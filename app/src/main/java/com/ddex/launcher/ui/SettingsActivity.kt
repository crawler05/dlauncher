package com.ddex.launcher.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CompoundButton
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.ddex.launcher.R
import com.ddex.launcher.data.LauncherSettings
import com.ddex.launcher.gestures.HyperOsHelper
import com.ddex.launcher.gestures.LauncherAccessibilityService
import com.ddex.launcher.permissions.PermissionsSetupHelper
import com.ddex.launcher.wallpaper.WallpaperHelper
import com.google.gson.Gson
import kotlinx.coroutines.launch

/**
 * Settings activity with toggles for grid, appearance, gestures,
 * icon packs, backup/restore, and about section.
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var settings: LauncherSettings
    private val gson = Gson()
    private val wallpaperPicker = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            lifecycleScope.launch {
                val applied = WallpaperHelper.setWallpaperFromUri(this@SettingsActivity, uri)
                android.widget.Toast.makeText(
                    this@SettingsActivity,
                    if (applied) "Wallpaper applied" else "Could not apply wallpaper",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = LauncherSettings(this)
        setContentView(R.layout.activity_settings)
        initViews()
    }

    private fun initViews() {
        // Grid settings
        setupIntSetting(R.id.switch_grid_columns, settings.gridColumns, 4, 6) { settings.gridColumns = it }
        setupIntSetting(R.id.switch_grid_rows, settings.gridRows, 4, 7) { settings.gridRows = it }
        setupIntSetting(R.id.switch_drawer_columns, settings.drawerColumns, 3, 6) { settings.drawerColumns = it }
        setupIntSetting(R.id.switch_icon_size, settings.iconSizeDp, 32, 72) { settings.iconSizeDp = it }
        setupIntSetting(R.id.switch_label_size, settings.labelSizeSp, 10, 18) { settings.labelSizeSp = it }

        // Visual toggles
        setupBoolToggle(R.id.toggle_show_labels, settings.showLabels) { settings.showLabels = it }
        setupBoolToggle(R.id.toggle_show_dock, settings.showDock) { settings.showDock = it }
        setupDockSlotCount()
        setupBoolToggle(R.id.toggle_show_search, settings.showSearchBar) { settings.showSearchBar = it }
        setupBoolToggle(R.id.toggle_dark_theme, settings.darkTheme) { settings.darkTheme = it }

        // Gesture toggles
        setupBoolToggle(R.id.toggle_double_tap_lock, settings.doubleTapLockEnabled) { settings.doubleTapLockEnabled = it }
        setupBoolToggle(R.id.toggle_builtin_gestures, settings.builtInGesturesEnabled) { enabled ->
            settings.builtInGesturesEnabled = enabled
            updateBuiltInGestureStatus()
            if (enabled && !LauncherAccessibilityService.isServiceEnabled(this)) {
                showAccessibilityGuidance()
            }
        }
        findViewById<Button>(R.id.btn_builtin_gesture_help)?.setOnClickListener {
            showBuiltInGestureHelp()
        }
        updateBuiltInGestureStatus()

        // Widget settings
        setupBoolToggle(R.id.toggle_widget_snap, settings.widgetResizeSnap) { settings.widgetResizeSnap = it }

        // Buttons
        findViewById<Button>(R.id.btn_set_default)?.setOnClickListener {
            val intent = Intent("android.intent.action.ACTION_HOME_SETTINGS")
            startActivity(intent)
        }

        findViewById<Button>(R.id.btn_permissions_setup)?.setOnClickListener {
            startActivity(Intent(this, PermissionsSetupActivity::class.java))
        }

        findViewById<Button>(R.id.btn_export_backup)?.setOnClickListener {
            exportBackup()
        }

        findViewById<Button>(R.id.btn_import_backup)?.setOnClickListener {
            importBackup()
        }

        findViewById<Button>(R.id.btn_reset_layout)?.setOnClickListener {
            try {
                settings.resetLayoutToDefault()
                android.widget.Toast.makeText(
                    this,
                    "Layout reset to default",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
                finish()
            } catch (e: Exception) {
                android.widget.Toast.makeText(
                    this,
                    "Could not reset layout",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }

        findViewById<Button>(R.id.btn_default_wallpaper)?.setOnClickListener {
            showDefaultWallpaperPreview()
        }

        findViewById<Button>(R.id.btn_pick_wallpaper)?.setOnClickListener {
            pickFromGallery()
        }

        findViewById<Button>(R.id.btn_accessibility_settings)?.setOnClickListener {
            openAccessibilitySettings()
        }

        findViewById<Button>(R.id.btn_overlay_settings)?.setOnClickListener {
            openOverlaySettings()
        }

        // About section links
        setupLink(R.id.link_github, "https://github.com/crawler05")
        setupLink(R.id.link_telegram, "https://t.me/addex_05")

        // Version info
        val versionName = try {
            packageManager.getPackageInfo(packageName, 0).versionName
        } catch (e: Exception) {
            "1.0"
        }
        val versionCode = try {
            val info = packageManager.getPackageInfo(packageName, 0)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
        } catch (e: Exception) {
            1L
        }
        findViewById<TextView>(R.id.text_version)?.text = "Version $versionName ($versionCode)"
    }

    private fun setupDockSlotCount() {
        val spinner = findViewById<Spinner>(R.id.spinner_dock_slots) ?: return
        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            (3..6).map { it.toString() }
        )
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinner.adapter = adapter
        spinner.setSelection(settings.dockSlotCount - 3)
        spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: android.widget.AdapterView<*>?,
                view: android.view.View?,
                position: Int,
                id: Long
            ) {
                val count = position + 3
                if (count == settings.dockSlotCount) return
                val oldSlots = settings.dockApps.map { value ->
                    value.takeIf { it.isNotEmpty() }
                }.toMutableList()
                settings.dockSlotCount = count
                while (oldSlots.size < count) oldSlots += null
                settings.saveDockSlots(oldSlots)
            }

            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
        }
    }

    private fun showDefaultWallpaperPreview() {
        val imageView = android.widget.ImageView(this).apply {
            setImageResource(R.drawable.default_wallpaper)
            adjustViewBounds = true
            scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                (320 * resources.displayMetrics.density).toInt()
            )
        }
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Default wallpaper")
            .setView(imageView)
            .setPositiveButton("Set Default Wallpaper") { _, _ -> applyDefaultWallpaper() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun applyDefaultWallpaper() {
        val applied = WallpaperHelper.applyDefaultWallpaper(this)
        if (applied) settings.hasOfferedDefaultWallpaper = true
        android.widget.Toast.makeText(
            this,
            if (applied) "Default wallpaper applied" else "Could not apply wallpaper",
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }

    private fun pickFromGallery() {
        try {
            wallpaperPicker.launch("image/*")
        } catch (t: Throwable) {
            android.widget.Toast.makeText(
                this,
                "Gallery picker is unavailable",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun openOverlaySettings() {
        if (!PermissionsSetupHelper.openOverlaySettings(this)) {
            android.widget.Toast.makeText(
                this,
                "Overlay settings are unavailable",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun updateBuiltInGestureStatus() {
        val status = findViewById<TextView>(R.id.text_builtin_gesture_status) ?: return
        status.text = when {
            !settings.builtInGesturesEnabled -> "Disabled"
            LauncherAccessibilityService.isServiceEnabled(this) -> "Enabled"
            else -> "On; enable the accessibility service"
        }
    }

    private fun showAccessibilityGuidance() {
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Accessibility access")
            .setMessage("Enable ddex launcher in Accessibility settings to allow optional Back, Home, and Recents actions.")
            .setPositiveButton("Open Settings") { _, _ -> openAccessibilitySettings() }
            .setNegativeButton("Not now", null)
            .show()
    }

    private fun showBuiltInGestureHelp() {
        val serviceState = if (LauncherAccessibilityService.isServiceEnabled(this)) {
            "enabled"
        } else {
            "not enabled"
        }
        val message = "Built-in gestures: ${if (settings.builtInGesturesEnabled) "on" else "off"}\n" +
                "Accessibility service: $serviceState\n\n${HyperOsHelper.guidance()}"
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Accessibility / HyperOS")
            .setMessage(message)
            .setPositiveButton("Accessibility Settings") { _, _ -> openAccessibilitySettings() }
            .setNeutralButton("App Settings") { _, _ -> openAppDetails() }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun openAccessibilitySettings() {
        if (!PermissionsSetupHelper.openAccessibilitySettings(this)) {
            android.widget.Toast.makeText(
                this,
                "Accessibility settings are unavailable",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun openAppDetails() {
        try {
            startActivity(Intent(
                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")
            ))
        } catch (e: Exception) {
            android.widget.Toast.makeText(this, "App settings are unavailable", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupIntSetting(
        switchId: Int,
        currentValue: Int,
        min: Int,
        max: Int,
        onChange: (Int) -> Unit
    ) {
        // For simplicity, using a Switch that cycles through values
        // In a production app, this would be a SeekBar or NumberPicker
        val switch = findViewById<Switch>(switchId) ?: return
        switch.isChecked = currentValue > min
        switch.setOnCheckedChangeListener { _, isChecked ->
            val newValue = if (isChecked) max else min
            onChange(newValue)
        }
    }

    private fun setupBoolToggle(
        switchId: Int,
        currentValue: Boolean,
        onChange: (Boolean) -> Unit
    ) {
        val switch = findViewById<Switch>(switchId) ?: return
        switch.isChecked = currentValue
        switch.setOnCheckedChangeListener { _, isChecked ->
            onChange(isChecked)
        }
    }

    private fun setupLink(textViewId: Int, url: String) {
        val textView = findViewById<TextView>(textViewId) ?: return
        textView.setOnClickListener {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        }
    }

    private fun exportBackup() {
        val json = settings.exportBackup()
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "ddex_launcher_backup.json")
        }
        startActivityForResult(intent, REQUEST_EXPORT)
        // Store pending JSON
        pendingBackupJson = json
    }

    private var pendingBackupJson: String? = null

    private fun importBackup() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
        }
        startActivityForResult(intent, REQUEST_IMPORT)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return

        when (requestCode) {
            REQUEST_EXPORT -> {
                pendingBackupJson?.let { json ->
                    data.data?.let { uri ->
                        contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                    }
                }
            }
            REQUEST_IMPORT -> {
                data.data?.let { uri ->
                    val json = contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                    json?.let { settings.importBackup(it) }
                }
            }
        }
    }

    companion object {
        private const val REQUEST_EXPORT = 1001
        private const val REQUEST_IMPORT = 1002
    }
}
