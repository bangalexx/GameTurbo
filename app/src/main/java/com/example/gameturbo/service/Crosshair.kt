package com.example.gameturbo.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.example.gameturbo.data.Prefs

/** Gambar crosshair: dipakai untuk overlay di layar dan untuk pratinjau di panel. */
class CrosshairView(context: Context, private val style: Int, private val color: Int) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

    override fun onDraw(canvas: Canvas) {
        val s = minOf(width, height).toFloat()
        val w = (s / 14f).coerceAtLeast(2f)
        // lintasan 1: garis tepi gelap agar terlihat di latar terang; lintasan 2: warna asli
        for (outline in listOf(true, false)) {
            paint.color = if (outline) 0xCC000000.toInt() else color
            val sw = if (outline) w + 3f else w
            drawShape(canvas, s / 2f - 3f, sw, outline)
        }
    }

    private fun drawShape(c: Canvas, r: Float, sw: Float, outline: Boolean) {
        val cx = width / 2f
        val cy = height / 2f
        paint.strokeWidth = sw
        fun ring(rad: Float) { paint.style = Paint.Style.STROKE; c.drawCircle(cx, cy, rad, paint) }
        fun dot(rad: Float) { paint.style = Paint.Style.FILL; c.drawCircle(cx, cy, rad + if (outline) 1.5f else 0f, paint) }
        fun plus(from: Float, to: Float) {
            paint.style = Paint.Style.STROKE
            c.drawLine(cx - to, cy, cx - from, cy, paint); c.drawLine(cx + from, cy, cx + to, cy, paint)
            c.drawLine(cx, cy - to, cx, cy - from, paint); c.drawLine(cx, cy + from, cx, cy + to, paint)
        }
        when (style) {
            0 -> plus(0f, r)
            1 -> { ring(r * 0.9f); plus(0f, r * 0.5f) }
            2 -> dot(r * 0.22f)
            3 -> { ring(r * 0.8f); dot(sw * 0.6f) }
            4 -> plus(r * 0.3f, r)
            else -> { ring(r * 0.85f); dot(r * 0.14f) }
        }
    }
}

/** Overlay crosshair di tengah layar; tidak menghalangi sentuhan. */
object Crosshair {
    val STYLE_NAMES = listOf("Plus", "Plus dalam lingkaran", "Titik", "Lingkaran", "Plus berjarak", "Titik dalam lingkaran")
    val COLORS = listOf(0xFF00E5FF, 0xFFFF3D9A, 0xFF39FF14, 0xFFFFE600, 0xFFFF2D2D, 0xFFFFFFFF, 0xFF8B5CFF).map { it.toInt() }

    private var view: View? = null

    fun isOn(c: Context) = Prefs.getInt(c, "xh_on", 0) == 1
    fun style(c: Context) = Prefs.getInt(c, "xh_style", 1)
    fun color(c: Context) = Prefs.getInt(c, "xh_color", COLORS[0])
    fun sizeDp(c: Context) = Prefs.getInt(c, "xh_size", 40)

    /** Pasang ulang sesuai pengaturan terkini (atau lepas bila dimatikan). */
    fun show(c: Context) {
        hide(c)
        if (!isOn(c)) return
        val d = c.resources.displayMetrics.density
        val size = (sizeDp(c) * d).toInt()
        val v = CrosshairView(c, style(c), color(c))
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            x = (Prefs.getInt(c, "xh_x", 0) * d).toInt()
            y = (Prefs.getInt(c, "xh_y", 0) * d).toInt()
        }
        runCatching { c.getSystemService(WindowManager::class.java).addView(v, lp); view = v }
    }

    fun hide(c: Context) {
        view?.let { v -> runCatching { c.getSystemService(WindowManager::class.java).removeView(v) } }
        view = null
    }
}
