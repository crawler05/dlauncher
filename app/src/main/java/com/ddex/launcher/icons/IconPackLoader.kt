package com.ddex.launcher.icons

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.core.content.ContextCompat
import com.ddex.launcher.data.AppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class IconPackLoader(private val context: Context) {
    private val packageManager: PackageManager = context.packageManager

    @Suppress("DEPRECATION")
    suspend fun loadInstalledApps(): List<AppInfo> = withContext(Dispatchers.IO) {
        try {
            val intent = android.content.Intent(android.content.Intent.ACTION_MAIN, null)
            intent.addCategory(android.content.Intent.CATEGORY_LAUNCHER)
            val resolveInfos = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.queryIntentActivities(
                        intent,
                        PackageManager.ResolveInfoFlags.of(0L)
                    )
                } else {
                    packageManager.queryIntentActivities(intent, 0)
                }
            }.getOrNull().orEmpty()

            resolveInfos.filter { it.activityInfo?.packageName != context.packageName }
                .mapNotNull { resolveInfo ->
                try {
                    val activityInfo = resolveInfo.activityInfo
                    val componentName = android.content.ComponentName(
                        activityInfo.packageName,
                        activityInfo.name
                    )
                    val label = runCatching {
                        resolveInfo.loadLabel(packageManager).toString()
                    }.getOrDefault(activityInfo.packageName)
                    val isSystemApp = (activityInfo.applicationInfo.flags and
                            android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                    AppInfo(
                        componentName = componentName,
                        label = label,
                        icon = loadIconSafely(resolveInfo),
                        isSystemApp = isSystemApp
                    )
                } catch (e: Exception) {
                    null
                } catch (e: OutOfMemoryError) {
                    null
                }
            }.distinctBy { it.componentName }
                .sortedBy { it.label.lowercase() }
        } catch (e: Exception) {
            emptyList()
        } catch (e: OutOfMemoryError) {
            emptyList()
        }
    }

    suspend fun detectIconPacks(): List<IconPackInfo> = IconPackManager(context).detectIconPacks()

    private fun loadIconSafely(resolveInfo: ResolveInfo): Drawable? {
        val icon = runCatching { resolveInfo.loadIcon(packageManager) }.getOrNull()
            ?: runCatching {
                resolveInfo.activityInfo.applicationInfo.loadIcon(packageManager)
            }.getOrNull()
        return icon ?: runCatching {
            ContextCompat.getDrawable(context, android.R.drawable.sym_def_app_icon)
        }.getOrNull()
    }
}
