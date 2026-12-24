package com.app.smartform.reps

import android.os.SystemClock
import com.app.smartform.pose.PoseFrame
import com.app.smartform.pose.PoseMath
import com.google.mlkit.vision.pose.PoseLandmark.*
import kotlin.math.exp

data class RepResult(
    val reps: Int,
    val phase: String, // "UP" / "DOWN" / "IDLE"
    val angle: Double? = null, // smoothed primary angle
    /** True on the frame a full movement ended, whether or not it was good enough to count. */
    val repFinished: Boolean = false,
    /** How long that movement took, from leaving the straight position to returning to it. */
    val repMs: Long = 0L,
    val debug: String = ""
)

/**
 * Counts reps from one joint angle. Every exercise has the same shape: start straight, bend,
 * and straighten again. The rep counts when the joint is straight again, so a curl counts once
 * the arm is back down.
 *
 * @param now injectable time source (defaults to [SystemClock.uptimeMillis]).
 *            Injecting it lets the rep state machine be unit-tested deterministically.
 */
class RepCounter(private val now: () -> Long = { SystemClock.uptimeMillis() }) {

    private class State {
        var reps = 0
        var phase = "IDLE"
        var ema = 0.0
        var lastFrameMs = 0L
        var lastTransitionMs = 0L
        var streak = 0
        var streakStartMs = 0L

        /** True from bending far enough to count until the joint is straight again. */
        var inRep = false

        // The current movement, from first leaving the straight position.
        var movementStartMs = 0L
        var frames = 0
        var goodFormFrames = 0
        var ranThroughout = true

        fun startMovement(nowMs: Long) {
            movementStartMs = nowMs
            frames = 0
            goodFormFrames = 0
            ranThroughout = true
        }
    }

    private val states = mutableMapOf<ExerciseMode, State>()

    fun reset() {
        states.clear()
    }

    /**
     * Frame-driven entry point. Extracts the primary joint angle from [frame] and
     * delegates to the pure [updateWithAngle] state machine.
     *
     * @param running whether the user has a session running.
     * @param formOk  whether form looks good on this frame. A rep counts if form was good for
     *                most of it, so a brief flicker never costs a rep.
     */
    fun update(
        mode: ExerciseMode,
        frame: PoseFrame?,
        running: Boolean,
        profile: CalibrationProfile,
        formOk: Boolean = true
    ): RepResult {
        val s = states.getOrPut(mode) { State() }

        if (frame == null) return RepResult(s.reps, s.phase, debug = "no-frame")

        val raw = currentPrimaryAngle(mode, frame)
            ?: return RepResult(s.reps, s.phase, debug = "missing-joints")

        return updateWithAngle(mode, raw, running, profile.forMode(mode), formOk)
    }

    /**
     * Pure rep state machine: given a freshly measured primary [rawAngle], advances
     * the hysteresis/confirm-frame state for [mode] and returns the current result.
     *
     * Kept free of frame/Android types so it can be exercised directly in unit tests.
     */
    fun updateWithAngle(
        mode: ExerciseMode,
        rawAngle: Double,
        running: Boolean,
        thresholds: RepThresholds,
        formOk: Boolean = true
    ): RepResult {
        val s = states.getOrPut(mode) { State() }

        val now = now()
        val ema = smooth(s, rawAngle, now)
        val depth = thresholds.depthOf(ema)

        val canMove = (now - s.lastTransitionMs) > MIN_GAP_MS

        // Time spent straight isn't part of a rep.
        if (!s.inRep && depth < STRAIGHT_BELOW) {
            s.startMovement(now)
        } else {
            s.frames++
            if (formOk) s.goodFormFrames++
            if (!running) s.ranThroughout = false
        }

        val crossed = if (s.inRep) depth < STRAIGHT_BELOW else depth > COUNTS_ABOVE
        s.streak = if (crossed && canMove) s.streak + 1 else 0
        if (s.streak == 1) s.streakStartMs = now

        var repFinished = false
        var repMs = 0L
        if (s.streak >= CONFIRM_FRAMES && now - s.streakStartMs >= CONFIRM_MS) {
            s.streak = 0
            s.lastTransitionMs = now
            s.inRep = !s.inRep
            if (!s.inRep) {
                repFinished = true
                // Timed to when the joint got straight, not to when that was confirmed.
                repMs = s.streakStartMs - s.movementStartMs
                // The session must have been running for the whole movement. Otherwise lowering
                // the hand after pinching "start" would count as a curl.
                val goodForm = s.goodFormFrames >= s.frames * MIN_GOOD_FORM_SHARE
                if (s.ranThroughout && goodForm) s.reps++
                s.startMovement(now)
            }
        }

        val bentPhase = if (mode == ExerciseMode.CURL) "UP" else "DOWN"
        val straightPhase = if (mode == ExerciseMode.CURL) "DOWN" else "UP"
        s.phase = if (s.inRep) bentPhase else straightPhase

        return RepResult(
            reps = s.reps,
            phase = s.phase,
            angle = ema,
            repFinished = repFinished,
            repMs = repMs,
            debug = "raw=${rawAngle.toInt()} ema=${ema.toInt()} depth=${(depth * 100).toInt()}% " +
                    "gap=${now - s.lastTransitionMs}ms"
        )
    }

    fun currentPrimaryAngle(mode: ExerciseMode, frame: PoseFrame?): Double? {
        if (frame == null) return null
        return when (mode) {
            // Whichever arm is actually curling drives the count (the more-flexed one),
            // so single-arm and either-hand curls are counted — not just the right arm.
            ExerciseMode.CURL -> moreFlexed(elbow(frame, true), elbow(frame, false))
            ExerciseMode.SQUAT -> avg(knee(frame, true), knee(frame, false))
            ExerciseMode.PUSHUP -> avg(elbow(frame, true), elbow(frame, false))
        }
    }

    private fun elbow(f: PoseFrame, right: Boolean): Double? =
        angle(
            f,
            if (right) RIGHT_SHOULDER else LEFT_SHOULDER,
            if (right) RIGHT_ELBOW else LEFT_ELBOW,
            if (right) RIGHT_WRIST else LEFT_WRIST
        )

    private fun knee(f: PoseFrame, right: Boolean): Double? =
        angle(
            f,
            if (right) RIGHT_HIP else LEFT_HIP,
            if (right) RIGHT_KNEE else LEFT_KNEE,
            if (right) RIGHT_ANKLE else LEFT_ANKLE
        )

    private fun angle(f: PoseFrame, a: Int, b: Int, c: Int): Double? {
        val pa = f.points[a] ?: return null
        val pb = f.points[b] ?: return null
        val pc = f.points[c] ?: return null

        if (pa.inFrameLikelihood < 0.45f || pb.inFrameLikelihood < 0.45f || pc.inFrameLikelihood < 0.45f) {
            return null
        }

        return PoseMath.angleDeg(pa, pb, pc)
    }

    /** Exponential smoothing by elapsed time, so the result doesn't depend on frame rate. */
    private fun smooth(s: State, angle: Double, nowMs: Long): Double {
        val first = s.phase == "IDLE"
        val elapsed = (nowMs - s.lastFrameMs).coerceAtLeast(0L)
        val weight = if (first) 1.0 else 1.0 - exp(-elapsed / SMOOTHING_MS)
        s.ema += weight * (angle - s.ema)
        s.lastFrameMs = nowMs
        return s.ema
    }

    private companion object {
        /** Bending past this share of full depth makes the movement a rep. */
        const val COUNTS_ABOVE = 0.5

        /** Below this share of full depth the joint counts as straight. */
        const val STRAIGHT_BELOW = 0.25

        /**
         * A boundary must stay crossed this long, over at least this many frames, so a single
         * bad frame can't start or end a rep. Times rather than frame counts keep slow phones
         * counting the same as fast ones.
         */
        const val CONFIRM_MS = 60L
        const val CONFIRM_FRAMES = 2

        /** Shortest time between the start and end of a rep, or between two reps. */
        const val MIN_GAP_MS = 200L

        /** How quickly the smoothed angle follows the measured one. */
        const val SMOOTHING_MS = 77.0

        /** A rep counts if form was good for at least this share of it. */
        const val MIN_GOOD_FORM_SHARE = 0.5
    }
}

/** Pick the more-flexed (smaller) of two elbow angles; tolerates a missing side. */
internal fun moreFlexed(a: Double?, b: Double?): Double? = when {
    a == null -> b
    b == null -> a
    else -> minOf(a, b)
}

/** Average two joint angles; tolerates a missing side. */
internal fun avg(a: Double?, b: Double?): Double? = when {
    a == null -> b
    b == null -> a
    else -> (a + b) / 2.0
}
