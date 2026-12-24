package com.app.smartform.calibration

sealed interface AngleReading {
    data class Steady(val angle: Double) : AngleReading
    data object Moving : AngleReading
    data object NotVisible : AngleReading
}

/**
 * Remembers the last moment of joint angles, so calibration captures the pose being held
 * rather than whatever a single frame happened to say.
 */
class AngleSampler(private val windowMs: Long = 600L) {

    private val samples = ArrayDeque<Pair<Long, Double>>()

    fun add(angle: Double, nowMs: Long) {
        samples.addLast(nowMs to angle)
        dropOld(nowMs)
    }

    /** The middle value of the recent angles, if the joint was visible and held still. */
    fun read(nowMs: Long): AngleReading {
        dropOld(nowMs)
        if (samples.size < MIN_SAMPLES) return AngleReading.NotVisible
        val sorted = samples.map { it.second }.sorted()
        // Ignore the outer values, so one bad frame doesn't look like movement.
        val trim = (sorted.size / 5).coerceAtLeast(1)
        val spread = sorted[sorted.size - 1 - trim] - sorted[trim]
        if (spread > MAX_SPREAD_DEG) return AngleReading.Moving
        return AngleReading.Steady(sorted[sorted.size / 2])
    }

    fun clear() = samples.clear()

    private fun dropOld(nowMs: Long) {
        while (samples.isNotEmpty() && nowMs - samples.first().first > windowMs) samples.removeFirst()
    }

    private companion object {
        const val MIN_SAMPLES = 3
        const val MAX_SPREAD_DEG = 12.0
    }
}
