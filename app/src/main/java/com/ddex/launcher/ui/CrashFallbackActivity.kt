package com.ddex.launcher.ui

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.ddex.launcher.data.CrashReporter

class CrashFallbackActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            val report = CrashReporter.readReport(this) ?: "No crash report was found."
            val content = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(24, 24, 24, 24)
            }
            content.addView(TextView(this).apply {
                text = "ddex launcher stopped after an error"
                textSize = 20f
                gravity = Gravity.CENTER
            })
            content.addView(TextView(this).apply {
                text = report
                textSize = 12f
                setPadding(0, 16, 0, 16)
            })
            content.addView(Button(this).apply {
                text = "Copy"
                setOnClickListener { copyReport(report) }
            })
            content.addView(Button(this).apply {
                text = "Clear"
                setOnClickListener {
                    CrashReporter.clear(this@CrashFallbackActivity)
                    finish()
                }
            })
            setContentView(ScrollView(this).apply { addView(content) })
        } catch (t: Throwable) {
            setContentView(TextView(this).apply {
                text = "ddex launcher is in safe mode. Clear the crash report to retry."
                setPadding(24, 24, 24, 24)
            })
        }
    }

    private fun copyReport(report: String) {
        try {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("ddex launcher crash report", report))
            Toast.makeText(this, "Crash report copied", Toast.LENGTH_SHORT).show()
        } catch (t: Throwable) {
            Toast.makeText(this, "Could not copy crash report", Toast.LENGTH_SHORT).show()
        }
    }
}
