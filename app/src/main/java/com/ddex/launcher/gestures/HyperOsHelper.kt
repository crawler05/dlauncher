package com.ddex.launcher.gestures

import android.os.Build

object HyperOsHelper {
    fun isXiaomiOrHyperOs(): Boolean {
        val deviceValues = listOfNotNull(
            Build.MANUFACTURER,
            Build.BRAND,
            Build.MODEL,
            Build.DISPLAY,
            Build.HARDWARE
        )
        if (deviceValues.any { value ->
                value.contains("xiaomi", ignoreCase = true) ||
                        value.contains("hyperos", ignoreCase = true) ||
                        value.contains("miui", ignoreCase = true)
            }
        ) {
            return true
        }
        return !systemProperty("ro.miui.ui.version.name").isNullOrBlank()
    }

    fun guidance(): String =
        if (isXiaomiOrHyperOs()) {
            "Xiaomi/HyperOS detected. Enable Autostart for ddex launcher and set battery usage to No restrictions so the launcher can restart reliably."
        } else {
            "No Xiaomi/HyperOS restriction detected. If optional gestures do not work, check Accessibility and battery settings."
        }

    private fun systemProperty(name: String): String? = try {
        val properties = Class.forName("android.os.SystemProperties")
        properties.getMethod("get", String::class.java).invoke(null, name) as? String
    } catch (t: Throwable) {
        null
    }
}
