package com.ddex.launcher.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doOnTextChanged
import androidx.core.content.ContextCompat
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.ddex.launcher.R
import com.ddex.launcher.data.AppInfo
import com.ddex.launcher.data.CrashReporter
import com.ddex.launcher.data.ItemInfo
import com.ddex.launcher.data.LauncherSettings
import com.ddex.launcher.drawer.AppDrawerAdapter
import com.ddex.launcher.gestures.HomeGestureListener
import com.ddex.launcher.grid.GridPlacement
import com.ddex.launcher.icons.IconPackLoader
import com.ddex.launcher.icons.IconPackManager
import com.ddex.launcher.widgets.WidgetHost
import kotlinx.coroutines.launch

/**
 * Main launcher activity. Hosts the home screen grid, app drawer,
 * dock, and search bar. Handles Home button behavior and widget lifecycle.
 */
class LauncherActivity : AppCompatActivity(), HomeGestureListener.GestureCallback {

    private lateinit var settings: LauncherSettings
    private lateinit var widgetHost: WidgetHost
    private lateinit var iconPackManager: IconPackManager
    private lateinit var iconPackLoader: IconPackLoader

    private lateinit var homeContainer: FrameLayout
    private lateinit var pageIndicator: LinearLayout
    private lateinit var searchBar: FrameLayout
    private lateinit var homeSearch: EditText
    private lateinit var dockRecycler: RecyclerView
    private lateinit var drawerContainer: FrameLayout
    private lateinit var drawerRecycler: RecyclerView
    private lateinit var drawerSearch: EditText
    private lateinit var drawerAdapter: AppDrawerAdapter
    private lateinit var dockAdapter: AppDrawerAdapter
    private lateinit var appStatus: TextView
    private lateinit var reloadApps: Button
    private lateinit var homeEmptyState: LinearLayout
    private lateinit var homeEmptyText: TextView
    private lateinit var homeReloadApps: Button
    private var allApps: List<AppInfo> = emptyList()

    private var currentPage = 0
    private var totalPages = 1
    private var drawerVisible = false
    private var drawerProgress = 0f
    private var safeMode = false
    private var crashDialogShowing = false
    private var defaultLayoutInProgress = false
    private var drawerSpring: SpringAnimation? = null
    private var trackHomeGestures = false
    private var gestureStartedOnDrawerList = false

    private val homeGestureListener by lazy {
        HomeGestureListener(this, this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        safeMode = CrashReporter.isSafeMode(this) || CrashReporter.readReport(this) != null
        if (safeMode) {
            setContentView(FrameLayout(this))
            showCrashReportDialog()
            return
        }
        settings = LauncherSettings(this)
        widgetHost = WidgetHost(this)
        iconPackManager = IconPackManager(this)
        iconPackLoader = IconPackLoader(this)

        setContentView(R.layout.activity_launcher)
        try {
            initViews()
        } catch (e: Exception) {
            handleInitializationFailure("views", e)
            return
        }
        try {
            applyWindowInsets()
        } catch (e: Exception) {
            Log.w("DdexLauncher", "Window insets unavailable", e)
        }
        try {
            widgetHost.startListening()
        } catch (e: Exception) {
            handleInitializationFailure("widgets", e)
            return
        }
        try {
            loadHomeScreen()
        } catch (e: Exception) {
            handleInitializationFailure("layout", e)
        }
        try {
            loadDock()
        } catch (e: Exception) {
            handleInitializationFailure("apps", e)
        }
        homeContainer.post { maybeOfferDefaultWallpaper() }
    }

    private fun initViews() {
        homeContainer = findViewById(R.id.home_container)
        pageIndicator = findViewById(R.id.page_indicator)
        searchBar = findViewById(R.id.search_bar)
        homeSearch = findViewById(R.id.home_search)
        dockRecycler = findViewById(R.id.dock_recycler)
        drawerContainer = findViewById(R.id.drawer_container)
        drawerRecycler = findViewById(R.id.drawer_recycler)
        drawerSearch = findViewById(R.id.drawer_search)
        appStatus = findViewById(R.id.app_status)
        reloadApps = findViewById(R.id.reload_apps)
        homeEmptyState = findViewById(R.id.home_empty_state)
        homeEmptyText = findViewById(R.id.home_empty_text)
        homeReloadApps = findViewById(R.id.home_reload_apps)

        homeSearch.inputType = InputType.TYPE_CLASS_TEXT
        drawerSearch.inputType = InputType.TYPE_CLASS_TEXT

        drawerRecycler.layoutManager = GridLayoutManager(this, settings.drawerColumns)
        drawerAdapter = AppDrawerAdapter(
            context = this,
            settings = settings,
            initialList = emptyList(),
            onAppClick = { appInfo -> launchApp(appInfo) },
            onAppLongClick = { appInfo ->
                showHomeOptionsMenu(drawerContainer, appInfo.componentName)
            }
        )
        drawerRecycler.adapter = drawerAdapter

        dockRecycler.layoutManager = GridLayoutManager(this, 4)
        dockAdapter = AppDrawerAdapter(
            context = this,
            settings = settings,
            initialList = emptyList(),
            onAppClick = { appInfo -> launchApp(appInfo) },
            onAppLongClick = { appInfo ->
                showHomeOptionsMenu(dockRecycler, appInfo.componentName)
            }
        )
        dockRecycler.adapter = dockAdapter

        homeContainer.setOnLongClickListener {
            showHomeOptionsMenu(homeContainer)
            true
        }

        homeSearch.setOnClickListener { openDrawerAndFocusSearch() }
        drawerSearch.setOnClickListener { showKeyboard(drawerSearch) }
        drawerSearch.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) showKeyboard(drawerSearch)
        }
        homeSearch.doOnTextChanged { text, _, _, _ ->
            filterApps(text?.toString().orEmpty())
        }
        drawerSearch.doOnTextChanged { text, _, _, _ ->
            filterApps(text?.toString().orEmpty())
        }
        reloadApps.setOnClickListener { loadDock() }
        homeReloadApps.setOnClickListener { loadDock() }

        searchBar.visibility = if (settings.showSearchBar) View.VISIBLE else View.GONE
        dockRecycler.visibility = if (settings.showDock) View.VISIBLE else View.GONE
        drawerRecycler.visibility = View.VISIBLE
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (safeMode || !::homeContainer.isInitialized) return super.dispatchTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            trackHomeGestures = shouldTrackGesture(ev)
            gestureStartedOnDrawerList = drawerVisible && isInside(drawerRecycler, ev)
        }
        if (trackHomeGestures) {
            homeGestureListener.onTouchEvent(ev)
        }
        val handled = super.dispatchTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
            trackHomeGestures = false
            gestureStartedOnDrawerList = false
        }
        return handled
    }

    private fun shouldTrackGesture(event: MotionEvent): Boolean {
        if (drawerVisible) {
            return !isInside(drawerSearch, event) && !isInside(reloadApps, event)
        }
        return isInside(homeContainer, event) && !isInside(homeEmptyState, event)
    }

    private fun isInside(view: View, event: MotionEvent): Boolean {
        if (view.visibility != View.VISIBLE) return false
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        val x = event.rawX
        val y = event.rawY
        return x >= location[0] && x < location[0] + view.width &&
                y >= location[1] && y < location[1] + view.height
    }

    private fun applyWindowInsets() {
        val root = findViewById<View>(android.R.id.content) ?: return
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val displayCutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            v.updatePadding(
                left = systemBars.left + displayCutout.left,
                top = systemBars.top + displayCutout.top,
                right = systemBars.right + displayCutout.right,
                bottom = systemBars.bottom + displayCutout.bottom
            )
            insets
        }
    }

    private fun loadHomeScreen() {
        lifecycleScope.launch {
            try {
                val items = settings.loadLayout()
                when {
                    items.isNotEmpty() -> {
                        if (!settings.hasInitializedDefaultLayout) {
                            settings.hasInitializedDefaultLayout = true
                        }
                        renderHomeItems(items)
                    }
                    !settings.hasInitializedDefaultLayout && !settings.isLayoutUserModified -> createDefaultLayout()
                    else -> renderHomeItems(emptyList())
                }
            } catch (e: Exception) {
                logModuleFailure("layout", e)
            } catch (e: OutOfMemoryError) {
                logModuleFailure("layout", e)
            }
        }
    }

    private suspend fun createDefaultLayout() {
        if (settings.hasInitializedDefaultLayout || settings.isLayoutUserModified || defaultLayoutInProgress) return
        defaultLayoutInProgress = true
        try {
            val apps = if (allApps.isNotEmpty()) {
                allApps
            } else {
                try {
                    iconPackLoader.loadInstalledApps()
                } catch (e: Exception) {
                    logModuleFailure("apps", e)
                    return
                } catch (e: OutOfMemoryError) {
                    logModuleFailure("apps", e)
                    return
                }
            }
            val columns = settings.gridColumns.coerceAtLeast(1)
            val rows = settings.gridRows.coerceAtLeast(1)
            val baseId = System.currentTimeMillis()
            val items = mutableListOf<ItemInfo>()
            val googleProvider = widgetHost.findGoogleWidgetProvider()
            val googleWidgetId = googleProvider?.let { widgetHost.bindAppWidget(it) }
            if (googleProvider != null && googleWidgetId != null) {
                items += ItemInfo.Widget(
                    id = baseId,
                    cellX = 0,
                    cellY = 0,
                    spanX = columns.coerceAtMost(4),
                    spanY = rows.coerceAtMost(2),
                    page = 0,
                    appWidgetId = googleWidgetId,
                    providerName = googleProvider
                )
            } else {
                val googleApp = findAppByPackage("com.google.android.googlequicksearchbox", apps)
                    ?: apps.firstOrNull { app ->
                        app.componentName.packageName.contains("google") &&
                                app.label.contains("google", ignoreCase = true)
                    }
                if (googleApp != null) {
                    items += ItemInfo.Shortcut(
                        id = baseId,
                        cellX = 0,
                        cellY = 0,
                        page = 0,
                        intentComponent = googleApp.componentName,
                        appInfo = googleApp
                    )
                } else {
                    items += ItemInfo.Folder(
                        id = baseId,
                        cellX = 0,
                        cellY = 0,
                        spanX = columns.coerceAtMost(4),
                        spanY = rows.coerceAtMost(2),
                        page = 0,
                        title = "Google Search"
                    )
                }
            }

            val settingsApp = findAppByPackage("com.android.settings", apps)
            if (settingsApp != null) {
                items += ItemInfo.Shortcut(
                    id = baseId + 1,
                    cellX = 0,
                    cellY = rows - 1,
                    page = 0,
                    intentComponent = settingsApp.componentName,
                    appInfo = settingsApp
                )
            }

            val normalized = GridPlacement.normalize(items, columns, rows)
            settings.saveLayout(normalized)
            settings.hasInitializedDefaultLayout = true
            settings.isLayoutUserModified = false
            settings.defaultPage = 0

            val dockComponents = mutableListOf<String>()
            settingsApp?.let { dockComponents += it.componentName.flattenToString() }
            val remainingDockSlots = (4 - dockComponents.size).coerceAtLeast(0)
            apps.filter { settingsApp == null || it.componentName != settingsApp.componentName }
                .take(remainingDockSlots)
                .forEach { dockComponents += it.componentName.flattenToString() }
            settings.dockApps = dockComponents.take(4)
            renderHomeItems(normalized)
            loadDock()
        } catch (e: Exception) {
            logModuleFailure("layout", e)
        } catch (e: OutOfMemoryError) {
            logModuleFailure("layout", e)
        } finally {
            defaultLayoutInProgress = false
        }
    }

    private fun findAppByPackage(packageName: String, apps: List<AppInfo>): AppInfo? {
        apps.firstOrNull { it.componentName.packageName == packageName }?.let { return it }
        val component = try {
            packageManager.getLaunchIntentForPackage(packageName)?.component
        } catch (e: Exception) {
            null
        } ?: return null
        return try {
            val info = packageManager.getActivityInfo(component, 0)
            AppInfo(
                componentName = component,
                label = info.loadLabel(packageManager).toString(),
                icon = runCatching { info.loadIcon(packageManager) }.getOrNull(),
                isSystemApp = true
            )
        } catch (e: Exception) {
            AppInfo(
                componentName = component,
                label = packageName,
                icon = null,
                isSystemApp = true
            )
        }
    }

    private fun renderHomeItems(items: List<ItemInfo>) {
        if (!::homeContainer.isInitialized) return
        val columns = settings.gridColumns.coerceAtLeast(1)
        val rows = settings.gridRows.coerceAtLeast(1)
        if (homeContainer.width == 0 || homeContainer.height == 0) {
            homeContainer.post {
                if (homeContainer.width > 0 && homeContainer.height > 0) {
                    renderHomeItems(items)
                }
            }
            return
        }
        val normalizedItems = GridPlacement.normalize(items, columns, rows)
        val validItems = normalizedItems.filter { item ->
            if (item is ItemInfo.Widget && !widgetHost.isWidgetValid(item.appWidgetId)) {
                widgetHost.deleteAppWidgetId(item.appWidgetId)
                false
            } else {
                true
            }
        }
        if (validItems != items) {
            try {
                settings.saveLayout(validItems)
            } catch (e: Exception) {
                logModuleFailure("layout", e)
            }
        }
        totalPages = (validItems.maxOfOrNull { it.page } ?: 0).plus(1).coerceAtLeast(1)
        if (currentPage >= totalPages) currentPage = totalPages - 1
        homeContainer.removeAllViews()
        val cellWidth = homeContainer.width / columns
        val cellHeight = homeContainer.height / rows
        if (cellWidth <= 0 || cellHeight <= 0) return

        validItems.filter { it.page == currentPage }.forEach { item ->
            when (item) {
                is ItemInfo.Shortcut -> {
                    val appInfo = item.appInfo
                        ?: allApps.firstOrNull { it.componentName == item.intentComponent }
                    val iconView = createAppIconView(appInfo, item.intentComponent)
                    iconView.layoutParams = FrameLayout.LayoutParams(cellWidth, cellHeight).apply {
                        leftMargin = item.cellX.coerceAtLeast(0) * cellWidth
                        topMargin = item.cellY.coerceAtLeast(0) * cellHeight
                    }
                    homeContainer.addView(iconView)
                }
                is ItemInfo.Widget -> {
                    val spanX = item.spanX.coerceAtLeast(1)
                    val spanY = item.spanY.coerceAtLeast(1)
                    widgetHost.createWidgetView(
                        item.appWidgetId,
                        spanX * cellWidth,
                        spanY * cellHeight
                    ) { widgetView ->
                        widgetView?.let { wv ->
                            wv.layoutParams = FrameLayout.LayoutParams(
                                spanX * cellWidth,
                                spanY * cellHeight
                            ).apply {
                                leftMargin = item.cellX.coerceAtLeast(0) * cellWidth
                                topMargin = item.cellY.coerceAtLeast(0) * cellHeight
                            }
                            wv.setOnLongClickListener {
                                showHomeOptionsMenu(wv)
                                true
                            }
                            homeContainer.addView(wv)
                        }
                    }
                }
                is ItemInfo.Folder -> {
                    val spanX = item.spanX.coerceAtLeast(1)
                    val spanY = item.spanY.coerceAtLeast(1)
                    val card = createFolderCard(item)
                    card.layoutParams = FrameLayout.LayoutParams(
                        spanX * cellWidth,
                        spanY * cellHeight
                    ).apply {
                        leftMargin = item.cellX.coerceAtLeast(0) * cellWidth
                        topMargin = item.cellY.coerceAtLeast(0) * cellHeight
                    }
                    homeContainer.addView(card)
                }
            }
        }
        updatePageIndicator()
    }

    private fun createAppIconView(appInfo: AppInfo?, componentName: android.content.ComponentName): View {
        val container = LinearLayout(this)
        container.orientation = LinearLayout.VERTICAL
        container.gravity = android.view.Gravity.CENTER
        container.isClickable = true
        container.isFocusable = true
        container.setOnClickListener {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = componentName
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
            animateLaunchScale(container)
        }
        container.setOnLongClickListener {
            showHomeOptionsMenu(container, componentName)
            true
        }

        val iconView = android.widget.ImageView(this).apply {
            setImageDrawable(
                appInfo?.icon ?: ContextCompat.getDrawable(this@LauncherActivity, android.R.drawable.sym_def_app_icon)
            )
            layoutParams = LinearLayout.LayoutParams(
                dpToPx(settings.iconSizeDp),
                dpToPx(settings.iconSizeDp)
            )
        }
        container.addView(iconView)

        if (settings.showLabels) {
            val labelView = TextView(this).apply {
                text = appInfo?.displayLabel ?: componentName.packageName
                textSize = settings.labelSizeSp.toFloat()
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                gravity = android.view.Gravity.CENTER
            }
            container.addView(labelView)
        }
        return container
    }

    private fun createFolderCard(folder: ItemInfo.Folder): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            setBackgroundResource(R.drawable.search_bar_bg)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                if (folder.title == "Google Search") openGoogleSearch() else openDrawerAndFocusSearch()
            }
            setOnLongClickListener {
                showHomeOptionsMenu(this)
                true
            }
        }
        card.addView(TextView(this).apply {
            text = folder.title.ifEmpty { "Folder" }
            textSize = 18f
            setTextColor(ContextCompat.getColor(this@LauncherActivity, R.color.text_primary))
        })
        card.addView(TextView(this).apply {
            text = "Tap to search"
            textSize = 12f
            setTextColor(ContextCompat.getColor(this@LauncherActivity, R.color.text_secondary))
        })
        return card
    }

    private fun animateLaunchScale(view: View) {
        view.animate()
            .scaleX(0.85f)
            .scaleY(0.85f)
            .setDuration(100)
            .withEndAction {
                view.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(150)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
            .start()
    }

    private fun showHomeOptionsMenu(anchor: View, component: android.content.ComponentName? = null) {
        anchor.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        val popup = android.widget.PopupMenu(this, anchor)
        popup.menu.add("Add Widget")
        popup.menu.add("Settings")
        popup.menu.add("Set Default Wallpaper")
        popup.menu.add("Reset Layout")
        if (component != null) {
            popup.menu.add("Rename")
            popup.menu.add("Change Icon")
            popup.menu.add("Hide App")
            popup.menu.add("Remove from Home")
            popup.menu.add("App Info")
            popup.menu.add("Uninstall")
        }
        popup.setOnMenuItemClickListener { item ->
            when (item.title) {
                "Add Widget" -> showWidgetPicker()
                "Settings" -> startActivity(Intent(this, SettingsActivity::class.java))
                "Set Default Wallpaper" -> applyDefaultWallpaper()
                "Reset Layout" -> resetHomeLayout()
                "Rename" -> component?.let { renameApp(it) }
                "Change Icon" -> component?.let { changeAppIcon(it) }
                "Hide App" -> component?.let { hideApp(it) }
                "Remove from Home" -> component?.let { removeFromHome(it) }
                "App Info" -> component?.let { openAppInfo(it) }
                "Uninstall" -> component?.let { uninstallApp(it) }
            }
            true
        }
        popup.show()
    }

    private fun showWidgetPicker() {
        val providers = widgetHost.getInstalledWidgetProviders()
        if (providers.isEmpty()) {
            Toast.makeText(this, "No widgets available", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = providers.map { info ->
            info.label ?: info.provider.className
        }.toTypedArray()
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Add Widget")
            .setItems(labels) { _, which -> addWidgetFromProvider(providers[which]) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun addWidgetFromProvider(info: android.appwidget.AppWidgetProviderInfo) {
        val appWidgetId = widgetHost.bindAppWidget(info.provider)
        if (appWidgetId == null) {
            Toast.makeText(
                this,
                "Widget binding needs approval; opening system picker",
                Toast.LENGTH_SHORT
            ).show()
            widgetHost.startAddWidgetIntent(this, info.provider)
            return
        }
        addWidgetToGrid(appWidgetId, info.provider)
    }

    private fun resetHomeLayout() {
        try {
            settings.loadLayout().filterIsInstance<ItemInfo.Widget>().forEach { widget ->
                widgetHost.deleteAppWidgetId(widget.appWidgetId)
            }
            settings.resetLayoutToDefault()
            loadHomeScreen()
            loadDock()
            Toast.makeText(this, "Layout reset to default", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.w("DdexLauncher", "Unable to reset layout", e)
            Toast.makeText(this, "Could not reset layout", Toast.LENGTH_SHORT).show()
        }
    }

    private fun maybeOfferDefaultWallpaper() {
        if (safeMode || settings.hasOfferedDefaultWallpaper || isFinishing || isDestroyed) return
        settings.hasOfferedDefaultWallpaper = true
        val hasLiveWallpaper = try {
            android.app.WallpaperManager.getInstance(this).wallpaperInfo != null
        } catch (t: Throwable) {
            false
        }
        if (hasLiveWallpaper) return
        try {
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Default wallpaper")
                .setMessage("Use the bundled dark wallpaper?")
                .setPositiveButton("Set Default Wallpaper") { _, _ -> applyDefaultWallpaper() }
                .setNegativeButton("Not now", null)
                .show()
        } catch (t: Throwable) {
            Log.w("DdexLauncher", "Unable to show wallpaper offer", t)
        }
    }

    private fun applyDefaultWallpaper() {
        try {
            android.app.WallpaperManager.getInstance(this)
                .setResource(R.drawable.default_wallpaper)
            settings.hasOfferedDefaultWallpaper = true
            Toast.makeText(this, "Default wallpaper applied", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.w("DdexLauncher", "Unable to apply default wallpaper", e)
            Toast.makeText(this, "Could not apply wallpaper", Toast.LENGTH_SHORT).show()
        } catch (t: Throwable) {
            Log.w("DdexLauncher", "Unable to apply default wallpaper", t)
            Toast.makeText(this, "Could not apply wallpaper", Toast.LENGTH_SHORT).show()
        }
    }

    private fun renameApp(component: android.content.ComponentName) {
        val input = android.widget.EditText(this)
        input.hint = "New label"
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Rename app")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val pkg = component.flattenToString()
                val override = settings.getOverrideFor(pkg) ?: LauncherSettings.AppOverride()
                settings.setOverrideFor(pkg, override.copy(customLabel = input.text.toString()))
                settings.markLayoutUserModified()
                loadHomeScreen()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun changeAppIcon(component: android.content.ComponentName) {
        // Icon pack picker would open here
    }

    private fun hideApp(component: android.content.ComponentName) {
        val pkg = component.flattenToString()
        val override = settings.getOverrideFor(pkg) ?: LauncherSettings.AppOverride()
        settings.setOverrideFor(pkg, override.copy(hidden = true))
        settings.markLayoutUserModified()
        loadHomeScreen()
    }

    private fun removeFromHome(component: android.content.ComponentName) {
        val items = settings.loadLayout().filterNot { item ->
            item is ItemInfo.Shortcut && item.intentComponent == component
        }
        settings.saveUserLayout(items)
        renderHomeItems(items)
    }

    private fun openAppInfo(component: android.content.ComponentName) {
        val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        intent.data = android.net.Uri.parse("package:${component.packageName}")
        startActivity(intent)
    }

    private fun uninstallApp(component: android.content.ComponentName) {
        val intent = Intent(Intent.ACTION_DELETE)
        intent.data = android.net.Uri.parse("package:${component.packageName}")
        startActivity(intent)
    }

    private fun loadDock() {
        lifecycleScope.launch {
            val apps = try {
                iconPackLoader.loadInstalledApps()
            } catch (e: Exception) {
                logModuleFailure("apps", e)
                allApps = emptyList()
                filterApps("")
                return@launch
            } catch (e: OutOfMemoryError) {
                logModuleFailure("apps", e)
                allApps = emptyList()
                filterApps("")
                return@launch
            }
            allApps = apps
            Log.d("DdexLauncher", "Loaded ${apps.size} launcher apps")
            try {
                val dockComponents = settings.dockApps.mapNotNull { flat ->
                    apps.find { it.componentName.flattenToString() == flat }?.componentName
                }
                val dockItems = if (dockComponents.isNotEmpty()) {
                    dockComponents.take(4).mapNotNull { comp -> apps.find { it.componentName == comp } }
                } else {
                    apps.take(4)
                }
                dockAdapter.submitList(dockItems)
                filterApps(drawerSearch.text?.toString().orEmpty())
            } catch (e: Exception) {
                logModuleFailure("dock", e)
            } catch (e: OutOfMemoryError) {
                logModuleFailure("dock", e)
            }
        }
    }

    private fun filterApps(query: String) {
        if (!::drawerAdapter.isInitialized || !::appStatus.isInitialized) return
        val normalized = query.trim()
        val filtered = if (normalized.isEmpty()) {
            allApps
        } else {
            allApps.filter { app ->
                app.displayLabel.contains(normalized, ignoreCase = true) ||
                        app.packageName.contains(normalized, ignoreCase = true)
            }
        }
        drawerAdapter.submitList(filtered)
        appStatus.text = if (normalized.isEmpty()) {
            "${allApps.size} apps loaded"
        } else {
            "${filtered.size} of ${allApps.size} apps match"
        }
        reloadApps.visibility = if (allApps.isEmpty()) View.VISIBLE else View.GONE
        if (::homeEmptyState.isInitialized) {
            val empty = allApps.isEmpty()
            homeEmptyState.visibility = if (empty) View.VISIBLE else View.GONE
            homeEmptyText.text = if (empty) "0 apps loaded" else ""
            homeReloadApps.visibility = if (empty) View.VISIBLE else View.GONE
        }
    }

    private fun openGoogleSearch() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/search?q=")))
        } catch (t: Throwable) {
            Log.w("DdexLauncher", "Unable to open Google Search", t)
            openDrawerAndFocusSearch()
        }
    }

    private fun openDrawerAndFocusSearch() {
        if (!drawerVisible) {
            toggleDrawer(true)
        }
        focusDrawerSearch()
    }

    private fun focusDrawerSearch() {
        if (!::drawerSearch.isInitialized || !drawerVisible) return
        drawerSearch.isEnabled = true
        drawerSearch.isFocusable = true
        drawerSearch.isFocusableInTouchMode = true
        drawerSearch.post {
            drawerSearch.requestFocus()
            showKeyboard(drawerSearch)
        }
    }

    private fun showKeyboard(view: EditText) {
        try {
            view.requestFocus()
            val inputMethodManager = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            inputMethodManager?.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
            WindowInsetsControllerCompat(window, view).show(WindowInsetsCompat.Type.ime())
        } catch (t: Throwable) {
            Log.w("DdexLauncher", "Unable to show keyboard", t)
        }
    }

    private fun toggleDrawer(show: Boolean, velocityY: Float = 0f) {
        val previousSpring = drawerSpring
        drawerSpring = null
        previousSpring?.cancel()
        drawerContainer.animate().cancel()
        drawerVisible = show
        if (show) {
            drawerContainer.visibility = View.VISIBLE
        }
        val targetY = if (show) {
            0f
        } else {
            drawerContainer.height.takeIf { it > 0 }?.toFloat()
                ?: resources.displayMetrics.heightPixels.toFloat()
        }
        val spring = SpringAnimation(drawerContainer, DynamicAnimation.TRANSLATION_Y, targetY)
        spring.spring = SpringForce().apply {
            stiffness = SpringForce.STIFFNESS_LOW
            dampingRatio = SpringForce.DAMPING_RATIO_NO_BOUNCY
        }
        if (velocityY != 0f) {
            spring.setStartVelocity(velocityY)
        }
        spring.addEndListener { animation, _, _, _ ->
            if (drawerSpring !== animation || drawerVisible != show) return@addEndListener
            drawerContainer.translationY = targetY
            drawerContainer.alpha = if (show) 1f else 0f
            if (show) {
                drawerContainer.visibility = View.VISIBLE
            } else {
                drawerContainer.visibility = View.GONE
                drawerSearch.clearFocus()
            }
        }
        drawerSpring = spring
        spring.start()
        drawerContainer.animate()
            .alpha(if (show) 1f else 0f)
            .setDuration(200)
            .start()
    }

    private fun launchApp(appInfo: AppInfo) {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = appInfo.componentName
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
        toggleDrawer(false)
    }

    private fun updatePageIndicator() {
        pageIndicator.removeAllViews()
        repeat(totalPages) { index ->
            val dot = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(dpToPx(8), dpToPx(8)).apply {
                    marginEnd = dpToPx(4)
                }
                setBackgroundResource(
                    if (index == currentPage) R.drawable.page_dot_selected
                    else R.drawable.page_dot_unselected
                )
            }
            pageIndicator.addView(dot)
        }
    }

    private fun showCrashReportDialog() {
        if (crashDialogShowing || isFinishing || isDestroyed) return
        try {
            val report = CrashReporter.readReport(this)
                ?: "No crash report was found. The launcher is in safe mode."
            crashDialogShowing = true
            val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("ddex launcher safe mode")
                .setMessage(report)
                .setPositiveButton("Copy") { _, _ -> copyCrashReport(report) }
                .setNegativeButton("Clear") { _, _ ->
                    CrashReporter.clear(this)
                    safeMode = false
                    recreate()
                }
                .setNeutralButton("Close", null)
                .create()
            dialog.setOnDismissListener { crashDialogShowing = false }
            dialog.show()
        } catch (t: Throwable) {
            crashDialogShowing = false
            Log.e("DdexLauncher", "Unable to show crash dialog", t)
        }
    }

    private fun copyCrashReport(report: String) {
        try {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("ddex launcher crash report", report))
            Toast.makeText(this, "Crash report copied", Toast.LENGTH_SHORT).show()
        } catch (t: Throwable) {
            Toast.makeText(this, "Could not copy crash report", Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleInitializationFailure(module: String, error: Throwable) {
        Log.e("DdexLauncher", "Failed to initialize $module", error)
        CrashReporter.record(this, error)
        safeMode = true
        showCrashReportDialog()
    }

    private fun logModuleFailure(module: String, error: Throwable) {
        Log.e("DdexLauncher", "Failed to load $module", error)
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    // GestureCallback implementation
    override fun onSwipeUp(velocityY: Float) {
        if (drawerVisible) return
        if (settings.swipeUpAction == "app_drawer") {
            toggleDrawer(true, velocityY)
        }
    }

    override fun onSwipeDown(velocityY: Float) {
        if (drawerVisible) {
            if (gestureStartedOnDrawerList && drawerRecycler.canScrollVertically(-1)) return
            toggleDrawer(false, velocityY)
            return
        }
        when (settings.swipeDownAction) {
            "notification_shade" -> openNotificationShade()
            "search" -> toggleDrawer(true, velocityY)
        }
    }

    private fun openNotificationShade() {
        try {
            val statusBarManager = getSystemService(Context.STATUS_BAR_SERVICE)
                ?: return
            statusBarManager.javaClass.getMethod("expandNotificationsPanel").invoke(statusBarManager)
        } catch (t: Throwable) {
            Log.w("DdexLauncher", "Unable to open system shade", t)
            Toast.makeText(this, "Notification shade is not available", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onSwipeLeft() {
        if (!drawerVisible && currentPage < totalPages - 1) {
            currentPage++
            renderHomeItems(settings.loadLayout())
        }
    }

    override fun onSwipeRight() {
        if (!drawerVisible && currentPage > 0) {
            currentPage--
            renderHomeItems(settings.loadLayout())
        }
    }

    override fun onDoubleTap() {
        if (!settings.doubleTapLockEnabled) return
        Toast.makeText(
            this,
            "Screen lock requires an enabled accessibility service or device admin",
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onSingleTapConfirmed() = Unit

    override fun onResume() {
        super.onResume()
        if (safeMode) {
            showCrashReportDialog()
            return
        }
        try {
            widgetHost.startListening()
        } catch (e: Exception) {
            handleInitializationFailure("widgets", e)
            return
        }
        if (drawerVisible) {
            toggleDrawer(false)
        }
        currentPage = settings.defaultPage.coerceAtLeast(0)
        loadHomeScreen()
    }

    override fun onPause() {
        super.onPause()
        if (::widgetHost.isInitialized) {
            widgetHost.stopListening()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (safeMode || !::widgetHost.isInitialized) return
        if (requestCode == WidgetHost.REQUEST_PICK_APPWIDGET) {
            widgetHost.handlePickWidgetResult(resultCode, data) { appWidgetId, provider ->
                if (appWidgetId != -1 && provider != null) {
                    // Add widget to current page at first empty cell
                    addWidgetToGrid(appWidgetId, provider)
                }
            }
        }
    }

    private fun addWidgetToGrid(appWidgetId: Int, provider: android.content.ComponentName) {
        try {
            val info = widgetHost.getWidgetInfo(appWidgetId) ?: run {
                widgetHost.deleteAppWidgetId(appWidgetId)
                return
            }
            val cellSize = dpToPx(40).coerceAtLeast(1)
            val spanX = (info.minWidth / cellSize).coerceAtLeast(1)
            val spanY = (info.minHeight / cellSize).coerceAtLeast(1)
            val widgetItem = ItemInfo.Widget(
                id = System.currentTimeMillis(),
                cellX = 0,
                cellY = 0,
                spanX = spanX,
                spanY = spanY,
                page = currentPage,
                appWidgetId = appWidgetId,
                providerName = provider
            )
            val items = settings.loadLayout().toMutableList()
            items.add(widgetItem)
            val normalized = GridPlacement.normalize(
                items,
                settings.gridColumns.coerceAtLeast(1),
                settings.gridRows.coerceAtLeast(1)
            )
            val placed = normalized.any { item ->
                item is ItemInfo.Widget && item.appWidgetId == appWidgetId
            }
            if (!placed) {
                widgetHost.deleteAppWidgetId(appWidgetId)
                Toast.makeText(this, "No space for widget", Toast.LENGTH_SHORT).show()
                return
            }
            settings.saveUserLayout(normalized)
            renderHomeItems(normalized)
        } catch (e: Exception) {
            logModuleFailure("widgets", e)
        } catch (e: OutOfMemoryError) {
            logModuleFailure("widgets", e)
        }
    }

    override fun onBackPressed() {
        if (drawerVisible) {
            toggleDrawer(false)
        } else {
            super.onBackPressed()
        }
    }
}
