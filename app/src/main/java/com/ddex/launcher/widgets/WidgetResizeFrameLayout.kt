package com.ddex.launcher.widgets

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout

/**
 * FrameLayout wrapper for AppWidgetHostView that provides
 * snap-to-grid resize handles.
 */
class WidgetResizeFrameLayout(context: Context) : FrameLayout(context) {

    private var resizeListener: ((Rect) -> Unit)? = null
    private var isResizing = false
    private var resizeEdge =ResizeEdge.NONE
    private var startX = 0f
    private var startY = 0f
    private var startWidth = 0
    private var startHeight = 0

    private enum class ResizeEdge { NONE, LEFT, TOP, RIGHT, BOTTOM }

    fun setOnResizeListener(listener: (Rect) -> Unit) {
        this.resizeListener = listener
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.action == MotionEvent.ACTION_DOWN) {
            val touchRect = Rect((ev.x - 24).toInt(), (ev.y - 24).toInt(), (ev.x + 24).toInt(), (ev.y + 24).toInt())
            val width = width
            val height = height
            resizeEdge = when {
                ev.x < 24 && ev.y < 24 -> ResizeEdge.TOP // simplified
                ev.x < 24 -> ResizeEdge.LEFT
                ev.x > width - 24 -> ResizeEdge.RIGHT
                ev.y > height - 24 -> ResizeEdge.BOTTOM
                else -> ResizeEdge.NONE
            }
            if (resizeEdge != ResizeEdge.NONE) {
                isResizing = true
                startX = ev.rawX
                startY = ev.rawY
                startWidth = width
                startHeight = height
                return true
            }
        }
        return isResizing
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.action) {
            MotionEvent.ACTION_MOVE -> {
                if (isResizing) {
                    val deltaX = ev.rawX - startX
                    val deltaY = ev.rawY - startY
                    val newWidth = (startWidth + when (resizeEdge) {
                        ResizeEdge.RIGHT -> deltaX
                        ResizeEdge.LEFT -> -deltaX
                        else -> 0f
                    }).toInt()
                    val newHeight = (startHeight + when (resizeEdge) {
                        ResizeEdge.BOTTOM -> deltaY
                        ResizeEdge.TOP -> -deltaY
                        else -> 0f
                    }).toInt()
                    if (newWidth > 0 && newHeight > 0) {
                        val params = layoutParams
                        if (params != null) {
                            params.width = newWidth
                            params.height = newHeight
                            requestLayout()
                        }
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isResizing) {
                    isResizing = false
                    resizeListener?.invoke(Rect(0, 0, width, height))
                }
            }
        }
        return isResizing || super.onTouchEvent(ev)
    }
}
