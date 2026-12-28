package com.app.smartform.calibration

import com.app.smartform.pose.PostureFeedback
import com.app.smartform.exercise.ExerciseMode
import com.app.smartform.reps.RepThresholds

/**
 * Captures the two poses of a calibration without anyone touching the phone. Each pose gets a
 * countdown, and is then captured as soon as it is held still. Until then it waits, with a
 * hint about what to change.
 */
class CalibrationFlow(private val mode: ExerciseMode, startMs: Long) {

    sealed interface Outcome {
        data class Done(val thresholds: RepThresholds) : Outcome

        /** Nobody held the pose for a long time, so they have probably walked away. */
        data object GaveUp : Outcome
    }

    var progress = CalibrationProgress(mode, CalibrationStep.STRAIGHT, secondsLeft(FIRST_COUNTDOWN_MS))
        private set

    private val sampler = AngleSampler()
    private var formIssue: String? = null
    private var countdownEndMs = startMs + FIRST_COUNTDOWN_MS
    private var straightAngle: Double? = null

    /**
     * Takes a camera frame. Angles only count while the form check is happy: someone still
     * walking back to their mat has straight arms too, but isn't at the top of a push-up.
     */
    fun addFrame(angle: Double?, posture: PostureFeedback, nowMs: Long) {
        formIssue = posture.details.takeIf { posture.needsFixing }
        if (angle != null && posture.isGood) sampler.add(angle, nowMs)
    }

    /** Call often. Updates [progress], and returns the outcome once there is one. */
    fun tick(nowMs: Long): Outcome? {
        val leftMs = countdownEndMs - nowMs
        if (leftMs > 0) {
            progress = CalibrationProgress(mode, progress.step, secondsLeft(leftMs))
            return null
        }
        if (-leftMs > GIVE_UP_MS) return Outcome.GaveUp

        val angle = when (val reading = sampler.read(nowMs)) {
            is AngleReading.Steady -> reading.angle
            AngleReading.Moving -> return waitFor(CalibrationHint.HOLD_STILL)
            AngleReading.NotVisible -> return waitFor(CalibrationHint.NOT_IN_POSITION)
        }

        val straight = straightAngle
        if (straight == null) {
            if (!Calibrator.isStraight(angle)) return waitFor(CalibrationHint.NOT_STRAIGHT)
            straightAngle = angle
            countdownEndMs = nowMs + SECOND_COUNTDOWN_MS
            progress = CalibrationProgress(mode, CalibrationStep.BENT, secondsLeft(SECOND_COUNTDOWN_MS))
            return null
        }

        val result = Calibrator.calibrate(mode, straight, angle)
        if (angle >= straight || result !is CalibrationResult.Usable) {
            return waitFor(CalibrationHint.NOT_FAR_ENOUGH)
        }
        return Outcome.Done(result.thresholds)
    }

    private fun waitFor(hint: CalibrationHint): Outcome? {
        progress = CalibrationProgress(mode, progress.step, secondsLeft = 0, hint, formIssue)
        return null
    }

    private fun secondsLeft(ms: Long): Int = ((ms + 999) / 1000).toInt()

    private companion object {
        /** Long enough to put the phone down, step back, and get into position. */
        const val FIRST_COUNTDOWN_MS = 8_000L

        /** Short, because the bottom of a push-up is hard to hold. */
        const val SECOND_COUNTDOWN_MS = 3_000L

        const val GIVE_UP_MS = 45_000L
    }
}
