package com.app.smartform.reps

import android.os.SystemClock
import com.app.smartform.pose.PoseFrame
import com.app.smartform.pose.PoseMath
import com.app.smartform.pose.PosePoint
import com.google.mlkit.vision.pose.PoseLandmark.*
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/** A rep that counted. */
data class CountedRep(
    /** The most bent the joint got. */
    val minAngle: Double,
    /** From leaving the straight position to returning to it. */
    val durationMs: Long
)

/** Where the body is in the picture, in pixels: how long the upper body looks, and how low the hips are. */
data class BodyPlace(val torso: Double, val hipY: Double)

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
        return updateWithAngles(mode, angles, running, profile.forMode(mode), formOk, place(frame))
    }

    /**
     * Pure rep state machine, free of frame and Android types so tests can drive it directly.
     *
     * @param angles one or two joints to follow. Null means that joint isn't visible right now.
     * @param place  where the body is, to tell reps from walking around. Null if that isn't known.
     */
    fun updateWithAngles(
        mode: ExerciseMode,
        angles: List<Double?>,
        running: Boolean,
        thresholds: RepThresholds,
        formOk: Boolean = true,
        place: BodyPlace? = null
    ): RepResult {
        val s = states.getOrPut(mode) { State() }
        val nowMs = now()
        val counted = mutableListOf<CountedRep>()

        angles.forEachIndexed { i, angle ->
            if (angle == null) return@forEachIndexed
            val done = s.joints[i].update(angle, place, nowMs, running, formOk, thresholds)
            if (done == null || !done.valid || !done.isOnTheSpot(mode)) return@forEachIndexed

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
        val pa = visible(f, a) ?: return null
        val pb = visible(f, b) ?: return null
        val pc = visible(f, c) ?: return null
        return PoseMath.angleDeg(pa, pb, pc)
    }

    private fun place(f: PoseFrame): BodyPlace? {
        val ls = visible(f, LEFT_SHOULDER) ?: return null
        val rs = visible(f, RIGHT_SHOULDER) ?: return null
        val lh = visible(f, LEFT_HIP) ?: return null
        val rh = visible(f, RIGHT_HIP) ?: return null
        val hipY = (lh.y + rh.y) / 2.0
        return BodyPlace(hypot((ls.x + rs.x - lh.x - rh.x) / 2.0, (ls.y + rs.y) / 2.0 - hipY), hipY)
    }

    private fun visible(f: PoseFrame, joint: Int): PosePoint? =
        f.points[joint]?.takeIf { it.inFrameLikelihood >= 0.45f }
}

/** One trip away from the straight position and back. */
private class Movement(
    val startMs: Long,
    private val startPlace: BodyPlace?,
    /** How high the hips were while standing before it. */
    private val standingHipY: Double?
) {
    private var endPlace: BodyPlace? = null
    private var lowestHipY = 0.0
    var durationMs = 0L
    var minAngle = Double.MAX_VALUE
    var frames = 0
    var goodFormFrames = 0
    var ranThroughout = true

    /** The longest time in it during which the joint couldn't be seen. */
    var longestGapMs = 0L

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

    fun follow(place: BodyPlace?) {
        endPlace = place
        if (place != null) lowestHipY = maxOf(lowestHipY, place.hipY)
    }

    /**
     * False if this was walking, which bends the knees and swings the arms as well. Someone who
     * walks towards the phone or away from it changes size in the picture. And in a squat the
     * hips go down, as far as the knees bend, while in a step they stay up.
     */
    fun isOnTheSpot(mode: ExerciseMode): Boolean {
        val start = startPlace ?: return true
        val end = endPlace ?: return true
        // Nobody walks in push-up position, and from the front the upper body is too short to compare.
        if (mode == ExerciseMode.PUSHUP) return true
        if (maxOf(start.torso, end.torso) > minOf(start.torso, end.torso) * MAX_SIZE_CHANGE) return false
        if (mode == ExerciseMode.CURL) return true

        if (durationMs < MIN_SQUAT_MS || longestGapMs > MAX_GAP_MS) return false
        val expected = start.torso * LEG_TO_TORSO * (1 - sin(Math.toRadians(minAngle / 2)))
        return lowestHipY - (standingHipY ?: start.hipY) >= expected * MIN_HIP_DROP_SHARE
    }

    private companion object {
        // Set between real squats and real walking, measured on the recorded sets at 7 to 30
        // frames per second. Check them against RecordedSetsTest before changing any.

        /** 1.18 at most in a squat. Walking to the phone is mostly 1.23 and up. */
        const val MAX_SIZE_CHANGE = 1.2

        /** A straight leg is about this many times as long as the upper body, hip to shoulder. */
        const val LEG_TO_TORSO = 1.7

        /** 0.56 and up in a squat, around 0 in most steps. */
        const val MIN_HIP_DROP_SHARE = 0.4

        /** 590 ms and up in a squat. A step bends the knee for about 400. */
        const val MIN_SQUAT_MS = 450L

        /** 400 ms at most in a squat. Next to the phone the ankles are out of the picture for longer. */
        const val MAX_GAP_MS = 450L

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

    private var place: BodyPlace? = null
    private var lastStraightPlace: BodyPlace? = null

    /**
     * Hip heights since the last movement, with their times. The hips have to be compared with
     * standing: from the front the knees still look straight when they are already well down.
     */
    private val standing = ArrayDeque<Pair<Long, Double>>()
    private var lastFrameMs = 0L
    private var lastStraightMs = 0L
    private var lastTransitionMs = 0L
    private var crossedFrames = 0
    private var crossedAtMs = 0L

    /** Returns the movement if this frame finished one that was deep enough to be a rep. */
    fun update(
        rawAngle: Double,
        rawPlace: BodyPlace?,
        nowMs: Long,
        running: Boolean,
        formOk: Boolean,
        thresholds: RepThresholds
    ): Movement? {
        val gapMs = if (started) nowMs - lastFrameMs else 0L
        smooth(rawAngle, rawPlace, nowMs)
        val depth = thresholds.depthOf(angle)

        // Time spent straight isn't part of a rep.
        if (!inRep && depth < STRAIGHT_BELOW) {
            current = null
            lastStraightMs = nowMs
            lastStraightPlace = place
            place?.let { standing += nowMs to it.hipY }
            while (standing.isNotEmpty() && nowMs - standing.first().first > STANDING_MS) standing.removeFirst()
        } else {
            val m = current
                ?: Movement(lastStraightMs, lastStraightPlace, standing.minOfOrNull { it.second }).also { current = it }
            m.follow(place)
            m.longestGapMs = maxOf(m.longestGapMs, gapMs)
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
        lastStraightPlace = place
        standing.clear()
        return done
    }

    /** Exponential smoothing by elapsed time, so the result doesn't depend on frame rate. */
    private fun smooth(rawAngle: Double, rawPlace: BodyPlace?, nowMs: Long) {
        val before = place
        if (started) {
            val elapsed = (nowMs - lastFrameMs).coerceAtLeast(0L)
            val share = 1.0 - exp(-elapsed / SMOOTHING_MS)
            angle += share * (rawAngle - angle)
            if (rawPlace != null) {
                place = if (before == null) rawPlace else BodyPlace(
                    torso = before.torso + share * (rawPlace.torso - before.torso),
                    hipY = before.hipY + share * (rawPlace.hipY - before.hipY)
                )
            }
        } else {
            started = true
            angle = rawAngle
            place = rawPlace
            lastStraightMs = nowMs
            lastStraightPlace = place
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

        /** How far back to look for how high the hips are when standing. Covers a slow way down. */
        const val STANDING_MS = 2_000L

        /** How quickly the smoothed angle and place follow the measured ones. */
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
