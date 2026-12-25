package com.example.gameturbo.service

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Space
import android.widget.TextView
import com.example.gameturbo.R
import com.example.gameturbo.data.CaptureSettings
import com.example.gameturbo.data.Prefs

/**
 * Halaman "Alat game": kartu melayang di atas game dengan ikon aksi cepat,
 * slider volume, dan halaman pengaturan screenshot / rekam layar.
 * Ketuk area gelap di luar kartu atau tombol X untuk menutup.
 */
class GameToolsPanel(
    private val context: Context,
    private val host: Host,
) {
    interface Host {
        fun gameLabel(): String
        fun screenshot()
        fun toggleRecord()
        fun cleanRam()
        fun isDndOn(): Boolean
        fun toggleDnd()
        fun isInfoOverlayOn(): Boolean
        fun toggleInfoOverlay()
        fun openApp()
        fun stopBooster()
    }

    private val wm = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    private var root: FrameLayout? = null
    private var content: LinearLayout? = null
    private var page = PAGE_MAIN

    private val params = WindowManager.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    )

    // ------------------------------------------------------------------
    // Tampil / sembunyi
    // ------------------------------------------------------------------

    fun toggle() {
        if (root != null) hide() else show()
    }

    fun show() {
        if (root != null) return
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(dm)
        val landscape = dm.widthPixels > dm.heightPixels
        val cardWidth = minOf(if (landscape) dp(620) else dp(340), dm.widthPixels - dp(32))
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        val maxHeight = (dm.heightPixels * 0.88f).toInt()

        val list = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(18))
        }
        val scroll = MaxHeightScrollView(context, maxHeight).apply {
            isVerticalScrollBarEnabled = false
            addView(list)
        }
        val card = FrameLayout(context).apply {
            background = rounded(COLOR_CARD, 24, stroke = true)
            isClickable = true // agar ketukan di kartu tidak menutup panel
            addView(scroll)
        }
        val scrim = FrameLayout(context).apply {
            setBackgroundColor(COLOR_SCRIM)
            setOnClickListener { hide() }
            addView(card, FrameLayout.LayoutParams(cardWidth, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        }

        content = list
        root = scrim
        page = PAGE_MAIN
        render()
        wm.addView(scrim, params)
    }

    fun hide() {
        root?.let { runCatching { wm.removeView(it) } }
        root = null
        content = null
    }

    /** Dipanggil saat status rekaman berubah agar tombol Rekam ikut diperbarui. */
    fun onRecordingChanged() {
        if (root != null && page == PAGE_MAIN) render()
    }

    private fun render() {
        when (page) {
            PAGE_SETTINGS -> showSettings()
            PAGE_APPS -> showAppPicker()
            PAGE_CROSSHAIR -> showCrosshair()
            PAGE_ICON -> showIconSettings()
            else -> showMain()
        }
    }

    // ------------------------------------------------------------------
    // Halaman utama
    // ------------------------------------------------------------------

    private fun showMain() {
        val c = content ?: return
        c.removeAllViews()
        val recording = CaptureService.recording.value

        c.addView(
            header(
                title = "Alat game",
                subtitle = if (recording) "Sedang merekam layar" else host.gameLabel(),
                back = false,
            )
        )

        val tiles = listOfNotNull(
            tile(R.drawable.ic_camera, "Screenshot") {
                hide(); host.screenshot()
            },
            tile(
                if (recording) R.drawable.ic_stop else R.drawable.ic_videocam,
                if (recording) "Stop rekam" else "Rekam layar",
                active = recording,
            ) {
                hide(); host.toggleRecord()
            },
            if (android.os.Build.VERSION.SDK_INT < 34)
                tile(R.drawable.ic_memory, "Bersihkan RAM") { host.cleanRam() } else null,
            tile(R.drawable.ic_dnd, "Jangan ganggu", active = host.isDndOn()) {
                host.toggleDnd(); render()
            },
            tile(R.drawable.ic_visibility, "Info overlay", active = host.isInfoOverlayOn()) {
                host.toggleInfoOverlay(); render()
            },
            tile(R.drawable.ic_bolt, "Crosshair", active = Crosshair.isOn(context)) {
                page = PAGE_CROSSHAIR; render()
            },
            tile(R.drawable.ic_bolt, "Ikon melayang") { page = PAGE_ICON; render() },
            tile(R.drawable.ic_tune, "Pengaturan") {
                page = PAGE_SETTINGS; render()
            },
            tile(R.drawable.ic_home, "Buka Game Turbo") {
                hide(); host.openApp()
            },
            tile(R.drawable.ic_power, "Stop booster", danger = true) {
                hide(); host.stopBooster()
            },
        )
        val cols = if (context.resources.displayMetrics.let { it.widthPixels > it.heightPixels }) 6 else COLUMNS
        tiles.chunked(cols).forEach { rowTiles ->
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            rowTiles.forEach { row.addView(it, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)) }
            repeat(cols - rowTiles.size) {
                row.addView(Space(context), LinearLayout.LayoutParams(0, 1, 1f))
            }
            c.addView(row, lp(top = 14))
        }

        c.addView(volumeRow(), lp(top = 18))
        c.addView(brightnessRow(), lp(top = 10))
        c.addView(profileRow(), lp(top = 8))
        c.addView(fieldLabel("Buka di jendela mengambang"), lp(top = 14))
        c.addView(appsRow(), lp(top = 8))
    }

    private fun profileRow(): View {
        val pkg = BoosterService.activePackage.value
        val saved = pkg?.let { Prefs.profile(context, it) } != null
        fun button(label: String, onTap: () -> Unit) = tv(label, 12f, true, COLOR_ACCENT).apply {
            gravity = Gravity.CENTER
            background = rounded(COLOR_TILE, 14)
            setOnClickListener { onTap() }
        }
        val row = LinearLayout(context)
        row.addView(button(if (saved) "Perbarui profil game" else "Simpan profil game") {
            if (pkg == null) return@button
            val am = context.getSystemService(android.media.AudioManager::class.java)
            val vol = am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) * 100 /
                am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
            val bri = android.provider.Settings.System.getInt(
                context.contentResolver, "screen_brightness", 128)
            Prefs.saveProfile(context, pkg, bri, vol)
            android.widget.Toast.makeText(context, "Kecerahan dan volume disimpan", android.widget.Toast.LENGTH_SHORT).show()
            render()
        }, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(8) })
        if (saved) row.addView(button("Hapus") {
            pkg?.let { Prefs.clearProfile(context, it) }; render()
        }, LinearLayout.LayoutParams(dp(80), dp(40)))
        return row
    }

    private fun brightnessRow(): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(COLOR_TILE, 16)
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        row.addView(tv("\u2600", 18f, false, COLOR_MUTED))
        if (!android.provider.Settings.System.canWrite(context)) {
            row.addView(tv("  Ketuk untuk izinkan atur kecerahan", 12f, false, COLOR_TEXT).apply {
                setPadding(0, dp(8), 0, dp(8))
            })
            row.setOnClickListener {
                hide()
                floating.add("com.android.settings")
                context.startActivity(
                    android.content.Intent(
                        android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        android.net.Uri.parse("package:${context.packageName}")
                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            return row
        }
        val resolver = context.contentResolver
        val key = android.provider.Settings.System.SCREEN_BRIGHTNESS
        val seek = SeekBar(context).apply {
            max = 254
            progress = android.provider.Settings.System.getInt(resolver, key, 128) - 1
            progressTintList = ColorStateList.valueOf(COLOR_ACCENT)
            thumbTintList = ColorStateList.valueOf(COLOR_ACCENT)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    Prefs.backupBrightness(context)
                    android.provider.Settings.System.putInt(
                        resolver, android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE, 0
                    )
                    android.provider.Settings.System.putInt(resolver, key, p + 1)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        row.addView(seek, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return row
    }

    private fun appsRow(): View {
        if (AppCache.apps == null) {
            AppCache.load(context) { if (page == PAGE_MAIN) render() }
            return tv("Memuat aplikasi...", 12f, false, COLOR_MUTED)
        }
        val pm = context.packageManager
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val chosen = Prefs.floatApps(context)
        AppCache.apps.orEmpty()
            .filter { it.packageName in chosen }
            .forEach { app ->
                val icon = ImageView(context).apply {
                    setImageDrawable(app.icon)
                    contentDescription = app.label
                    setOnClickListener { hide(); openFloating(app.packageName) }
                }
                row.addView(icon, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(12) })
            }
        row.addView(
            tv("+", 24f, true, COLOR_ACCENT).apply {
                gravity = Gravity.CENTER
                background = rounded(COLOR_TILE, 14)
                contentDescription = "Pilih aplikasi"
                setOnClickListener { page = PAGE_APPS; render() }
            },
            LinearLayout.LayoutParams(dp(44), dp(44))
        )
        return android.widget.HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
        }
    }

    private fun showIconSettings() {
        val c = content ?: return
        c.removeAllViews()
        c.addView(header("Ikon melayang", "Ukuran, ikon, dan sensitivitas geser", back = true))

        fun slider(label: String, key: String, min: Int, max: Int, def: Int) {
            c.addView(fieldLabel(label), lp(top = 14))
            c.addView(SeekBar(context).apply {
                this.max = max - min
                progress = Prefs.getInt(context, key, def) - min
                progressTintList = ColorStateList.valueOf(COLOR_ACCENT)
                thumbTintList = ColorStateList.valueOf(COLOR_ACCENT)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                        if (!fromUser) return
                        Prefs.putInt(context, key, p + min)
                        QuickPanel.current?.applyAppearance()
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }, lp(top = 4))
        }
        slider("Ukuran", "ic_size", 28, 72, 42)
        slider("Sensitivitas geser (rendah = tidak mudah bergeser saat diketuk)", "ic_sens", 0, 100, 60)

        c.addView(fieldLabel("Ikon"), lp(top = 14))
        val chosen = Prefs.getInt(context, "ic_icon", 0)
        val row = LinearLayout(context)
        QuickPanel.ICONS.forEachIndexed { i, res ->
            val box = FrameLayout(context).apply {
                background = rounded(COLOR_TILE, 14)
                if (i == chosen) foreground = outline(COLOR_ACCENT, 14)
                addView(ImageView(context).apply {
                    setImageResource(res)
                    setColorFilter(COLOR_TEXT)
                }, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
                setOnClickListener {
                    Prefs.putInt(context, "ic_icon", i)
                    QuickPanel.current?.applyAppearance()
                    render()
                }
            }
            row.addView(box, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(6) })
        }
        c.addView(row, lp(top = 8))
    }

    private fun showCrosshair() {
        val c = content ?: return
        c.removeAllViews()
        c.addView(header("Crosshair", "Titik bidik di tengah layar", back = true))
        fun change(key: String, v: Int) { Prefs.putInt(context, key, v); Crosshair.show(context); render() }

        val on = Crosshair.isOn(context)
        c.addView(tv(if (on) "Crosshair: AKTIF" else "Crosshair: MATI", 14f, true,
            if (on) COLOR_ON_ACCENT else COLOR_TEXT).apply {
            gravity = Gravity.CENTER
            background = rounded(if (on) COLOR_ACCENT else COLOR_TILE, 14)
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener { change("xh_on", if (on) 0 else 1) }
        }, lp(top = 12))

        c.addView(fieldLabel("Bentuk"), lp(top = 14))
        val color = Crosshair.color(context)
        for (rowStart in listOf(0, 3)) {
            val row = LinearLayout(context)
            for (i in rowStart until rowStart + 3) {
                val selected = i == Crosshair.style(context)
                val box = FrameLayout(context).apply {
                    background = rounded(COLOR_TILE, 14)
                    if (selected) foreground = outline(COLOR_ACCENT, 14)
                    contentDescription = Crosshair.STYLE_NAMES[i]
                    addView(CrosshairView(context, i, color), FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER))
                    setOnClickListener { change("xh_style", i) }
                }
                row.addView(box, LinearLayout.LayoutParams(0, dp(64), 1f).apply { marginEnd = dp(8) })
            }
            c.addView(row, lp(top = 8))
        }

        c.addView(fieldLabel("Warna"), lp(top = 14))
        val colors = LinearLayout(context)
        Crosshair.COLORS.forEach { col ->
            val dot = View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(col)
                    if (col == color) setStroke(dp(3), 0xFFFFFFFF.toInt())
                }
                setOnClickListener { change("xh_color", col) }
            }
            colors.addView(dot, LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(10) })
        }
        c.addView(colors, lp(top = 8))

        c.addView(fieldLabel("Ukuran"), lp(top = 14))
        c.addView(SeekBar(context).apply {
            max = 64
            progress = Crosshair.sizeDp(context) - 16
            progressTintList = ColorStateList.valueOf(COLOR_ACCENT)
            thumbTintList = ColorStateList.valueOf(COLOR_ACCENT)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    Prefs.putInt(context, "xh_size", p + 16)
                    Crosshair.show(context)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }, lp(top = 4))

        c.addView(fieldLabel("Geser posisi"), lp(top = 14))
        val moves = LinearLayout(context)
        listOf("\u25C0" to ("xh_x" to -2), "\u25B2" to ("xh_y" to -2),
            "\u25BC" to ("xh_y" to 2), "\u25B6" to ("xh_x" to 2)).forEach { (label, move) ->
            moves.addView(tv(label, 16f, true, COLOR_ACCENT).apply {
                gravity = Gravity.CENTER
                background = rounded(COLOR_TILE, 14)
                setOnClickListener {
                    Prefs.putInt(context, move.first, Prefs.getInt(context, move.first, 0) + move.second)
                    Crosshair.show(context)
                }
            }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(8) })
        }
        c.addView(moves, lp(top = 8))
    }

    private fun showAppPicker() {
        val c = content ?: return
        c.removeAllViews()
        c.addView(header("Pilih aplikasi", "Ketuk untuk menambah atau menghapus", back = true))
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val initial = Prefs.floatApps(context)
        val all = AppCache.apps.orEmpty().sortedByDescending { it.packageName in initial }

        fun fill(query: String) {
            box.removeAllViews()
            all.filter { it.label.contains(query, ignoreCase = true) }.forEach { app ->
                val mark = tv("", 18f, true, COLOR_ACCENT)
                fun refresh() {
                    mark.text = if (app.packageName in Prefs.floatApps(context)) "\u2611" else "\u2610"
                }
                refresh()
                val row = LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    background = rounded(COLOR_TILE, 14)
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    addView(ImageView(context).apply { setImageDrawable(app.icon) },
                        LinearLayout.LayoutParams(dp(32), dp(32)))
                    addView(tv(app.label, 13f, false, COLOR_TEXT).apply { setPadding(dp(12), 0, dp(8), 0) },
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    addView(mark)
                    setOnClickListener {
                        val now = Prefs.floatApps(context)
                        Prefs.saveFloatApps(
                            context,
                            if (app.packageName in now) now - app.packageName else now + app.packageName
                        )
                        refresh()
                    }
                }
                box.addView(row, lp(top = 8))
            }
        }

        val search = android.widget.EditText(context).apply {
            hint = "Cari aplikasi"
            setHintTextColor(COLOR_MUTED)
            setTextColor(COLOR_TEXT)
            textSize = 14f
            isSingleLine = true
            background = rounded(COLOR_TILE, 14)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            // jendela panel perlu fokus agar keyboard bisa muncul
            setOnTouchListener { _, e ->
                if (e.action == android.view.MotionEvent.ACTION_DOWN) {
                    params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
                    root?.let { runCatching { wm.updateViewLayout(it, params) } }
                }
                false
            }
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) { fill(s?.toString().orEmpty()) }
            })
        }
        c.addView(search, lp(top = 12))
        c.addView(box)
        fill("")
    }

    private fun openFloating(target: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(target) ?: return
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        val dm = context.resources.displayMetrics
        val options = android.app.ActivityOptions.makeBasic()
        options.launchBounds = android.graphics.Rect(
            dm.widthPixels / 2, dm.heightPixels / 8,
            dm.widthPixels - dp(16), dm.heightPixels * 7 / 8
        )
        // 5 = mode jendela bebas (freeform); diabaikan bila HP tidak mendukung
        runCatching {
            android.app.ActivityOptions::class.java
                .getMethod("setLaunchWindowingMode", Int::class.javaPrimitiveType)
                .invoke(options, 5)
        }
        floating.add(target)
        runCatching { context.startActivity(intent, options.toBundle()) }
    }

    private fun volumeRow(): View {
        val am = context.getSystemService(AudioManager::class.java)
        val maxVolume = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(COLOR_TILE, 16)
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        row.addView(
            ImageView(context).apply {
                setImageResource(R.drawable.ic_volume)
                setColorFilter(COLOR_MUTED)
            },
            LinearLayout.LayoutParams(dp(22), dp(22))
        )
        val seek = SeekBar(context).apply {
            max = maxVolume
            progress = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            progressTintList = ColorStateList.valueOf(COLOR_ACCENT)
            thumbTintList = ColorStateList.valueOf(COLOR_ACCENT)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) am.setStreamVolume(AudioManager.STREAM_MUSIC, p, 0)
                }

                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        row.addView(seek, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(8)
        })
        return row
    }

    // ------------------------------------------------------------------
    // Halaman pengaturan tangkap layar
    // ------------------------------------------------------------------

    private fun showSettings() {
        val c = content ?: return
        c.removeAllViews()
        val s = Prefs.capture(context)

        c.addView(header("Pengaturan tangkap layar", "Berlaku untuk semua game", back = true))

        // Screenshot
        c.addView(sectionLabel("SCREENSHOT"), lp(top = 18))
        c.addView(fieldLabel("Format"), lp(top = 8))
        c.addView(
            chips(listOf("PNG", "JPG"), if (s.shotFormat == "jpg") 1 else 0) { i ->
                save(s.copy(shotFormat = if (i == 1) "jpg" else "png"))
            },
            lp(top = 6)
        )
        c.addView(fieldLabel("Timer"), lp(top = 12))
        val delays = listOf(0, 3, 5)
        c.addView(
            chips(listOf("Langsung", "3 dtk", "5 dtk"), delays.indexOf(s.shotDelay).coerceAtLeast(0)) { i ->
                save(s.copy(shotDelay = delays[i]))
            },
            lp(top = 6)
        )

        // Rekam layar
        c.addView(sectionLabel("REKAM LAYAR"), lp(top = 22))
        c.addView(fieldLabel("Resolusi"), lp(top = 8))
        val heights = listOf(720, 1080, 0)
        c.addView(
            chips(listOf("720p", "1080p", "Asli"), heights.indexOf(s.recHeight).coerceAtLeast(0)) { i ->
                save(s.copy(recHeight = heights[i]))
            },
            lp(top = 6)
        )
        c.addView(fieldLabel("Frame rate"), lp(top = 12))
        val fpsList = listOf(30, 60)
        c.addView(
            chips(listOf("30 fps", "60 fps"), fpsList.indexOf(s.recFps).coerceAtLeast(0)) { i ->
                save(s.copy(recFps = fpsList[i]))
            },
            lp(top = 6)
        )
        c.addView(fieldLabel("Kualitas"), lp(top = 12))
        val qualities = listOf("low", "mid", "high")
        c.addView(
            chips(listOf("Hemat", "Standar", "Tinggi"), qualities.indexOf(s.recQuality).coerceAtLeast(0)) { i ->
                save(s.copy(recQuality = qualities[i]))
            },
            lp(top = 6)
        )
        c.addView(fieldLabel("Suara"), lp(top = 12))
        c.addView(
            chips(listOf("Tanpa suara", "Mikrofon"), if (s.recMic) 1 else 0) { i ->
                save(s.copy(recMic = i == 1))
            },
            lp(top = 6)
        )
        if (s.recMic) {
            c.addView(
                tv("Izin mikrofon akan diminta saat Anda mulai merekam. Audio game tidak ikut terekam.", 11f, false, COLOR_MUTED),
                lp(top = 8)
            )
        }
    }

    private fun save(s: CaptureSettings) {
        Prefs.saveCapture(context, s)
        showSettings()
    }

    // ------------------------------------------------------------------
    // Komponen UI
    // ------------------------------------------------------------------

    private fun header(title: String, subtitle: String?, back: Boolean): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(
            if (back) iconButton(R.drawable.ic_back) { page = PAGE_MAIN; render() } else badge(),
            LinearLayout.LayoutParams(dp(40), dp(40))
        )
        val texts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(8), 0)
            addView(tv(title, 18f, true, COLOR_TEXT))
            if (subtitle != null) addView(tv(subtitle, 12f, false, COLOR_MUTED))
        }
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(iconButton(R.drawable.ic_close) { hide() }, LinearLayout.LayoutParams(dp(40), dp(40)))
        return row
    }

    private fun badge(): View = FrameLayout(context).apply {
        background = rounded(COLOR_ACCENT_BG, 14)
        addView(
            ImageView(context).apply {
                setImageResource(R.drawable.ic_bolt)
                setColorFilter(COLOR_ACCENT)
            },
            FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER)
        )
    }

    private fun iconButton(icon: Int, onClick: () -> Unit): View = FrameLayout(context).apply {
        background = rounded(COLOR_TILE, 20)
        setOnClickListener { onClick() }
        addView(
            ImageView(context).apply {
                setImageResource(icon)
                setColorFilter(COLOR_MUTED)
            },
            FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER)
        )
    }

    private fun tile(
        icon: Int,
        label: String,
        active: Boolean = false,
        danger: Boolean = false,
        onClick: () -> Unit,
    ): View {
        val tint = when {
            danger -> COLOR_DANGER
            active -> COLOR_ACCENT
            else -> COLOR_TEXT
        }
        val box = FrameLayout(context).apply {
            background = rounded(if (active) COLOR_ACCENT_BG else COLOR_TILE, 16)
            addView(
                ImageView(context).apply {
                    setImageResource(icon)
                    setColorFilter(tint)
                },
                FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER)
            )
        }
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(2), dp(4), dp(2), dp(4))
            setOnClickListener { onClick() }
            addView(box, LinearLayout.LayoutParams(dp(52), dp(52)))
            addView(
                tv(label, 11f, false, if (active) COLOR_ACCENT else COLOR_MUTED).apply {
                    gravity = Gravity.CENTER
                    maxLines = 2
                    setPadding(0, dp(6), 0, 0)
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
        }
    }

    private fun chips(options: List<String>, selected: Int, onSelect: (Int) -> Unit): View {
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        options.forEachIndexed { i, label ->
            val on = i == selected
            val chip = tv(label, 12f, on, if (on) COLOR_ON_ACCENT else COLOR_TEXT).apply {
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(10), dp(4), dp(10))
                background = rounded(if (on) COLOR_ACCENT else COLOR_TILE, 12)
                setOnClickListener { onSelect(i) }
            }
            row.addView(
                chip,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (i > 0) marginStart = dp(6)
                }
            )
        }
        return row
    }

    private fun sectionLabel(text: String) = tv(text, 11f, true, COLOR_ACCENT).apply { letterSpacing = 0.1f }

    private fun fieldLabel(text: String) = tv(text, 12f, false, COLOR_MUTED)

    private fun tv(text: String, sp: Float, bold: Boolean, color: Int) = TextView(context).apply {
        this.text = text
        textSize = sp
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun rounded(color: Int, radiusDp: Int, stroke: Boolean = false) = GradientDrawable().apply {
        cornerRadius = dp(radiusDp).toFloat()
        setColor(color)
        if (stroke) setStroke(dp(1), 0x22FFFFFF)
    }

    /** Hanya garis tepi berwarna, tanpa isi. */
    private fun outline(color: Int, radiusDp: Int) = GradientDrawable().apply {
        cornerRadius = dp(radiusDp).toFloat()
        setColor(0)
        setStroke(dp(2), color)
    }

    private fun lp(top: Int) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dp(top) }

    /** ScrollView yang tingginya dibatasi agar kartu tidak melebihi layar. */
    private class MaxHeightScrollView(context: Context, private val maxHeight: Int) : ScrollView(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            super.onMeasure(
                widthMeasureSpec,
                MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST)
            )
        }
    }

    companion object {
        /** Aplikasi yang dibuka dari panel, agar booster tidak berhenti otomatis. */
        val floating = mutableSetOf<String>()

        const val PAGE_MAIN = 0
        const val PAGE_SETTINGS = 1
        const val PAGE_APPS = 2
        const val PAGE_CROSSHAIR = 3
        const val PAGE_ICON = 4
        const val COLUMNS = 4

        val COLOR_SCRIM = 0x99050A18.toInt()
        val COLOR_CARD = 0xF2160F38.toInt()
        val COLOR_TILE = 0xFF241A56.toInt()
        val COLOR_TEXT = 0xFFEAEAFB.toInt()
        val COLOR_MUTED = 0xFFB9AEE6.toInt()
        val COLOR_ACCENT = 0xFF22D3EE.toInt()
        val COLOR_ACCENT_BG = 0xFF0E4A5C.toInt()
        val COLOR_ON_ACCENT = 0xFF0B0720.toInt()
        val COLOR_DANGER = 0xFFFF6B35.toInt()
    }
}
