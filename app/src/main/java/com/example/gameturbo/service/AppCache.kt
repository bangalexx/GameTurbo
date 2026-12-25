package com.example.gameturbo.service

import android.content.Context
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper

/** Daftar aplikasi dan ikon, dimuat di latar belakang agar panel cepat terbuka. */
object AppCache {
    data class Entry(val packageName: String, val label: String, val icon: Drawable?)

    var apps: List<Entry>? = null
        private set
    private var loading = false
    private val waiting = mutableListOf<() -> Unit>()

    fun load(context: Context, done: () -> Unit = {}) {
        waiting.add(done)
        if (loading) return
        loading = true
        val app = context.applicationContext
        Thread {
            val result = runCatching {
                com.example.gameturbo.ui.loadLaunchableApps(app).map {
                    Entry(it.packageName, it.label,
                        runCatching { app.packageManager.getApplicationIcon(it.packageName) }.getOrNull())
                }
            }.getOrDefault(emptyList())
            Handler(Looper.getMainLooper()).post {
                apps = result
                loading = false
                val callbacks = waiting.toList()
                waiting.clear()
                callbacks.forEach { it() }
            }
        }.start()
    }
}
