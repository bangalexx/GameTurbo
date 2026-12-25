package com.example.gameturbo.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.gameturbo.data.Prefs

/**
 * Mengatur "DNS pribadi" (DNS-over-TLS) bawaan Android selama sesi bermain.
 * Butuh izin WRITE_SECURE_SETTINGS yang hanya bisa diberikan lewat ADB:
 *   adb shell pm grant <package> android.permission.WRITE_SECURE_SETTINGS
 */
object PrivateDns {

    /** kode -> (nama tampilan, hostname) */
    val presets: LinkedHashMap<String, Pair<String, String>> = linkedMapOf(
        "off" to ("Nonaktif" to ""),
        "cloudflare" to ("Cloudflare (1.1.1.1)" to "one.one.one.one"),
        "google" to ("Google (8.8.8.8)" to "dns.google"),
        "quad9" to ("Quad9 (9.9.9.9)" to "dns.quad9.net"),
    )

    private const val KEY_MODE = "private_dns_mode"
    private const val KEY_HOST = "private_dns_specifier"

    fun canWrite(c: Context): Boolean =
        ContextCompat.checkSelfPermission(c, Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    fun adbCommand(c: Context): String =
        "adb shell pm grant ${c.packageName} android.permission.WRITE_SECURE_SETTINGS"

    /** Terapkan DNS pilihan. Mengembalikan true bila berhasil. */
    fun apply(c: Context, code: String): Boolean {
        val hostname = presets[code]?.second.orEmpty()
        if (hostname.isEmpty() || !canWrite(c)) return false
        return try {
            val r = c.contentResolver
            // Simpan cadangan hanya sekali agar tidak menimpa nilai asli
            if (!Prefs.dnsApplied(c)) {
                Prefs.saveDnsBackup(
                    c,
                    Settings.Global.getString(r, KEY_MODE),
                    Settings.Global.getString(r, KEY_HOST),
                )
            }
            Settings.Global.putString(r, KEY_HOST, hostname)
            Settings.Global.putString(r, KEY_MODE, "hostname")
            true
        } catch (e: SecurityException) {
            false
        }
    }

    /** Kembalikan DNS ke pengaturan sebelum booster. Aman dipanggil berulang. */
    fun restore(c: Context) {
        if (!Prefs.dnsApplied(c)) return
        try {
            if (canWrite(c)) {
                val r = c.contentResolver
                Settings.Global.putString(r, KEY_MODE, Prefs.dnsBackupMode(c) ?: "opportunistic")
                Prefs.dnsBackupHost(c)?.let { Settings.Global.putString(r, KEY_HOST, it) }
            }
        } catch (e: SecurityException) {
            // diabaikan: izin dicabut di tengah jalan
        } finally {
            Prefs.clearDnsBackup(c)
        }
    }
}
