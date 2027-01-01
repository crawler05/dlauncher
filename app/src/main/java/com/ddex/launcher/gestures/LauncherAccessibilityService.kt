package com.ddex.launcher.gestures

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.ddex.launcher.data.LauncherSettings

class LauncherAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    fun performBack(): Boolean = performIfEnabled(GLOBAL_ACTION_BACK)

    fun performHome(): Boolean = performIfEnabled(GLOBAL_ACTION_HOME)

    fun performRecents(): Boolean = performIfEnabled(GLOBAL_ACTION_RECENTS)

    private fun performIfEnabled(action: Int): Boolean {
        if (!LauncherSettings(this).builtInGesturesEnabled) return false
        return performGlobalAction(action)
    }

    companion object {
        fun isServiceEnabled(context: Context): Boolean {
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            )?.split(':').orEmpty()
            val component = ComponentName(context, LauncherAccessibilityService::class.java)
            return enabledServices.any { value ->
                value.equals(component.flattenToString(), ignoreCase = true) ||
                        value.equals(component.flattenToShortString(), ignoreCase = true) ||
                        runCatching { ComponentName.unflattenFromString(value) == component }.getOrDefault(false)
            }
        }
    }
}
