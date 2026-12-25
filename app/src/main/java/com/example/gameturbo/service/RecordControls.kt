package com.example.gameturbo.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

/** Tombol Jeda dan Stop yang muncul di layar selama merekam. Bisa digeser lewat pegangan kiri. */
class RecordControls(
    private val context: Context,
    private val onTogglePause: () -> Unit,
    private val onStop: () -> Unit,
) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private val d = context.resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()

    private val pauseBtn = label("\u23F8", 0xFF22D3EE.toInt()).apply { setOnClickListener { onTogglePause() } }
    private val stopBtn = label("\u23F9", 0xFFFF5A7A.toInt()).apply { setOnClickListener { onStop() } }
    private val grip = label("\u22EE", 0xFFB9AEE6.toInt())

    private val bar = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(6), dp(4), dp(6), dp(4))
        background = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(0xE60B0720.toInt())
            setStroke(dp(1), 0x668B5CF6)
        }
        addView(grip); addView(pauseBtn); addView(stopBtn)
    }

    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(28) }

    private var attached = false

    init { attachDrag() }

    private fun label(text: String, color: Int) = TextView(context).apply {
        this.text = text
        textSize = 20f
        setTextColor(color)
        gravity = Gravity.CENTER
        minWidth = dp(40); minHeight = dp(40)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDrag() {
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f
        grip.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = params.x; sy = params.y; tx = e.rawX; ty = e.rawY }
                MotionEvent.ACTION_MOVE -> {
                    params.x = sx + (e.rawX - tx).toInt()
                    params.y = (sy + (e.rawY - ty).toInt()).coerceAtLeast(0)
                    if (attached) runCatching { wm.updateViewLayout(bar, params) }
                }
            }
            true
        }
    }

    fun setPaused(paused: Boolean) {
        pauseBtn.text = if (paused) "\u25B6" else "\u23F8"
        (bar.background as GradientDrawable).setStroke(dp(1), if (paused) 0xFFFFFFFF.toInt() else 0x668B5CF6)
    }

    fun show() {
        if (attached) return
        attached = runCatching { wm.addView(bar, params) }.isSuccess
    }

    fun hide() {
        if (!attached) return
        attached = false
        runCatching { wm.removeView(bar) }
    }
}
