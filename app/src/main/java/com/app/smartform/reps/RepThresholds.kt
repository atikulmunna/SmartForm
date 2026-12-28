package com.app.smartform.reps

import com.app.smartform.exercise.ExerciseMode

/** The joint's angle at the two ends of a rep, in degrees. */
data class RepThresholds(val straight: Double, val bent: Double) {
    /**
     * How far the joint has bent towards the target: 0 = straight, 1 = full depth. Goes above
     * 1 past the target and below 0 when straighter than the straight end.
     */
    fun depthOf(angle: Double): Double = (straight - angle) / (straight - bent).coerceAtLeast(1.0)
}

/** The range of every exercise: [own] where someone calibrated it, otherwise the default. */
data class CalibrationProfile(private val own: Map<ExerciseMode, RepThresholds> = emptyMap()) {

    fun forMode(mode: ExerciseMode): RepThresholds = own[mode] ?: mode.defaultRange

    fun with(mode: ExerciseMode, thresholds: RepThresholds) = CalibrationProfile(own + (mode to thresholds))

    /** Back to the default for [mode]. */
    fun without(mode: ExerciseMode) = CalibrationProfile(own - mode)
}
