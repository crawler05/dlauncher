package com.ddex.launcher.permissions

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import com.ddex.launcher.data.LauncherSettings
import com.ddex.launcher.gestures.LauncherAccessibilityService

object PermissionsSetupHelper {
    fun isDefaultHome(context: Context): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            context.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName ==
                    context.packageName
        } catch (t: Throwable) {
            false
        }
    }

    fun isBatteryOptimizationIgnored(context: Context): Boolean {
        return try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
        } catch (t: Throwable) {
            false
        }
    }

    fun canDrawOverlays(context: Context): Boolean = try {
        Settings.canDrawOverlays(context)
    } catch (t: Throwable) {
        false
    }

    fun needsAttention(context: Context): Boolean {
        val settings = LauncherSettings(context)
        return !isDefaultHome(context) ||
                (settings.builtInGesturesEnabled &&
                        !LauncherAccessibilityService.isServiceEnabled(context)) ||
                (settings.overlayGesturesEnabled && !canDrawOverlays(context))
    }

    fun openHomeSettings(activity: Activity): Boolean =
        startSafely(activity, Intent(Settings.ACTION_HOME_SETTINGS))

    fun openBatterySettings(activity: Activity): Boolean {
        val request = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${activity.packageName}")
        )
        return startSafely(activity, request) || startSafely(
            activity,
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        )
    }

    fun openAccessibilitySettings(activity: Activity): Boolean =
        startSafely(activity, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    fun openOverlaySettings(activity: Activity): Boolean = try {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${activity.packageName}")
        )
        startSafely(activity, intent) || startSafely(
            activity,
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
        )
    } catch (t: Throwable) {
        false
    }

    fun startSafely(activity: Activity, intent: Intent): Boolean = try {
        activity.startActivity(intent)
        true
    } catch (t: Throwable) {
        false
    }
}
