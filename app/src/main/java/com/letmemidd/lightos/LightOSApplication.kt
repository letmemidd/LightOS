package com.letmemidd.lightos

import android.app.Application
import android.util.Log
import java.io.File
import java.util.Date

class LightOSApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        // v1.2.81: process-start stamp for clipboard retention mode
        // "until the app stops" (kb_clip_ttl = 3 in KbClip).
        try {
            getSharedPreferences("lightos_prefs", MODE_PRIVATE).edit()
                .putLong("kb_clip_boot", System.currentTimeMillis()).apply()
        } catch (ignored: Exception) { }
        // v1.2.77: record the last uncaught crash (the LightBoard IME
        // runs in this process, so its crashes land here too) so the
        // stack trace can be shown in Pengaturan > Keyboard instead
        // of guessing at causes from screenshots alone.
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val text = buildString {
                    append("Waktu: ").append(Date().toString()).append('\n')
                    append("Thread: ").append(thread.name).append('\n')
                    append(Log.getStackTraceString(error))
                }
                File(filesDir, "lightboard_last_crash.txt").writeText(text.take(12000))
            } catch (ignored: Exception) {
            }
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                kotlin.system.exitProcess(2)
            }
        }
    }
}
