package com.example.gameturbo.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/** Membagikan file APK aplikasi ini lewat Bluetooth, WhatsApp, Nearby Share, dll. */
object ShareApp {
    fun share(context: Context) {
        runCatching {
            val dir = File(context.cacheDir, "share").apply { mkdirs() }
            val apk = File(dir, "GameTurbo.apk")
            File(context.applicationInfo.sourceDir).copyTo(apk, overwrite = true)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, "Game Turbo - aplikasi booster game")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(send, "Bagikan aplikasi").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure {
            android.widget.Toast.makeText(context, "Gagal membagikan aplikasi", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}
