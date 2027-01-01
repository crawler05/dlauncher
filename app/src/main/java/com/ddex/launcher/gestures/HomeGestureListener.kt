package com.ddex.launcher.gestures

import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View

/**
 * Handles gesture detection for the home screen.
 * Distinguishes between horizontal paging, vertical drawer drag,
 * and tap/double-tap gestures.
 */
class HomeGestureListener(
    private val context: android.content.Context,
    private val callback: GestureCallback
) : GestureDetector.SimpleOnGestureListener() {

    interface GestureCallback {
        fun onSwipeUp()
        fun onSwipeDown()
        fun onSwipeLeft()
        fun onSwipeRight()
        fun onDoubleTap()
        fun onSingleTapConfirmed()
    }

    private val detector = GestureDetector(context, this)

    fun onTouchEvent(ev: MotionEvent): Boolean {
        return detector.onTouchEvent(ev)
    }

    override fun onDown(e: MotionEvent): Boolean = true

    override fun onFling(
        e1: MotionEvent?,
        e2: MotionEvent,
        velocityX: Float,
        velocityY: Float
    ): Boolean {
        if (e1 == null) return false
        val deltaX = e2.x - e1.x
        val deltaY = e2.y - e1.y
        val absDeltaX = kotlin.math.abs(deltaX)
        val absDeltaY = kotlin.math.abs(deltaY)

        if (absDeltaY > absDeltaX && absDeltaY > SWIPE_THRESHOLD) {
            if (deltaY < 0 && kotlin.math.abs(velocityY) > VELOCITY_THRESHOLD) {
                callback.onSwipeUp()
                return true
            } else if (deltaY > 0 && kotlin.math.abs(velocityY) > VELOCITY_THRESHOLD) {
                callback.onSwipeDown()
                return true
            }
        } else if (absDeltaX > absDeltaX * 0.5 && absDeltaX > SWIPE_THRESHOLD) {
            if (deltaX < 0 && kotlin.math.abs(velocityX) > VELOCITY_THRESHOLD) {
                callback.onSwipeLeft()
                return true
            } else if (deltaX > 0 && kotlin.math.abs(velocityX) > VELOCITY_THRESHOLD) {
                callback.onSwipeRight()
                return true
            }
        }
        return false
    }

    override fun onDoubleTap(e: MotionEvent): Boolean {
        callback.onDoubleTap()
        return true
    }

    override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
        callback.onSingleTapConfirmed()
        return true
    }

    companion object {
        private const val SWIPE_THRESHOLD = 100
        private const val VELOCITY_THRESHOLD = 500
    }
}
