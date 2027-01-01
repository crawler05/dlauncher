package com.ddex.launcher.gestures

/**
 * Defines the available gesture actions.
 */
enum class GestureAction {
    NONE,
    APP_DRAWER,
    NOTIFICATION_SHADE,
    QUICK_SETTINGS,
    SEARCH,
    LOCK_SCREEN
}

/**
 * Defines the type of gesture.
 */
enum class GestureType {
    SWIPE_UP,
    SWIPE_DOWN,
    SWIPE_LEFT,
    SWIPE_RIGHT,
    DOUBLE_TAP
}

data class GestureConfig(
    val swipeUp: GestureAction = GestureAction.APP_DRAWER,
    val swipeDown: GestureAction = GestureAction.NOTIFICATION_SHADE,
    val doubleTap: GestureAction = GestureAction.LOCK_SCREEN,
    val doubleTapEnabled: Boolean = false
)
