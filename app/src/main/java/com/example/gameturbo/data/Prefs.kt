package com.example.gameturbo.data

import android.content.Context

data class BoosterSettings(
    val enableDnd: Boolean = true,
    val strictDnd: Boolean = false,
    val killBackground: Boolean = true,
    val showOverlay: Boolean = true,
    val keepScreenOn: Boolean = true,
    val autoStop: Boolean = true,
    val pingHost: String = "1.1.1.1",
    val quickPanel: Boolean = true,
    /** off | cloudflare | google | quad9 */
    val dnsMode: String = "off",
)

/** Pengaturan screenshot dan rekam layar (berlaku untuk semua game). */
data class CaptureSettings(
    /** png | jpg */
    val shotFormat: String = "png",
    /** detik: 0, 3, atau 5 */
    val shotDelay: Int = 0,
    /** tinggi sisi pendek: 720, 1080, atau 0 = asli (maks 1920 px) */
    val recHeight: Int = 0,
    /** 30 atau 60 */
    val recFps: Int = 30,
    /** low | mid | high */
    val recQuality: String = "mid",
    val recMic: Boolean = false,
)

data class GameStats(
    val sessions: Int,
    val seconds: Long,
    val avgPing: Int?,
)

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("gameturbo", Context.MODE_PRIVATE)

    // ---- Daftar game (urutan dipertahankan) ----

    fun games(c: Context): List<String> =
        (sp(c).getString("games", "") ?: "").split(",").filter { it.isNotBlank() }

    fun saveGames(c: Context, list: List<String>) {
        sp(c).edit().putString("games", list.joinToString(",")).apply()
    }

    // ---- Pengaturan booster (global atau per game) ----

    private fun prefix(pkg: String?) = if (pkg == null) "" else "g_${pkg}_"

    fun hasCustom(c: Context, pkg: String): Boolean = sp(c).getBoolean("custom_$pkg", false)

    fun setCustom(c: Context, pkg: String, value: Boolean) {
        sp(c).edit().putBoolean("custom_$pkg", value).apply()
    }

    /**
     * Pengaturan efektif. Jika [pkg] punya profil khusus, pakai profil itu;
     * jika tidak, pakai pengaturan global.
     */
    fun settings(c: Context, pkg: String? = null): BoosterSettings {
        val p = sp(c)
        val d = BoosterSettings()
        val x = if (pkg != null && hasCustom(c, pkg)) prefix(pkg) else ""
        return BoosterSettings(
            enableDnd = p.getBoolean("${x}dnd", d.enableDnd),
            strictDnd = p.getBoolean("${x}strict_dnd", d.strictDnd),
            killBackground = p.getBoolean("${x}kill_bg", d.killBackground),
            showOverlay = p.getBoolean("${x}overlay", d.showOverlay),
            keepScreenOn = p.getBoolean("${x}keep_on", d.keepScreenOn),
            autoStop = p.getBoolean("${x}auto_stop", d.autoStop),
            pingHost = p.getString("${x}ping_host", d.pingHost) ?: d.pingHost,
            quickPanel = p.getBoolean("${x}panel", d.quickPanel),
            dnsMode = p.getString("${x}dns_mode", d.dnsMode) ?: d.dnsMode,
        )
    }

    /** Simpan pengaturan global ([pkg] = null) atau profil khusus game. */
    fun saveSettings(c: Context, s: BoosterSettings, pkg: String? = null) {
        val x = prefix(pkg)
        sp(c).edit()
            .putBoolean("${x}dnd", s.enableDnd)
            .putBoolean("${x}strict_dnd", s.strictDnd)
            .putBoolean("${x}kill_bg", s.killBackground)
            .putBoolean("${x}overlay", s.showOverlay)
            .putBoolean("${x}keep_on", s.keepScreenOn)
            .putBoolean("${x}auto_stop", s.autoStop)
            .putString("${x}ping_host", s.pingHost)
            .putBoolean("${x}panel", s.quickPanel)
            .putString("${x}dns_mode", s.dnsMode)
            .apply()
    }

    // ---- Pengaturan tangkap layar ----

    fun capture(c: Context): CaptureSettings {
        val p = sp(c)
        val d = CaptureSettings()
        return CaptureSettings(
            shotFormat = p.getString("cap_shot_format", d.shotFormat) ?: d.shotFormat,
            shotDelay = p.getInt("cap_shot_delay", d.shotDelay),
            recHeight = p.getInt("cap_rec_height", d.recHeight),
            recFps = p.getInt("cap_rec_fps", d.recFps),
            recQuality = p.getString("cap_rec_quality", d.recQuality) ?: d.recQuality,
            recMic = p.getBoolean("cap_rec_mic", d.recMic),
        )
    }

    fun saveCapture(c: Context, s: CaptureSettings) {
        sp(c).edit()
            .putString("cap_shot_format", s.shotFormat)
            .putInt("cap_shot_delay", s.shotDelay)
            .putInt("cap_rec_height", s.recHeight)
            .putInt("cap_rec_fps", s.recFps)
            .putString("cap_rec_quality", s.recQuality)
            .putBoolean("cap_rec_mic", s.recMic)
            .apply()
    }

    // ---- Cadangan Private DNS (agar bisa dipulihkan walau proses mati) ----

    fun saveDnsBackup(c: Context, mode: String?, host: String?) {
        sp(c).edit()
            .putBoolean("dns_applied", true)
            .putString("dns_b_mode", mode)
            .putString("dns_b_host", host)
            .apply()
    }

    fun dnsApplied(c: Context): Boolean = sp(c).getBoolean("dns_applied", false)

    fun dnsBackupMode(c: Context): String? = sp(c).getString("dns_b_mode", null)

    fun dnsBackupHost(c: Context): String? = sp(c).getString("dns_b_host", null)

    fun clearDnsBackup(c: Context) {
        sp(c).edit().remove("dns_applied").remove("dns_b_mode").remove("dns_b_host").apply()
    }

    // ---- Cadangan DND (agar pulih walau proses mati) ----

    fun dndBackup(c: Context): Int? =
        if (sp(c).contains("dnd_prev")) sp(c).getInt("dnd_prev", 1) else null

    fun saveDndBackup(c: Context, filter: Int) {
        sp(c).edit().putInt("dnd_prev", filter).apply()
    }

    fun restoreDnd(c: Context) {
        val previous = dndBackup(c) ?: return
        val nm = c.getSystemService(android.app.NotificationManager::class.java)
        if (!nm.isNotificationPolicyAccessGranted) return
        // Android 15+: ALL hanya mematikan aturan DND milik aplikasi ini
        val all = android.app.NotificationManager.INTERRUPTION_FILTER_ALL
        nm.setInterruptionFilter(
            if (android.os.Build.VERSION.SDK_INT >= 35 || previous == 0) all else previous
        )
        sp(c).edit().remove("dnd_prev").apply()
    }

    // ---- Aplikasi mengambang pilihan pengguna ----

    fun floatApps(c: Context): List<String> =
        (sp(c).getString("float_apps", "") ?: "").split(",").filter { it.isNotBlank() }

    fun saveFloatApps(c: Context, list: List<String>) {
        sp(c).edit().putString("float_apps", list.joinToString(",")).apply()
    }

    // ---- Cadangan kecerahan ----

    fun backupBrightness(c: Context) {
        if (sp(c).contains("bri")) return
        val r = c.contentResolver
        sp(c).edit()
            .putInt("bri", android.provider.Settings.System.getInt(r, "screen_brightness", 128))
            .putInt("bri_mode", android.provider.Settings.System.getInt(r, "screen_brightness_mode", 1))
            .apply()
    }

    fun restoreBrightness(c: Context) {
        if (!sp(c).contains("bri") || !android.provider.Settings.System.canWrite(c)) return
        val r = c.contentResolver
        android.provider.Settings.System.putInt(r, "screen_brightness", sp(c).getInt("bri", 128))
        android.provider.Settings.System.putInt(r, "screen_brightness_mode", sp(c).getInt("bri_mode", 1))
        sp(c).edit().remove("bri").remove("bri_mode").apply()
    }

    fun getInt(c: Context, key: String, def: Int) = sp(c).getInt(key, def)
    fun putInt(c: Context, key: String, v: Int) = sp(c).edit().putInt(key, v).apply()

    // ---- Profil kecerahan dan volume per game ----

    fun profile(c: Context, pkg: String): Pair<Int, Int>? =
        sp(c).getString("pf_$pkg", null)?.split(",")?.takeIf { it.size == 2 }
            ?.let { it[0].toInt() to it[1].toInt() }

    fun saveProfile(c: Context, pkg: String, brightness: Int, volumePct: Int) {
        sp(c).edit().putString("pf_$pkg", "$brightness,$volumePct").apply()
    }

    fun clearProfile(c: Context, pkg: String) { sp(c).edit().remove("pf_$pkg").apply() }

    fun applyProfile(c: Context, pkg: String) {
        val (bri, vol) = profile(c, pkg) ?: return
        if (android.provider.Settings.System.canWrite(c)) {
            backupBrightness(c)
            val r = c.contentResolver
            android.provider.Settings.System.putInt(r, "screen_brightness_mode", 0)
            android.provider.Settings.System.putInt(r, "screen_brightness", bri.coerceIn(1, 255))
        }
        val am = c.getSystemService(android.media.AudioManager::class.java)
        val max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
        am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, vol * max / 100, 0)
    }

    fun getString(c: Context, key: String, def: String) = sp(c).getString(key, def) ?: def
    fun putString(c: Context, key: String, v: String) = sp(c).edit().putString(key, v).apply()

    // ---- Riwayat lonjakan ping ----

    fun lagLog(c: Context): List<String> =
        (sp(c).getString("lag_log", "") ?: "").split(";").filter { it.isNotBlank() }

    fun addLag(c: Context, line: String) {
        sp(c).edit().putString("lag_log", (lagLog(c) + line).takeLast(200).joinToString(";")).apply()
    }

    // ---- Statistik sesi ----

    fun addSession(c: Context, pkg: String, seconds: Long, pingSum: Long, pingCount: Long) {
        val p = sp(c)
        p.edit()
            .putInt("s_$pkg", p.getInt("s_$pkg", 0) + 1)
            .putLong("t_$pkg", p.getLong("t_$pkg", 0L) + seconds)
            .putLong("ps_$pkg", p.getLong("ps_$pkg", 0L) + pingSum)
            .putLong("pc_$pkg", p.getLong("pc_$pkg", 0L) + pingCount)
            .apply()
    }

    fun stats(c: Context, pkg: String): GameStats {
        val p = sp(c)
        val count = p.getLong("pc_$pkg", 0L)
        val avg = if (count > 0) (p.getLong("ps_$pkg", 0L) / count).toInt() else null
        return GameStats(
            sessions = p.getInt("s_$pkg", 0),
            seconds = p.getLong("t_$pkg", 0L),
            avgPing = avg,
        )
    }
}
