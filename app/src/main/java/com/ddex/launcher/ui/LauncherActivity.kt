package com.ddex.launcher.ui

import android.animation.ValueAnimator
import android.app.ActivityOptions
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doOnTextChanged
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
import com.ddex.launcher.drawer.AlphabetScrubberView
import com.ddex.launcher.drawer.AppDrawerAdapter
import com.ddex.launcher.drawer.ProfileAppLoader
import com.ddex.launcher.gestures.AppDragController
import com.ddex.launcher.gestures.HomeGestureListener
import com.ddex.launcher.grid.GridPlacement
import com.ddex.launcher.icons.IconPackLoader
import com.ddex.launcher.icons.IconPackManager
import com.ddex.launcher.permissions.PermissionsSetupHelper
import com.ddex.launcher.widgets.WidgetHost
import com.ddex.launcher.wallpaper.WallpaperHelper
import kotlinx.coroutines.launch
import kotlin.math.abs

class LauncherActivity : AppCompatActivity(), HomeGestureListener.GestureCallback, AppDragController.Callback {

    private lateinit var settings: LauncherSettings
    private lateinit var widgetHost: WidgetHost
    private lateinit var iconPackManager: IconPackManager
    private lateinit var iconPackLoader: IconPackLoader
    private lateinit var profileAppLoader: ProfileAppLoader
    private lateinit var launcherRoot: FrameLayout
    private lateinit var homeContent: LinearLayout
    private lateinit var homeContainer: FrameLayout
    private lateinit var pageIndicator: LinearLayout
    private lateinit var setupBanner: Button
    private lateinit var searchBar: FrameLayout
    private lateinit var homeSearch: EditText
    private lateinit var dockContainer: LinearLayout
    private lateinit var drawerContainer: FrameLayout
    private lateinit var drawerRecycler: RecyclerView
    private lateinit var drawerSearch: EditText
    private lateinit var drawerAdapter: AppDrawerAdapter
    private lateinit var drawerTopBar: LinearLayout
    private lateinit var drawerBottomSearch: FrameLayout
    private lateinit var personalTab: TextView
    private lateinit var workTab: TextView
    private lateinit var drawerSettings: ImageButton
    private lateinit var drawerEmptyState: TextView
    private lateinit var alphabetScrubber: AlphabetScrubberView
    private lateinit var appStatus: TextView
    private lateinit var reloadApps: Button
    private lateinit var homeEmptyState: LinearLayout
    private lateinit var homeEmptyText: TextView
    private lateinit var homeReloadApps: Button
    private var allApps: List<AppInfo> = emptyList()
    private var workApps: List<AppInfo> = emptyList()
    private var showingWorkProfile = false
    private var workProfileAvailable = false
    private var workAppsLoaded = false
    private var workAppsLoading = false
    private var currentPage = 0
    private var totalPages = 1
    private var drawerVisible = false
    private var safeMode = false
    private var crashDialogShowing = false
    private var defaultLayoutInProgress = false
    private var defaultLayoutCreated = false
    private var pendingWidgetAppWidgetId = -1
    private var pendingWidgetProviderInfo: android.appwidget.AppWidgetProviderInfo? = null
    private var returnAnimationPending = false
    private var motionGeneration = 0
    private var drawerSpring: SpringAnimation? = null
    private var drawerMinY = 0f
    private var drawerMaxY = 0f
    private val returnSprings = mutableListOf<SpringAnimation>()
    private var launchSourceView: View? = null
    private var returnSourceView: View? = null
    private var returnAppInfo: AppInfo? = null
    private var returnBounds: Rect? = null
    private var returnCornerRadius = 0f
    private var launchOverlay: FrameLayout? = null
    private var launchOverlayAnimator: ValueAnimator? = null
    private var trackHomeGestures = false
    private var gestureStartedOnDrawerList = false
    private var dragSource: AppDragController.Source? = null
    private var dragGhost: ImageView? = null
    private var dragHighlight: View? = null
    private var dragTargetPage = 0
    private var dragTargetCellX = 0
    private var dragTargetCellY = 0
    private var dragTargetDockIndex: Int? = null
    private var dragTargetValid = false
    private var dragEdgeHandled = false
    private var gestureDownX = 0f
    private var gestureDownY = 0f
    private var drawerDragging = false
    private var drawerDragStartY = 0f
    private var drawerDragStartVisible = false
    private var velocityTracker: VelocityTracker? = null

    private val homeGestureListener by lazy { HomeGestureListener(this, this) }
    private val dragController by lazy { AppDragController(this, this) }
    private val wallpaperPicker = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            lifecycleScope.launch {
                val applied = WallpaperHelper.setWallpaperFromUri(this@LauncherActivity, uri)
                if (applied && ::launcherRoot.isInitialized) launcherRoot.postInvalidate()
                Toast.makeText(
                    this@LauncherActivity,
                    if (applied) "Wallpaper applied" else "Could not apply wallpaper",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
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
        profileAppLoader = ProfileAppLoader(this)
        currentPage = settings.activePage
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
        homeContainer.post { maybeApplyDefaultWallpaper() }
    }

    private fun initViews() {
        launcherRoot = findViewById(R.id.launcher_root)
        homeContent = findViewById(R.id.home_content)
        homeContainer = findViewById(R.id.home_container)
        pageIndicator = findViewById(R.id.page_indicator)
        setupBanner = findViewById(R.id.setup_banner)
        setupBanner.setOnClickListener {
            startActivity(Intent(this, PermissionsSetupActivity::class.java))
        }
        searchBar = findViewById(R.id.search_bar)
        homeSearch = findViewById(R.id.home_search)
        dockContainer = findViewById(R.id.dock_container)
        drawerContainer = findViewById(R.id.drawer_container)
        drawerContainer.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            updateDrawerTravelBounds()
        }
        drawerRecycler = findViewById(R.id.drawer_recycler)
        drawerSearch = findViewById(R.id.drawer_search)
        drawerTopBar = findViewById(R.id.drawer_top_bar)
        drawerBottomSearch = findViewById(R.id.drawer_bottom_search)
        personalTab = findViewById(R.id.tab_personal)
        workTab = findViewById(R.id.tab_work)
        drawerSettings = findViewById(R.id.drawer_settings)
        drawerEmptyState = findViewById(R.id.drawer_empty_state)
        alphabetScrubber = findViewById(R.id.alphabet_scrubber)
        appStatus = findViewById(R.id.app_status)
        reloadApps = findViewById(R.id.reload_apps)
        homeEmptyState = findViewById(R.id.home_empty_state)
        homeEmptyText = findViewById(R.id.home_empty_text)
        homeReloadApps = findViewById(R.id.home_reload_apps)
        homeSearch.inputType = InputType.TYPE_CLASS_TEXT
        drawerSearch.inputType = InputType.TYPE_CLASS_TEXT
        drawerRecycler.layoutManager = GridLayoutManager(
            this,
            settings.drawerColumns.coerceIn(3, 6)
        )
        drawerAdapter = AppDrawerAdapter(
            context = this,
            settings = settings,
            initialList = emptyList(),
            onAppClick = { appInfo, sourceView -> launchApp(appInfo, sourceView) },
            onAppDrag = { view, appInfo ->
                dragController.attach(view, AppDragController.Source(appInfo, AppDragController.Kind.DRAWER))
            }
        )
        drawerRecycler.adapter = drawerAdapter
        personalTab.setOnClickListener { selectDrawerProfile(false) }
        workTab.setOnClickListener { selectDrawerProfile(true) }
        drawerSettings.setOnClickListener {
            try {
                startActivity(Intent(this, SettingsActivity::class.java))
            } catch (t: Throwable) {
                Toast.makeText(this, "Settings are unavailable", Toast.LENGTH_SHORT).show()
            }
        }
        alphabetScrubber.onLetterSelected = { letter -> scrollToLetter(letter) }
        homeContainer.setOnLongClickListener {
            showHomeOptionsMenu(homeContainer)
            true
        }
        pageIndicator.setOnLongClickListener {
            showHomeOptionsMenu(pageIndicator)
            true
        }
        homeSearch.setOnClickListener { openDrawerAndFocusSearch() }
        drawerSearch.setOnClickListener { showKeyboard(drawerSearch) }
        drawerSearch.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) showKeyboard(drawerSearch)
        }
        homeSearch.doOnTextChanged { text, _, _, _ -> filterApps(text?.toString().orEmpty()) }
        drawerSearch.doOnTextChanged { text, _, _, _ -> filterApps(text?.toString().orEmpty()) }
        reloadApps.setOnClickListener { reloadDrawerApps() }
        homeReloadApps.setOnClickListener { loadDock() }
        searchBar.visibility = if (settings.showSearchBar) View.VISIBLE else View.GONE
        dockContainer.visibility = if (settings.showDock) View.VISIBLE else View.GONE
        drawerRecycler.visibility = View.VISIBLE
        selectDrawerProfile(false)
        updateSetupBanner()
        renderDock()
    }

    private fun updateSetupBanner() {
        if (!::setupBanner.isInitialized) return
        setupBanner.visibility = if (PermissionsSetupHelper.needsAttention(this)) {
            View.VISIBLE
        } else {
            View.GONE
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (safeMode || !::homeContainer.isInitialized) return super.dispatchTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            resetInterruptedMotion()
            drawerDragging = false
            gestureDownX = ev.rawX
            gestureDownY = ev.rawY
            velocityTracker?.recycle()
            velocityTracker = VelocityTracker.obtain()
            trackHomeGestures = shouldTrackGesture(ev)
            gestureStartedOnDrawerList = drawerVisible && isInside(drawerRecycler, ev)
        }
        velocityTracker?.addMovement(ev)
        if (drawerDragging) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_MOVE -> updateDrawerDrag(ev)
                MotionEvent.ACTION_UP -> {
                    cancelDrawerChildTouch(ev)
                    finishDrawerDrag(cancelled = false)
                }
                MotionEvent.ACTION_CANCEL -> {
                    cancelDrawerChildTouch(ev)
                    finishDrawerDrag(cancelled = true)
                }
            }
            if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                trackHomeGestures = false
                gestureStartedOnDrawerList = false
                velocityTracker?.recycle()
                velocityTracker = null
                return true
            }
            return true
        }
        if (trackHomeGestures && dragSource == null) {
            homeGestureListener.onTouchEvent(ev)
            if (ev.actionMasked == MotionEvent.ACTION_MOVE && maybeStartDrawerDrag(ev)) {
                updateDrawerDrag(ev)
                return true
            }
        }
        val handled = super.dispatchTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
            trackHomeGestures = false
            gestureStartedOnDrawerList = false
            velocityTracker?.recycle()
            velocityTracker = null
        }
        return handled
    }

    private fun maybeStartDrawerDrag(event: MotionEvent): Boolean {
        if (drawerDragging || dragSource != null || dragController.isLongPressActive()) return false
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        val deltaX = event.rawX - gestureDownX
        val deltaY = event.rawY - gestureDownY
        if (abs(deltaY) <= slop || abs(deltaY) <= abs(deltaX)) return false
        if (!drawerVisible && deltaY >= 0) return false
        if (drawerVisible && deltaY <= 0) return false
        if (drawerVisible && gestureStartedOnDrawerList && drawerRecycler.canScrollVertically(-1)) {
            return false
        }
        val travel = drawerTravelHeight()
        if (travel <= 0) return false
        val wasVisible = drawerVisible
        val spring = drawerSpring
        drawerSpring = null
        spring?.cancel()
        drawerContainer.animate().cancel()
        dragController.cancel()
        drawerDragging = true
        drawerDragStartVisible = wasVisible
        drawerDragStartY = if (wasVisible) {
            drawerContainer.translationY.coerceIn(0f, travel.toFloat())
        } else {
            travel.toFloat()
        }
        if (!wasVisible) {
            drawerVisible = true
            drawerContainer.visibility = View.VISIBLE
            drawerContainer.translationY = travel.toFloat()
            drawerContainer.alpha = 0f
        }
        return true
    }

    private fun updateDrawerDrag(event: MotionEvent) {
        val travel = drawerTravelHeight().toFloat().coerceAtLeast(1f)
        val translation = (drawerDragStartY + event.rawY - gestureDownY).coerceIn(0f, travel)
        drawerContainer.translationY = translation
        drawerContainer.alpha = (1f - translation / travel).coerceIn(0f, 1f)
    }

    private fun finishDrawerDrag(cancelled: Boolean) {
        if (!drawerDragging) return
        drawerDragging = false
        val tracker = velocityTracker
        tracker?.computeCurrentVelocity(1000)
        val velocityY = tracker?.yVelocity ?: 0f
        val travel = drawerTravelHeight().toFloat().coerceAtLeast(1f)
        val show = if (cancelled) {
            drawerDragStartVisible
        } else {
            when {
                velocityY < -1000f -> true
                velocityY > 1000f -> false
                else -> drawerContainer.translationY < travel / 2f
            }
        }
        toggleDrawer(show, if (cancelled) 0f else velocityY)
    }

    private fun cancelDrawerChildTouch(event: MotionEvent) {
        val cancelEvent = MotionEvent.obtain(event)
        cancelEvent.action = MotionEvent.ACTION_CANCEL
        super.dispatchTouchEvent(cancelEvent)
        cancelEvent.recycle()
    }

    private fun shouldTrackGesture(event: MotionEvent): Boolean {
        if (dragSource != null) return false
        if (drawerVisible) {
            return !isInside(drawerSearch, event) &&
                    !isInside(reloadApps, event) &&
                    !isInside(drawerTopBar, event) &&
                    !isInside(drawerBottomSearch, event) &&
                    !isInside(alphabetScrubber, event)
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
                val order = settings.ensurePageOrder(items)
                totalPages = order.size.coerceAtLeast(1)
                currentPage = currentPage.coerceIn(0, totalPages - 1)
                if (settings.activePage != currentPage) settings.activePage = currentPage
                if (settings.defaultPage >= totalPages) settings.defaultPage = totalPages - 1
                when {
                    items.isNotEmpty() -> {
                        settings.hasInitializedDefaultLayout = true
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
            val apps = if (allApps.isNotEmpty()) allApps else iconPackLoader.loadInstalledApps()
            val columns = settings.gridColumns.coerceAtLeast(1)
            val rows = settings.gridRows.coerceAtLeast(1)
            val baseId = System.currentTimeMillis()
            val items = mutableListOf<ItemInfo>()
            val googleProvider = widgetHost.findGoogleWidgetProvider()
            val googleWidgetId = googleProvider?.let { widgetHost.bindAppWidget(it) }
            if (googleProvider != null && googleWidgetId != null) {
                items += ItemInfo.Widget(
                    id = baseId, cellX = 0, cellY = 0,
                    spanX = columns.coerceAtMost(4), spanY = rows.coerceAtMost(2), page = 0,
                    appWidgetId = googleWidgetId, providerName = googleProvider
                )
            } else {
                val googleApp = findAppByPackage("com.google.android.googlequicksearchbox", apps)
                    ?: apps.firstOrNull { app ->
                        app.componentName.packageName.contains("google") && app.label.contains("google", true)
                    }
                if (googleApp != null) {
                    items += ItemInfo.Shortcut(
                        id = baseId, cellX = 0, cellY = 0, page = 0,
                        intentComponent = googleApp.componentName, appInfo = googleApp
                    )
                } else {
                    items += ItemInfo.Folder(
                        id = baseId, cellX = 0, cellY = 0,
                        spanX = columns.coerceAtMost(4), spanY = rows.coerceAtMost(2),
                        page = 0, title = "Google Search"
                    )
                }
            }
            val settingsApp = findAppByPackage("com.android.settings", apps)
            if (settingsApp != null) {
                items += ItemInfo.Shortcut(
                    id = baseId + 1, cellX = 0, cellY = rows - 1, page = 0,
                    intentComponent = settingsApp.componentName, appInfo = settingsApp
                )
            }
            settings.pageOrder = listOf(0)
            val normalized = GridPlacement.normalize(items, columns, rows, settings.pageOrder)
            settings.pageOrder = settings.ensurePageOrder(normalized)
            settings.saveLayout(normalized)
            settings.hasInitializedDefaultLayout = true
            settings.isLayoutUserModified = false
            settings.defaultPage = 0
            settings.activePage = 0
            defaultLayoutCreated = true
            if (!settings.hasOfferedDefaultWallpaper) applyDefaultWallpaper(automatic = true)
            val dockSlots = MutableList(settings.dockSlotCount) { null as String? }
            settingsApp?.let { dockSlots[0] = it.componentName.flattenToString() }
            apps.filter { settingsApp == null || it.componentName != settingsApp.componentName }
                .take((settings.dockSlotCount - 1).coerceAtLeast(0))
                .forEachIndexed { index, app -> dockSlots[index + 1] = app.componentName.flattenToString() }
            settings.saveDockSlots(dockSlots)
            currentPage = 0
            renderHomeItems(normalized)
            renderDock()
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
            AppInfo(componentName = component, label = packageName, icon = null, isSystemApp = true)
        }
    }

    private fun appFromComponent(component: ComponentName): AppInfo {
        allApps.firstOrNull { it.componentName == component }?.let { return resolveAppInfo(it) }
        return try {
            val info = packageManager.getActivityInfo(component, 0)
            resolveAppInfo(AppInfo(
                componentName = component,
                label = info.loadLabel(packageManager).toString(),
                icon = runCatching { info.loadIcon(packageManager) }.getOrNull()
            ))
        } catch (e: Exception) {
            AppInfo(componentName = component, label = component.packageName)
        }
    }

    private fun installedAppFromComponent(component: ComponentName): AppInfo? {
        if (isAppHidden(component)) return null
        allApps.firstOrNull { it.componentName == component }?.let { return resolveAppInfo(it) }
        return try {
            val info = packageManager.getActivityInfo(component, 0)
            resolveAppInfo(AppInfo(
                componentName = component,
                label = info.loadLabel(packageManager).toString(),
                icon = runCatching { info.loadIcon(packageManager) }.getOrNull()
            ))
        } catch (e: Exception) {
            null
        }
    }

    private fun resolveAppInfo(appInfo: AppInfo): AppInfo {
        val override = settings.getOverrideFor(appInfo.componentName)
        return appInfo.copy(
            customLabel = override?.customLabel?.trim()?.takeIf { it.isNotEmpty() },
            customIconPackage = override?.customIconPackage,
            isHidden = override?.hidden == true
        )
    }

    private fun isAppHidden(component: ComponentName): Boolean =
        settings.getOverrideFor(component)?.hidden == true

    private fun currentPageId(): Int {
        val order = settings.ensurePageOrder(settings.loadLayout())
        return order.getOrNull(currentPage) ?: order.firstOrNull() ?: 0
    }

    private fun renderHomeItems(items: List<ItemInfo>) {
        if (!::homeContainer.isInitialized) return
        val columns = settings.gridColumns.coerceAtLeast(1)
        val rows = settings.gridRows.coerceAtLeast(1)
        if (homeContainer.width == 0 || homeContainer.height == 0) {
            homeContainer.post {
                if (homeContainer.width > 0 && homeContainer.height > 0) renderHomeItems(items)
            }
            return
        }
        val sanitizedItems = sanitizeLayoutItems(items)
        val normalizedItems = GridPlacement.normalize(
            sanitizedItems,
            columns,
            rows,
            settings.pageOrder
        )
        val validItems = normalizedItems
        val order = settings.ensurePageOrder(validItems)
        totalPages = order.size.coerceAtLeast(1)
        currentPage = currentPage.coerceIn(0, totalPages - 1)
        if (settings.activePage != currentPage) settings.activePage = currentPage
        if (settings.defaultPage >= totalPages) settings.defaultPage = totalPages - 1
        val pageId = order[currentPage]
        if (sanitizedItems != items) {
            try {
                settings.saveLayout(validItems)
            } catch (e: Exception) {
                logModuleFailure("layout", e)
            }
        }
        homeContainer.removeAllViews()
        val cellWidth = homeContainer.width / columns
        val cellHeight = homeContainer.height / rows
        if (cellWidth <= 0 || cellHeight <= 0) return
        val labelSpace = if (settings.showLabels) {
            (settings.labelSizeSp * resources.displayMetrics.scaledDensity + dpToPx(4)).toInt()
        } else 0
        val maxHomeIconSize = minOf(
            cellWidth - dpToPx(4),
            cellHeight - labelSpace
        ).coerceAtLeast(1)
        validItems.filter { item ->
            item.page == pageId && (item !is ItemInfo.Shortcut || !isAppHidden(item.intentComponent))
        }.forEach { item ->
            when (item) {
                is ItemInfo.Shortcut -> {
                    val appInfo = resolveAppInfo(
                        allApps.firstOrNull { it.componentName == item.intentComponent }
                            ?: item.appInfo ?: appFromComponent(item.intentComponent)
                    )
                    val source = AppDragController.Source(
                        app = appInfo,
                        kind = AppDragController.Kind.HOME,
                        homeItem = item.copy(appInfo = appInfo)
                    )
                    val iconView = createAppIconView(
                        appInfo,
                        item.intentComponent,
                        source,
                        maxIconSizePx = maxHomeIconSize
                    )
                    iconView.layoutParams = FrameLayout.LayoutParams(cellWidth, cellHeight).apply {
                        leftMargin = item.cellX.coerceAtLeast(0) * cellWidth
                        topMargin = item.cellY.coerceAtLeast(0) * cellHeight
                    }
                    homeContainer.addView(iconView)
                }
                is ItemInfo.Widget -> {
                    val spanX = item.spanX.coerceAtLeast(1)
                    val spanY = item.spanY.coerceAtLeast(1)
                    widgetHost.createWidgetView(item.appWidgetId, spanX * cellWidth, spanY * cellHeight) { widgetView ->
                        if (widgetView == null) {
                            failWidgetPlacement(item.appWidgetId, "Widget could not be displayed")
                            return@createWidgetView
                        }
                        val wv = widgetView
                        wv.layoutParams = FrameLayout.LayoutParams(spanX * cellWidth, spanY * cellHeight).apply {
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
                is ItemInfo.Folder -> {
                    val spanX = item.spanX.coerceAtLeast(1)
                    val spanY = item.spanY.coerceAtLeast(1)
                    val card = createFolderCard(item)
                    card.layoutParams = FrameLayout.LayoutParams(spanX * cellWidth, spanY * cellHeight).apply {
                        leftMargin = item.cellX.coerceAtLeast(0) * cellWidth
                        topMargin = item.cellY.coerceAtLeast(0) * cellHeight
                    }
                    homeContainer.addView(card)
                }
            }
        }
        updatePageIndicator()
    }

    private fun sanitizeLayoutItems(items: List<ItemInfo>): List<ItemInfo> = items.filter { item ->
        when (item) {
            is ItemInfo.Widget -> {
                val valid = item.appWidgetId >= 0 && widgetHost.isWidgetValid(item.appWidgetId)
                if (!valid) widgetHost.deleteAppWidgetId(item.appWidgetId)
                valid
            }
            is ItemInfo.Folder -> !isBrokenWidgetPlaceholder(item)
            else -> true
        }
    }

    private fun isBrokenWidgetPlaceholder(item: ItemInfo.Folder): Boolean {
        val title = item.title.trim().lowercase()
        return title.contains("widget") &&
                (title.contains("could") || title.contains("error") || title.contains("fail"))
    }

    private fun createAppIconView(
        appInfo: AppInfo,
        componentName: ComponentName,
        source: AppDragController.Source? = null,
        maxIconSizePx: Int? = null
    ): View {
        val resolvedApp = resolveAppInfo(appInfo)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            isClickable = true
            isFocusable = true
        }
        if (source != null) {
            dragController.attach(container, source.copy(app = resolvedApp))
        } else {
            container.setOnLongClickListener {
                showHomeOptionsMenu(container, componentName)
                true
            }
        }
        val iconView = ImageView(this).apply {
            setImageDrawable(resolvedApp.icon ?: ContextCompat.getDrawable(this@LauncherActivity, android.R.drawable.sym_def_app_icon))
            background = ContextCompat.getDrawable(this@LauncherActivity, R.drawable.app_icon_bg)
            clipToOutline = true
            val iconSize = minOf(
                dpToPx(settings.iconSizeDp),
                maxIconSizePx ?: Int.MAX_VALUE
            ).coerceAtLeast(1)
            layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
        }
        container.addView(iconView)
        container.setOnClickListener { launchApp(resolvedApp, iconView) }
        if (settings.showLabels) {
            container.addView(TextView(this).apply {
                text = settings.resolveAppLabel(resolvedApp)
                textSize = settings.labelSizeSp.toFloat()
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                gravity = android.view.Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            })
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

    private fun animateLaunchHandoff(view: View?) {
        if (view == null) return
        launchSourceView = view
        view.pivotX = view.width / 2f
        view.pivotY = view.height / 2f
        val generation = motionGeneration
        view.animate().cancel()
        view.animate()
            .scaleX(0.92f)
            .scaleY(0.92f)
            .alpha(0.78f)
            .setDuration(120)
            .withEndAction {
                if (generation != motionGeneration || launchSourceView !== view) return@withEndAction
                view.scaleX = 1f
                view.scaleY = 1f
                view.alpha = 1f
            }
            .start()
    }

    private fun createLaunchOptions(sourceView: View?): ActivityOptions? {
        val validSource = sourceView?.takeIf {
            it.isShown && it.width > 0 && it.height > 0
        }
        return try {
            if (validSource != null) {
                validSource.pivotX = validSource.width / 2f
                validSource.pivotY = validSource.height / 2f
                try {
                    ActivityOptions.makeClipRevealAnimation(
                        validSource,
                        0,
                        0,
                        validSource.width,
                        validSource.height
                    )
                } catch (t: Throwable) {
                    Log.w("DdexLauncher", "Clip reveal unavailable; using scale-up", t)
                    ActivityOptions.makeScaleUpAnimation(
                        validSource,
                        0,
                        0,
                        validSource.width,
                        validSource.height
                    )
                }
            } else {
                val fallback = when {
                    ::launcherRoot.isInitialized && canAnimateView(launcherRoot) -> launcherRoot
                    canAnimateView(window.decorView) -> window.decorView
                    else -> null
                }
                if (fallback != null) {
                    ActivityOptions.makeScaleUpAnimation(
                        fallback,
                        0,
                        0,
                        fallback.width,
                        fallback.height
                    )
                } else {
                    ActivityOptions.makeCustomAnimation(
                        this,
                        android.R.anim.fade_in,
                        android.R.anim.fade_out
                    )
                }
            }
        } catch (t: Throwable) {
            Log.w("DdexLauncher", "Unable to create launch animation", t)
            null
        }
    }

    private fun captureGlobalRect(view: View?): Rect? {
        if (view == null) return null
        val rect = Rect()
        if (view.getGlobalVisibleRect(rect) && rect.width() > 0 && rect.height() > 0) {
            return rect
        }
        if (view.width <= 0 || view.height <= 0) return null
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        return Rect(
            location[0],
            location[1],
            location[0] + view.width,
            location[1] + view.height
        )
    }

    private fun captureCornerRadius(view: View?): Float =
        findCornerRadius(view) ?: dpToPx(14).toFloat()

    private fun findCornerRadius(view: View?): Float? {
        if (view == null) return null
        (view.background as? GradientDrawable)?.cornerRadius
            ?.takeIf { it > 0f }?.let { return it }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findCornerRadius(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }

    private fun intLerp(start: Int, end: Int, fraction: Float): Int =
        (start + (end - start) * fraction).toInt()

    private fun floatLerp(start: Float, end: Float, fraction: Float): Float =
        start + (end - start) * fraction

    private fun showLaunchOverlay(sourceView: View?, appInfo: AppInfo) {
        cleanupLaunchOverlay()
        if (!::launcherRoot.isInitialized || !canAnimateView(launcherRoot)) return
        val rect = captureGlobalRect(sourceView) ?: return
        val rootLocation = IntArray(2)
        launcherRoot.getLocationOnScreen(rootLocation)
        val startWidth = rect.width().coerceIn(1, launcherRoot.width)
        val startHeight = rect.height().coerceIn(1, launcherRoot.height)
        val startLeft = (rect.left - rootLocation[0]).coerceIn(
            0,
            (launcherRoot.width - startWidth).coerceAtLeast(0)
        )
        val startTop = (rect.top - rootLocation[1]).coerceIn(
            0,
            (launcherRoot.height - startHeight).coerceAtLeast(0)
        )
        val cornerRadius = captureCornerRadius(sourceView)
        val overlay = FrameLayout(this).apply {
            isClickable = true
            isFocusable = true
        }
        val scrim = View(this)
        overlay.addView(
            scrim,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        val iconContainer = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                this.cornerRadius = cornerRadius
                setColor(Color.rgb(38, 38, 38))
            }
            isClickable = false
            isFocusable = false
        }
        val icon = ImageView(this).apply {
            setImageDrawable(
                (sourceView as? ImageView)?.drawable
                    ?: appInfo.icon
                    ?: ContextCompat.getDrawable(
                        this@LauncherActivity,
                        android.R.drawable.sym_def_app_icon
                    )
            )
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dpToPx(4), dpToPx(4), dpToPx(4), dpToPx(4))
        }
        iconContainer.addView(
            icon,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        overlay.addView(
            iconContainer,
            FrameLayout.LayoutParams(startWidth, startHeight).apply {
                leftMargin = startLeft
                topMargin = startTop
            }
        )
        launcherRoot.addView(
            overlay,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        launchOverlay = overlay
        val animator = ValueAnimator.ofFloat(0f, 1f)
        animator.duration = 260
        animator.interpolator = DecelerateInterpolator()
        animator.addUpdateListener { animation ->
            val fraction = animation.animatedFraction
            val width = intLerp(startWidth, launcherRoot.width, fraction)
            val height = intLerp(startHeight, launcherRoot.height, fraction)
            val left = intLerp(startLeft, 0, fraction)
            val top = intLerp(startTop, 0, fraction)
            iconContainer.layoutParams = FrameLayout.LayoutParams(width, height).apply {
                leftMargin = left
                topMargin = top
            }
            (iconContainer.background as? GradientDrawable)?.let {
                it.cornerRadius = floatLerp(cornerRadius, 0f, fraction)
                it.setColor(
                    Color.argb(
                        (180 * (1f - fraction)).toInt().coerceIn(0, 255),
                        38,
                        38,
                        38
                    )
                )
            }
            scrim.setBackgroundColor(
                Color.argb((110 * fraction).toInt().coerceIn(0, 255), 0, 0, 0)
            )
            icon.alpha = (1f - fraction).coerceIn(0f, 1f)
        }
        launchOverlayAnimator = animator
        animator.start()
        launcherRoot.postDelayed({
            if (launchOverlay === overlay) cleanupLaunchOverlay()
        }, 600)
    }

    private fun showReturnOverlay(
        bounds: Rect,
        cornerRadius: Float,
        iconDrawable: android.graphics.drawable.Drawable?
    ) {
        cleanupLaunchOverlay()
        if (!::launcherRoot.isInitialized || !canAnimateView(launcherRoot)) return
        val rootLocation = IntArray(2)
        launcherRoot.getLocationOnScreen(rootLocation)
        val targetWidth = bounds.width().coerceIn(1, launcherRoot.width)
        val targetHeight = bounds.height().coerceIn(1, launcherRoot.height)
        val targetLeft = (bounds.left - rootLocation[0]).coerceIn(
            0,
            (launcherRoot.width - targetWidth).coerceAtLeast(0)
        )
        val targetTop = (bounds.top - rootLocation[1]).coerceIn(
            0,
            (launcherRoot.height - targetHeight).coerceAtLeast(0)
        )
        val overlay = FrameLayout(this).apply {
            isClickable = true
            isFocusable = true
        }
        val scrim = View(this)
        overlay.addView(
            scrim,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        val iconContainer = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                this.cornerRadius = 0f
                setColor(Color.argb(120, 38, 38, 38))
            }
            isClickable = false
            isFocusable = false
        }
        val icon = ImageView(this).apply {
            setImageDrawable(
                iconDrawable ?: ContextCompat.getDrawable(
                    this@LauncherActivity,
                    android.R.drawable.sym_def_app_icon
                )
            )
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dpToPx(4), dpToPx(4), dpToPx(4), dpToPx(4))
            alpha = 0f
        }
        iconContainer.addView(
            icon,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        overlay.addView(
            iconContainer,
            FrameLayout.LayoutParams(launcherRoot.width, launcherRoot.height)
        )
        launcherRoot.addView(
            overlay,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        launchOverlay = overlay
        val animator = ValueAnimator.ofFloat(0f, 1f)
        animator.duration = 260
        animator.interpolator = DecelerateInterpolator()
        animator.addUpdateListener { animation ->
            val fraction = animation.animatedFraction
            val width = intLerp(launcherRoot.width, targetWidth, fraction)
            val height = intLerp(launcherRoot.height, targetHeight, fraction)
            val left = intLerp(0, targetLeft, fraction)
            val top = intLerp(0, targetTop, fraction)
            iconContainer.layoutParams = FrameLayout.LayoutParams(width, height).apply {
                leftMargin = left
                topMargin = top
            }
            (iconContainer.background as? GradientDrawable)?.let {
                it.cornerRadius = floatLerp(0f, cornerRadius, fraction)
                it.setColor(
                    Color.argb(
                        (120 * (1f - fraction)).toInt().coerceIn(0, 255),
                        38,
                        38,
                        38
                    )
                )
            }
            scrim.setBackgroundColor(
                Color.argb((80 * (1f - fraction)).toInt().coerceIn(0, 255), 0, 0, 0)
            )
            icon.alpha = fraction.coerceIn(0f, 1f)
        }
        launchOverlayAnimator = animator
        animator.start()
        launcherRoot.postDelayed({
            if (launchOverlay === overlay) cleanupLaunchOverlay()
        }, 320)
    }

    private fun cleanupLaunchOverlay() {
        try {
            launchOverlayAnimator?.cancel()
        } catch (t: Throwable) {
            Log.w("DdexLauncher", "Unable to cancel transition animator", t)
        }
        launchOverlayAnimator = null
        launchOverlay?.let { (it.parent as? ViewGroup)?.removeView(it) }
        launchOverlay = null
    }

    private fun showHomeOptionsMenu(
        anchor: View,
        component: ComponentName? = null,
        source: AppDragController.Source? = null
    ) {
        anchor.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        val popup = android.widget.PopupMenu(this, anchor)
        popup.menu.add("Add Widget")
        popup.menu.add("Settings")
        popup.menu.add("Set Default Wallpaper")
        popup.menu.add("Pick from Gallery")
        popup.menu.add("Add Page")
        popup.menu.add("Remove Empty Page")
        popup.menu.add("Set Default Page")
        popup.menu.add("Reset Layout")
        if (component != null) {
            if (source?.kind != AppDragController.Kind.HOME) popup.menu.add("Add to Home Screen")
            if (source?.kind != AppDragController.Kind.DOCK) popup.menu.add("Add to Dock")
            if (source?.kind == AppDragController.Kind.DOCK) {
                popup.menu.add("Remove from Dock")
                popup.menu.add("Move Dock Left")
                popup.menu.add("Move Dock Right")
            }
            popup.menu.add("Rename")
            popup.menu.add("Change Icon")
            popup.menu.add("Hide App")
            popup.menu.add("Remove from Home")
            popup.menu.add("App Info")
            popup.menu.add("Uninstall")
        }
        popup.setOnMenuItemClickListener { item ->
            val app = source?.app ?: component?.let(::appFromComponent)
            when (item.title) {
                "Add Widget" -> showWidgetPicker()
                "Settings" -> startActivity(Intent(this, SettingsActivity::class.java))
                "Set Default Wallpaper" -> applyDefaultWallpaper()
                "Pick from Gallery" -> pickFromGallery()
                "Add Page" -> addHomePage()
                "Remove Empty Page" -> removeEmptyPage()
                "Set Default Page" -> {
                    settings.defaultPage = currentPage
                    Toast.makeText(this, "Default page set", Toast.LENGTH_SHORT).show()
                }
                "Reset Layout" -> resetHomeLayout()
                "Add to Home Screen" -> app?.let { addAppToHome(it, source = source) }
                "Add to Dock" -> app?.let { addAppToDock(it, source = source) }
                "Remove from Dock" -> source?.dockIndex?.let(::removeFromDock)
                "Move Dock Left" -> source?.dockIndex?.let { moveDockSlot(it, it - 1) }
                "Move Dock Right" -> source?.dockIndex?.let { moveDockSlot(it, it + 1) }
                "Rename" -> component?.let { renameApp(it) }
                "Change Icon" -> component?.let { changeAppIcon(it) }
                "Hide App" -> component?.let { hideApp(it) }
                "Remove from Home" -> removeFromHome(component, source?.homeItem?.id)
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
        val labels = providers.map { info -> info.label ?: info.provider.className }.toTypedArray()
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Add Widget")
            .setItems(labels) { _, which -> addWidgetFromProvider(providers[which]) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun addWidgetFromProvider(info: android.appwidget.AppWidgetProviderInfo) {
        pendingWidgetAppWidgetId.takeIf { it != -1 }?.let { widgetHost.deleteAppWidgetId(it) }
        clearPendingWidget()
        widgetHost.startListening()
        val appWidgetId = widgetHost.allocateAppWidgetId() ?: run {
            Toast.makeText(this, "Could not allocate widget ID", Toast.LENGTH_SHORT).show()
            return
        }
        pendingWidgetAppWidgetId = appWidgetId
        pendingWidgetProviderInfo = info
        val bound = widgetHost.bindAppWidgetIdIfAllowed(appWidgetId, info.provider, Bundle())
        if (bound && widgetHost.getWidgetInfo(appWidgetId) != null) {
            continueWidgetBinding(appWidgetId, info)
            return
        }
        Toast.makeText(this, "Approve widget binding to continue", Toast.LENGTH_SHORT).show()
        if (!widgetHost.startBindWidgetIntent(this, appWidgetId, info.provider)) {
            failWidgetPlacement(appWidgetId, "Unable to open widget approval")
        }
    }

    private fun continueWidgetBinding(
        appWidgetId: Int,
        info: android.appwidget.AppWidgetProviderInfo
    ) {
        if (widgetHost.getWidgetInfo(appWidgetId) == null) {
            failWidgetPlacement(appWidgetId, "Widget binding was not completed")
            return
        }
        if (info.configure != null) {
            if (!widgetHost.startConfigureWidgetIntent(this, appWidgetId, info)) {
                failWidgetPlacement(appWidgetId, "Unable to open widget configuration")
            }
            return
        }
        addWidgetToGrid(appWidgetId, info.provider)
    }

    private fun clearPendingWidget() {
        pendingWidgetAppWidgetId = -1
        pendingWidgetProviderInfo = null
    }

    private fun failWidgetPlacement(appWidgetId: Int, message: String) {
        widgetHost.deleteAppWidgetId(appWidgetId)
        removeSavedWidget(appWidgetId)
        if (pendingWidgetAppWidgetId == appWidgetId) clearPendingWidget()
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun removeSavedWidget(appWidgetId: Int) {
        try {
            val items = settings.loadLayout()
            val remaining = items.filterNot { item ->
                item is ItemInfo.Widget && item.appWidgetId == appWidgetId
            }
            if (remaining.size != items.size) {
                settings.saveLayout(remaining)
                if (::homeContainer.isInitialized) renderHomeItems(remaining)
            }
        } catch (t: Throwable) {
            Log.w("DdexLauncher", "Unable to remove broken widget entry", t)
        }
    }

    private fun resetHomeLayout() {
        try {
            settings.loadLayout().filterIsInstance<ItemInfo.Widget>().forEach { widget ->
                widgetHost.deleteAppWidgetId(widget.appWidgetId)
            }
            settings.resetLayoutToDefault()
            currentPage = 0
            loadHomeScreen()
            loadDock()
            Toast.makeText(this, "Layout reset to default", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.w("DdexLauncher", "Unable to reset layout", e)
            Toast.makeText(this, "Could not reset layout", Toast.LENGTH_SHORT).show()
        }
    }

    private fun maybeApplyDefaultWallpaper() {
        if (safeMode || settings.hasOfferedDefaultWallpaper || settings.isLayoutUserModified ||
            isFinishing || isDestroyed
        ) return
        val hasSavedLayout = settings.loadLayout().isNotEmpty()
        if (hasSavedLayout || settings.hasInitializedDefaultLayout && !defaultLayoutCreated) return
        applyDefaultWallpaper(automatic = true)
    }

    private fun applyDefaultWallpaper(automatic: Boolean = false) {
        val applied = WallpaperHelper.applyDefaultWallpaper(this)
        if (applied) settings.hasOfferedDefaultWallpaper = true
        if (!automatic || !applied) {
            Toast.makeText(
                this,
                if (applied) "Default wallpaper applied" else "Could not apply wallpaper",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun pickFromGallery() {
        try {
            wallpaperPicker.launch("image/*")
        } catch (t: Throwable) {
            Log.w("DdexLauncher", "Unable to open gallery picker", t)
            Toast.makeText(this, "Gallery picker is unavailable", Toast.LENGTH_SHORT).show()
        }
    }

    private fun renameApp(component: ComponentName) {
        val input = EditText(this).apply {
            hint = "New label"
            setText(settings.getOverrideFor(component)?.customLabel.orEmpty())
            setSelection(text.length)
        }
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Rename app")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val label = input.text.toString().trim()
                val override = settings.getOverrideFor(component) ?: LauncherSettings.AppOverride()
                settings.setOverrideFor(component, override.copy(customLabel = label.ifEmpty { null }))
                settings.markLayoutUserModified()
                refreshAppOverrideViews()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun changeAppIcon(component: ComponentName) {
        lifecycleScope.launch {
            val packs = iconPackManager.detectIconPacks()
            val labels = (listOf("Default icon") + packs.map { it.label }).toTypedArray()
            androidx.appcompat.app.AlertDialog.Builder(this@LauncherActivity)
                .setTitle("Change icon")
                .setItems(labels) { _, which ->
                    val iconPackage = if (which == 0) null else packs.getOrNull(which - 1)?.packageName
                    val override = settings.getOverrideFor(component) ?: LauncherSettings.AppOverride()
                    settings.setOverrideFor(component, override.copy(customIconPackage = iconPackage))
                    settings.markLayoutUserModified()
                    refreshAppOverrideViews()
                    loadDock()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun hideApp(component: ComponentName) {
        val override = settings.getOverrideFor(component) ?: LauncherSettings.AppOverride()
        settings.setOverrideFor(component, override.copy(hidden = true))
        settings.markLayoutUserModified()
        refreshAppOverrideViews()
    }

    private fun refreshAppOverrideViews() {
        allApps = allApps.map(::resolveAppInfo).filterNot { it.isHidden }
        renderDock()
        if (::drawerSearch.isInitialized) {
            filterApps(drawerSearch.text?.toString().orEmpty())
        }
        if (dragSource?.kind != AppDragController.Kind.HOME) {
            renderHomeItems(settings.loadLayout())
        }
    }

    private fun removeFromHome(component: ComponentName?, itemId: Long? = null) {
        if (component == null) return
        val items = settings.loadLayout().filterNot { item ->
            item is ItemInfo.Shortcut && item.intentComponent == component &&
                    (itemId == null || item.id == itemId)
        }
        settings.saveUserLayout(items)
        renderHomeItems(items)
    }

    private fun openAppInfo(component: ComponentName) {
        val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        intent.data = android.net.Uri.parse("package:${component.packageName}")
        startActivity(intent)
    }

    private fun uninstallApp(component: ComponentName) {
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
                renderDock()
                filterApps("")
                return@launch
            } catch (e: OutOfMemoryError) {
                logModuleFailure("apps", e)
                allApps = emptyList()
                renderDock()
                filterApps("")
                return@launch
            }
            val resolvedApps = apps.map(::resolveAppInfo).map { app ->
                val iconPackage = app.customIconPackage
                if (iconPackage.isNullOrEmpty()) {
                    app
                } else {
                    val icon = iconPackManager.getIcon(
                        iconPackage,
                        app.componentName.flattenToString(),
                        app.icon
                    )
                    app.copy(icon = icon ?: app.icon)
                }
            }
            allApps = resolvedApps.filterNot { it.isHidden }
            workProfileAvailable = profileAppLoader.hasWorkProfile()
            Log.d("DdexLauncher", "Loaded ${allApps.size} launcher apps")
            renderDock()
            if (showingWorkProfile && !workAppsLoaded) loadWorkApps()
            filterApps(drawerSearch.text?.toString().orEmpty())
            if (dragSource?.kind != AppDragController.Kind.HOME) {
                renderHomeItems(settings.loadLayout())
            }
        }
    }

    private fun renderDock() {
        if (!::dockContainer.isInitialized) return
        dockContainer.removeAllViews()
        val slotCount = settings.dockSlotCount
        val availableWidth = if (dockContainer.width > 0) {
            dockContainer.width - dpToPx(8)
        } else {
            resources.displayMetrics.widthPixels - dpToPx(8)
        }
        val slotWidth = (availableWidth / slotCount).coerceAtLeast(1)
        val dockHeight = if (dockContainer.height > 0) dockContainer.height else dpToPx(72)
        val labelSpace = if (settings.showLabels) {
            (settings.labelSizeSp * resources.displayMetrics.scaledDensity + dpToPx(4)).toInt()
        } else 0
        val maxDockIconSize = minOf(
            slotWidth - dpToPx(8),
            dockHeight - dpToPx(8) - labelSpace
        ).coerceAtLeast(1)
        settings.dockSlots().forEachIndexed { index, flatComponent ->
            val component = flatComponent?.let { ComponentName.unflattenFromString(it) }
            val app = component?.let { installedAppFromComponent(it) }
            val slot = if (app != null && component != null) {
                createAppIconView(
                    app,
                    component,
                    AppDragController.Source(app, AppDragController.Kind.DOCK, dockIndex = index),
                    maxIconSizePx = maxDockIconSize
                )
            } else {
                createEmptyDockSlot()
            }
            slot.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            dockContainer.addView(slot)
        }
        dockContainer.visibility = if (settings.showDock) View.VISIBLE else View.GONE
    }

    private fun createEmptyDockSlot(): View {
        return FrameLayout(this).apply {
            isClickable = true
            isFocusable = true
            contentDescription = "Empty dock slot"
            setOnClickListener { openDrawerAndFocusSearch() }
            addView(TextView(this@LauncherActivity).apply {
                text = "+"
                textSize = 20f
                gravity = android.view.Gravity.CENTER
                setTextColor(ContextCompat.getColor(this@LauncherActivity, R.color.text_secondary))
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            })
        }
    }

    private fun addAppToHome(
        app: AppInfo,
        targetPage: Int = currentPage,
        targetCell: Pair<Int, Int>? = null,
        source: AppDragController.Source? = null
    ) {
        try {
            val resolvedApp = resolveAppInfo(app)
            var items = settings.loadLayout().toMutableList()
            var order = settings.ensurePageOrder(items).toMutableList()
            var pageIndex = targetPage.coerceIn(0, order.lastIndex)
            var pageId = order[pageIndex]
            val columns = settings.gridColumns.coerceAtLeast(1)
            val rows = settings.gridRows.coerceAtLeast(1)
            val existing = items.filterIsInstance<ItemInfo.Shortcut>()
                .firstOrNull { it.intentComponent == resolvedApp.componentName }
            val movingItem = source?.homeItem ?: existing
            val ignoreItemId = movingItem?.id
            var cell = targetCell
            if (cell != null && !GridPlacement.isCellFree(
                    items, pageId, cell.first, cell.second, columns, rows, ignoreItemId = ignoreItemId
                )
            ) {
                Toast.makeText(this, "Cell occupied", Toast.LENGTH_SHORT).show()
                return
            }
            if (cell == null) {
                cell = GridPlacement.findFirstFreeCell(
                    items, pageId, columns, rows, ignoreItemId = ignoreItemId
                )
            }
            if (cell == null) {
                if (targetCell != null) {
                    Toast.makeText(this, "No space on this page", Toast.LENGTH_SHORT).show()
                    return
                }
                val nextPageIndex = order.indices.drop(pageIndex + 1).firstOrNull { index ->
                    GridPlacement.findFirstFreeCell(
                        items,
                        order[index],
                        columns,
                        rows,
                        ignoreItemId = ignoreItemId
                    ) != null
                }
                if (nextPageIndex != null) {
                    pageIndex = nextPageIndex
                    pageId = order[pageIndex]
                    cell = GridPlacement.findFirstFreeCell(
                        items,
                        pageId,
                        columns,
                        rows,
                        ignoreItemId = ignoreItemId
                    )
                    Toast.makeText(this, "Page full; moved to next page", Toast.LENGTH_SHORT).show()
                }
                if (cell == null) {
                    val newPage = settings.addPage(items)
                    order = settings.pageOrder.toMutableList()
                    pageIndex = order.indexOf(newPage).coerceAtLeast(0)
                    pageId = newPage
                    cell = GridPlacement.findFirstFreeCell(items, pageId, columns, rows) ?: (0 to 0)
                    Toast.makeText(this, "Page full; added to a new page", Toast.LENGTH_SHORT).show()
                }
            }
            val resolvedCell = cell ?: (0 to 0)
            if (movingItem != null) {
                val moved = GridPlacement.moveItem(
                    items, movingItem.id, pageId, resolvedCell.first, resolvedCell.second, columns, rows
                ) ?: run {
                    Toast.makeText(this, "Could not place app", Toast.LENGTH_SHORT).show()
                    return
                }
                items = moved.toMutableList()
                items = items.map { item ->
                    if (item.id == movingItem.id && item is ItemInfo.Shortcut) {
                        item.copy(appInfo = resolvedApp)
                    } else item
                }.toMutableList()
            } else {
                items += ItemInfo.Shortcut(
                    id = System.currentTimeMillis(),
                    cellX = resolvedCell.first,
                    cellY = resolvedCell.second,
                    page = pageId,
                    intentComponent = resolvedApp.componentName,
                    appInfo = resolvedApp
                )
            }
            if (source?.kind == AppDragController.Kind.DOCK) {
                source.dockIndex?.let { clearDockSlot(it) }
            }
            settings.saveUserLayout(items)
            currentPage = pageIndex
            settings.activePage = pageIndex
            renderHomeItems(items)
            renderDock()
            if (source?.kind == AppDragController.Kind.DRAWER && drawerVisible) closeDrawerImmediately()
            Toast.makeText(this, "Added to Home Screen", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            logModuleFailure("layout", e)
            Toast.makeText(this, "Could not add app", Toast.LENGTH_SHORT).show()
        }
    }

    private fun addAppToDock(
        app: AppInfo,
        targetIndex: Int? = null,
        source: AppDragController.Source? = null
    ) {
        try {
            val slots = settings.dockSlots().toMutableList()
            val flatComponent = app.componentName.flattenToString()
            if (source?.kind == AppDragController.Kind.DOCK) {
                val from = source.dockIndex ?: return
                val to = targetIndex ?: slots.indexOfFirst { it == null }
                if (to !in slots.indices || from == to) return
                val moved = slots[from]
                slots[from] = slots[to]
                slots[to] = moved
            } else {
                val to = targetIndex ?: slots.indexOfFirst { it == null }
                if (to !in slots.indices) {
                    Toast.makeText(this, "Dock is full", Toast.LENGTH_SHORT).show()
                    return
                }
                if (slots[to] != null) {
                    Toast.makeText(this, "Dock slot occupied", Toast.LENGTH_SHORT).show()
                    return
                }
                slots[to] = flatComponent
                if (source?.kind == AppDragController.Kind.HOME) {
                    source.homeItem?.let { removeHomeItem(it.id) }
                }
            }
            settings.saveDockSlots(slots)
            renderDock()
            if (source?.kind == AppDragController.Kind.DRAWER && drawerVisible) closeDrawerImmediately()
            Toast.makeText(this, "Dock updated", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            logModuleFailure("dock", e)
            Toast.makeText(this, "Could not update dock", Toast.LENGTH_SHORT).show()
        }
    }

    private fun clearDockSlot(index: Int) {
        val slots = settings.dockSlots().toMutableList()
        if (index !in slots.indices) return
        slots[index] = null
        settings.saveDockSlots(slots)
    }

    private fun removeFromDock(index: Int) {
        clearDockSlot(index)
        renderDock()
        Toast.makeText(this, "Removed from Dock", Toast.LENGTH_SHORT).show()
    }

    private fun moveDockSlot(from: Int, to: Int) {
        val slots = settings.dockSlots().toMutableList()
        if (from !in slots.indices || to !in slots.indices || from == to) return
        val value = slots[from]
        slots[from] = slots[to]
        slots[to] = value
        settings.saveDockSlots(slots)
        renderDock()
    }

    private fun removeHomeItem(itemId: Long) {
        val items = settings.loadLayout().filterNot { it.id == itemId }
        settings.saveUserLayout(items)
        renderHomeItems(items)
    }

    private fun selectDrawerProfile(work: Boolean) {
        showingWorkProfile = work
        updateProfileTabs()
        if (!work) {
            filterApps(drawerSearch.text?.toString().orEmpty())
            return
        }
        workProfileAvailable = profileAppLoader.hasWorkProfile()
        if (!workProfileAvailable) {
            workApps = emptyList()
            filterApps(drawerSearch.text?.toString().orEmpty())
        } else if (!workAppsLoaded) {
            loadWorkApps()
        } else {
            filterApps(drawerSearch.text?.toString().orEmpty())
        }
    }

    private fun updateProfileTabs() {
        personalTab.setBackgroundResource(
            if (showingWorkProfile) R.drawable.pill_inactive else R.drawable.pill_active
        )
        workTab.setBackgroundResource(
            if (showingWorkProfile) R.drawable.pill_active else R.drawable.pill_inactive
        )
        personalTab.setTextColor(
            ContextCompat.getColor(
                this,
                if (showingWorkProfile) R.color.text_secondary else R.color.text_primary
            )
        )
        workTab.setTextColor(
            ContextCompat.getColor(
                this,
                if (showingWorkProfile) R.color.text_primary else R.color.text_secondary
            )
        )
    }

    private fun loadWorkApps() {
        if (workAppsLoading) return
        workAppsLoading = true
        if (showingWorkProfile) {
            appStatus.text = "Loading work apps…"
            drawerEmptyState.text = "Loading work apps…"
            drawerEmptyState.visibility = View.VISIBLE
            drawerRecycler.visibility = View.GONE
            alphabetScrubber.visibility = View.GONE
        }
        lifecycleScope.launch {
            val apps = try {
                profileAppLoader.loadWorkApps()
            } catch (e: Exception) {
                logModuleFailure("work apps", e)
                emptyList()
            }
            workApps = apps
            workAppsLoaded = true
            workAppsLoading = false
            workProfileAvailable = profileAppLoader.hasWorkProfile()
            if (showingWorkProfile) {
                filterApps(drawerSearch.text?.toString().orEmpty())
            }
        }
    }

    private fun reloadDrawerApps() {
        if (showingWorkProfile) {
            workAppsLoaded = false
            loadWorkApps()
        } else {
            loadDock()
        }
    }

    private fun scrollToLetter(letter: String) {
        val apps = drawerAdapter.currentList
        if (apps.isEmpty()) return
        val position = apps.indexOfFirst { app ->
            val first = settings.resolveAppLabel(app).trim().firstOrNull()?.uppercaseChar() ?: '#'
            if (letter == "#") first !in 'A'..'Z' else first == letter[0]
        }
        if (position >= 0) drawerRecycler.smoothScrollToPosition(position)
    }

    private fun filterApps(query: String) {
        if (!::drawerAdapter.isInitialized || !::appStatus.isInitialized ||
            !::drawerEmptyState.isInitialized
        ) return
        val normalized = query.trim()
        val sourceApps = if (showingWorkProfile) workApps else allApps
        val visibleApps = sourceApps.filterNot { it.isHidden }
        val filtered = if (normalized.isEmpty()) visibleApps else visibleApps.filter { app ->
            settings.resolveAppLabel(app).contains(normalized, ignoreCase = true) ||
                    app.packageName.contains(normalized, ignoreCase = true)
        }
        drawerAdapter.submitList(filtered)
        val profileMissing = showingWorkProfile && !workProfileAvailable
        val profileLoading = showingWorkProfile && !workAppsLoaded
        appStatus.text = when {
            profileMissing -> "Work profile unavailable"
            profileLoading -> "Loading work apps…"
            normalized.isEmpty() -> "${visibleApps.size} apps loaded"
            else -> "${filtered.size} of ${visibleApps.size} apps match"
        }
        val emptyMessage = when {
            profileMissing -> "No work profile found"
            profileLoading -> "Loading work apps…"
            filtered.isEmpty() && normalized.isNotEmpty() -> "No matching apps"
            filtered.isEmpty() && showingWorkProfile -> "No work apps found"
            filtered.isEmpty() -> "No apps found"
            else -> null
        }
        drawerEmptyState.text = emptyMessage.orEmpty()
        drawerEmptyState.visibility = if (emptyMessage == null) View.GONE else View.VISIBLE
        drawerRecycler.visibility = if (emptyMessage == null) View.VISIBLE else View.GONE
        alphabetScrubber.visibility = if (filtered.isEmpty()) View.GONE else View.VISIBLE
        reloadApps.visibility = if (filtered.isEmpty() && !profileLoading) {
            View.VISIBLE
        } else {
            View.GONE
        }
        if (::homeEmptyState.isInitialized) {
            val personalApps = allApps.filterNot { it.isHidden }
            val empty = personalApps.isEmpty()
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
        if (!drawerVisible) toggleDrawer(true)
        focusDrawerSearch()
    }

    private fun focusDrawerSearch() {
        if (!::drawerSearch.isInitialized || !drawerVisible) return
        drawerSearch.isEnabled = true
        drawerSearch.isFocusable = true
        drawerSearch.isFocusableInTouchMode = true
        drawerSearch.post {
            if (!drawerVisible) return@post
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

    private fun drawerTravelHeight(): Int {
        if (!::drawerContainer.isInitialized) return 0
        drawerContainer.height.takeIf { it > 0 }?.let { return it }
        return (drawerContainer.parent as? View)?.height?.takeIf { it > 0 } ?: 0
    }

    private fun updateDrawerTravelBounds() {
        if (!::drawerContainer.isInitialized) return
        val travel = drawerTravelHeight()
        if (travel <= 0) {
            drawerMinY = 0f
            drawerMaxY = 0f
            return
        }
        drawerMinY = 0f
        drawerMaxY = travel.toFloat()
        if (drawerSpring != null) {
            settleDrawerImmediately()
        } else {
            drawerContainer.translationY = drawerContainer.translationY.coerceIn(drawerMinY, drawerMaxY)
        }
    }

    private fun toggleDrawer(show: Boolean, velocityY: Float = 0f) {
        if (!::drawerContainer.isInitialized || safeMode) return
        val previousSpring = drawerSpring
        drawerSpring = null
        previousSpring?.cancel()
        drawerContainer.animate().cancel()
        drawerVisible = show
        if (show) drawerContainer.visibility = View.VISIBLE
        if (!canAnimateView(drawerContainer) || drawerTravelHeight() <= 0) {
            drawerContainer.post {
                if (!::drawerContainer.isInitialized || safeMode || drawerVisible != show) return@post
                if (canAnimateView(drawerContainer) && drawerTravelHeight() > 0) {
                    toggleDrawer(show, velocityY)
                } else {
                    settleDrawerImmediately()
                }
            }
            return
        }
        updateDrawerTravelBounds()
        val minY = drawerMinY
        val maxY = drawerMaxY.coerceAtLeast(minY)
        if (maxY <= minY) {
            settleDrawerImmediately()
            return
        }
        val targetY = (if (show) minY else maxY).coerceIn(minY, maxY)
        drawerContainer.translationY = drawerContainer.translationY.coerceIn(minY, maxY)
        val spring = SpringAnimation(drawerContainer, DynamicAnimation.TRANSLATION_Y, targetY)
        spring.addEndListener { animation, _, _, _ ->
            if (drawerSpring !== animation || drawerVisible != show) return@addEndListener
            drawerContainer.translationY = targetY
            drawerContainer.alpha = if (show) 1f else 0f
            if (show) {
                drawerContainer.visibility = View.VISIBLE
            } else {
                drawerContainer.visibility = View.GONE
                if (::drawerSearch.isInitialized) drawerSearch.clearFocus()
            }
            drawerSpring = null
        }
        drawerSpring = spring
        val started = startSpringSafely(
            spring = spring,
            targetValue = targetY,
            minValue = minY,
            maxValue = maxY,
            currentValue = drawerContainer.translationY,
            onFailure = {
                drawerSpring = null
                settleDrawerImmediately()
            },
            startVelocity = velocityY
        )
        if (started) {
            drawerContainer.animate().alpha(if (show) 1f else 0f).setDuration(220).start()
        }
    }

    private fun closeDrawerImmediately() {
        drawerVisible = false
        settleDrawerImmediately()
    }

    private fun settleDrawerImmediately() {
        if (!::drawerContainer.isInitialized) return
        val spring = drawerSpring
        drawerSpring = null
        spring?.cancel()
        drawerContainer.animate().cancel()
        if (drawerVisible) {
            drawerContainer.visibility = View.VISIBLE
            drawerContainer.alpha = 1f
            drawerContainer.translationY = 0f
        } else {
            drawerContainer.alpha = 0f
            drawerContainer.translationY = drawerTravelHeight().takeIf { it > 0 }?.toFloat()
                ?: resources.displayMetrics.heightPixels.toFloat()
            drawerContainer.visibility = View.GONE
            if (::drawerSearch.isInitialized) drawerSearch.clearFocus()
        }
    }

    private fun launchApp(appInfo: AppInfo, sourceView: View? = null) {
        val resolvedApp = resolveAppInfo(appInfo)
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = resolvedApp.componentName
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        resetHomeMotion()
        returnSourceView = sourceView
        returnAppInfo = resolvedApp
        returnBounds = captureGlobalRect(sourceView)
        returnCornerRadius = captureCornerRadius(sourceView)
        returnAnimationPending = true
        animateLaunchHandoff(sourceView)
        try {
            showLaunchOverlay(sourceView, resolvedApp)
        } catch (t: Throwable) {
            Log.w("DdexLauncher", "Unable to show launch overlay", t)
            cleanupLaunchOverlay()
        }
        val options = createLaunchOptions(sourceView)
        try {
            if (resolvedApp.profileKey != null) {
                launchProfileApp(resolvedApp, sourceView, options)
            } else if (options != null) {
                startActivity(intent, options.toBundle())
            } else {
                startActivity(intent)
            }
        } catch (t: Throwable) {
            returnAnimationPending = false
            returnSourceView = null
            returnAppInfo = null
            returnBounds = null
            cleanupLaunchOverlay()
            resetViewMotion(sourceView)
            Log.w("DdexLauncher", "Unable to launch app", t)
            Toast.makeText(this, "Could not open app", Toast.LENGTH_SHORT).show()
        }
    }

    private fun launchProfileApp(
        app: AppInfo,
        sourceView: View?,
        options: ActivityOptions?
    ) {
        val manager = getSystemService(Context.LAUNCHER_APPS_SERVICE) as? android.content.pm.LauncherApps
            ?: throw IllegalStateException("Work profiles are unavailable")
        val userManager = getSystemService(Context.USER_SERVICE) as? android.os.UserManager
            ?: throw IllegalStateException("Work profiles are unavailable")
        val user = userManager.userProfiles.firstOrNull { it.toString() == app.profileKey }
            ?: throw IllegalStateException("Work profile is unavailable")
        manager.startMainActivity(
            app.componentName,
            user,
            captureGlobalRect(sourceView),
            options?.toBundle()
        )
    }

    private fun canAnimateView(view: View): Boolean =
        view.width > 0 && view.height > 0 && ViewCompat.isLaidOut(view)

    private fun configureBoundedSpring(
        spring: SpringAnimation,
        targetValue: Float,
        minValue: Float,
        maxValue: Float,
        currentValue: Float,
        startVelocity: Float = 0f
    ): SpringAnimation {
        val finiteBounds = minValue.isFinite() && maxValue.isFinite()
        val lower = if (finiteBounds) minOf(minValue, maxValue) else -Float.MAX_VALUE
        val upper = if (finiteBounds) maxOf(minValue, maxValue) else Float.MAX_VALUE
        val safeTarget = if (targetValue.isFinite()) targetValue.coerceIn(lower, upper) else lower
        val safeMin = minOf(lower, safeTarget)
        val safeMax = maxOf(upper, safeTarget)
        val safeCurrent = if (currentValue.isFinite()) {
            currentValue.coerceIn(safeMin, safeMax)
        } else {
            safeTarget
        }
        spring.setMinValue(safeMin)
        spring.setMaxValue(safeMax)
        spring.setStartValue(safeCurrent)
        spring.spring = SpringForce(safeTarget).apply {
            stiffness = SpringForce.STIFFNESS_MEDIUM
            dampingRatio = SpringForce.DAMPING_RATIO_NO_BOUNCY
        }
        if (startVelocity != 0f && startVelocity.isFinite()) spring.setStartVelocity(startVelocity)
        return spring
    }

    private fun startSpringSafely(
        spring: SpringAnimation,
        targetValue: Float,
        minValue: Float,
        maxValue: Float,
        currentValue: Float,
        onFailure: () -> Unit,
        startVelocity: Float = 0f
    ): Boolean {
        return try {
            configureBoundedSpring(
                spring,
                targetValue,
                minValue,
                maxValue,
                currentValue,
                startVelocity
            )
            spring.start()
            true
        } catch (t: Throwable) {
            Log.w("DdexLauncher", "Spring animation failed; restoring resting state", t)
            try {
                spring.cancel()
            } catch (cancelError: Throwable) {
                Log.w("DdexLauncher", "Unable to cancel failed spring", cancelError)
            }
            try {
                onFailure()
            } catch (fallbackError: Throwable) {
                Log.w("DdexLauncher", "Unable to restore resting state", fallbackError)
            }
            false
        }
    }

    private fun animateLauncherReturn() {
        if (!::homeContent.isInitialized || safeMode) return
        returnAnimationPending = false
        val targetView = returnSourceView
        val savedBounds = returnBounds
        val savedApp = returnAppInfo
        val savedRadius = returnCornerRadius
        resetHomeMotion()
        returnAppInfo = null
        returnBounds = null
        try {
            if (drawerVisible) toggleDrawer(false) else settleDrawerImmediately()
            if (!canAnimateView(homeContent)) {
                resetViewMotion(homeContent)
                return
            }
            val generation = motionGeneration
            if (!animateReturnView(homeContent, generation)) return
            if (::dockContainer.isInitialized && !animateReturnView(dockContainer, generation)) return
            if (targetView != null && targetView.isAttachedToWindow && targetView.isShown) {
                if (!animateReturnView(targetView, generation)) return
            }
            val bounds = captureGlobalRect(targetView) ?: savedBounds
            if (bounds != null) {
                val iconDrawable = (targetView as? ImageView)?.drawable ?: savedApp?.icon
                try {
                    showReturnOverlay(
                        bounds,
                        savedRadius.takeIf { it > 0f } ?: dpToPx(14).toFloat(),
                        iconDrawable
                    )
                } catch (t: Throwable) {
                    Log.w("DdexLauncher", "Unable to show return overlay", t)
                    cleanupLaunchOverlay()
                }
            }
        } finally {
            returnSourceView = null
        }
    }

    private fun animateReturnView(view: View, generation: Int): Boolean {
        if (generation != motionGeneration) return false
        if (!canAnimateView(view)) return true
        view.pivotX = view.width / 2f
        view.pivotY = view.height / 2f
        view.scaleX = 0.94f
        view.scaleY = 0.94f
        view.alpha = 0.82f
        view.translationY = 0f
        val scaleXSpring = SpringAnimation(view, DynamicAnimation.SCALE_X, 1f)
        scaleXSpring.addEndListener { _, _, _, _ ->
            if (generation == motionGeneration) view.scaleX = 1f
        }
        returnSprings += scaleXSpring
        if (!startSpringSafely(
                spring = scaleXSpring,
                targetValue = 1f,
                minValue = 0.5f,
                maxValue = 1.1f,
                currentValue = view.scaleX,
                onFailure = { resetHomeMotion() }
            )
        ) {
            return false
        }
        if (generation != motionGeneration) return false
        val scaleYSpring = SpringAnimation(view, DynamicAnimation.SCALE_Y, 1f)
        scaleYSpring.addEndListener { _, _, _, _ ->
            if (generation == motionGeneration) view.scaleY = 1f
        }
        returnSprings += scaleYSpring
        if (!startSpringSafely(
                spring = scaleYSpring,
                targetValue = 1f,
                minValue = 0.5f,
                maxValue = 1.1f,
                currentValue = view.scaleY,
                onFailure = { resetHomeMotion() }
            )
        ) {
            return false
        }
        view.animate().alpha(1f).setDuration(240).withEndAction {
            if (generation != motionGeneration) return@withEndAction
            view.alpha = 1f
            view.translationY = 0f
        }.start()
        return true
    }

    private fun resetViewMotion(view: View?) {
        view?.animate()?.cancel()
        view?.let {
            it.scaleX = 1f
            it.scaleY = 1f
            it.alpha = 1f
            it.translationX = 0f
            it.translationY = 0f
        }
    }

    private fun resetHomeMotion() {
        motionGeneration++
        cleanupLaunchOverlay()
        returnSprings.forEach { spring ->
            try {
                spring.cancel()
            } catch (t: Throwable) {
                Log.w("DdexLauncher", "Unable to cancel return spring", t)
            }
        }
        returnSprings.clear()
        if (::homeContainer.isInitialized) {
            homeContainer.animate().cancel()
            resetViewMotion(homeContainer)
        }
        if (::homeContent.isInitialized) {
            homeContent.animate().cancel()
            resetViewMotion(homeContent)
        }
        if (::dockContainer.isInitialized) {
            dockContainer.animate().cancel()
            resetViewMotion(dockContainer)
        }
        resetViewMotion(launchSourceView)
        resetViewMotion(returnSourceView)
        launchSourceView = null
    }

    private fun resetInterruptedMotion() {
        resetHomeMotion()
        settleDrawerImmediately()
    }

    private fun changePage(targetPage: Int, animate: Boolean = true) {
        if (targetPage !in 0 until totalPages || targetPage == currentPage) return
        resetHomeMotion()
        currentPage = targetPage
        settings.activePage = targetPage
        if (dragSource?.kind == AppDragController.Kind.HOME) {
            totalPages = settings.pageOrder.size.coerceAtLeast(1)
            updatePageIndicator()
            return
        }
        renderHomeItems(settings.loadLayout())
        animatePageEntrance(animate)
    }

    private fun addHomePage(animate: Boolean = true) {
        val items = settings.loadLayout()
        val newPage = settings.addPage(items)
        currentPage = settings.pageOrder.indexOf(newPage).coerceAtLeast(0)
        totalPages = settings.pageOrder.size.coerceAtLeast(1)
        settings.activePage = currentPage
        if (dragSource?.kind == AppDragController.Kind.HOME) {
            updatePageIndicator()
            Toast.makeText(this, "Page added", Toast.LENGTH_SHORT).show()
            return
        }
        renderHomeItems(items)
        animatePageEntrance(animate)
        Toast.makeText(this, "Page added", Toast.LENGTH_SHORT).show()
    }

    private fun animatePageEntrance(animate: Boolean) {
        if (!animate || !canAnimateView(homeContainer)) {
            resetHomeMotion()
            return
        }
        homeContainer.animate().cancel()
        homeContainer.pivotX = homeContainer.width / 2f
        homeContainer.pivotY = homeContainer.height / 2f
        homeContainer.scaleX = 0.96f
        homeContainer.scaleY = 0.96f
        homeContainer.alpha = 0.45f
        val generation = motionGeneration
        homeContainer.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(220)
            .withEndAction {
                if (generation != motionGeneration) return@withEndAction
                homeContainer.scaleX = 1f
                homeContainer.scaleY = 1f
                homeContainer.alpha = 1f
            }
            .start()
    }

    private fun removeEmptyPage() {
        val items = settings.loadLayout()
        val order = settings.ensurePageOrder(items)
        val pageId = order.getOrNull(currentPage) ?: return
        if (items.any { it.page == pageId }) {
            Toast.makeText(this, "Remove items from this page first", Toast.LENGTH_SHORT).show()
            return
        }
        if (settings.removePage(pageId, items)) {
            currentPage = settings.activePage.coerceIn(0, settings.pageOrder.lastIndex)
            totalPages = settings.pageOrder.size.coerceAtLeast(1)
            renderHomeItems(items)
            Toast.makeText(this, "Empty page removed", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Cannot remove the last page", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updatePageIndicator() {
        pageIndicator.removeAllViews()
        repeat(totalPages) { index ->
            pageIndicator.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(dpToPx(8), dpToPx(8)).apply {
                    marginEnd = dpToPx(4)
                }
                setBackgroundResource(
                    if (index == currentPage) R.drawable.page_dot_selected
                    else R.drawable.page_dot_unselected
                )
                contentDescription = "Page ${index + 1}"
                setOnClickListener { changePage(index) }
            })
        }
        pageIndicator.addView(TextView(this).apply {
            text = "+"
            textSize = 20f
            gravity = android.view.Gravity.CENTER
            setTextColor(ContextCompat.getColor(this@LauncherActivity, R.color.text_primary))
            contentDescription = "Add page"
            layoutParams = LinearLayout.LayoutParams(dpToPx(32), dpToPx(32))
            setOnClickListener { addHomePage() }
        })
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

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

    override fun onLongPress(source: AppDragController.Source, view: View) {
        showHomeOptionsMenu(view, source.app.componentName, source)
    }

    override fun onDragStarted(source: AppDragController.Source, event: MotionEvent) {
        dragSource = source
        resetHomeMotion()
        if (drawerVisible) {
            drawerContainer.alpha = 0.25f
            drawerContainer.translationY = 0f
        }
        createDragOverlay(source.app)
        updateDragTarget(event)
    }

    override fun onDragMoved(event: MotionEvent) {
        updateDragTarget(event)
    }

    override fun onDragEnded(event: MotionEvent, cancelled: Boolean) {
        val source = dragSource
        val homeDrag = source?.kind == AppDragController.Kind.HOME
        val targetPage = dragTargetPage
        val targetCell = dragTargetCellX to dragTargetCellY
        val targetDock = dragTargetDockIndex
        val valid = dragTargetValid
        val wasDrawerVisible = drawerVisible
        cleanupDragOverlay()
        dragSource = null
        if (wasDrawerVisible) closeDrawerImmediately()
        if (!cancelled && source != null && valid) {
            if (targetDock != null) addAppToDock(source.app, targetDock, source)
            else addAppToHome(source.app, targetPage, targetCell, source)
        }
        resetHomeMotion()
        if (homeDrag) renderHomeItems(settings.loadLayout())
    }

    private fun createDragOverlay(app: AppInfo) {
        cleanupDragOverlay()
        val size = dpToPx(settings.iconSizeDp).coerceAtLeast(1)
        val highlight = View(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            visibility = View.INVISIBLE
            isClickable = false
            isFocusable = false
        }
        launcherRoot.addView(highlight, FrameLayout.LayoutParams(size, size))
        val ghost = ImageView(this).apply {
            setImageDrawable(app.icon ?: ContextCompat.getDrawable(this@LauncherActivity, android.R.drawable.sym_def_app_icon))
            alpha = 0.9f
            isClickable = false
            isFocusable = false
        }
        launcherRoot.addView(ghost, FrameLayout.LayoutParams(size, size))
        dragHighlight = highlight
        dragGhost = ghost
    }

    private fun updateDragTarget(event: MotionEvent) {
        val source = dragSource ?: return
        positionDragGhost(event)
        if (settings.showDock && isInside(dockContainer, event)) {
            val location = IntArray(2)
            dockContainer.getLocationOnScreen(location)
            val slotWidth = (dockContainer.width / settings.dockSlotCount).coerceAtLeast(1)
            val index = ((event.rawX - location[0]) / slotWidth).toInt().coerceIn(0, settings.dockSlotCount - 1)
            dragTargetDockIndex = index
            dragTargetPage = currentPage
            dragTargetValid = settings.dockSlots().getOrNull(index) == null ||
                    source.kind == AppDragController.Kind.DOCK
            positionDockHighlight(index)
            return
        }
        dragTargetDockIndex = null
        if (!isInside(homeContainer, event)) {
            dragTargetValid = false
            dragHighlight?.visibility = View.INVISIBLE
            return
        }
        handleDragEdges(event)
        if (!isInside(homeContainer, event)) {
            dragTargetValid = false
            dragHighlight?.visibility = View.INVISIBLE
            return
        }
        val columns = settings.gridColumns.coerceAtLeast(1)
        val rows = settings.gridRows.coerceAtLeast(1)
        val homeLocation = IntArray(2)
        homeContainer.getLocationOnScreen(homeLocation)
        val cellWidth = (homeContainer.width / columns).coerceAtLeast(1)
        val cellHeight = (homeContainer.height / rows).coerceAtLeast(1)
        val cellX = ((event.rawX - homeLocation[0]) / cellWidth).toInt().coerceIn(0, columns - 1)
        val cellY = ((event.rawY - homeLocation[1]) / cellHeight).toInt().coerceIn(0, rows - 1)
        val pageId = currentPageId()
        val items = settings.loadLayout()
        val existing = items.filterIsInstance<ItemInfo.Shortcut>()
            .firstOrNull { it.intentComponent == source.app.componentName }
        val ignoreItemId = source.homeItem?.id ?: existing?.id
        val valid = GridPlacement.isCellFree(
            items, pageId, cellX, cellY, columns, rows, ignoreItemId = ignoreItemId
        )
        dragTargetPage = currentPage
        dragTargetCellX = cellX
        dragTargetCellY = cellY
        dragTargetValid = valid
        positionHomeHighlight(homeLocation, cellX, cellY, cellWidth, cellHeight)
    }

    private fun handleDragEdges(event: MotionEvent) {
        val location = IntArray(2)
        homeContainer.getLocationOnScreen(location)
        val edgeSize = dpToPx(40).coerceAtLeast(1)
        val withinVertical = event.rawY >= location[1] && event.rawY < location[1] + homeContainer.height
        if (!withinVertical) {
            dragEdgeHandled = false
            return
        }
        when {
            event.rawX >= location[0] + homeContainer.width - edgeSize -> {
                if (!dragEdgeHandled) {
                    dragEdgeHandled = true
                    if (currentPage < totalPages - 1) changePage(currentPage + 1, animate = false)
                    else addHomePage(animate = false)
                }
            }
            event.rawX <= location[0] + edgeSize -> {
                if (!dragEdgeHandled && currentPage > 0) {
                    dragEdgeHandled = true
                    changePage(currentPage - 1, animate = false)
                }
            }
            else -> dragEdgeHandled = false
        }
    }

    private fun positionDragGhost(event: MotionEvent) {
        val ghost = dragGhost ?: return
        val rootLocation = IntArray(2)
        launcherRoot.getLocationOnScreen(rootLocation)
        ghost.x = event.rawX - rootLocation[0] - ghost.width / 2f
        ghost.y = event.rawY - rootLocation[1] - ghost.height / 2f
    }

    private fun positionHomeHighlight(
        homeLocation: IntArray,
        cellX: Int,
        cellY: Int,
        cellWidth: Int,
        cellHeight: Int
    ) {
        val highlight = dragHighlight ?: return
        val rootLocation = IntArray(2)
        launcherRoot.getLocationOnScreen(rootLocation)
        highlight.layoutParams = FrameLayout.LayoutParams(cellWidth, cellHeight).apply {
            leftMargin = homeLocation[0] - rootLocation[0] + cellX * cellWidth
            topMargin = homeLocation[1] - rootLocation[1] + cellY * cellHeight
        }
        highlight.setBackgroundColor(Color.TRANSPARENT)
        highlight.visibility = View.VISIBLE
    }

    private fun positionDockHighlight(index: Int) {
        val highlight = dragHighlight ?: return
        val dockLocation = IntArray(2)
        val rootLocation = IntArray(2)
        dockContainer.getLocationOnScreen(dockLocation)
        launcherRoot.getLocationOnScreen(rootLocation)
        val slotWidth = (dockContainer.width / settings.dockSlotCount).coerceAtLeast(1)
        highlight.layoutParams = FrameLayout.LayoutParams(slotWidth, dockContainer.height.coerceAtLeast(1)).apply {
            leftMargin = dockLocation[0] - rootLocation[0] + index * slotWidth
            topMargin = dockLocation[1] - rootLocation[1]
        }
        highlight.setBackgroundColor(Color.TRANSPARENT)
        highlight.visibility = View.VISIBLE
    }

    private fun cleanupDragOverlay() {
        dragGhost?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }
        dragHighlight?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }
        dragGhost = null
        dragHighlight = null
        dragTargetDockIndex = null
        dragTargetValid = false
        dragEdgeHandled = false
    }

    override fun onSwipeUp(velocityY: Float) {
        if (drawerVisible) return
        if (settings.swipeUpAction == "app_drawer") toggleDrawer(true, velocityY)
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
            val statusBarManager = getSystemService(Context.STATUS_BAR_SERVICE) ?: return
            statusBarManager.javaClass.getMethod("expandNotificationsPanel").invoke(statusBarManager)
        } catch (t: Throwable) {
            Log.w("DdexLauncher", "Unable to open system shade", t)
            Toast.makeText(this, "Notification shade is not available", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onSwipeLeft() {
        if (!drawerVisible && currentPage < totalPages - 1) changePage(currentPage + 1)
    }

    override fun onSwipeRight() {
        if (!drawerVisible && currentPage > 0) changePage(currentPage - 1)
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
        currentPage = settings.activePage.coerceAtLeast(0)
        if (!returnAnimationPending) {
            if (drawerVisible) toggleDrawer(false) else settleDrawerImmediately()
        }
        updateSetupBanner()
        loadHomeScreen()
        renderDock()
        if (returnAnimationPending) {
            homeContainer.post {
                if (returnAnimationPending) animateLauncherReturn()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (safeMode) return
        returnAnimationPending = true
        currentPage = settings.defaultPage
        settings.activePage = currentPage
        loadHomeScreen()
        homeContainer.post {
            if (returnAnimationPending) animateLauncherReturn()
        }
    }

    override fun onStop() {
        resetHomeMotion()
        super.onStop()
    }

    override fun onPause() {
        if (::homeContainer.isInitialized && ::homeContent.isInitialized) {
            if (drawerDragging) finishDrawerDrag(cancelled = true)
            velocityTracker?.recycle()
            velocityTracker = null
            returnAnimationPending = true
            dragController.cancel()
            resetHomeMotion()
            settleDrawerImmediately()
        }
        if (::widgetHost.isInitialized) widgetHost.stopListening()
        super.onPause()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (safeMode || !::widgetHost.isInitialized) return
        widgetHost.startListening()
        when (requestCode) {
            WidgetHost.REQUEST_BIND_APPWIDGET -> {
                val appWidgetId = pendingWidgetAppWidgetId.takeIf { it != -1 }
                    ?: data?.getIntExtra(
                        android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID,
                        -1
                    ) ?: -1
                val info = pendingWidgetProviderInfo
                if (appWidgetId == -1) return
                if (info == null) {
                    failWidgetPlacement(appWidgetId, "Widget binding state was lost")
                    return
                }
                if (resultCode == RESULT_OK) {
                    continueWidgetBinding(appWidgetId, info)
                } else {
                    failWidgetPlacement(appWidgetId, "Widget binding cancelled")
                }
            }
            WidgetHost.REQUEST_CONFIGURE_APPWIDGET -> {
                val appWidgetId = pendingWidgetAppWidgetId.takeIf { it != -1 }
                    ?: data?.getIntExtra(
                        android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID,
                        -1
                    ) ?: -1
                val info = pendingWidgetProviderInfo
                if (appWidgetId == -1) return
                if (info == null) {
                    failWidgetPlacement(appWidgetId, "Widget configuration state was lost")
                    return
                }
                if (resultCode == RESULT_OK) {
                    addWidgetToGrid(appWidgetId, info.provider)
                } else {
                    failWidgetPlacement(appWidgetId, "Widget configuration cancelled")
                }
            }
            WidgetHost.REQUEST_PICK_APPWIDGET -> {
                if (resultCode != RESULT_OK) {
                    val appWidgetId = data?.getIntExtra(
                        android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID,
                        -1
                    ) ?: -1
                    if (appWidgetId != -1) widgetHost.deleteAppWidgetId(appWidgetId)
                    return
                }
                widgetHost.handlePickWidgetResult(resultCode, data) { appWidgetId, provider ->
                    if (appWidgetId == -1) return@handlePickWidgetResult
                    if (provider == null) {
                        failWidgetPlacement(appWidgetId, "Widget selection was not completed")
                        return@handlePickWidgetResult
                    }
                    val info = widgetHost.getInstalledWidgetProviders()
                        .firstOrNull { it.provider == provider }
                    if (info == null) {
                        failWidgetPlacement(appWidgetId, "Widget provider is unavailable")
                        return@handlePickWidgetResult
                    }
                    pendingWidgetAppWidgetId = appWidgetId
                    pendingWidgetProviderInfo = info
                    val bound = widgetHost.bindAppWidgetIdIfAllowed(
                        appWidgetId,
                        provider,
                        Bundle()
                    )
                    if (bound && widgetHost.getWidgetInfo(appWidgetId) != null) {
                        continueWidgetBinding(appWidgetId, info)
                    } else if (!widgetHost.startBindWidgetIntent(this, appWidgetId, provider)) {
                        failWidgetPlacement(appWidgetId, "Unable to open widget approval")
                    }
                }
            }
        }
    }

    private fun addWidgetToGrid(appWidgetId: Int, provider: ComponentName) {
        try {
            widgetHost.startListening()
            val info = widgetHost.getWidgetInfo(appWidgetId) ?: run {
                failWidgetPlacement(appWidgetId, "Widget is not bound")
                return
            }
            val columns = settings.gridColumns.coerceAtLeast(1)
            val rows = settings.gridRows.coerceAtLeast(1)
            val cellWidth = if (::homeContainer.isInitialized && homeContainer.width > 0) {
                (homeContainer.width / columns).coerceAtLeast(1)
            } else {
                dpToPx(40).coerceAtLeast(1)
            }
            val cellHeight = if (::homeContainer.isInitialized && homeContainer.height > 0) {
                (homeContainer.height / rows).coerceAtLeast(1)
            } else {
                dpToPx(40).coerceAtLeast(1)
            }
            val resizeWidth = info.minResizeWidth.takeIf { it > 0 } ?: info.minWidth
            val resizeHeight = info.minResizeHeight.takeIf { it > 0 } ?: info.minHeight
            val spanX = (resizeWidth / cellWidth).coerceIn(1, columns)
            val spanY = (resizeHeight / cellHeight).coerceIn(1, rows)
            widgetHost.createWidgetView(
                appWidgetId,
                spanX * cellWidth,
                spanY * cellHeight
            ) { widgetView ->
                if (widgetView == null) {
                    failWidgetPlacement(appWidgetId, "Could not create widget view")
                    return@createWidgetView
                }
                try {
                    val widgetItem = ItemInfo.Widget(
                        id = System.currentTimeMillis(),
                        cellX = 0,
                        cellY = 0,
                        spanX = spanX,
                        spanY = spanY,
                        page = currentPageId(),
                        appWidgetId = appWidgetId,
                        providerName = provider
                    )
                    val items = sanitizeLayoutItems(settings.loadLayout()).toMutableList()
                    items.add(widgetItem)
                    val normalized = GridPlacement.normalize(
                        items,
                        columns,
                        rows,
                        settings.ensurePageOrder(items)
                    )
                    val placedWidget = normalized.firstOrNull { item ->
                        item is ItemInfo.Widget && item.appWidgetId == appWidgetId
                    } ?: run {
                        failWidgetPlacement(appWidgetId, "No space for widget")
                        return@createWidgetView
                    }
                    settings.pageOrder = settings.ensurePageOrder(normalized)
                    currentPage = settings.pageOrder.indexOf(placedWidget.page).coerceAtLeast(0)
                    settings.activePage = currentPage
                    settings.saveUserLayout(normalized)
                    renderHomeItems(normalized)
                    clearPendingWidget()
                } catch (e: Exception) {
                    logModuleFailure("widgets", e)
                    failWidgetPlacement(appWidgetId, "Could not place widget")
                } catch (e: OutOfMemoryError) {
                    logModuleFailure("widgets", e)
                    failWidgetPlacement(appWidgetId, "Could not place widget")
                }
            }
        } catch (e: Exception) {
            logModuleFailure("widgets", e)
            failWidgetPlacement(appWidgetId, "Could not place widget")
        } catch (e: OutOfMemoryError) {
            logModuleFailure("widgets", e)
            failWidgetPlacement(appWidgetId, "Could not place widget")
        }
    }

    override fun onBackPressed() {
        if (drawerVisible) toggleDrawer(false) else super.onBackPressed()
    }
}
