package com.ddex.launcher.ui

import android.animation.ObjectAnimator
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.ddex.launcher.R
import com.ddex.launcher.data.AppInfo
import com.ddex.launcher.data.ItemInfo
import com.ddex.launcher.data.LauncherSettings
import com.ddex.launcher.drawer.AppDrawerAdapter
import com.ddex.launcher.gestures.GestureAction
import com.ddex.launcher.gestures.HomeGestureListener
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
    private lateinit var dockRecycler: RecyclerView
    private lateinit var drawerContainer: FrameLayout
    private lateinit var drawerRecycler: RecyclerView
    private lateinit var drawerSearch: TextView

    private var currentPage = 0
    private var totalPages = 1
    private var drawerVisible = false
    private var drawerProgress = 0f

    private val homeGestureListener by lazy {
        HomeGestureListener(this, this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = LauncherSettings(this)
        widgetHost = WidgetHost(this)
        iconPackManager = IconPackManager(this)
        iconPackLoader = IconPackLoader(this)

        setContentView(R.layout.activity_launcher)
        initViews()
        applyWindowInsets()
        loadHomeScreen()
        loadDock()
        observeDrawerDrag()
    }

    private fun initViews() {
        homeContainer = findViewById(R.id.home_container)
        pageIndicator = findViewById(R.id.page_indicator)
        searchBar = findViewById(R.id.search_bar)
        dockRecycler = findViewById(R.id.dock_recycler)
        drawerContainer = findViewById(R.id.drawer_container)
        drawerRecycler = findViewById(R.id.drawer_recycler)
        drawerSearch = findViewById(R.id.drawer_search)

        // Setup drawer
        drawerRecycler.layoutManager = GridLayoutManager(this, settings.drawerColumns)
        drawerRecycler.adapter = AppDrawerAdapter(
            context = this,
            settings = settings,
            initialList = emptyList(),
            onAppClick = { appInfo -> launchApp(appInfo) }
        )

        // Setup dock
        dockRecycler.layoutManager = GridLayoutManager(this, 4, GridLayoutManager.HORIZONTAL, false)

        // Touch handling for gestures
        homeContainer.setOnTouchListener { _, ev ->
            homeGestureListener.onTouchEvent(ev)
            false
        }

        // Search bar click
        if (settings.showSearchBar) {
            searchBar.setOnClickListener {
                toggleDrawer(true)
                drawerSearch.requestFocus()
            }
        } else {
            searchBar.visibility = View.GONE
        }

        // Dock visibility
        dockRecycler.visibility = if (settings.showDock) View.VISIBLE else View.GONE
    }

    private fun applyWindowInsets() {
        findViewById<View>(android.R.id.content).setOnApplyWindowInsetsListener { v, insets ->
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
            // Load saved layout or create default
            val items = settings.loadLayout()
            if (items.isEmpty()) {
                createDefaultLayout()
            } else {
                renderHomeItems(items)
            }
        }
    }

    private fun createDefaultLayout() {
        // Create a default layout with the first 4 apps in the dock position
        lifecycleScope.launch {
            val apps = iconPackLoader.loadInstalledApps()
            val dockApps = apps.take(4)
            val items = dockApps.mapIndexed { index, app ->
                ItemInfo.Shortcut(
                    id = index.toLong() + 1000,
                    cellX = index,
                    cellY = settings.gridRows - 1,
                    page = 0,
                    intentComponent = app.componentName,
                    appInfo = app
                )
            }
            settings.saveLayout(items)
            renderHomeItems(items)
        }
    }

    private fun renderHomeItems(items: List<ItemInfo>) {
        homeContainer.removeAllViews()
        val cellWidth = homeContainer.width / settings.gridColumns
        val cellHeight = homeContainer.height / settings.gridRows

        items.filter { it.page == currentPage }.forEach { item ->
            when (item) {
                is ItemInfo.Shortcut -> {
                    val iconView = createAppIconView(item.appInfo, item.intentComponent)
                    iconView.layoutParams = FrameLayout.LayoutParams(cellWidth, cellHeight).apply {
                        leftMargin = item.cellX * cellWidth
                        topMargin = item.cellY * cellHeight
                    }
                    homeContainer.addView(iconView)
                }
                is ItemInfo.Widget -> {
                    widgetHost.createWidgetView(
                        item.appWidgetId,
                        item.spanX * cellWidth,
                        item.spanY * cellHeight
                    ) { widgetView ->
                        widgetView?.let { wv ->
                            wv.layoutParams = FrameLayout.LayoutParams(
                                item.spanX * cellWidth,
                                item.spanY * cellHeight
                            ).apply {
                                leftMargin = item.cellX * cellWidth
                                topMargin = item.cellY * cellHeight
                            }
                            homeContainer.addView(wv)
                        }
                    }
                }
                is ItemInfo.Folder -> {
                    // Folder rendering would go here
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
            showAppContextMenu(appInfo, componentName)
            true
        }

        val iconView = android.widget.ImageView(this).apply {
            appInfo?.icon?.let { setImageDrawable(it) }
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

    private fun showAppContextMenu(appInfo: AppInfo?, component: android.content.ComponentName) {
        homeContainer.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        val popup = android.widget.PopupMenu(this, homeContainer)
        popup.menu.add("Rename")
        popup.menu.add("Change Icon")
        popup.menu.add("Hide App")
        popup.menu.add("App Info")
        popup.menu.add("Uninstall")
        popup.setOnMenuItemClickListener { item ->
            when (item.title) {
                "Rename" -> renameApp(component)
                "Change Icon" -> changeAppIcon(component)
                "Hide App" -> hideApp(component)
                "App Info" -> openAppInfo(component)
                "Uninstall" -> uninstallApp(component)
            }
            true
        }
        popup.show()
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
        loadHomeScreen()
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
            val apps = iconPackLoader.loadInstalledApps()
            val dockComponents = settings.dockApps.mapNotNull { flat ->
                apps.find { it.componentName.flattenToString() == flat }?.componentName
            }
            val dockItems = if (dockComponents.isNotEmpty()) {
                dockComponents.mapNotNull { comp -> apps.find { it.componentName == comp } }
            } else {
                apps.take(4)
            }
            (dockRecycler.adapter as? AppDrawerAdapter)?.submitList(dockItems)
        }
    }

    private fun observeDrawerDrag() {
        // Drawer drag handling would be set up here with touch coordinate tracking
    }

    private fun toggleDrawer(show: Boolean) {
        drawerVisible = show
        val targetAlpha = if (show) 1f else 0f
        val targetTranslation = if (show) 0f else drawerContainer.height.toFloat()

        drawerContainer.animate()
            .alpha(targetAlpha)
            .translationY(targetTranslation)
            .setDuration(300)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                drawerContainer.visibility = if (show) View.VISIBLE else View.GONE
            }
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

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    // GestureCallback implementation
    override fun onSwipeUp() {
        if (settings.swipeUpAction == "app_drawer") {
            toggleDrawer(true)
        }
    }

    override fun onSwipeDown() {
        when (settings.swipeDownAction) {
            "notification_shade" -> {
                val intent = Intent("android.intent.action.CLOSE_SYSTEM_DIALOGS")
                sendBroadcast(intent)
                // Expand notification shade via StatusBarManager (requires system permission)
            }
            "search" -> toggleDrawer(true)
        }
    }

    override fun onSwipeLeft() {
        if (currentPage < totalPages - 1) {
            currentPage++
            renderHomeItems(settings.loadLayout())
        }
    }

    override fun onSwipeRight() {
        if (currentPage > 0) {
            currentPage--
            renderHomeItems(settings.loadLayout())
        }
    }

    override fun onDoubleTap() {
        if (settings.doubleTapLockEnabled) {
            // Lock screen - requires Device Admin or Accessibility Service
            // Guide user to enable the feature
        }
    }

    override fun onSingleTapConfirmed() {
        if (drawerVisible) {
            toggleDrawer(false)
        }
    }

    override fun onResume() {
        super.onResume()
        widgetHost.startListening()
        // Handle Home button press while already on launcher
        if (drawerVisible) {
            toggleDrawer(false)
        }
        currentPage = settings.defaultPage
        loadHomeScreen()
    }

    override fun onPause() {
        super.onPause()
        widgetHost.stopListening()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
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
        val info = widgetHost.getWidgetInfo(appWidgetId) ?: return
        val spanX = maxOf(1, info.minWidth / dpToPx(40))
        val spanY = maxOf(1, info.minHeight / dpToPx(40))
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
        settings.saveLayout(items)
        renderHomeItems(items)
    }

    override fun onBackPressed() {
        if (drawerVisible) {
            toggleDrawer(false)
        } else {
            super.onBackPressed()
        }
    }
}
