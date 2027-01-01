package com.ddex.launcher.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.widget.FrameLayout

/**
 * Manages the AppWidgetHost lifecycle. Ties startListening/stopListening
 * to the host Activity lifecycle to prevent battery drain and leaks.
 */
class WidgetHost(
    private val context: Context,
    private val hostId: Int = WIDGET_HOST_ID
) {
    private var appWidgetHost: AppWidgetHost? = null
    private val appWidgetManager: AppWidgetManager =
        AppWidgetManager.getInstance(context)

    companion object {
        const val WIDGET_HOST_ID = 1001
        const val REQUEST_PICK_APPWIDGET = 1
        const val REQUEST_CREATE_APPWIDGET = 2
    }

    fun startListening() {
        if (appWidgetHost == null) {
            appWidgetHost = AppWidgetHost(context, hostId)
        }
        appWidgetHost?.startListening()
    }

    fun stopListening() {
        appWidgetHost?.stopListening()
    }

    fun allocateAppWidgetId(): Int? {
        return try {
            appWidgetHost?.allocateAppWidgetId()
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Create a view for an existing app widget.
     */
    fun createWidgetView(
        appWidgetId: Int,
        minWidth: Int,
        minHeight: Int,
        reply: (AppWidgetHostView?) -> Unit
    ) {
        val host = appWidgetHost ?: run {
            reply(null)
            return
        }
        val options = Bundle().apply {
            putInt(
                AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH,
                minWidth
            )
            putInt(
                AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT,
                minHeight
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                putInt(
                    AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,
                    minWidth
                )
                putInt(
                    AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,
                    minHeight
                )
            }
        }
        try {
            val info = appWidgetManager.getAppWidgetInfo(appWidgetId)
            if (info == null) {
                reply(null)
                return
            }
            appWidgetManager.updateAppWidgetOptions(appWidgetId, options)
            val view = host.createView(context, appWidgetId, info)
            reply(view)
        } catch (e: Exception) {
            reply(null)
        }
    }

    /**
     * Start an activity to add a new widget (system picker).
     */
    fun startAddWidgetIntent(activity: android.app.Activity, providerName: android.content.ComponentName? = null) {
        val intent = android.content.Intent(AppWidgetManager.ACTION_APPWIDGET_PICK)
        if (providerName != null) {
            intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, providerName)
        }
        activity.startActivityForResult(intent, REQUEST_PICK_APPWIDGET)
    }

    /**
     * Handle the result from the widget picker.
     */
    fun handlePickWidgetResult(
        resultCode: Int,
        data: android.content.Intent?,
        onResult: (appWidgetId: Int, provider: android.content.ComponentName?) -> Unit
    ) {
        if (resultCode != android.app.Activity.RESULT_OK || data == null) {
            onResult(-1, null)
            return
        }
        val appWidgetId = data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        val provider = data.getParcelableExtra<android.content.ComponentName>(
            AppWidgetManager.EXTRA_APPWIDGET_PROVIDER
        )
        onResult(appWidgetId, provider)
    }

    /**
     * Delete an app widget.
     */
    fun deleteAppWidgetId(appWidgetId: Int) {
        appWidgetHost?.deleteAppWidgetId(appWidgetId)
    }

    /**
     * Get widget info (minWidth, minHeight, resize limits).
     */
    fun getWidgetInfo(appWidgetId: Int): android.appwidget.AppWidgetProviderInfo? {
        return appWidgetManager.getAppWidgetInfo(appWidgetId)
    }

    /**
     * Update widget options (for resize).
     */
    fun updateWidgetOptions(appWidgetId: Int, widthPx: Int, heightPx: Int) {
        val options = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, widthPx)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, heightPx)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthPx)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightPx)
            }
        }
        appWidgetManager.updateAppWidgetOptions(appWidgetId, options)
    }

    /**
     * Broadcast receiver to handle widget updates/deletes.
     */
    class WidgetChangeReceiver : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: android.content.Intent) {
            // Handle widget update/delete/enable/disable events
            // The launcher activity will re-query widgets on resume
        }
    }
}
