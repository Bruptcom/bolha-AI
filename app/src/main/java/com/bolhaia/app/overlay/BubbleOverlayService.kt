package com.bolhaia.app.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.bolhaia.app.R
import com.bolhaia.app.accessibility.TextReaderAccessibilityService
import com.bolhaia.app.ai.AiAction
import com.bolhaia.app.ai.GeminiRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

class BubbleOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var bubbleView: View
    private lateinit var bubbleParams: WindowManager.LayoutParams

    private var panelView: View? = null
    private var lastTargetNodeText: String = ""
    private var lastResultText: String = ""

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val gemini = GeminiRepository()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        setupBubbleView()
    }

    private fun startAsForeground() {
        val channelId = "bolha_ia_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "BolhaIA ativa",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("BolhaIA está flutuando")
            .setContentText("Arraste a bolha sobre qualquer texto para usar a IA.")
            .setSmallIcon(R.drawable.ic_bubble_ai)
            .setOngoing(true)
            .build()
        startForeground(1001, notification)
    }

    private fun setupBubbleView() {
        val prefs = getSharedPreferences("bolha_prefs", Context.MODE_PRIVATE)
        val opacity = prefs.getFloat("bubble_opacity", 0.72f).coerceIn(0.35f, 1.0f)

        bubbleView = LayoutInflater.from(this).inflate(R.layout.overlay_bubble, null)
        bubbleView.alpha = opacity

        val icon = bubbleView.findViewById<ImageView>(R.id.bubbleIcon)
        icon.setImageResource(R.drawable.ic_bubble_ai)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        bubbleParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 420
        }

        bubbleView.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var touchX = 0f
            private var touchY = 0f
            private var moved = false

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = bubbleParams.x
                        startY = bubbleParams.y
                        touchX = event.rawX
                        touchY = event.rawY
                        moved = false
                        bubbleView.animate().alpha(1f).setDuration(120).start()
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - touchX).toInt()
                        val dy = (event.rawY - touchY).toInt()
                        if (abs(dx) > 10 || abs(dy) > 10) moved = true
                        bubbleParams.x = startX + dx
                        bubbleParams.y = startY + dy
                        windowManager.updateViewLayout(bubbleView, bubbleParams)
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        bubbleView.animate().alpha(opacity).setDuration(180).start()
                        if (!moved) {
                            // Toque rápido: lê texto focado ou área de transferência
                            inspectTextAt(event.rawX.toInt(), event.rawY.toInt())
                        } else {
                            // Arrastou e soltou sobre um texto na tela
                            inspectTextAt(event.rawX.toInt(), event.rawY.toInt())
                        }
                        return true
                    }
                }
                return false
            }
        })

        windowManager.addView(bubbleView, bubbleParams)
    }

    private fun inspectTextAt(screenX: Int, screenY: Int) {
        val service = TextReaderAccessibilityService.instance
        val textFound = service?.findTextAtScreenPoint(screenX, screenY)
            ?: readFromClipboard()

        if (textFound.isNullOrBlank()) {
            Toast.makeText(
                this,
                "Nenhum texto detectado aqui. Solte sobre uma mensagem ou copie o texto.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        lastTargetNodeText = textFound
        showActionPanel(textFound)
    }

    private fun readFromClipboard(): String? {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val item = clipboard.primaryClip?.getItemAt(0)
        return item?.coerceToText(this)?.toString()
    }

    private fun showActionPanel(sourceText: String) {
        dismissPanel()

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val view = LayoutInflater.from(this).inflate(R.layout.overlay_action_panel, null)
        val preview = view.findViewById<TextView>(R.id.tvOriginalPreview)
        val resultView = view.findViewById<TextView>(R.id.tvResult)
        val summaryView = view.findViewById<TextView>(R.id.tvSummary)
        val progress = view.findViewById<ProgressBar>(R.id.progressAi)
        val resultContainer = view.findViewById<LinearLayout>(R.id.resultContainer)

        preview.text = sourceText.take(180) + if (sourceText.length > 180) "…" else ""

        fun runAction(action: AiAction) {
            progress.visibility = View.VISIBLE
            resultContainer.visibility = View.GONE
            val prefs = getSharedPreferences("bolha_prefs", Context.MODE_PRIVATE)
            val targetLang = prefs.getString("target_lang", "en") ?: "en"

            scope.launch {
                val response = gemini.processText(sourceText, action, targetLang)
                progress.visibility = View.GONE
                resultContainer.visibility = View.VISIBLE
                response.onSuccess { res ->
                    lastResultText = res.result
                    resultView.text = res.result
                    summaryView.text = res.summary
                }.onFailure { err ->
                    lastResultText = ""
                    resultView.text = err.message ?: "Erro ao consultar a IA."
                    summaryView.text = "Verifique a conexão e o endpoint configurado."
                }
            }
        }

        view.findViewById<View>(R.id.btnCorrect).setOnClickListener { runAction(AiAction.CORRIGIR) }
        view.findViewById<View>(R.id.btnTranslate).setOnClickListener { runAction(AiAction.TRADUZIR) }
        view.findViewById<View>(R.id.btnEmoji).setOnClickListener { runAction(AiAction.EMOJI) }
        view.findViewById<View>(R.id.btnSum).setOnClickListener { runAction(AiAction.SOMAR) }

        view.findViewById<View>(R.id.btnCopy).setOnClickListener {
            if (lastResultText.isNotBlank()) {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("BolhaIA", lastResultText))
                Toast.makeText(this, "Copiado!", Toast.LENGTH_SHORT).show()
            }
        }

        view.findViewById<View>(R.id.btnApply).setOnClickListener {
            if (lastResultText.isNotBlank()) {
                val replaced = TextReaderAccessibilityService.instance
                    ?.replaceLastNodeText(lastResultText) == true
                if (!replaced) {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("BolhaIA", lastResultText))
                    Toast.makeText(this, "Texto copiado (campo somente leitura).", Toast.LENGTH_SHORT).show()
                }
                dismissPanel()
            }
        }

        view.findViewById<View>(R.id.btnClose).setOnClickListener { dismissPanel() }

        val panelParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = 48
        }

        panelView = view
        windowManager.addView(view, panelParams)
    }

    private fun dismissPanel() {
        panelView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
            panelView = null
        }
    }

    override fun onDestroy() {
        scope.cancel()
        dismissPanel()
        if (::bubbleView.isInitialized) {
            try { windowManager.removeView(bubbleView) } catch (_: Exception) {}
        }
        super.onDestroy()
    }
}
