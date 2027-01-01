package com.ddex.launcher.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.ddex.launcher.R
import com.ddex.launcher.data.LauncherSettings
import com.ddex.launcher.gestures.LauncherAccessibilityService
import com.ddex.launcher.permissions.PermissionsSetupHelper

class PermissionsSetupActivity : AppCompatActivity() {
    private lateinit var settings: LauncherSettings
    private lateinit var content: LinearLayout
    private val statusViews = mutableMapOf<String, TextView>()
    private var overlayRow: LinearLayout? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshStatuses()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = LauncherSettings(this)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        val scroll = ScrollView(this)
        scroll.addView(
            content,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        setContentView(scroll)
        buildUi()
        refreshStatuses()
    }

    override fun onResume() {
        super.onResume()
        if (::content.isInitialized) refreshStatuses()
    }

    private fun buildUi() {
        addTitle("Permissions & Setup")
        addDescription("Review launcher access and open the correct system screen. Optional items are never requested automatically.")
        addSection("Launcher")
        addRow(
            "home",
            "Default Home App",
            "Required only when you want ddex launcher to be the default Home app.",
            "Open Home Settings"
        ) {
            showResult(PermissionsSetupHelper.openHomeSettings(this))
        }
        addRow(
            "battery",
            "Battery optimization",
            "Optional: allows the launcher to restart reliably on restrictive systems.",
            "Allow"
        ) {
            showResult(PermissionsSetupHelper.openBatterySettings(this))
        }
        addRow(
            "accessibility",
            "Accessibility Service",
            "Optional: used only for enabled launcher gesture actions.",
            "Open Accessibility Settings"
        ) {
            showResult(PermissionsSetupHelper.openAccessibilitySettings(this))
        }
        val overlaySwitch = Switch(this).apply {
            text = "Overlay gestures (optional)"
            isChecked = settings.overlayGesturesEnabled
            setOnCheckedChangeListener { _, checked ->
                settings.overlayGesturesEnabled = checked
                refreshStatuses()
            }
        }
        content.addView(overlaySwitch)
        overlayRow = addRow(
            "overlay",
            "Display over other apps",
            "Optional: required only when overlay gestures are enabled.",
            "Open Overlay Settings"
        ) {
            showResult(PermissionsSetupHelper.openOverlaySettings(this))
        }
        addSection("Optional runtime access")
        addDescription("Storage access is requested only when you tap Request access. Bundled wallpapers and icon packs do not need it.")
        addRow(
            "storage",
            "Storage / custom wallpapers",
            "Optional: only request if you intend to use a storage-based picker. No access is requested automatically.",
            "Request access"
        ) {
            requestStorageAccess()
        }
        addRow(
            "notifications",
            "Notifications",
            "Optional: not used by this launcher, so no notification permission is requested.",
            ""
        ) {}
    }

    private fun addTitle(text: String) {
        content.addView(TextView(this).apply {
            this.text = text
            textSize = 24f
            setTextColor(ContextCompat.getColor(this@PermissionsSetupActivity, R.color.text_primary))
        })
    }

    private fun addSection(text: String) {
        content.addView(TextView(this).apply {
            this.text = text
            textSize = 17f
            setTextColor(ContextCompat.getColor(this@PermissionsSetupActivity, R.color.text_accent))
            setPadding(0, dp(20), 0, dp(4))
        })
    }

    private fun addDescription(text: String) {
        content.addView(TextView(this).apply {
            this.text = text
            textSize = 14f
            setTextColor(ContextCompat.getColor(this@PermissionsSetupActivity, R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(4))
        })
    }

    private fun addRow(
        key: String,
        title: String,
        description: String,
        actionLabel: String,
        onAction: () -> Unit
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, dp(10))
        }
        row.addView(TextView(this).apply {
            this.text = title
            textSize = 16f
            setTextColor(ContextCompat.getColor(this@PermissionsSetupActivity, R.color.text_primary))
        })
        row.addView(TextView(this).apply {
            this.text = description
            textSize = 13f
            setTextColor(ContextCompat.getColor(this@PermissionsSetupActivity, R.color.text_secondary))
        })
        val status = TextView(this).apply {
            text = "Optional"
            textSize = 14f
            setTextColor(ContextCompat.getColor(this@PermissionsSetupActivity, R.color.text_accent))
            setPadding(0, dp(4), 0, dp(4))
        }
        statusViews[key] = status
        row.addView(status)
        if (actionLabel.isNotEmpty()) {
            row.addView(Button(this).apply {
                text = actionLabel
                setOnClickListener { onAction() }
            })
        }
        content.addView(row)
        return row
    }

    private fun refreshStatuses() {
        statusViews["home"]?.text = if (PermissionsSetupHelper.isDefaultHome(this)) {
            "Granted"
        } else {
            "Needs action"
        }
        statusViews["battery"]?.text = if (PermissionsSetupHelper.isBatteryOptimizationIgnored(this)) {
            "Granted"
        } else {
            "Optional"
        }
        val accessibilityEnabled = LauncherAccessibilityService.isServiceEnabled(this)
        statusViews["accessibility"]?.text = when {
            accessibilityEnabled -> "Granted"
            settings.builtInGesturesEnabled -> "Needs action"
            else -> "Optional"
        }
        overlayRow?.visibility = if (settings.overlayGesturesEnabled) View.VISIBLE else View.GONE
        statusViews["overlay"]?.text = when {
            !settings.overlayGesturesEnabled -> "Optional"
            PermissionsSetupHelper.canDrawOverlays(this) -> "Granted"
            else -> "Needs action"
        }
        statusViews["storage"]?.text = if (hasStoragePermission()) "Granted" else "Optional"
        statusViews["notifications"]?.text = "Optional"
    }

    private fun hasStoragePermission(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestStorageAccess() {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        try {
            permissionLauncher.launch(arrayOf(permission))
        } catch (t: Throwable) {
            Toast.makeText(this, "Unable to request storage access", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showResult(success: Boolean) {
        if (!success) Toast.makeText(this, "This system screen is unavailable", Toast.LENGTH_SHORT).show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
