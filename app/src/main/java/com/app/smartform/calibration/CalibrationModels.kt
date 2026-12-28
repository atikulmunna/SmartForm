package com.app.smartform.calibration

import com.app.smartform.exercise.ExerciseMode

enum class CalibrationStep {
    STRAIGHT, // standing, top of a push-up, or arms hanging
    BENT      // bottom of a squat or push-up, or arms curled
}

/** Why a pose hasn't been captured yet. */
enum class CalibrationHint { NOT_IN_POSITION, HOLD_STILL, NOT_STRAIGHT, NOT_FAR_ENOUGH }

/** What to show while calibrating. */
data class CalibrationProgress(
    val mode: ExerciseMode,
    val step: CalibrationStep,
    /** Time left to get into the pose. At 0 the pose is captured as soon as it is held still. */
    val secondsLeft: Int,
    val hint: CalibrationHint? = null,
    /** What the form check says is wrong, if anything. */
    val formIssue: String? = null
)
