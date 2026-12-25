package com.example.gameturbo

import android.Manifest
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.example.gameturbo.data.Prefs
import com.example.gameturbo.service.CaptureService

/**
 * Activity transparan yang hanya meminta izin (mikrofon bila dipilih, lalu tangkap layar),
 * kemudian menyerahkan hasilnya ke [CaptureService] dan langsung menutup diri.
 */
class CaptureActivity : ComponentActivity() {

    companion object {
        const val EXTRA_MODE = "mode"
    }

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        val mode = intent.getStringExtra(EXTRA_MODE)
        if (result.resultCode == RESULT_OK && data != null && mode != null) {
            CaptureService.start(this, mode, result.resultCode, data)
        } else {
            Toast.makeText(this, "Izin tangkap layar ditolak", Toast.LENGTH_SHORT).show()
        }
        finish()
    }

    private val micLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(
                this, "Izin mikrofon ditolak, merekam tanpa suara", Toast.LENGTH_SHORT
            ).show()
        }
        requestProjection()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mode = intent.getStringExtra(EXTRA_MODE)
        if (mode == null) {
            finish()
            return
        }
        if (savedInstanceState != null) return

        val needMic = mode == CaptureService.MODE_RECORD && Prefs.capture(this).recMic &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        if (needMic) micLauncher.launch(Manifest.permission.RECORD_AUDIO) else requestProjection()
    }

    private fun requestProjection() {
        val manager = getSystemService(MediaProjectionManager::class.java)
        projectionLauncher.launch(manager.createScreenCaptureIntent())
    }
}
