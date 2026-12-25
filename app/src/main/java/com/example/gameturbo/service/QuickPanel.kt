package com.example.gameturbo.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageView
import com.example.gameturbo.R
import kotlin.math.abs

/**
 * Ikon melayang yang bisa digeser dan menyelip ke tepi layar.
 *
 *  - Dilepas di dekat tepi: menempel ke tepi kiri/kanan, lalu setelah 3 detik tanpa
 *    sentuhan menyelip sehingga hanya sisi kecilnya yang terlihat (transparan).
 *  - Ketuk sisi yang terlihat, atau geser ke arah dalam layar, untuk memunculkannya lagi.
 *  - Geser keluar melewati tepi layar untuk langsung menyembunyikannya.
 *  - Saat tampil, ketuk untuk membuka halaman Alat game ([onOpenTools]).
 */
class QuickPanel(
    private val context: Context,
    private val onOpenTools: () -> Unit,
) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    private var size = dp(42)
    private var peek = dp(18)
    private var slop = dp(6)
    private val handler = Handler(Looper.getMainLooper())
    private val dockRunnable = Runnable { dock() }
    private var animator: ValueAnimator? = null

    private var attached = false
    private var docked = false
    private var onRight = false
    private var recording = false

    private val background = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(COLOR_IDLE)
        setStroke(dp(1), 0x33FFFFFF)
    }

    private val handle = ImageView(context).apply {
        setImageResource(R.drawable.ic_bolt)
        setColorFilter(0xFFFFFFFF.toInt())
        setPadding(dp(11), dp(11), dp(11), dp(11))
        background = this@QuickPanel.background
    }

    private val params = WindowManager.LayoutParams(
        size,
        size,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, // agar boleh sebagian keluar layar
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = 0
        y = dp(240)
    }

    init {
        attachDragAndTap()
        applyAppearance()
    }

    /** Terapkan ukuran dan ikon pilihan pengguna (dipanggil juga saat slider digeser). */
    fun applyAppearance() {
        val prefs = com.example.gameturbo.data.Prefs
        size = dp(prefs.getInt(context, "ic_size", 42))
        peek = size * 3 / 7
        params.width = size
        params.height = size
        val pad = size / 4
        handle.setPadding(pad, pad, pad, pad)
        handle.setImageResource(ICONS[prefs.getInt(context, "ic_icon", 0).coerceIn(0, ICONS.lastIndex)])
        if (attached) {
            params.x = targetX(docked)
            runCatching { wm.updateViewLayout(handle, params) }
        }
    }

    // ------------------------------------------------------------------
    // Siklus tampil
    // ------------------------------------------------------------------

    fun show() {
        if (attached) return
        current = this
        onRight = false
        params.x = 0
        wm.addView(handle, params)
        attached = true
        scheduleDock()
    }

    fun hide() {
        if (current === this) current = null
        cancelDock()
        animator?.cancel()
        if (!attached) return
        attached = false
        runCatching { wm.removeView(handle) }
    }

    /** Ikon berwarna merah redup saat sedang merekam. */
    fun setRecording(on: Boolean) {
        recording = on
        background.setColor(if (on) COLOR_RECORDING else COLOR_IDLE)
    }

    // ------------------------------------------------------------------
    // Menempel dan menyelip ke tepi
    // ------------------------------------------------------------------

    private fun screenWidth(): Int {
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(dm)
        return dm.widthPixels
    }

    /** Posisi X window: [dock] true = hanya [peek] yang terlihat. */
    private fun targetX(dock: Boolean): Int {
        val sw = screenWidth()
        return if (onRight) {
            if (dock) sw - peek else sw - size
        } else {
            if (dock) -(size - peek) else 0
        }
    }

    private fun animateX(target: Int) {
        animator?.cancel()
        if (!attached) {
            params.x = target
            return
        }
        animator = ValueAnimator.ofInt(params.x, target).apply {
            duration = 180
            addUpdateListener {
                params.x = it.animatedValue as Int
                if (attached) wm.updateViewLayout(handle, params)
            }
            start()
        }
    }

    private fun dock() {
        docked = true
        handle.animate().alpha(0.5f).setDuration(180).start()
        animateX(targetX(true))
    }

    private fun undock() {
        docked = false
        handle.animate().alpha(1f).setDuration(120).start()
        animateX(targetX(false))
        scheduleDock()
    }

    private fun scheduleDock() {
        handler.removeCallbacks(dockRunnable)
        handler.postDelayed(dockRunnable, 3000)
    }

    private fun cancelDock() {
        handler.removeCallbacks(dockRunnable)
    }

    // ------------------------------------------------------------------
    // Sentuhan
    // ------------------------------------------------------------------

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragAndTap() {
        handle.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var touchX = 0f
            private var touchY = 0f
            private var moved = false

            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        cancelDock()
                        animator?.cancel()
                        startX = params.x
                        startY = params.y
                        touchX = e.rawX
                        touchY = e.rawY
                        moved = false
                        // sensitivitas rendah = harus digeser lebih jauh sebelum dianggap geseran
                        val sens = com.example.gameturbo.data.Prefs.getInt(context, "ic_sens", 60)
                        slop = dp(2) + ((100 - sens) * density * 0.16f).toInt()
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - touchX).toInt()
                        val dy = (e.rawY - touchY).toInt()
                        if (!moved && (abs(dx) > slop || abs(dy) > slop)) {
                            moved = true
                            handle.animate().cancel()
                            handle.alpha = 1f
                        }
                        if (moved) {
                            params.x = startX + dx
                            params.y = (startY + dy).coerceIn(0, (context.resources.displayMetrics.heightPixels - size).coerceAtLeast(0))
                            if (attached) wm.updateViewLayout(handle, params)
                        }
                    }

                    MotionEvent.ACTION_UP -> {
                        if (!moved) {
                            if (docked) {
                                undock()
                            } else {
                                onOpenTools()
                                scheduleDock()
                            }
                        } else {
                            val sw = screenWidth()
                            onRight = params.x + size / 2 > sw / 2
                            val pushedOut = params.x < -size * 3 / 10 ||
                                params.x + size > sw + size * 3 / 10
                            if (pushedOut) dock() else undock()
                        }
                    }

                    MotionEvent.ACTION_CANCEL -> undock()
                }
                return true
            }
        })
    }

    companion object {
        var current: QuickPanel? = null
        val ICONS = listOf(
            R.drawable.ic_bolt, R.drawable.ic_power, R.drawable.ic_tune,
            R.drawable.ic_memory, R.drawable.ic_camera, R.drawable.ic_home,
        )
        val COLOR_IDLE = 0xE68B5CF6.toInt()
        val COLOR_RECORDING = 0xE6FF5A00.toInt()
    }
}
