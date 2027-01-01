package com.ddex.launcher.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.Log

class WidgetHost(
    private val context: Context,
    private val hostId: Int = WIDGET_HOST_ID
) {
    private var appWidgetHost: AppWidgetHost? = null
    private val appWidgetManager: AppWidgetManager = AppWidgetManager.getInstance(context)

    companion object {
        const val WIDGET_HOST_ID = 1001
        const val REQUEST_PICK_APPWIDGET = 1
        const val REQUEST_CREATE_APPWIDGET = 2
        const val REQUEST_BIND_APPWIDGET = 3
        const val REQUEST_CONFIGURE_APPWIDGET = 4
        private const val TAG = "DdexWidgetHost"
    }

    fun startListening() {
        try {
            if (appWidgetHost == null) {
                appWidgetHost = AppWidgetHost(context, hostId)
            }
            appWidgetHost?.startListening()
        } catch (e: Exception) {
            Log.w(TAG, "Unable to start widget host", e)
            appWidgetHost = null
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to start widget host", t)
            appWidgetHost = null
        }
    }

    fun stopListening() {
        try {
            appWidgetHost?.stopListening()
        } catch (e: Exception) {
            Log.w(TAG, "Unable to stop widget host", e)
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to stop widget host", t)
        } finally {
            appWidgetHost = null
        }
    }

    fun allocateAppWidgetId(): Int? {
        startListening()
        return try {
            appWidgetHost?.allocateAppWidgetId()
        } catch (e: Exception) {
            Log.w(TAG, "Unable to allocate widget ID", e)
            null
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to allocate widget ID", t)
            null
        }
    }

    fun createWidgetView(
        appWidgetId: Int,
        minWidth: Int,
        minHeight: Int,
        reply: (AppWidgetHostView?) -> Unit
    ) {
        if (appWidgetHost == null) startListening()
        val host = appWidgetHost
        if (host == null) {
            reply(null)
            return
        }
        try {
            val info = appWidgetManager.getAppWidgetInfo(appWidgetId)
            if (info == null) {
                reply(null)
                return
            }
            val options = Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, minWidth)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, minHeight)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, minWidth)
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, minHeight)
                }
            }
            appWidgetManager.updateAppWidgetOptions(appWidgetId, options)
            reply(host.createView(context, appWidgetId, info))
        } catch (e: Exception) {
            Log.w(TAG, "Unable to create widget view", e)
            reply(null)
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to create widget view", t)
            reply(null)
        }
    }

    fun startAddWidgetIntent(activity: android.app.Activity, providerName: android.content.ComponentName? = null) {
        try {
            val intent = android.content.Intent(AppWidgetManager.ACTION_APPWIDGET_PICK)
            if (providerName != null) {
                intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, providerName)
            }
            activity.startActivityForResult(intent, REQUEST_PICK_APPWIDGET)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to open widget picker", e)
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to open widget picker", t)
        }
    }

    fun handlePickWidgetResult(
        resultCode: Int,
        data: android.content.Intent?,
        onResult: (appWidgetId: Int, provider: android.content.ComponentName?) -> Unit
    ) {
        try {
            if (resultCode != android.app.Activity.RESULT_OK || data == null) {
                onResult(-1, null)
                return
            }
            val appWidgetId = data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
            val provider = data.getParcelableExtra<android.content.ComponentName>(
                AppWidgetManager.EXTRA_APPWIDGET_PROVIDER
            )
            onResult(appWidgetId, provider)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read widget picker result", e)
            onResult(-1, null)
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to read widget picker result", t)
            onResult(-1, null)
        }
    }

    fun deleteAppWidgetId(appWidgetId: Int) {
        try {
            val host = appWidgetHost ?: android.appwidget.AppWidgetHost(context, hostId)
            host.deleteAppWidgetId(appWidgetId)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to delete widget ID", e)
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to delete widget ID", t)
        }
    }

    fun getInstalledWidgetProviders(): List<AppWidgetProviderInfo> = try {
        appWidgetManager.installedProviders.sortedWith(
            compareBy<AppWidgetProviderInfo> { info ->
                if (info.provider.packageName.lowercase().contains("google")) 0 else 1
            }.thenBy { info -> info.label?.toString().orEmpty() }
        )
    } catch (e: Exception) {
        Log.w(TAG, "Unable to list widget providers", e)
        emptyList()
    } catch (t: Throwable) {
        Log.w(TAG, "Unable to list widget providers", t)
        emptyList()
    }

    fun findGoogleWidgetProvider(): android.content.ComponentName? = try {
        val providers = appWidgetManager.installedProviders
        providers.firstOrNull { info ->
            val packageName = info.provider.packageName.lowercase()
            val className = info.provider.className.lowercase()
            packageName.contains("google") &&
                    (className.contains("search") || className.contains("widget"))
        }?.provider
            ?: providers.firstOrNull { info ->
                info.provider.packageName.lowercase().contains("google")
            }?.provider
    } catch (e: Exception) {
        Log.w(TAG, "Unable to find Google widget provider", e)
        null
    } catch (t: Throwable) {
        Log.w(TAG, "Unable to find Google widget provider", t)
        null
    }

    fun bindAppWidget(provider: android.content.ComponentName): Int? {
        startListening()
        val appWidgetId = allocateAppWidgetId() ?: return null
        val bound = try {
            appWidgetManager.bindAppWidgetIdIfAllowed(appWidgetId, provider)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to bind widget", e)
            false
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to bind widget", t)
            false
        }
        if (!bound || getWidgetInfo(appWidgetId) == null) {
            deleteAppWidgetId(appWidgetId)
            return null
        }
        return appWidgetId
    }

    fun bindAppWidgetIdIfAllowed(
        appWidgetId: Int,
        provider: android.content.ComponentName,
        options: Bundle
    ): Boolean = try {
        appWidgetManager.bindAppWidgetIdIfAllowed(appWidgetId, provider, options)
    } catch (e: Exception) {
        Log.w(TAG, "Unable to bind widget with options", e)
        false
    } catch (t: Throwable) {
        Log.w(TAG, "Unable to bind widget with options", t)
        false
    }

    fun startBindWidgetIntent(
        activity: android.app.Activity,
        appWidgetId: Int,
        provider: android.content.ComponentName
    ): Boolean = try {
        val intent = android.content.Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
        }
        activity.startActivityForResult(intent, REQUEST_BIND_APPWIDGET)
        true
    } catch (e: Exception) {
        Log.w(TAG, "Unable to open widget bind approval", e)
        false
    } catch (t: Throwable) {
        Log.w(TAG, "Unable to open widget bind approval", t)
        false
    }

    fun startConfigureWidgetIntent(
        activity: android.app.Activity,
        appWidgetId: Int,
        info: AppWidgetProviderInfo
    ): Boolean {
        val configure = info.configure ?: return false
        return try {
            val intent = android.content.Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                component = configure
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            activity.startActivityForResult(intent, REQUEST_CONFIGURE_APPWIDGET)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Unable to open widget configuration", e)
            false
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to open widget configuration", t)
            false
        }
    }

    fun getWidgetInfo(appWidgetId: Int): android.appwidget.AppWidgetProviderInfo? = try {
        appWidgetManager.getAppWidgetInfo(appWidgetId)
    } catch (e: Exception) {
        Log.w(TAG, "Unable to read widget info", e)
        null
    } catch (t: Throwable) {
        Log.w(TAG, "Unable to read widget info", t)
        null
    }

    fun isWidgetValid(appWidgetId: Int): Boolean = getWidgetInfo(appWidgetId) != null

    fun updateWidgetOptions(appWidgetId: Int, widthPx: Int, heightPx: Int) {
        try {
            val options = Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, widthPx)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, heightPx)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthPx)
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightPx)
                }
            }
            appWidgetManager.updateAppWidgetOptions(appWidgetId, options)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to update widget options", e)
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to update widget options", t)
        }
    }

    class WidgetChangeReceiver : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: android.content.Intent) = Unit
    }
}
