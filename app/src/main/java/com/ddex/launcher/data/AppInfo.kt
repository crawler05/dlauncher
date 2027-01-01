package com.ddex.launcher.data

import android.content.ComponentName
import android.graphics.drawable.Drawable

/**
 * Represents an installed application that can be displayed in the drawer
 * or placed on the home screen.
 */
data class AppInfo(
    val componentName: ComponentName,
    val label: String,
    val icon: Drawable? = null,
    val isSystemApp: Boolean = false,
    val isHidden: Boolean = false,
    val customLabel: String? = null,
    val customIconPackage: String? = null,
    val profileKey: String? = null
) {
    val displayLabel: String get() = customLabel?.trim()?.takeIf { it.isNotEmpty() } ?: label
    val packageName: String get() = componentName.packageName
    val className: String get() = componentName.className

    fun withCustomLabel(newLabel: String?): AppInfo = copy(customLabel = newLabel)
    fun withCustomIcon(pkg: String?): AppInfo = copy(customIconPackage = pkg)
    fun withHidden(hidden: Boolean): AppInfo = copy(isHidden = hidden)
}
