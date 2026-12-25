package com.example.gameturbo.service

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.gameturbo.CaptureActivity
import com.example.gameturbo.MainActivity
import com.example.gameturbo.R
import com.example.gameturbo.data.BoosterSettings
import com.example.gameturbo.data.Prefs
import com.example.gameturbo.util.Permissions
import com.example.gameturbo.util.PrivateDns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Service foreground yang aktif selama sesi bermain:
 *  - menyalakan DND (blokir notifikasi) lalu memulihkannya,
 *  - menutup proses latar belakang,
 *  - menampilkan overlay ping / RAM / suhu / baterai,
 *  - berhenti otomatis saat game ditinggalkan (jika izin Usage Access diberikan).
 */
class BoosterService : Service() {

    companion object {
        const val ACTION_START = "com.example.gameturbo.START"
        const val ACTION_STOP = "com.example.gameturbo.STOP"
        const val EXTRA_PACKAGE = "package"

        private const val CHANNEL_ID = "booster"
        private const val NOTIF_ID = 1

        /** Paket game yang sedang di-boost, atau null bila tidak ada. */
        val activePackage = MutableStateFlow<String?>(null)

        fun start(context: Context, pkg: String) {
            val intent = Intent(context, BoosterService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_PACKAGE, pkg)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BoosterService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var monitorJob: Job? = null
    private var recordingJob: Job? = null
    private var pauseJob: Job? = null
    private var recordControls: RecordControls? = null
    private var panel: QuickPanel? = null
    private var tools: GameToolsPanel? = null

    private var running = false
    private var pkg = ""
    private var settings = BoosterSettings()
    private var startTime = 0L
    private var pingSum = 0L
    private var pingCount = 0L
    private var maxTemp = 0f
    private var startBattery = 0

    private var overlayView: TextView? = null
    private var previousFilter = NotificationManager.INTERRUPTION_FILTER_ALL
    private var dndChanged = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopBooster()
            }

            ACTION_START -> {
                val target = intent.getStringExtra(EXTRA_PACKAGE)
                if (target == null) {
                    stopSelf()
                } else if (!running) {
                    begin(target)
                }
            }

            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        finish()
        scope.cancel()
        super.onDestroy()
    }

    // ------------------------------------------------------------------
    // Siklus hidup sesi
    // ------------------------------------------------------------------

    private fun begin(target: String) {
        running = true
        pkg = target
        settings = Prefs.settings(this, target)
        startTime = SystemClock.elapsedRealtime()
        pingSum = 0
        pingCount = 0
        maxTemp = 0f
        startBattery = batteryPercent()
        AppCache.load(this)
        preflight()

        createChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
        activePackage.value = target

        if (settings.enableDnd) applyDnd()
        if (settings.dnsMode != "off") {
            if (!PrivateDns.apply(this, settings.dnsMode)) {
                Toast.makeText(
                    this,
                    "DNS cepat tidak aktif: izin WRITE_SECURE_SETTINGS belum diberikan (lihat Pengaturan)",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
        if (settings.killBackground && Build.VERSION.SDK_INT < 34) {
            val n = killBackground()
            Toast.makeText(this, "Game Turbo: $n aplikasi latar belakang ditutup", Toast.LENGTH_SHORT).show()
        }
        if (settings.showOverlay) showOverlay()
        if (settings.quickPanel) showPanel()
        Crosshair.show(this)
        Prefs.applyProfile(this, target)

        monitorJob = scope.launch { monitor() }
    }

    private fun stopBooster() {
        finish()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Pembersihan idempoten: aman dipanggil berkali-kali. */
    private fun finish() {
        if (!running) return
        running = false
        monitorJob?.cancel()
        recordingJob?.cancel()
        tools?.hide()
        tools = null
        panel?.hide()
        panel = null
        if (CaptureService.recording.value) CaptureService.stop(this)
        removeOverlay()
        restoreDnd()
        PrivateDns.restore(this)

        val seconds = (SystemClock.elapsedRealtime() - startTime) / 1000
        if (seconds >= 5) Prefs.addSession(this, pkg, seconds, pingSum, pingCount)
        Prefs.restoreBrightness(this)
        if (seconds >= 60) showSummary(seconds)
        activePackage.value = null
        GameToolsPanel.floating.clear()
        Crosshair.hide(this)
        recordControls?.hide()
        recordControls = null
        pauseJob?.cancel()
    }

    // ------------------------------------------------------------------
    // Monitor: ping, overlay, auto-stop
    // ------------------------------------------------------------------

    private suspend fun monitor() {
        var lastQuery = System.currentTimeMillis()
        var lastForeground: String? = null
        var awaySince = 0L
        var hotWarned = false

        while (currentCoroutineContext().isActive) {
            val host = settings.pingHost.ifBlank { "1.1.1.1" }
            val ping = withContext(Dispatchers.IO) { measurePing(host) }
            recordLag(ping)
            if (ping >= 0) {
                pingSum += ping
                pingCount++
            }
            overlayView?.text = overlayText(ping)

            val temp = (registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                ?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
            if (temp > maxTemp) maxTemp = temp
            if (temp >= 43f && !hotWarned) {
                hotWarned = true
                Toast.makeText(this, "Baterai panas (${temp.toInt()}°C). Istirahatkan HP sebentar.", Toast.LENGTH_LONG).show()
            } else if (temp < 40f) hotWarned = false

            if (settings.autoStop && Permissions.usageGranted(this)) {
                val now = System.currentTimeMillis()
                foregroundSince(lastQuery, now)?.let { lastForeground = it }
                lastQuery = now

                val fg = lastForeground
                val elapsed = SystemClock.elapsedRealtime() - startTime
                val away = fg != null &&
                    fg != pkg &&
                    fg != packageName &&
                    fg !in GameToolsPanel.floating &&
                    fg !in setOf(
                        "com.android.systemui", "com.android.permissioncontroller",
                        "com.google.android.permissioncontroller",
                        "com.google.android.gms", "com.android.vending"
                    )
                if (!away) awaySince = 0L
                else if (awaySince == 0L) awaySince = SystemClock.elapsedRealtime()
                if (elapsed > 15_000 && away && SystemClock.elapsedRealtime() - awaySince >= 8_000) {
                    stopBooster()
                    return
                }
            }
            delay(2000)
        }
    }

    /** Waktu koneksi TCP (ms) ke host:443, atau -1 jika gagal. */
    private fun measurePing(host: String): Int {
        val start = SystemClock.elapsedRealtime()
        return try {
            Socket().use { it.connect(InetSocketAddress(host, 443), 1500) }
            (SystemClock.elapsedRealtime() - start).toInt()
        } catch (e: Exception) {
            -1
        }
    }

    private fun foregroundSince(from: Long, to: Long): String? {
        val usm = getSystemService(UsageStatsManager::class.java)
        val events = usm.queryEvents(from, to)
        val e = UsageEvents.Event()
        var last: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            @Suppress("DEPRECATION")
            if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) last = e.packageName
        }
        return last
    }

    // ------------------------------------------------------------------
    // DND
    // ------------------------------------------------------------------

    private fun applyDnd() {
        val nm = getSystemService(NotificationManager::class.java)
        if (!nm.isNotificationPolicyAccessGranted) return
        previousFilter = Prefs.dndBackup(this) ?: nm.currentInterruptionFilter
        Prefs.saveDndBackup(this, previousFilter)
        nm.setInterruptionFilter(
            if (settings.strictDnd) NotificationManager.INTERRUPTION_FILTER_ALARMS
            else NotificationManager.INTERRUPTION_FILTER_PRIORITY
        )
        dndChanged = true
    }

    private fun restoreDnd() {
        if (!dndChanged) return
        dndChanged = false
        Prefs.restoreDnd(this)
    }

    // ------------------------------------------------------------------
    // Pembersih RAM
    // ------------------------------------------------------------------

    private fun killBackground(): Int {
        val am = getSystemService(ActivityManager::class.java)
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        var count = 0
        packageManager.queryIntentActivities(launcher, 0).forEach { ri ->
            val info = ri.activityInfo.applicationInfo
            val p = info.packageName
            if (p == pkg || p == packageName) return@forEach
            if ((info.flags and ApplicationInfo.FLAG_SYSTEM) != 0) return@forEach
            am.killBackgroundProcesses(p)
            count++
        }
        return count
    }

    // ------------------------------------------------------------------
    // Overlay
    // ------------------------------------------------------------------

    private fun showOverlay() {
        if (!Settings.canDrawOverlays(this)) return

        val tv = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 11f
            setPadding(16, 8, 16, 8)
            setBackgroundColor(0x99000000.toInt())
            text = "Memuat..."
        }
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (settings.keepScreenOn) flags = flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = Prefs.getInt(this@BoosterService, "info_x", 24)
            y = Prefs.getInt(this@BoosterService, "info_y", 96)
        }
        val wm = getSystemService(WindowManager::class.java)
        // geser dengan satu jari; posisi disimpan
        var startX = 0; var startY = 0; var touchX = 0f; var touchY = 0f
        tv.setOnTouchListener { v, e ->
            val dm = resources.displayMetrics
            when (e.action) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    startX = lp.x; startY = lp.y; touchX = e.rawX; touchY = e.rawY
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    lp.x = (startX + (e.rawX - touchX)).toInt()
                        .coerceIn(0, (dm.widthPixels - v.width).coerceAtLeast(0))
                    lp.y = (startY + (e.rawY - touchY)).toInt()
                        .coerceIn(0, (dm.heightPixels - v.height).coerceAtLeast(0))
                    runCatching { wm.updateViewLayout(v, lp) }
                }
                android.view.MotionEvent.ACTION_UP -> {
                    Prefs.putInt(this, "info_x", lp.x)
                    Prefs.putInt(this, "info_y", lp.y)
                }
            }
            true
        }
        wm.addView(tv, lp)
        overlayView = tv
    }

    // ------------------------------------------------------------------
    // Panel cepat (screenshot / rekam layar)
    // ------------------------------------------------------------------

    private fun showPanel() {
        if (!Settings.canDrawOverlays(this)) return
        val toolsPanel = GameToolsPanel(this, toolsHost)
        tools = toolsPanel
        val p = QuickPanel(context = this, onOpenTools = { toolsPanel.toggle() })
        p.show()
        panel = p
        recordingJob = scope.launch {
            CaptureService.recording.collect {
                panel?.setRecording(it)
                tools?.onRecordingChanged()
                if (it) {
                    val rc = recordControls ?: RecordControls(
                        this@BoosterService,
                        onTogglePause = { CaptureService.togglePause(this@BoosterService) },
                        onStop = { CaptureService.stop(this@BoosterService) },
                    ).also { c -> recordControls = c }
                    rc.show()
                } else recordControls?.hide()
            }
        }
        pauseJob = scope.launch { CaptureService.paused.collect { recordControls?.setPaused(it) } }
    }

    /** Aksi yang dipanggil dari halaman Alat game. */
    private val toolsHost = object : GameToolsPanel.Host {
        override fun gameLabel(): String = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)

        override fun screenshot() {
            if (CaptureService.recording.value) {
                Toast.makeText(this@BoosterService, "Hentikan rekaman dulu", Toast.LENGTH_SHORT).show()
            } else {
                launchCapture(CaptureService.MODE_SHOT)
            }
        }

        override fun toggleRecord() {
            if (CaptureService.recording.value) CaptureService.stop(this@BoosterService)
            else launchCapture(CaptureService.MODE_RECORD)
        }

        override fun cleanRam() {
            val n = killBackground()
            Toast.makeText(
                this@BoosterService, "$n aplikasi latar belakang ditutup", Toast.LENGTH_SHORT
            ).show()
        }

        override fun isDndOn(): Boolean = dndChanged

        override fun toggleDnd() {
            if (dndChanged) {
                restoreDnd()
            } else if (Permissions.dndGranted(this@BoosterService)) {
                applyDnd()
            } else {
                Toast.makeText(
                    this@BoosterService,
                    "Izin Jangan Ganggu belum diberikan (buka Game Turbo > Beranda)",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        override fun isInfoOverlayOn(): Boolean = overlayView != null

        override fun toggleInfoOverlay() {
            if (overlayView != null) removeOverlay() else showOverlay()
        }

        override fun openApp() {
            startActivity(
                Intent(this@BoosterService, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }

        override fun stopBooster() {
            this@BoosterService.stopBooster()
        }
    }

    private fun launchCapture(mode: String) {
        startActivity(
            Intent(this, CaptureActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(CaptureActivity.EXTRA_MODE, mode)
        )
    }

    private fun removeOverlay() {
        overlayView?.let {
            runCatching { getSystemService(WindowManager::class.java).removeView(it) }
        }
        overlayView = null
    }

    private var lastLag = 0L

    /** Catat lonjakan ping (timeout atau 150 ms ke atas), paling sering sekali per 30 detik. */
    private fun recordLag(ping: Int) {
        val now = System.currentTimeMillis()
        if ((ping >= 0 && ping < 150) || now - lastLag < 30_000) return
        lastLag = now
        val hour = java.text.SimpleDateFormat("yyyyMMddHH", java.util.Locale.US).format(java.util.Date(now))
        Prefs.addLag(this, "$hour|${networkType().replace("|", "").replace(";", "")}|$ping")
    }

    /** Cek hal yang sering mengganggu sebelum main; tampil sebagai notifikasi bila ada masalah. */
    private fun preflight() {
        val issues = mutableListOf<String>()
        if (getSystemService(android.os.PowerManager::class.java).isPowerSaveMode)
            issues += "Mode hemat baterai aktif, performa bisa dibatasi"
        val cm = getSystemService(android.net.ConnectivityManager::class.java)
        if (cm.activeNetwork == null) issues += "Tidak ada koneksi internet"
        else if (cm.restrictBackgroundStatus == android.net.ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED)
            issues += "Hemat data aktif"
        val b = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryPercent()
        val charging = (b?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val temp = (b?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10
        if (level < 20 && !charging) issues += "Baterai tinggal $level%"
        if (temp >= 40) issues += "Suhu sudah $temp\u00B0C sebelum main"
        if (android.os.StatFs(filesDir.path).availableBytes < 1_000_000_000L) issues += "Penyimpanan hampir penuh"
        if (issues.isEmpty()) return
        val nm = getSystemService(android.app.NotificationManager::class.java)
        nm.createNotificationChannel(
            android.app.NotificationChannel("check", "Cek sebelum main", android.app.NotificationManager.IMPORTANCE_DEFAULT)
        )
        nm.notify(
            91, NotificationCompat.Builder(this, "check")
                .setSmallIcon(com.example.gameturbo.R.drawable.ic_memory)
                .setContentTitle("Cek sebelum main")
                .setContentText(issues.first())
                .setStyle(NotificationCompat.BigTextStyle().bigText(issues.joinToString("\n") { "\u2022 $it" }))
                .setAutoCancel(true)
                .build()
        )
    }

    private fun batteryPercent(): Int =
        getSystemService(BatteryManager::class.java)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

    private fun showSummary(seconds: Long) {
        val used = (startBattery - batteryPercent()).coerceAtLeast(0)
        val ping = if (pingCount > 0) "${pingSum / pingCount} ms" else "-"
        val text = "Durasi ${seconds / 60} menit\nBaterai terpakai $used%\n" +
            "Suhu tertinggi ${maxTemp.toInt()}°C\nPing rata-rata $ping"
        val nm = getSystemService(android.app.NotificationManager::class.java)
        nm.createNotificationChannel(
            android.app.NotificationChannel(
                "summary", "Ringkasan sesi", android.app.NotificationManager.IMPORTANCE_DEFAULT
            )
        )
        nm.notify(
            90, NotificationCompat.Builder(this, "summary")
                .setSmallIcon(com.example.gameturbo.R.drawable.ic_memory)
                .setContentTitle("Ringkasan sesi")
                .setContentText("Durasi ${seconds / 60} menit, baterai $used%")
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .build()
        )
    }

    private fun tone(text: String, color: Int) =
        android.text.SpannableString(text).apply {
            setSpan(android.text.style.ForegroundColorSpan(color), 0, length, 0)
        }

    private fun overlayText(ping: Int): CharSequence {
        val am = getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val freeMb = mi.availMem / 1_048_576
        val usedPct = if (mi.totalMem > 0) 100 - (mi.availMem * 100 / mi.totalMem) else 0

        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val temp = (battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
        val scale = (battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
        val batteryPct = level * 100 / scale

        val good = 0xFF2EF2B0.toInt()
        val warn = 0xFFFFE600.toInt()
        val bad = 0xFFFF4D8D.toInt()
        val pingColor = if (ping < 0) bad else if (ping < 60) good else if (ping < 120) warn else bad
        val tempColor = if (temp < 40f) good else if (temp < 43f) warn else bad
        val pingText = if (ping >= 0) "$ping ms" else "timeout"
        return android.text.SpannableStringBuilder()
            .append("Ping ").append(tone(pingText, pingColor)).append(" | ${networkType()}\n")
            .append("RAM terpakai $usedPct% (bebas $freeMb MB)\n")
            .append("Suhu ").append(tone("${"%.1f".format(temp)}°C", tempColor))
            .append(" | Baterai $batteryPct%")
    }

    private fun networkType(): String {
        val cm = getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "Offline"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WiFi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Seluler"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Lainnya"
        }
    }

    // ------------------------------------------------------------------
    // Notifikasi foreground
    // ------------------------------------------------------------------

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID, "Mode booster", NotificationManager.IMPORTANCE_LOW
        ).apply { description = "Ditampilkan selama Game Turbo aktif" }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val stop = PendingIntent.getService(
            this, 0,
            Intent(this, BoosterService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val open = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val label = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bolt)
            .setContentTitle("Game Turbo aktif")
            .setContentText(label)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(0, "Hentikan", stop)
            .build()
    }
}
