package com.ddex.launcher.data

import android.content.Context
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

object CrashReporter {
    const val FILE_NAME = "last_crash.txt"
    private const val PREFS_NAME = "ddex_launcher_settings"
    private const val SAFE_MODE_KEY = "safe_mode"
    private const val TAG = "DdexCrash"

    fun record(context: Context, throwable: Throwable, thread: Thread = Thread.currentThread()) {
        try {
            val stackTrace = StringWriter().also {
                throwable.printStackTrace(PrintWriter(it))
            }.toString()
            val report = buildString {
                append("Thread: ").append(thread.name).append('\n')
                append("Time: ").append(System.currentTimeMillis()).append('\n')
                append(stackTrace)
            }
            File(context.filesDir, FILE_NAME).writeText(report)
            Log.e(TAG, "Uncaught exception", throwable)
        } catch (t: Throwable) {
            Log.e(TAG, "Could not write crash report", t)
        }
        setSafeMode(context, true)
    }

    fun setSafeMode(context: Context, enabled: Boolean) {
        try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(SAFE_MODE_KEY, enabled)
                .commit()
        } catch (t: Throwable) {
            Log.e(TAG, "Could not update safe mode", t)
        }
    }

    fun isSafeMode(context: Context): Boolean = try {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(SAFE_MODE_KEY, false)
    } catch (t: Throwable) {
        Log.e(TAG, "Could not read safe mode", t)
        false
    }

    fun readReport(context: Context): String? = try {
        val file = File(context.filesDir, FILE_NAME)
        if (file.isFile && file.length() > 0L) file.readText() else null
    } catch (t: Throwable) {
        Log.e(TAG, "Could not read crash report", t)
        null
    }

    fun clear(context: Context) {
        val cleared = try {
            val file = File(context.filesDir, FILE_NAME)
            !file.exists() || file.delete()
        } catch (t: Throwable) {
            Log.e(TAG, "Could not clear crash report", t)
            false
        }
        if (cleared) {
            setSafeMode(context, false)
        }
    }
}
