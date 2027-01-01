package com.ddex.launcher.data

import android.content.ComponentName

/**
 * Represents an item on the home screen grid. Can be an app shortcut,
 * a folder, or an app widget.
 */
sealed class ItemInfo(
    open val id: Long,
    open val cellX: Int,
    open val cellY: Int,
    open val spanX: Int,
    open val spanY: Int,
    open val page: Int
) {
    data class Shortcut(
        override val id: Long,
        override val cellX: Int,
        override val cellY: Int,
        override val spanX: Int = 1,
        override val spanY: Int = 1,
        override val page: Int = 0,
        val intentComponent: ComponentName,
        val appInfo: AppInfo? = null
    ) : ItemInfo(id, cellX, cellY, spanX, spanY, page)

    data class Folder(
        override val id: Long,
        override val cellX: Int,
        override val cellY: Int,
        override val spanX: Int = 1,
        override val spanY: Int = 1,
        override val page: Int = 0,
        val title: String = "",
        val items: MutableList<Shortcut> = mutableListOf()
    ) : ItemInfo(id, cellX, cellY, spanX, spanY, page)

    data class Widget(
        override val id: Long,
        override val cellX: Int,
        override val cellY: Int,
        override val spanX: Int,
        override val spanY: Int,
        override val page: Int = 0,
        val appWidgetId: Int,
        val providerName: ComponentName
    ) : ItemInfo(id, cellX, cellY, spanX, spanY, page)
}
