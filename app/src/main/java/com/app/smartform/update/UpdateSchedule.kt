package com.app.smartform.update

/**
 * When to look for a new version and when to bring it up. Times are from the phone's clock, which
 * people can turn back, so a time in the future counts as long ago.
 */
data class UpdateSchedule(
    val lastCheckMs: Long = 0,
    /** The version that was put off with "Later", and when. */
    val putOff: String? = null,
    val putOffMs: Long = 0
) {
    fun checkIsDue(nowMs: Long): Boolean = nowMs - lastCheckMs !in 0 until CHECK_EVERY_MS

    fun mayOffer(version: String, nowMs: Long): Boolean =
        version != putOff || nowMs - putOffMs !in 0 until ASK_AGAIN_AFTER_MS

    companion object {
        private const val DAY_MS = 24 * 60 * 60 * 1000L
        const val CHECK_EVERY_MS = DAY_MS
        const val ASK_AGAIN_AFTER_MS = 3 * DAY_MS
    }
}
