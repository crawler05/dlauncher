package com.ddex.launcher.icons

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Resources
import android.content.res.XmlResourceParser
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser

class IconPackManager(private val context: Context) {
    private val packageManager: PackageManager = context.packageManager
    private val iconCache = object : LruCache<String, Drawable>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Drawable): Int {
            val width = value.intrinsicWidth.coerceAtLeast(1).toLong()
            val height = value.intrinsicHeight.coerceAtLeast(1).toLong()
            return (width * height * 4L).coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
        }
    }

    private val iconPackActions = listOf(
        "org.adw.launcher.THEMES",
        "com.teslacoilsw.launcher.THEME",
        "com.novalauncher.THEME",
        "com.fede.launcher.THEME_ICONPACK",
        "com.gau.go.launcher.theme",
        "com.gau.go.launcherex.theme",
        "app.lawnchair.THEME",
        "com.anddoes.launcher THEME",
        "android.intent.action.APPLICATION_PREFERENCES"
    )

    suspend fun detectIconPacks(): List<IconPackInfo> = withContext(Dispatchers.IO) {
        val packs = mutableListOf<IconPackInfo>()
        val seenPackages = mutableSetOf<String>()
        try {
            for (action in iconPackActions) {
                val intent = android.content.Intent(action)
                val resolveInfos = packageManager.queryIntentActivities(intent, PackageManager.GET_META_DATA)
                for (resolveInfo in resolveInfos) {
                    try {
                        val pkg = resolveInfo.activityInfo.packageName
                        if (seenPackages.add(pkg)) {
                            val label = resolveInfo.loadLabel(packageManager).toString()
                            packs.add(IconPackInfo(packageName = pkg, label = label))
                        }
                    } catch (e: Exception) {
                    } catch (e: OutOfMemoryError) {
                    }
                }
            }
        } catch (e: Exception) {
        } catch (e: OutOfMemoryError) {
        }
        packs
    }

    suspend fun parseAppFilter(packageName: String): Map<String, String> = withContext(Dispatchers.IO) {
        val result = mutableMapOf<String, String>()
        var parser: XmlResourceParser? = null
        try {
            val appContext = context.createPackageContext(packageName, 0)
            val xmlId = appContext.resources.getIdentifier("appfilter", "xml", packageName)
            if (xmlId != 0) {
                val xmlParser = appContext.resources.getXml(xmlId)
                parser = xmlParser
                var eventType = xmlParser.eventType
                while (eventType != XmlPullParser.END_DOCUMENT) {
                    if (eventType == XmlPullParser.START_TAG && xmlParser.name == "item") {
                        val component = xmlParser.getAttributeValue(null, "component")
                        val drawable = xmlParser.getAttributeValue(null, "drawable")
                        if (component != null && drawable != null) {
                            result[component] = drawable
                        }
                    }
                    eventType = xmlParser.next()
                }
            }
        } catch (e: PackageManager.NameNotFoundException) {
        } catch (e: Resources.NotFoundException) {
        } catch (e: OutOfMemoryError) {
        } catch (e: Exception) {
        } finally {
            try {
                parser?.close()
            } catch (t: Throwable) {
            }
        }
        result
    }

    suspend fun getIcon(
        packageName: String,
        componentFlattened: String,
        defaultDrawable: Drawable?
    ): Drawable? = withContext(Dispatchers.IO) {
        val cacheKey = "$packageName:$componentFlattened"
        iconCache.get(cacheKey)?.let { return@withContext it }
        try {
            val appContext = context.createPackageContext(packageName, 0)
            val appFilter = parseAppFilter(packageName)
            val drawableName = appFilter[componentFlattened]
            if (drawableName == null) {
                return@withContext fallbackDrawable(defaultDrawable)
            }
            val resId = appContext.resources.getIdentifier(drawableName, "drawable", packageName)
            val drawable = if (resId != 0) appContext.resources.getDrawable(resId, null) else null
            val result = drawable ?: fallbackDrawable(defaultDrawable)
            if (result != null) {
                iconCache.put(cacheKey, result)
            }
            result
        } catch (e: PackageManager.NameNotFoundException) {
            fallbackDrawable(defaultDrawable)
        } catch (e: Resources.NotFoundException) {
            fallbackDrawable(defaultDrawable)
        } catch (e: OutOfMemoryError) {
            fallbackDrawable(defaultDrawable)
        } catch (e: Exception) {
            fallbackDrawable(defaultDrawable)
        }
    }

    suspend fun getIconBack(packageName: String): Drawable? = getPackDrawable(packageName, "iconback")

    suspend fun getIconMask(packageName: String): Drawable? = getPackDrawable(packageName, "iconmask")

    private suspend fun getPackDrawable(packageName: String, name: String): Drawable? =
        withContext(Dispatchers.IO) {
            try {
                val appContext = context.createPackageContext(packageName, 0)
                val resId = appContext.resources.getIdentifier(name, "drawable", packageName)
                if (resId != 0) appContext.resources.getDrawable(resId, null) else null
            } catch (e: PackageManager.NameNotFoundException) {
                null
            } catch (e: Resources.NotFoundException) {
                null
            } catch (e: OutOfMemoryError) {
                null
            } catch (e: Exception) {
                null
            }
        }

    private fun fallbackDrawable(defaultDrawable: Drawable?): Drawable? {
        if (defaultDrawable != null) return defaultDrawable
        return try {
            ContextCompat.getDrawable(context, android.R.drawable.sym_def_app_icon)
        } catch (t: Throwable) {
            null
        }
    }

    fun clearCache() {
        iconCache.evictAll()
    }
}
