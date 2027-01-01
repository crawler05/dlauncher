package com.ddex.launcher.gestures

import android.view.GestureDetector
import android.view.MotionEvent

class HomeGestureListener(
    private val context: android.content.Context,
    private val callback: GestureCallback
) : GestureDetector.SimpleOnGestureListener() {

    interface GestureCallback {
        fun onSwipeUp(velocityY: Float)
        fun onSwipeDown(velocityY: Float)
        fun onSwipeLeft()
        fun onSwipeRight()
        fun onDoubleTap()
        fun onSingleTapConfirmed()
    }

    private val detector = GestureDetector(context, this)

    fun onTouchEvent(ev: MotionEvent): Boolean {
        detector.onTouchEvent(ev)
        return false
    }

    override fun onDown(e: MotionEvent): Boolean = true

    override fun onFling(
        e1: MotionEvent?,
        e2: MotionEvent,
        velocityX: Float,
        velocityY: Float
    ): Boolean {
        if (e1 == null) return false
        val deltaX = e2.rawX - e1.rawX
        val deltaY = e2.rawY - e1.rawY
        val absDeltaX = kotlin.math.abs(deltaX)
        val absDeltaY = kotlin.math.abs(deltaY)

        if (absDeltaY > absDeltaX && absDeltaY > SWIPE_THRESHOLD &&
            kotlin.math.abs(velocityY) > VELOCITY_THRESHOLD
        ) {
            if (deltaY < 0) {
                callback.onSwipeUp(velocityY)
            } else {
                callback.onSwipeDown(velocityY)
            }
            return true
        }
        if (absDeltaX > absDeltaY && absDeltaX > SWIPE_THRESHOLD &&
            kotlin.math.abs(velocityX) > VELOCITY_THRESHOLD
        ) {
            if (deltaX < 0) {
                callback.onSwipeLeft()
            } else {
                callback.onSwipeRight()
            }
            return true
        }
        return false
    }

    override fun onDoubleTap(e: MotionEvent): Boolean {
        callback.onDoubleTap()
        return false
    }

    override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
        callback.onSingleTapConfirmed()
        return false
    }

    companion object {
        private const val SWIPE_THRESHOLD = 100
        private const val VELOCITY_THRESHOLD = 500
    }
}
