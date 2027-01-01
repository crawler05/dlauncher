package com.ddex.launcher.drawer

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.ddex.launcher.data.AppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ProfileAppLoader(private val context: Context) {
    private val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
    private val userManager = context.getSystemService(Context.USER_SERVICE) as? UserManager

    fun hasWorkProfile(): Boolean = try {
        accessibleProfiles().any { it != Process.myUserHandle() }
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
            accessibleProfiles().filter { it != Process.myUserHandle() }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read work profiles", e)
            emptyList()
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to read work profiles", t)
            emptyList()
        }
        profiles.forEach { user ->
            val activities = try {
                launcherApps?.getActivityList(null, user).orEmpty()
            } catch (e: Exception) {
                Log.w(TAG, "Unable to query work profile apps", e)
                emptyList()
            } catch (t: Throwable) {
                Log.w(TAG, "Unable to query work profile apps", t)
                emptyList()
            }
            activities.mapNotNullTo(result) { info -> appFromActivity(info, user) }
        }
        result.distinctBy { it.componentName to it.profileKey }
            .sortedBy { it.label.lowercase() }
    }

    private fun accessibleProfiles(): List<UserHandle> =
        userManager?.userProfiles.orEmpty()

    private fun appFromActivity(info: LauncherActivityInfo, user: UserHandle): AppInfo? {
        return try {
            val component = info.componentName
            if (component.packageName == context.packageName) return null
            val activityInfo = info.activityInfo
            AppInfo(
                componentName = component,
                label = info.label?.toString() ?: component.packageName,
                icon = loadIcon(info),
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

    private fun loadIcon(info: LauncherActivityInfo) =
        runCatching { info.getBadgedIcon(0) }.getOrNull()
            ?: runCatching { info.getIcon(0) }.getOrNull()
            ?: ContextCompat.getDrawable(context, android.R.drawable.sym_def_app_icon)

    companion object {
        private const val TAG = "DdexProfiles"
    }
}
