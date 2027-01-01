package com.ddex.launcher.gestures

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.ddex.launcher.data.AppInfo
import com.ddex.launcher.data.ItemInfo

class AppDragController(context: Context, private val callback: Callback) {
    enum class Kind { DRAWER, HOME, DOCK }

    data class Source(
        val app: AppInfo,
        val kind: Kind,
        val homeItem: ItemInfo.Shortcut? = null,
        val dockIndex: Int? = null
    )

    interface Callback {
        fun onLongPress(source: Source, view: View)
        fun onDragStarted(source: Source, event: MotionEvent)
        fun onDragMoved(event: MotionEvent)
        fun onDragEnded(event: MotionEvent, cancelled: Boolean)
    }

    private val handler = Handler(Looper.getMainLooper())
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val longPressTimeout = ViewConfiguration.getLongPressTimeout()
    private var activeSource: Source? = null
    private var activeView: View? = null
    private var downX = 0f
    private var downY = 0f
    private var longPressTriggered = false
    private var dragging = false

    private val longPressRunnable = Runnable {
        if (activeView == null || dragging) return@Runnable
        longPressTriggered = true
        activeView?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    fun attach(view: View, source: Source) {
        view.setOnLongClickListener(null)
        view.setOnTouchListener { v, event -> handleTouch(v, source, event) }
    }

    private fun handleTouch(view: View, source: Source, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancel()
                activeSource = source
                activeView = view
                downX = event.rawX
                downY = event.rawY
                longPressTriggered = false
                dragging = false
                handler.postDelayed(longPressRunnable, longPressTimeout.toLong())
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                val sourceInfo = activeSource ?: return false
                if (sourceInfo != source) return false
                val moved = Math.abs(event.rawX - downX) > touchSlop ||
                        Math.abs(event.rawY - downY) > touchSlop
                if (!longPressTriggered) {
                    if (moved) handler.removeCallbacks(longPressRunnable)
                    return false
                }
                if (!dragging && moved) {
                    dragging = true
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                    callback.onDragStarted(source, event)
                    return true
                }
                if (dragging) {
                    callback.onDragMoved(event)
                    return true
                }
            }
            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longPressRunnable)
                if (dragging) {
                    callback.onDragEnded(event, false)
                    reset()
                    return true
                }
                if (longPressTriggered) {
                    callback.onLongPress(source, view)
                    reset()
                    return true
                }
                reset()
                return false
            }
            MotionEvent.ACTION_CANCEL -> {
                val wasDragging = dragging
                handler.removeCallbacks(longPressRunnable)
                if (wasDragging) callback.onDragEnded(event, true)
                reset()
                return wasDragging
            }
        }
        return false
    }

    fun isLongPressActive(): Boolean = longPressTriggered || dragging

    fun cancel() {
        if (dragging) {
            val event = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
            callback.onDragEnded(event, true)
            event.recycle()
        }
        reset()
    }

    private fun reset() {
        handler.removeCallbacks(longPressRunnable)
        activeSource = null
        activeView = null
        longPressTriggered = false
        dragging = false
    }
}
