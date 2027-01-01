package com.ddex.launcher.icons

import android.content.Context

/**
 * Information about a detected icon pack.
 */
data class IconPackInfo(
    val packageName: String,
    val label: String,
    val iconBackDrawable: String? = null,
    val iconMaskDrawable: String? = null,
    val iconUponDrawable: String? = null,
    val iconOnDrawable: String? = null
)
