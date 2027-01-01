package com.ddex.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * Central settings storage using SharedPreferences for scalar values
 * and JSON files for complex structures (layout, per-app overrides).
 */
class LauncherSettings(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("ddex_launcher_settings", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val filesDir = context.filesDir

    // Grid settings
    var gridColumns: Int
        get() = prefs.getInt("grid_columns", 4).coerceAtLeast(1)
        set(value) = prefs.edit().putInt("grid_columns", value.coerceAtLeast(1)).apply()

    var gridRows: Int
        get() = prefs.getInt("grid_rows", 5).coerceAtLeast(1)
        set(value) = prefs.edit().putInt("grid_rows", value.coerceAtLeast(1)).apply()

    var drawerColumns: Int
        get() = prefs.getInt("drawer_columns", 4).coerceAtLeast(1)
        set(value) = prefs.edit().putInt("drawer_columns", value.coerceAtLeast(1)).apply()

    var iconSizeDp: Int
        get() = prefs.getInt("icon_size_dp", 48).coerceAtLeast(1)
        set(value) = prefs.edit().putInt("icon_size_dp", value.coerceAtLeast(1)).apply()

    var labelSizeSp: Int
        get() = prefs.getInt("label_size_sp", 12).coerceAtLeast(1)
        set(value) = prefs.edit().putInt("label_size_sp", value.coerceAtLeast(1)).apply()

    // Visual toggles
    var showLabels: Boolean
        get() = prefs.getBoolean("show_labels", true)
        set(value) = prefs.edit().putBoolean("show_labels", value).apply()

    var showDock: Boolean
        get() = prefs.getBoolean("show_dock", true)
        set(value) = prefs.edit().putBoolean("show_dock", value).apply()

    var showSearchBar: Boolean
        get() = prefs.getBoolean("show_search_bar", true)
        set(value) = prefs.edit().putBoolean("show_search_bar", value).apply()

    var darkTheme: Boolean
        get() = prefs.getBoolean("dark_theme", true)
        set(value) = prefs.edit().putBoolean("dark_theme", value).apply()

    // Gesture settings
    var swipeUpAction: String
        get() = prefs.getString("swipe_up_action", "app_drawer") ?: "app_drawer"
        set(value) = prefs.edit().putString("swipe_up_action", value).apply()

    var swipeDownAction: String
        get() = prefs.getString("swipe_down_action", "notification_shade") ?: "notification_shade"
        set(value) = prefs.edit().putString("swipe_down_action", value).apply()

    var doubleTapLockEnabled: Boolean
        get() = prefs.getBoolean("double_tap_lock", false)
        set(value) = prefs.edit().putBoolean("double_tap_lock", value).apply()

    var builtInGesturesEnabled: Boolean
        get() = prefs.getBoolean("built_in_gestures_enabled", false)
        set(value) = prefs.edit().putBoolean("built_in_gestures_enabled", value).apply()

    var overlayGesturesEnabled: Boolean
        get() = prefs.getBoolean("overlay_gestures_enabled", false)
        set(value) = prefs.edit().putBoolean("overlay_gestures_enabled", value).apply()

    var animationSpeed: Float
        get() = prefs.getFloat("animation_speed", 1.0f)
        set(value) = prefs.edit().putFloat("animation_speed", value).apply()

    // Icon pack
    var selectedIconPack: String?
        get() = prefs.getString("selected_icon_pack", null)
        set(value) = prefs.edit().putString("selected_icon_pack", value).apply()

    // Widget settings
    var widgetResizeSnap: Boolean
        get() = prefs.getBoolean("widget_resize_snap", true)
        set(value) = prefs.edit().putBoolean("widget_resize_snap", value).apply()

    // Home page
    var defaultPage: Int
        get() = prefs.getInt("default_page", 0).coerceAtLeast(0)
        set(value) = prefs.edit().putInt("default_page", value.coerceAtLeast(0)).apply()

    var activePage: Int
        get() = prefs.getInt("active_page", 0).coerceAtLeast(0)
        set(value) = prefs.edit().putInt("active_page", value.coerceAtLeast(0)).apply()

    var pageOrder: List<Int>
        get() {
            val json = prefs.getString("page_order", null) ?: return emptyList()
            val type = object : TypeToken<List<Int>>() {}.type
            val pages: List<Int>? = gson.fromJson(json, type)
            return pages.orEmpty().distinct()
        }
        set(value) = prefs.edit().putString("page_order", gson.toJson(value)).apply()

    var hasInitializedDefaultLayout: Boolean
        get() = prefs.getBoolean("has_initialized_default_layout", false)
        set(value) = prefs.edit().putBoolean("has_initialized_default_layout", value).apply()

    var isLayoutUserModified: Boolean
        get() = prefs.getBoolean("layout_user_modified", false)
        set(value) = prefs.edit().putBoolean("layout_user_modified", value).apply()

    var hasOfferedDefaultWallpaper: Boolean
        get() = prefs.getBoolean("has_offered_default_wallpaper", false)
        set(value) = prefs.edit().putBoolean("has_offered_default_wallpaper", value).apply()

    var dockSlotCount: Int
        get() = prefs.getInt("dock_slot_count", 4).coerceIn(3, 6)
        set(value) = prefs.edit().putInt("dock_slot_count", value.coerceIn(3, 6)).apply()

    // Dock apps use empty strings for unoccupied slots so reordering is stable.
    var dockApps: List<String>
        get() {
            val json = prefs.getString("dock_apps", "[]") ?: "[]"
            val type = object : TypeToken<List<String>>() {}.type
            val apps: List<String>? = gson.fromJson(json, type)
            return apps.orEmpty()
        }
        set(value) = prefs.edit().putString("dock_apps", gson.toJson(value)).apply()

    fun dockSlots(): List<String?> = List(dockSlotCount) { index ->
        dockApps.getOrNull(index)?.takeIf { it.isNotEmpty() }
    }

    fun saveDockSlots(slots: List<String?>) {
        val size = maxOf(dockSlotCount, slots.size, dockApps.size)
        dockApps = List(size) { index ->
            if (index < slots.size) slots[index].orEmpty() else dockApps.getOrNull(index).orEmpty()
        }
    }

    fun ensurePageOrder(items: List<ItemInfo>): List<Int> {
        val result = pageOrder.toMutableList()
        if (result.isEmpty()) {
            val lastPage = items.maxOfOrNull { it.page } ?: 0
            for (page in 0..lastPage) result += page
        }
        items.map { it.page }.distinct().forEach { page ->
            if (page !in result) result += page
        }
        if (result.isEmpty()) result += 0
        if (result != pageOrder) pageOrder = result
        return result
    }

    fun addPage(items: List<ItemInfo>): Int {
        val order = ensurePageOrder(items).toMutableList()
        val newPage = (order.maxOrNull() ?: -1) + 1
        order += newPage
        pageOrder = order
        activePage = order.lastIndex
        return newPage
    }

    fun removePage(page: Int, items: List<ItemInfo>): Boolean {
        val order = pageOrder
        if (order.size <= 1 || page !in order || items.any { it.page == page }) return false
        val removedIndex = order.indexOf(page)
        val newOrder = order.filterNot { it == page }
        pageOrder = newOrder
        activePage = when {
            activePage == removedIndex -> removedIndex.coerceAtMost(newOrder.lastIndex)
            activePage > removedIndex -> activePage - 1
            else -> activePage
        }
        defaultPage = when {
            defaultPage == removedIndex -> removedIndex.coerceAtMost(newOrder.lastIndex)
            defaultPage > removedIndex -> defaultPage - 1
            else -> defaultPage
        }
        return true
    }

    // Per-app overrides stored as JSON in filesDir
    private val overridesFile = java.io.File(filesDir, "app_overrides.json")

    fun getAppOverrides(): Map<String, AppOverride> {
        if (!overridesFile.exists()) return emptyMap()
        return try {
            val json = overridesFile.readText()
            val type = object : TypeToken<Map<String, AppOverride>>() {}.type
            gson.fromJson(json, type) ?: emptyMap()
        } catch (e: Exception) {
            emptyMap()
        }
    }

    fun saveAppOverrides(overrides: Map<String, AppOverride>) {
        overridesFile.writeText(gson.toJson(overrides))
    }

    fun getOverrideFor(packageName: String): AppOverride? {
        return getAppOverrides()[packageName]
    }

    fun getOverrideFor(component: ComponentName): AppOverride? =
        getOverrideFor(component.flattenToString())

    fun setOverrideFor(packageName: String, override: AppOverride?) {
        val all = getAppOverrides().toMutableMap()
        if (override == null) {
            all.remove(packageName)
        } else {
            all[packageName] = override
        }
        saveAppOverrides(all)
    }

    fun setOverrideFor(component: ComponentName, override: AppOverride?) {
        setOverrideFor(component.flattenToString(), override)
    }

    fun resolveAppLabel(app: AppInfo): String {
        val customLabel = getOverrideFor(app.componentName)?.customLabel?.trim().orEmpty()
        return customLabel.ifEmpty { app.label }
    }

    // Layout persistence
    private val layoutFile = java.io.File(filesDir, "layout.json")

    fun saveLayout(items: List<ItemInfo>) {
        layoutFile.writeText(ItemInfoJson.toJson(items))
    }

    fun saveUserLayout(items: List<ItemInfo>) {
        isLayoutUserModified = true
        hasInitializedDefaultLayout = true
        saveLayout(items)
    }

    fun markLayoutUserModified() {
        isLayoutUserModified = true
        hasInitializedDefaultLayout = true
    }

    fun loadLayout(): List<ItemInfo> {
        if (!layoutFile.exists()) return emptyList()
        return try {
            val json = layoutFile.readText()
            val items = ItemInfoJson.fromJson(json)
            val rawCount = try {
                org.json.JSONArray(json).length()
            } catch (t: Throwable) {
                items.size
            }
            if (rawCount != items.size) {
                layoutFile.writeText(ItemInfoJson.toJson(items))
            }
            items
        } catch (e: Exception) {
            runCatching { layoutFile.delete() }
            emptyList()
        } catch (e: OutOfMemoryError) {
            runCatching { layoutFile.delete() }
            emptyList()
        }
    }

    fun resetLayoutToDefault() {
        if (layoutFile.exists() && !layoutFile.delete()) {
            throw java.io.IOException("Could not delete saved layout")
        }
        defaultPage = 0
        activePage = 0
        pageOrder = listOf(0)
        dockApps = List(dockSlotCount) { "" }
        hasInitializedDefaultLayout = false
        isLayoutUserModified = false
        hasOfferedDefaultWallpaper = false
    }

    // Backup & restore
    fun exportBackup(): String {
        val backup = BackupData(
            gridColumns = gridColumns,
            gridRows = gridRows,
            drawerColumns = drawerColumns,
            iconSizeDp = iconSizeDp,
            labelSizeSp = labelSizeSp,
            showLabels = showLabels,
            showDock = showDock,
            showSearchBar = showSearchBar,
            darkTheme = darkTheme,
            swipeUpAction = swipeUpAction,
            swipeDownAction = swipeDownAction,
            doubleTapLockEnabled = doubleTapLockEnabled,
            builtInGesturesEnabled = builtInGesturesEnabled,
            animationSpeed = animationSpeed,
            selectedIconPack = selectedIconPack,
            widgetResizeSnap = widgetResizeSnap,
            defaultPage = defaultPage,
            activePage = activePage,
            pageOrder = ensurePageOrder(loadLayout()),
            dockSlotCount = dockSlotCount,
            dockApps = dockApps,
            appOverrides = getAppOverrides(),
            layout = loadLayout()
        )
        return gson.toJson(backup)
    }

    fun importBackup(json: String): Boolean {
        return try {
            val backup = gson.fromJson(json, BackupData::class.java)
            gridColumns = backup.gridColumns
            gridRows = backup.gridRows
            drawerColumns = backup.drawerColumns
            iconSizeDp = backup.iconSizeDp
            labelSizeSp = backup.labelSizeSp
            showLabels = backup.showLabels
            showDock = backup.showDock
            showSearchBar = backup.showSearchBar
            darkTheme = backup.darkTheme
            swipeUpAction = backup.swipeUpAction
            swipeDownAction = backup.swipeDownAction
            doubleTapLockEnabled = backup.doubleTapLockEnabled
            builtInGesturesEnabled = backup.builtInGesturesEnabled
            animationSpeed = backup.animationSpeed
            selectedIconPack = backup.selectedIconPack
            widgetResizeSnap = backup.widgetResizeSnap
            defaultPage = backup.defaultPage
            activePage = backup.activePage
            dockSlotCount = backup.dockSlotCount.takeIf { it in 3..6 } ?: 4
            pageOrder = backup.pageOrder.orEmpty().ifEmpty { listOf(0) }
            dockApps = backup.dockApps.orEmpty()
            saveAppOverrides(backup.appOverrides.orEmpty())
            val importedLayout = backup.layout.orEmpty()
            saveLayout(importedLayout)
            ensurePageOrder(importedLayout)
            saveDockSlots(dockSlots())
            true
        } catch (e: Exception) {
            false
        }
    }

    data class AppOverride(
        val customLabel: String? = null,
        val customIconPackage: String? = null,
        val hidden: Boolean = false
    )

    data class BackupData(
        val gridColumns: Int = 4,
        val gridRows: Int = 5,
        val drawerColumns: Int = 4,
        val iconSizeDp: Int = 48,
        val labelSizeSp: Int = 12,
        val showLabels: Boolean = true,
        val showDock: Boolean = true,
        val showSearchBar: Boolean = true,
        val darkTheme: Boolean = true,
        val swipeUpAction: String = "app_drawer",
        val swipeDownAction: String = "notification_shade",
        val doubleTapLockEnabled: Boolean = false,
        val builtInGesturesEnabled: Boolean = false,
        val animationSpeed: Float = 1.0f,
        val selectedIconPack: String? = null,
        val widgetResizeSnap: Boolean = true,
        val defaultPage: Int = 0,
        val activePage: Int = 0,
        val pageOrder: List<Int> = listOf(0),
        val dockSlotCount: Int = 4,
        val dockApps: List<String> = emptyList(),
        val appOverrides: Map<String, AppOverride> = emptyMap(),
        val layout: List<ItemInfo> = emptyList()
    )
}
