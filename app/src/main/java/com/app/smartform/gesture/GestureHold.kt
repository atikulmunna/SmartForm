package com.app.smartform.gesture

/** Turns a gesture held for long enough into one action. */
class GestureHold {

    enum class Action { PINCH, PALM }

    private var held: Gesture = Gesture.None
    private var heldSinceMs = 0L
    private var lastUpdateMs = 0L
    private var lastActionMs: Long? = null
    private var lastTouchMs: Long? = null

    /**
     * The screen was touched, so the hand in view is tapping, not gesturing. Close to the camera
     * a pointing hand looks like a pinch, which would pause a set right after tapping Start.
     */
    fun touched(nowMs: Long) {
        held = Gesture.None
        lastTouchMs = nowMs
    }

    /** Returns an action on the frame where the hold becomes long enough. */
    fun update(gesture: Gesture, nowMs: Long): Action? {
        val coolingDown = lastActionMs?.let { nowMs - it < COOLDOWN_MS } ?: false ||
            lastTouchMs?.let { nowMs - it < AFTER_TOUCH_MS } ?: false
        val wasAway = nowMs - lastUpdateMs > MAX_GAP_MS
        lastUpdateMs = nowMs
        if (coolingDown || gesture == Gesture.None) {
            held = Gesture.None
            return null
        }
        if (gesture != held || wasAway) {
            held = gesture
            heldSinceMs = nowMs
            return null
        }

        val isPinch = gesture == Gesture.Pinch
        if (nowMs - heldSinceMs < (if (isPinch) PINCH_HOLD_MS else PALM_HOLD_MS)) return null

        held = Gesture.None
        lastActionMs = nowMs
        return if (isPinch) Action.PINCH else Action.PALM
    }

    /** How much of the hold is done, from 0 to 1, for the gesture given to the last [update]. */
    fun progress(nowMs: Long): Float {
        if (held == Gesture.None) return 0f
        val neededMs = if (held == Gesture.Pinch) PINCH_HOLD_MS else PALM_HOLD_MS
        return ((nowMs - heldSinceMs).toFloat() / neededMs).coerceIn(0f, 1f)
    }

    private companion object {
        const val PINCH_HOLD_MS = 1000L
        const val PALM_HOLD_MS = 750L

        /** After an action, so lowering the hand can't trigger another one. */
        const val COOLDOWN_MS = 1100L

        /** Nobody knows what the hand did in a longer time without looking at it. */
        const val MAX_GAP_MS = 600L

        /** Long enough to take the hand away from the phone. */
        const val AFTER_TOUCH_MS = 1500L
    }
}
