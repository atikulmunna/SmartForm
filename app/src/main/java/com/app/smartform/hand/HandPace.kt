package com.app.smartform.hand

/**
 * Decides which camera frames are searched for hands. Tracking hands takes as much work as
 * tracking the body, but a gesture is held for about a second, so until one shows up a look
 * now and then is enough.
 *
 * [need] is set on the main thread, the rest is called on the camera and hand threads.
 */
class HandPace {

    enum class Need { NONE, WAITING, IN_SET }

    @Volatile
    var need = Need.NONE

    @Volatile
    private var gestureMs: Long? = null
    private var lastLookMs: Long? = null

    /** A hand in view may be starting a gesture, so follow it closely for a moment. */
    fun sawGesture(nowMs: Long) {
        gestureMs = nowMs
    }

    /** Whether to search the frame from [nowMs]. If so, it counts as searched. */
    fun isDue(nowMs: Long): Boolean {
        val intervalMs = when {
            need == Need.NONE -> return false
            gestureMs?.let { nowMs - it < FOLLOW_MS } ?: false -> FOLLOWING_MS
            need == Need.IN_SET -> IN_SET_MS
            else -> WAITING_MS
        }
        if (lastLookMs?.let { nowMs - it < intervalMs } == true) return false
        lastLookMs = nowMs
        return true
    }

    private companion object {
        /** How long to keep following after a gesture was last seen. */
        const val FOLLOW_MS = 800L

        // A little less than 2, 4 and 8 camera frames at 30 per second, so none is just missed.
        const val FOLLOWING_MS = 55L
        const val WAITING_MS = 120L
        const val IN_SET_MS = 250L
    }
}
