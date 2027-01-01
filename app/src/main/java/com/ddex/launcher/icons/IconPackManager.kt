package com.ddex.launcher.icons

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.XmlResourceParser
import android.graphics.drawable.Drawable
import android.util.LruCache
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream

/**
 * Manages detection, parsing, and caching of external icon packs.
 * Supports ADW, Nova, Apex, Lawnchair, and generic icon pack formats.
 */
class IconPackManager(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager
    private val iconCache = LruCache<String, Drawable>(maxSize = 200)

    // Known icon pack intent actions
    private val iconPackActions = listOf(
        "org.adw.launcher.THEMES",
        "com.teslacoilsw.launcher.THEME",
        "com.gau.go.launcher.theme",
        "app.lawnchair.THEME",
        "com.anddoes.launcher THEME",
        "android.intent.action.APPLICATION_PREFERENCES"
    )

    /**
     * Detect all installed icon packs.
     */
    fun detectIconPacks(): List<IconPackInfo> {
        val packs = mutableListOf<IconPackInfo>()
        val seenPackages = mutableSetOf<String>()

        for (action in iconPackActions) {
            val intent = android.content.Intent(action)
            val resolveInfos = packageManager.queryIntentActivities(intent, PackageManager.GET_META_DATA)
            for (resolveInfo in resolveInfos) {
                val pkg = resolveInfo.activityInfo.packageName
                if (seenPackages.add(pkg)) {
                    val label = resolveInfo.loadLabel(packageManager).toString()
                    packs.add(IconPackInfo(packageName = pkg, label = label))
                }
            }
        }
        return packs
    }

    /**
     * Parse appfilter.xml from an icon pack asynchronously.
     * Returns a map of component flatten string -> drawable resource name.
     */
    fun parseAppFilter(packageName: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        try {
            val pkgInfo = packageManager.getApplicationInfo(packageName, 0)
            val sourceDir = pkgInfo.sourceDir
            // Try to open appfilter.xml from the package's assets or res/xml
            val appContext = context.createPackageContext(packageName, 0)
            val xmlId = appContext.resources.getIdentifier("appfilter", "xml", packageName)
            if (xmlId != 0) {
                val parser: XmlResourceParser = appContext.resources.getXml(xmlId)
                var eventType = parser.eventType
                var currentComponent: String? = null
                while (eventType != XmlPullParser.END_DOCUMENT) {
                    when (eventType) {
                        XmlPullParser.START_TAG -> {
                            when (parser.name) {
                                "item" -> {
                                    val component = parser.getAttributeValue(null, "component")
                                    val drawable = parser.getAttributeValue(null, "drawable")
                                    if (component != null && drawable != null) {
                                        result[component] = drawable
                                    }
                                }
                                "iconback" -> {
                                    // handled at pack level
                                }
                                "iconmask" -> {
                                    // handled at pack level
                                }
                            }
                        }
                    }
                    eventType = parser.next()
                }
                parser.close()
            }
        } catch (e: Exception) {
            // Icon pack parsing failed, fall back to default icons
        }
        return result
    }

    /**
     * Get a drawable from an icon pack for a given component.
     * Uses a bounded LRU cache to avoid decoding all icons at once.
     */
    fun getIcon(
        packageName: String,
        componentFlattened: String,
        defaultDrawable: Drawable?
    ): Drawable? {
        val cacheKey = "$packageName:$componentFlattened"
        iconCache.get(cacheKey)?.let { return it }

        val drawable = try {
            val appContext = context.createPackageContext(packageName, 0)
            val appFilter = parseAppFilter(packageName)
            val drawableName = appFilter[componentFlattened] ?: return defaultDrawable
            val resId = appContext.resources.getIdentifier(
                drawableName, "drawable", packageName
            )
            if (resId != 0) appContext.resources.getDrawable(resId, null) else defaultDrawable
        } catch (e: Exception) {
            defaultDrawable
        }
        if (drawable != null) {
            iconCache.put(cacheKey, drawable)
        }
        return drawable
    }

    /**
     * Get the icon backdrop drawable for masking.
     */
    fun getIconBack(packageName: String): Drawable? {
        return getPackDrawable(packageName, "iconback")
    }

    /**
     * Get the icon mask drawable for shaping icons.
     */
    fun getIconMask(packageName: String): Drawable? {
        return getPackDrawable(packageName, "iconmask")
    }

    private fun getPackDrawable(packageName: String, name: String): Drawable? {
        return try {
            val appContext = context.createPackageContext(packageName, 0)
            val resId = appContext.resources.getIdentifier(name, "drawable", packageName)
            if (resId != 0) appContext.resources.getDrawable(resId, null) else null
        } catch (e: Exception) {
            null
        }
    }

    fun clearCache() {
        iconCache.evictAll()
    }
}
