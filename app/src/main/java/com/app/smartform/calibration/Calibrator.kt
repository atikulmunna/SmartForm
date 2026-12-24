package com.app.smartform.calibration

import com.app.smartform.reps.CalibrationProfile
import com.app.smartform.reps.ExerciseMode
import com.app.smartform.reps.RepThresholds

sealed interface CalibrationResult {
    data class Usable(val thresholds: RepThresholds) : CalibrationResult

    /** The two poses were nearly the same, so small movements would count as reps. */
    data class TooSimilar(val differenceDeg: Double) : CalibrationResult

    /** Neither pose was the straight one. */
    data object NeverStraight : CalibrationResult
}

/** Turns two captured poses into rep thresholds, or explains why they can't be used. */
object Calibrator {

    /** The order of the poses doesn't matter: the straighter one is the start of the rep. */
    fun calibrate(mode: ExerciseMode, firstAngle: Double, secondAngle: Double): CalibrationResult {
        val straight = maxOf(firstAngle, secondAngle)
        val bent = minOf(firstAngle, secondAngle)
        val range = straight - bent
        if (range < MIN_RANGE_DEG) return CalibrationResult.TooSimilar(range)
        if (!isStraight(straight)) return CalibrationResult.NeverStraight

        // Aim a little inside the captured range, so normal reps reach full depth.
        val margin = range * 0.15
        val straightTarget = (straight - margin).coerceIn(80.0, 180.0)
        val bentTarget = bent + margin
        return CalibrationResult.Usable(
            when (mode) {
                ExerciseMode.CURL ->
                    RepThresholds(downThresh = straightTarget, upThresh = bentTarget.coerceIn(20.0, 140.0))
                else ->
                    RepThresholds(downThresh = bentTarget.coerceIn(40.0, 160.0), upThresh = straightTarget)
            }
        )
    }

    fun isStraight(angle: Double): Boolean = angle >= MIN_STRAIGHT_DEG

    /**
     * Replaces thresholds that can't work with the defaults. Version 1.0.2 and older could save
     * them, for example when the same pose was captured twice.
     */
    fun repair(profile: CalibrationProfile): CalibrationProfile {
        val defaults = CalibrationProfile()
        return ExerciseMode.entries.fold(profile) { p, mode ->
            if (isUsable(mode, p.forMode(mode))) p else p.with(mode, defaults.forMode(mode))
        }
    }

    private fun isUsable(mode: ExerciseMode, t: RepThresholds): Boolean {
        val range = if (mode == ExerciseMode.CURL) t.downThresh - t.upThresh else t.upThresh - t.downThresh
        return range >= MIN_TARGET_RANGE_DEG
    }

    private const val MIN_RANGE_DEG = 40.0
    private const val MIN_STRAIGHT_DEG = 120.0

    /** What [MIN_RANGE_DEG] leaves after the margin on both ends, with a little slack. */
    private const val MIN_TARGET_RANGE_DEG = 25.0
}
