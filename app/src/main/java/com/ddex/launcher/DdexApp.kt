package com.ddex.launcher

import android.app.Application
import android.content.Intent
import android.util.Log
import com.ddex.launcher.data.CrashReporter
import com.ddex.launcher.ui.CrashFallbackActivity

class DdexApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val wasSafeMode = CrashReporter.isSafeMode(this)
            CrashReporter.record(this, throwable, thread)
            if (!wasSafeMode) {
                try {
                    val fallback = Intent(this, CrashFallbackActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    }
                    startActivity(fallback)
                } catch (t: Throwable) {
                    Log.e("DdexApp", "Could not open crash fallback", t)
                }
            }
            try {
                previousHandler?.uncaughtException(thread, throwable)
            } catch (t: Throwable) {
                Log.e("DdexApp", "Previous exception handler failed", t)
            }
        }
    }
}
