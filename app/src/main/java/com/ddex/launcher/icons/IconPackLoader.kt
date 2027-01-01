package com.ddex.launcher.icons

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Async helper for loading installed applications and icon packs
 * without blocking the main thread.
 */
class IconPackLoader(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager

    /**
     * Load all launchable apps asynchronously.
     */
    suspend fun loadInstalledApps(): List<com.ddex.launcher.data.AppInfo> = withContext(Dispatchers.IO) {
        val intent = android.content.Intent(android.content.Intent.ACTION_MAIN, null)
        intent.addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        val resolveInfos = packageManager.queryIntentActivities(intent, 0)

        resolveInfos.mapNotNull { resolveInfo ->
            try {
                val activityInfo = resolveInfo.activityInfo
                val componentName = android.content.ComponentName(
                    activityInfo.packageName, activityInfo.name
                )
                val label = resolveInfo.loadLabel(packageManager).toString()
                val icon = resolveInfo.loadIcon(packageManager)
                val isSystemApp = (activityInfo.applicationInfo.flags and
                        android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                com.ddex.launcher.data.AppInfo(
                    componentName = componentName,
                    label = label,
                    icon = icon,
                    isSystemApp = isSystemApp
                )
            } catch (e: Exception) {
                null
            }
        }.distinctBy { it.componentName.flattenToString() }
            .sortedBy { it.label.lowercase() }
    }

    /**
     * Detect icon packs asynchronously.
     */
    suspend fun detectIconPacks(): List<IconPackInfo> = withContext(Dispatchers.IO) {
        IconPackManager(context).detectIconPacks()
    }
}
