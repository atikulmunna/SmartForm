package com.app.smartform.reps

import android.os.SystemClock
import com.app.smartform.pose.PoseFrame
import com.app.smartform.pose.PoseMath
import com.google.mlkit.vision.pose.PoseLandmark.*
import kotlin.math.abs
import kotlin.math.exp

/** A rep that counted. */
data class CountedRep(
    /** The most bent the joint got. */
    val minAngle: Double,
    /** From leaving the straight position to returning to it. */
    val durationMs: Long
)

data class RepResult(
    val reps: Int,
    val phase: String, // "UP" / "DOWN" / "IDLE"
    val angle: Double? = null, // smoothed angle of the most bent joint
    /** Reps that finished on this frame. */
    val counted: List<CountedRep> = emptyList(),
    val debug: String = ""
)

/**
 * Counts reps from joint angles. Every exercise has the same shape: start straight, bend, and
 * straighten again. The rep counts when the joint is straight again, so a curl counts once the
 * arm is back down.
 *
 * Squats and push-ups use both sides averaged together. For curls each arm is followed on its
 * own, so alternating arms count separately, while two arms moving together count once.
 *
 * @param now injectable time source (defaults to [SystemClock.uptimeMillis]).
 *            Injecting it lets the rep state machine be unit-tested deterministically.
 */
class RepCounter(private val now: () -> Long = { SystemClock.uptimeMillis() }) {

    private class State {
        var reps = 0
        val joints = List(2) { JointTracker() }

        /** The last rep each joint was credited with. */
        val lastCounted = arrayOfNulls<Movement>(2)
    }

    private val states = mutableMapOf<ExerciseMode, State>()

    fun reset() {
        states.clear()
    }

    /**
     * Counts from the joint angles in [frame].
     *
     * @param running whether the user has a session running.
     * @param formOk  whether form looks good on this frame. A rep counts if form was good for
     *                most of it, so a brief flicker never costs a rep.
     */
    fun update(
        mode: ExerciseMode,
        frame: PoseFrame,
        running: Boolean,
        profile: CalibrationProfile,
        formOk: Boolean = true
    ): RepResult {
        val angles = when (mode) {
            ExerciseMode.CURL -> listOf(elbow(frame, true), elbow(frame, false))
            else -> listOf(currentPrimaryAngle(mode, frame))
        }
        return updateWithAngles(mode, angles, running, profile.forMode(mode), formOk)
    }

    /**
     * Pure rep state machine, free of frame and Android types so tests can drive it directly.
     *
     * @param angles one or two joints to follow. Null means that joint isn't visible right now.
     */
    fun updateWithAngles(
        mode: ExerciseMode,
        angles: List<Double?>,
        running: Boolean,
        thresholds: RepThresholds,
        formOk: Boolean = true
    ): RepResult {
        val s = states.getOrPut(mode) { State() }
        val nowMs = now()
        val counted = mutableListOf<CountedRep>()

        angles.forEachIndexed { i, angle ->
            if (angle == null) return@forEachIndexed
            val done = s.joints[i].update(angle, nowMs, running, formOk, thresholds)
            if (done == null || !done.valid) return@forEachIndexed

            // Two arms curling together are one rep, counted when the first arm finishes.
            val other = 1 - i
            if (s.lastCounted[other]?.isTogetherWith(done) == true) return@forEachIndexed
            val partner = s.joints[other].current?.takeIf { it.isTogetherWith(done) }

            s.lastCounted[i] = done
            s.reps++
            counted += CountedRep(
                minAngle = minOf(done.minAngle, partner?.minAngle ?: done.minAngle),
                durationMs = done.durationMs
            )
        }

        val visible = angles.indices.filter { angles[it] != null }.map { s.joints[it] }
        val bentPhase = if (mode == ExerciseMode.CURL) "UP" else "DOWN"
        val straightPhase = if (mode == ExerciseMode.CURL) "DOWN" else "UP"
        return RepResult(
            reps = s.reps,
            phase = when {
                s.joints.none { it.started } -> "IDLE"
                s.joints.any { it.inRep } -> bentPhase
                else -> straightPhase
            },
            angle = visible.minOfOrNull { it.angle },
            counted = counted,
            debug = if (visible.isEmpty()) "missing-joints" else visible.joinToString(" | ") {
                "angle=${it.angle.toInt()} depth=${(thresholds.depthOf(it.angle) * 100).toInt()}%"
            }
        )
    }

    /** The angle calibration measures: the more bent arm for curls, otherwise both sides averaged. */
    fun currentPrimaryAngle(mode: ExerciseMode, frame: PoseFrame?): Double? {
        if (frame == null) return null
        return when (mode) {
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
}

/** One trip away from the straight position and back. */
private class Movement(val startMs: Long) {
    var durationMs = 0L
    var minAngle = Double.MAX_VALUE
    var frames = 0
    var goodFormFrames = 0
    var ranThroughout = true

    /**
     * Form was good for most of it, and the session ran for all of it. Without the second part,
     * lowering the hand after pinching "start" would count as a curl.
     */
    val valid: Boolean
        get() = ranThroughout && goodFormFrames >= frames * MIN_GOOD_FORM_SHARE

    /**
     * Whether two arms made these movements together. Alternating arms start about half a curl
     * apart or more; arms working together start almost at once.
     */
    fun isTogetherWith(finished: Movement): Boolean =
        abs(startMs - finished.startMs) < finished.durationMs * TOGETHER_SHARE

    private companion object {
        const val MIN_GOOD_FORM_SHARE = 0.5
        const val TOGETHER_SHARE = 0.5
    }
}

/** Follows one joint through straight, bent, and straight again. */
private class JointTracker {

    var started = false; private set

    /** Smoothed angle. */
    var angle = 0.0; private set

    /** True from bending far enough to count until the joint is straight again. */
    var inRep = false; private set

    /** The movement in progress, or null while the joint is straight. */
    var current: Movement? = null; private set

    private var lastFrameMs = 0L
    private var lastStraightMs = 0L
    private var lastTransitionMs = 0L
    private var crossedFrames = 0
    private var crossedAtMs = 0L

    /** Returns the movement if this frame finished one that was deep enough to be a rep. */
    fun update(
        rawAngle: Double,
        nowMs: Long,
        running: Boolean,
        formOk: Boolean,
        thresholds: RepThresholds
    ): Movement? {
        smooth(rawAngle, nowMs)
        val depth = thresholds.depthOf(angle)

        // Time spent straight isn't part of a rep.
        if (!inRep && depth < STRAIGHT_BELOW) {
            current = null
            lastStraightMs = nowMs
        } else {
            val m = current ?: Movement(lastStraightMs).also { current = it }
            m.frames++
            if (formOk) m.goodFormFrames++
            if (!running) m.ranThroughout = false
            m.minAngle = minOf(m.minAngle, angle)
        }

        val crossed = if (inRep) depth < STRAIGHT_BELOW else depth > COUNTS_ABOVE
        if (!crossed || nowMs - lastTransitionMs <= MIN_GAP_MS) {
            crossedFrames = 0
            return null
        }
        if (crossedFrames++ == 0) crossedAtMs = nowMs
        if (crossedFrames < CONFIRM_FRAMES || nowMs - crossedAtMs < CONFIRM_MS) return null

        crossedFrames = 0
        lastTransitionMs = nowMs
        inRep = !inRep
        if (inRep) return null

        // Timed to when the joint got straight, not to when that was confirmed.
        val done = current?.also { it.durationMs = crossedAtMs - it.startMs }
        current = null
        lastStraightMs = nowMs
        return done
    }

    /** Exponential smoothing by elapsed time, so the result doesn't depend on frame rate. */
    private fun smooth(rawAngle: Double, nowMs: Long) {
        if (started) {
            val elapsed = (nowMs - lastFrameMs).coerceAtLeast(0L)
            angle += (1.0 - exp(-elapsed / SMOOTHING_MS)) * (rawAngle - angle)
        } else {
            started = true
            angle = rawAngle
            lastStraightMs = nowMs
        }
        lastFrameMs = nowMs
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
