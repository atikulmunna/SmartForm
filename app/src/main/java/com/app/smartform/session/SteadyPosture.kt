package com.app.smartform.session

import com.app.smartform.pose.PostureFeedback

/**
 * Keeps the form message on screen readable. Landmarks jitter, so the raw feedback can change
 * several times a second; a new message is only shown once it has lasted [holdMs].
 */
class SteadyPosture(private val holdMs: Long = 400L) {

    private var shown: PostureFeedback? = null
    private var candidate: PostureFeedback? = null
    private var candidateSinceMs = 0L

    fun update(latest: PostureFeedback, nowMs: Long): PostureFeedback {
        val current = shown
        if (current == null || latest == current) {
            shown = latest
            candidate = null
            return latest
        }
        if (latest != candidate) {
            candidate = latest
            candidateSinceMs = nowMs
        }
        if (nowMs - candidateSinceMs < holdMs) return current
        shown = latest
        candidate = null
        return latest
    }

    fun reset() {
        shown = null
        candidate = null
    }
}
