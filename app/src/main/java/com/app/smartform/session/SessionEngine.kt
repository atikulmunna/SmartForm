package com.app.smartform.session

import android.os.SystemClock
import com.app.smartform.pose.PoseFrame
import com.app.smartform.pose.PostureEvaluator
import com.app.smartform.pose.PostureFeedback
import com.app.smartform.reps.CalibrationProfile
import com.app.smartform.exercise.ExerciseMode
import com.app.smartform.reps.RepCounter
import com.app.smartform.reps.RepQuality
import com.app.smartform.reps.RepResult
import com.app.smartform.reps.RepThresholds

/**
 * Everything one pose frame produced.
 *
 * [posture], [formOk], and [effectiveRunning] are steadied for display. Rep counting uses the
 * unsteadied form of every frame instead.
 */
data class EngineFrame(
    val rep: RepResult,
    val posture: PostureFeedback,
    val formOk: Boolean,
    val effectiveRunning: Boolean,
    val thresholds: RepThresholds,
    /** The last rep, for a few seconds after it, so its tip can be shown and then clears. */
    val justFinished: RepQuality?
)

/**
 * The full pose-to-reps pipeline: posture check, rep counting, and rep scoring.
 *
 * Holds no UI, storage, or lifecycle code, so the pieces can be tested working together
 * on the host JVM, the way they run in the app.
 *
 * @param now injectable time source in milliseconds.
 */
class SessionEngine(private val now: () -> Long = { SystemClock.uptimeMillis() }) {

    private val repCounter = RepCounter(now)
    private val tracker = SessionTracker()
    private val steadyPosture = SteadyPosture()
    private var lastRepAtMs = 0L

    val lastQuality: RepQuality? get() = tracker.lastQuality

    fun onFrame(
        frame: PoseFrame,
        mode: ExerciseMode,
        running: Boolean,
        profile: CalibrationProfile
    ): EngineFrame {
        val nowMs = now()
        val thresholds = profile.forMode(mode)
        val framePosture = PostureEvaluator.evaluate(frame, mode)

        val rep = repCounter.update(mode, frame, running, profile, formOk = framePosture.isGood)
        for (r in rep.counted) tracker.addRep(mode, r.minAngle, thresholds, r.durationMs)
        if (rep.counted.isNotEmpty()) lastRepAtMs = nowMs
        val justFinished = lastQuality?.takeIf { nowMs - lastRepAtMs < TIP_MS }

        val posture = steadyPosture.update(framePosture, nowMs)
        return EngineFrame(rep, posture, posture.isGood, running && posture.isGood, thresholds, justFinished)
    }

    /** Session totals so far. */
    fun stats(): SessionStats = tracker.snapshot()

    /** The joint angle that drives counting for [mode], or null if it isn't visible. */
    fun primaryAngle(mode: ExerciseMode, frame: PoseFrame): Double? =
        repCounter.currentPrimaryAngle(mode, frame)

    fun reset() {
        repCounter.reset()
        tracker.reset()
        steadyPosture.reset()
    }

    private companion object {
        /** Long enough to read, and to last until the next rep at a normal pace. */
        const val TIP_MS = 4_000L
    }
}
