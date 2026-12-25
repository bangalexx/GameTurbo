package com.example.gameturbo.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.DisplayMetrics
import android.view.WindowManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.example.gameturbo.R
import com.example.gameturbo.data.CaptureSettings
import com.example.gameturbo.data.Prefs
import kotlinx.coroutines.flow.MutableStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Menangkap layar lewat MediaProjection.
 *  - MODE_SHOT   : satu screenshot, disimpan ke Pictures/GameTurbo.
 *  - MODE_RECORD : rekam layar (tanpa suara), disimpan ke Movies/GameTurbo.
 * Setiap aksi meminta izin sistem lewat [com.example.gameturbo.CaptureActivity].
 */
class CaptureService : Service() {

    companion object {
        const val MODE_SHOT = "shot"
        const val MODE_RECORD = "record"

        private const val EXTRA_MODE = "mode"
        private const val EXTRA_CODE = "code"
        private const val EXTRA_DATA = "data"
        private const val ACTION_STOP = "com.example.gameturbo.CAPTURE_STOP"
        private const val ACTION_PAUSE = "com.example.gameturbo.CAPTURE_PAUSE"
        private const val CHANNEL_ID = "capture"
        private const val NOTIF_ID = 2

        /** True selama perekaman layar berjalan. */
        val recording = MutableStateFlow(false)
        val paused = MutableStateFlow(false)

        fun togglePause(context: Context) {
            runCatching {
                context.startService(Intent(context, CaptureService::class.java).setAction(ACTION_PAUSE))
            }
        }

        fun start(context: Context, mode: String, resultCode: Int, data: Intent) {
            val intent = Intent(context, CaptureService::class.java)
                .putExtra(EXTRA_MODE, mode)
                .putExtra(EXTRA_CODE, resultCode)
                .putExtra(EXTRA_DATA, data)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, CaptureService::class.java))
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var projection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var recorder: MediaRecorder? = null
    private var recordPfd: ParcelFileDescriptor? = null
    private var recordUri: Uri? = null
    private var started = false
    private var cap = CaptureSettings()
    private var withAudio = false
    private var cleaned = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_PAUSE) {
            runCatching {
                if (paused.value) recorder?.resume() else recorder?.pause()
                paused.value = !paused.value
            }
            return START_STICKY
        }
        if (started) return START_NOT_STICKY

        val mode = intent?.getStringExtra(EXTRA_MODE)
        val code = intent?.getIntExtra(EXTRA_CODE, 0) ?: 0
        val data = intent?.let { IntentCompat.getParcelableExtra(it, EXTRA_DATA, Intent::class.java) }
        if (mode == null || data == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        started = true
        cap = Prefs.capture(this)
        withAudio = mode == MODE_RECORD && cap.recMic &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

        createChannel()
        var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        if (withAudio && Build.VERSION.SDK_INT >= 30) {
            type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        }
        startForeground(NOTIF_ID, buildNotification(mode), type)

        try {
            val manager = getSystemService(MediaProjectionManager::class.java)
            val p = manager.getMediaProjection(code, data)
            val callback = object : MediaProjection.Callback() {
                override fun onStop() {
                    handler.post { stopSelf() }
                }
            }
            p.registerCallback(callback, handler)
            projection = p
            projectionCallback = callback

            when (mode) {
                MODE_SHOT -> {
                    if (cap.shotDelay > 0) {
                        Toast.makeText(
                            this, "Screenshot dalam ${cap.shotDelay} detik", Toast.LENGTH_SHORT
                        ).show()
                    }
                    handler.postDelayed({ takeScreenshot() }, 500L + cap.shotDelay * 1000L)
                }
                MODE_RECORD -> startRecording()
                else -> stopSelf()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Gagal memulai tangkap layar", Toast.LENGTH_SHORT).show()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    // ------------------------------------------------------------------
    // Screenshot
    // ------------------------------------------------------------------

    private fun takeScreenshot() {
        val p = projection ?: return
        val (w, h, dpi) = realSize()
        val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        imageReader = reader
        var done = false

        reader.setOnImageAvailableListener({ r ->
            val image = try {
                r.acquireLatestImage()
            } catch (e: Exception) {
                null
            } ?: return@setOnImageAvailableListener

            if (done) {
                image.close()
                return@setOnImageAvailableListener
            }
            done = true

            val plane = image.planes[0]
            val pixelStride = plane.pixelStride
            val rowPadding = plane.rowStride - pixelStride * w
            val padded = Bitmap.createBitmap(
                w + rowPadding / pixelStride, h, Bitmap.Config.ARGB_8888
            )
            padded.copyPixelsFromBuffer(plane.buffer)
            image.close()
            val bitmap = if (padded.width != w) {
                Bitmap.createBitmap(padded, 0, 0, w, h).also { padded.recycle() }
            } else padded

            Thread {
                val ok = saveBitmap(bitmap)
                handler.post {
                    Toast.makeText(
                        this,
                        if (ok) "Screenshot disimpan di Pictures/GameTurbo"
                        else "Gagal menyimpan screenshot",
                        Toast.LENGTH_SHORT
                    ).show()
                    stopSelf()
                }
            }.start()
        }, handler)

        virtualDisplay = p.createVirtualDisplay(
            "gameturbo-shot", w, h, dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface, null, handler
        )
    }

    private fun saveBitmap(bitmap: Bitmap): Boolean {
        val jpg = cap.shotFormat == "jpg"
        val values = ContentValues().apply {
            put(
                MediaStore.MediaColumns.DISPLAY_NAME,
                "GameTurbo_${timestamp()}." + if (jpg) "jpg" else "png"
            )
            put(MediaStore.MediaColumns.MIME_TYPE, if (jpg) "image/jpeg" else "image/png")
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/GameTurbo"
            )
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return false
        return try {
            contentResolver.openOutputStream(uri)?.use {
                if (jpg) bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)
                else bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            contentResolver.update(uri, values, null, null)
            true
        } catch (e: Exception) {
            contentResolver.delete(uri, null, null)
            false
        } finally {
            bitmap.recycle()
        }
    }

    // ------------------------------------------------------------------
    // Rekam layar
    // ------------------------------------------------------------------

    private fun startRecording() {
        val p = projection ?: return
        val (w, h, dpi) = realSize()

        // Skala sesuai pengaturan; hasil dibuat genap agar encoder H.264 menerima
        val scale = if (cap.recHeight > 0) {
            min(1f, cap.recHeight.toFloat() / min(w, h))
        } else {
            min(1f, 1920f / max(w, h))
        }
        val rw = ((w * scale).toInt() / 2) * 2
        val rh = ((h * scale).toInt() / 2) * 2

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "GameTurbo_${timestamp()}.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                "${Environment.DIRECTORY_MOVIES}/GameTurbo"
            )
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        val pfd = uri?.let { contentResolver.openFileDescriptor(it, "w") }
        if (uri == null || pfd == null) {
            Toast.makeText(this, "Tidak bisa membuat file rekaman", Toast.LENGTH_SHORT).show()
            stopSelf()
            return
        }
        recordUri = uri
        recordPfd = pfd

        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        if (withAudio) r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setVideoSource(MediaRecorder.VideoSource.SURFACE)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
        if (withAudio) {
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(128_000)
            r.setAudioSamplingRate(44_100)
        }
        r.setVideoSize(rw, rh)
        r.setVideoFrameRate(cap.recFps)
        val baseBitrate = when (cap.recQuality) {
            "low" -> 4_000_000
            "high" -> 14_000_000
            else -> 8_000_000
        }
        r.setVideoEncodingBitRate(if (cap.recFps >= 60) baseBitrate * 3 / 2 else baseBitrate)
        r.setOutputFile(pfd.fileDescriptor)
        r.prepare()
        recorder = r

        virtualDisplay = p.createVirtualDisplay(
            "gameturbo-rec", rw, rh, dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            r.surface, null, handler
        )
        r.start()
        recording.value = true
    }

    // ------------------------------------------------------------------
    // Pembersihan (idempoten)
    // ------------------------------------------------------------------

    private fun cleanup() {
        if (cleaned) return
        cleaned = true
        handler.removeCallbacksAndMessages(null)

        val r = recorder
        if (r != null) {
            var ok = true
            try {
                r.stop()
            } catch (e: RuntimeException) {
                ok = false // rekaman terlalu singkat / tidak valid
            }
            r.release()
            recorder = null

            runCatching { recordPfd?.close() }
            recordPfd = null
            recordUri?.let { uri ->
                if (ok) {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    contentResolver.update(uri, values, null, null)
                    Toast.makeText(
                        this, "Rekaman disimpan di Movies/GameTurbo", Toast.LENGTH_SHORT
                    ).show()
                } else {
                    contentResolver.delete(uri, null, null)
                }
            }
            recordUri = null
        }

        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null

        projectionCallback?.let { runCatching { projection?.unregisterCallback(it) } }
        runCatching { projection?.stop() }
        projection = null
        recording.value = false
        paused.value = false
    }

    // ------------------------------------------------------------------
    // Util
    // ------------------------------------------------------------------

    private fun realSize(): Triple<Int, Int, Int> {
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        getSystemService(WindowManager::class.java).defaultDisplay.getRealMetrics(dm)
        return Triple(dm.widthPixels, dm.heightPixels, dm.densityDpi)
    }

    private fun timestamp(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID, "Tangkap layar", NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(mode: String): Notification {
        val stop = PendingIntent.getService(
            this, 2,
            Intent(this, CaptureService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bolt)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentTitle(if (mode == MODE_RECORD) "Merekam layar" else "Mengambil screenshot")
            .setContentText("Game Turbo")
            .addAction(0, if (mode == MODE_RECORD) "Berhenti" else "Batal", stop)
            .build()
    }
}
