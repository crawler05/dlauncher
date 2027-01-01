package com.ddex.launcher.drawer

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.LauncherApps
import android.content.pm.ResolveInfo
import android.os.Process
import android.os.UserHandle
import android.util.Log
import androidx.core.content.ContextCompat
import com.ddex.launcher.data.AppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ProfileAppLoader(private val context: Context) {
    private val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
    private val packageManager = context.packageManager

    fun hasWorkProfile(): Boolean = try {
        launcherApps?.userProfiles?.any { it != Process.myUserHandle() } == true
    } catch (e: Exception) {
        Log.w(TAG, "Unable to read user profiles", e)
        false
    } catch (t: Throwable) {
        Log.w(TAG, "Unable to read user profiles", t)
        false
    }

    suspend fun loadWorkApps(): List<AppInfo> = withContext(Dispatchers.IO) {
        val result = mutableListOf<AppInfo>()
        val profiles = try {
            launcherApps?.userProfiles.orEmpty().filter { it != Process.myUserHandle() }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read work profiles", e)
            emptyList()
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to read work profiles", t)
            emptyList()
        }
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        profiles.forEach { user ->
            val resolveInfos = try {
                launcherApps?.getActivities(intent, user).orEmpty()
            } catch (e: Exception) {
                Log.w(TAG, "Unable to query work profile apps", e)
                emptyList()
            } catch (t: Throwable) {
                Log.w(TAG, "Unable to query work profile apps", t)
                emptyList()
            }
            resolveInfos.mapNotNullTo(result) { resolveInfo ->
                appFromResolveInfo(resolveInfo, user)
            }
        }
        result.distinctBy { it.componentName to it.profileKey }
            .sortedBy { it.label.lowercase() }
    }

    private fun appFromResolveInfo(resolveInfo: ResolveInfo, user: UserHandle): AppInfo? {
        return try {
            val activityInfo = resolveInfo.activityInfo ?: return null
            val component = ComponentName(activityInfo.packageName, activityInfo.name)
            AppInfo(
                componentName = component,
                label = runCatching { resolveInfo.loadLabel(packageManager).toString() }
                    .getOrDefault(activityInfo.packageName),
                icon = loadIcon(resolveInfo),
                isSystemApp = (activityInfo.applicationInfo.flags and
                        android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0,
                profileKey = user.toString()
            )
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read work app", e)
            null
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to read work app", t)
            null
        }
    }

    private fun loadIcon(resolveInfo: ResolveInfo) =
        runCatching { resolveInfo.loadIcon(packageManager) }.getOrNull()
            ?: runCatching {
                resolveInfo.activityInfo.applicationInfo.loadIcon(packageManager)
            }.getOrNull()
            ?: ContextCompat.getDrawable(context, android.R.drawable.sym_def_app_icon)

    companion object {
        private const val TAG = "DdexProfiles"
    }
}
