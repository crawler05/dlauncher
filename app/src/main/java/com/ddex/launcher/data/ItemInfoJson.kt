package com.ddex.launcher.data

import android.content.ComponentName
import org.json.JSONArray
import org.json.JSONObject

object ItemInfoJson {
    fun toJson(items: List<ItemInfo>): String {
        val array = JSONArray()
        items.forEach { array.put(writeItem(it)) }
        return array.toString()
    }

    fun fromJson(json: String): List<ItemInfo> {
        val array = JSONArray(json)
        return (0 until array.length()).mapNotNull { index ->
            readItem(array.getJSONObject(index))
        }
    }

    private fun writeItem(item: ItemInfo): JSONObject {
        val obj = JSONObject()
        obj.put("type", when (item) {
            is ItemInfo.Shortcut -> "shortcut"
            is ItemInfo.Folder -> "folder"
            is ItemInfo.Widget -> "widget"
        })
        obj.put("id", item.id)
        obj.put("page", item.page)
        obj.put("cellX", item.cellX)
        obj.put("cellY", item.cellY)
        obj.put("spanX", item.spanX)
        obj.put("spanY", item.spanY)

        when (item) {
            is ItemInfo.Shortcut -> {
                obj.put("component", item.intentComponent.flattenToString())
                item.appInfo?.let { app ->
                    obj.put("label", app.label)
                    app.customLabel?.let { obj.put("customLabel", it) }
                    app.customIconPackage?.let { obj.put("customIconPackage", it) }
                    app.profileKey?.let { obj.put("profileKey", it) }
                    obj.put("hidden", app.isHidden)
                    obj.put("systemApp", app.isSystemApp)
                }
            }
            is ItemInfo.Widget -> {
                obj.put("appWidgetId", item.appWidgetId)
                obj.put("provider", item.providerName.flattenToString())
            }
            is ItemInfo.Folder -> {
                obj.put("title", item.title)
                obj.put("items", JSONArray(item.items.map { writeItem(it) }))
            }
        }
        return obj
    }

    private fun readItem(obj: JSONObject): ItemInfo? {
        val id = obj.optLong("id", 0L)
        val page = obj.optInt("page", 0)
        val cellX = obj.optInt("cellX", 0)
        val cellY = obj.optInt("cellY", 0)
        val spanX = obj.optInt("spanX", 1)
        val spanY = obj.optInt("spanY", 1)

        return when (obj.optString("type")) {
            "shortcut" -> {
                val component = ComponentName.unflattenFromString(obj.optString("component"))
                    ?: return null
                val appInfo = AppInfo(
                    componentName = component,
                    label = obj.optionalString("label") ?: component.packageName,
                    icon = null,
                    isSystemApp = obj.optBoolean("systemApp", false),
                    isHidden = obj.optBoolean("hidden", false),
                    customLabel = obj.optionalString("customLabel"),
                    customIconPackage = obj.optionalString("customIconPackage"),
                    profileKey = obj.optionalString("profileKey")
                )
                ItemInfo.Shortcut(
                    id = id,
                    cellX = cellX,
                    cellY = cellY,
                    spanX = spanX,
                    spanY = spanY,
                    page = page,
                    intentComponent = component,
                    appInfo = appInfo
                )
            }
            "widget" -> {
                val provider = ComponentName.unflattenFromString(obj.optString("provider"))
                    ?: return null
                val appWidgetId = obj.optInt("appWidgetId", -1)
                if (appWidgetId < 0) return null
                ItemInfo.Widget(
                    id = id,
                    cellX = cellX,
                    cellY = cellY,
                    spanX = spanX,
                    spanY = spanY,
                    page = page,
                    appWidgetId = appWidgetId,
                    providerName = provider
                )
            }
            "folder" -> {
                val title = obj.optString("title")
                if (isBrokenWidgetTitle(title)) return null
                val itemsArray = obj.optJSONArray("items")
                val items = itemsArray?.let { array ->
                    (0 until array.length()).mapNotNull { index ->
                        readItem(array.getJSONObject(index)) as? ItemInfo.Shortcut
                    }
                }?.toMutableList() ?: mutableListOf()
                ItemInfo.Folder(
                    id = id,
                    cellX = cellX,
                    cellY = cellY,
                    spanX = spanX,
                    spanY = spanY,
                    page = page,
                    title = title,
                    items = items
                )
            }
            "error", "placeholder", "widget_error" -> null
            else -> null
        }
    }

    private fun isBrokenWidgetTitle(title: String): Boolean {
        val normalized = title.trim().lowercase()
        return normalized.contains("widget") &&
                (normalized.contains("could") || normalized.contains("error") ||
                        normalized.contains("fail"))
    }

    private fun JSONObject.optionalString(key: String): String? =
        optString(key).takeIf { it.isNotEmpty() && it != "null" }
}
