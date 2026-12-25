package com.example.gameturbo.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.gameturbo.R
import com.example.gameturbo.data.Prefs
import com.example.gameturbo.util.Permissions

/** Memantau game yang dibuka dan menyalakan booster otomatis. */
class GameWatcherService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var current: String? = null
    private var handled: String? = null
    private var lastQuery = System.currentTimeMillis() - 10 * 60_000L

    private val tick = object : Runnable {
        override fun run() {
            if (!enabled(this@GameWatcherService)) { stopSelf(); return }
            check()
            handler.postDelayed(this, 2500)
        }
    }

    private fun check() {
        val now = System.currentTimeMillis()
        val events = getSystemService(UsageStatsManager::class.java).queryEvents(lastQuery, now)
        lastQuery = now
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) current = e.packageName
        }
        val fg = current ?: return
        if (fg != handled) handled = null
        if (fg in Prefs.games(this) && handled == null && BoosterService.activePackage.value == null) {
            handled = fg
            BoosterService.start(this, fg)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("watch", "Pemantau game", NotificationManager.IMPORTANCE_MIN)
        )
        val n = NotificationCompat.Builder(this, "watch")
            .setSmallIcon(R.drawable.ic_memory)
            .setContentTitle("Booster otomatis aktif")
            .setContentText("Menunggu game dibuka")
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(77, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(77, n)
        handler.removeCallbacks(tick)
        handler.post(tick)
        return START_STICKY
    }

    override fun onDestroy() { handler.removeCallbacks(tick) }
    override fun onBind(i: Intent?): IBinder? = null

    companion object {
        fun enabled(c: Context) = Prefs.getInt(c, "auto_on", 0) == 1 && Permissions.usageGranted(c)

        /** Jalankan atau hentikan pemantau sesuai pengaturan. */
        fun sync(c: Context) {
            val i = Intent(c, GameWatcherService::class.java)
            if (enabled(c)) runCatching { ContextCompat.startForegroundService(c, i) } else c.stopService(i)
        }
    }
}

class BootReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { GameWatcherService.sync(c) }
}
