package com.app.smartform.reps

/**
 * Joint angles for the two ends of a rep. Which one is the bent end depends on the exercise:
 * "up" is bent for a curl, "down" is bent for a squat or push-up.
 */
data class RepThresholds(
    val downThresh: Double,
    val upThresh: Double
) {
    /**
     * How far the joint has bent towards the target: 0 = straight, 1 = full depth. Goes above
     * 1 past the target and below 0 when straighter than the straight end.
     */
    fun depthOf(angle: Double): Double {
        val straight = maxOf(downThresh, upThresh)
        val bent = minOf(downThresh, upThresh)
        return (straight - angle) / (straight - bent).coerceAtLeast(1.0)
    }
}

data class CalibrationProfile(
    val curl: RepThresholds = RepThresholds(downThresh = 150.0, upThresh = 70.0),
    val squat: RepThresholds = RepThresholds(downThresh = 115.0, upThresh = 165.0),
    val pushup: RepThresholds = RepThresholds(downThresh = 100.0, upThresh = 165.0)
) {
    fun forMode(mode: ExerciseMode): RepThresholds = when (mode) {
        ExerciseMode.CURL -> curl
        ExerciseMode.SQUAT -> squat
        ExerciseMode.PUSHUP -> pushup
    }

    fun with(mode: ExerciseMode, thresholds: RepThresholds): CalibrationProfile = when (mode) {
        ExerciseMode.CURL -> copy(curl = thresholds)
        ExerciseMode.SQUAT -> copy(squat = thresholds)
        ExerciseMode.PUSHUP -> copy(pushup = thresholds)
    }
}