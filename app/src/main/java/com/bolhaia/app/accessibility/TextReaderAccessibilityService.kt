package com.bolhaia.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class TextReaderAccessibilityService : AccessibilityService() {

    private var lastMatchedNode: AccessibilityNodeInfo? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Leitura feita sob demanda quando o usuário solta a bolha sobre o texto.
    }

    override fun onInterrupt() {
        instance = null
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    fun findTextAtScreenPoint(x: Int, y: Int): String? {
        val root = rootInActiveWindow ?: return null
        val candidate = findDeepestTextNode(root, x, y)
        lastMatchedNode = candidate
        return candidate?.text?.toString()?.takeIf { it.isNotBlank() }
    }

    fun replaceLastNodeText(newText: String): Boolean {
        val node = lastMatchedNode ?: return false
        if (!node.isEditable) return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, newText)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun findDeepestTextNode(
        node: AccessibilityNodeInfo,
        x: Int,
        y: Int
    ): AccessibilityNodeInfo? {
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (!rect.contains(x, y)) return null

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val deeper = findDeepestTextNode(child, x, y)
            if (deeper != null) return deeper
        }

        val hasText = !node.text.isNullOrBlank()
        return if (hasText) node else null
    }

    companion object {
        @Volatile
        var instance: TextReaderAccessibilityService? = null
    }
}
