package com.bolhaia.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.bolhaia.app.overlay.BubbleOverlayService

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val prefs = getSharedPreferences("bolha_prefs", Context.MODE_PRIVATE)
        val opacitySeek = findViewById<SeekBar>(R.id.seekOpacity)
        val opacityLabel = findViewById<TextView>(R.id.tvOpacityValue)
        val savedOpacity = (prefs.getFloat("bubble_opacity", 0.72f) * 100).toInt()

        opacitySeek.progress = savedOpacity
        opacityLabel.text = "Translucidez: $savedOpacity%"

        opacitySeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val safe = progress.coerceIn(35, 100)
                opacityLabel.text = "Translucidez: $safe%"
                prefs.edit().putFloat("bubble_opacity", safe / 100f).apply()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        findViewById<Button>(R.id.btnOverlayPermission).setOnClickListener {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }

        findViewById<Button>(R.id.btnAccessibilityPermission).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        findViewById<Button>(R.id.btnStartBubble).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(
                    this,
                    "Ative primeiro a permissão 'Sobrepor a outros apps'.",
                    Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }
            val intent = Intent(this, BubbleOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
            Toast.makeText(this, "Bolha ativada! Minimize o app e teste.", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnStopBubble).setOnClickListener {
            stopService(Intent(this, BubbleOverlayService::class.java))
            Toast.makeText(this, "Bolha desativada.", Toast.LENGTH_SHORT).show()
        }
    }
}
