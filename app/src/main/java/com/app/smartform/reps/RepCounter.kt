package com.app.smartform.reps

import android.os.SystemClock
import com.app.smartform.exercise.ExerciseMode
import com.app.smartform.pose.BodyPart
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

/** Where the body is: how long the upper body looks and how low the hips are, as shares of the picture's height. */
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
 * own, so alternating arms count separately, while two arms moving together count once. Which it
 * is, and everything else that differs between exercises, is part of [ExerciseMode].
 *
 * @param now injectable time source (defaults to [SystemClock.uptimeMillis]).
 *            Injecting it lets the rep state machine be unit-tested deterministically.
 */
class RepCounter(private val now: () -> Long = { SystemClock.uptimeMillis() }) {

    private class State {
        var reps = 0
        val joints = List(2) { JointTracker() }
        val places = PlaceTracker()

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
        val angles =
            if (mode.eachSideCounts) listOf(sideAngle(mode, frame, true), sideAngle(mode, frame, false))
            else listOf(currentPrimaryAngle(mode, frame))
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
        s.places.update(place, nowMs)

        angles.forEachIndexed { i, angle ->
            if (angle == null) return@forEachIndexed
            val done = s.joints[i].update(angle, s.places, nowMs, running, formOk, thresholds)
            if (done == null || !done.valid || !done.isOnTheSpot(mode.strayCheck)) return@forEachIndexed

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
        val bentPhase = if (mode.bendsUpwards) "UP" else "DOWN"
        val straightPhase = if (mode.bendsUpwards) "DOWN" else "UP"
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

    /** The angle calibration measures: the more bent side if each side counts, otherwise both averaged. */
    fun currentPrimaryAngle(mode: ExerciseMode, frame: PoseFrame): Double? {
        val right = sideAngle(mode, frame, true)
        val left = sideAngle(mode, frame, false)
        return if (mode.eachSideCounts) moreFlexed(right, left) else avg(right, left)
    }

    /** The angle that [mode] bends, on one side of the body. */
    private fun sideAngle(mode: ExerciseMode, f: PoseFrame, right: Boolean): Double? =
        if (mode.workingPart == BodyPart.LEGS) angle(
            f,
            if (right) RIGHT_HIP else LEFT_HIP,
            if (right) RIGHT_KNEE else LEFT_KNEE,
            if (right) RIGHT_ANKLE else LEFT_ANKLE
        ) else angle(
            f,
            if (right) RIGHT_SHOULDER else LEFT_SHOULDER,
            if (right) RIGHT_ELBOW else LEFT_ELBOW,
            if (right) RIGHT_WRIST else LEFT_WRIST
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
        val torso = hypot((ls.x + rs.x - lh.x - rh.x) / 2.0, (ls.y + rs.y) / 2.0 - hipY)
        return BodyPlace(torso / f.imageHeight, hipY / f.imageHeight)
    }

    private fun visible(f: PoseFrame, joint: Int): PosePoint? =
        f.points[joint]?.takeIf { it.inFrameLikelihood >= 0.45f }
}

/** How to tell a rep from walking to or from the phone, which bends the same joints. */
enum class StrayCheck {
    /** The form rules only let a position through that nobody walks in. */
    NOT_NEEDED,

    /** The person stood still for a second before the rep. */
    STANDS_STILL_FIRST,

    /** The hips go down as the knees bend. */
    HIPS_GO_DOWN
}

/** Remembers where the body was over the last two seconds, smoothed. */
private class PlaceTracker {
    private class Seen(val ms: Long, val place: BodyPlace)

    private val seen = ArrayDeque<Seen>()

    val latest: BodyPlace? get() = seen.lastOrNull()?.place

    fun update(raw: BodyPlace?, nowMs: Long) {
        if (raw == null) return
        val last = seen.lastOrNull()
        val place = if (last == null) raw else {
            val share = smoothingShare(nowMs - last.ms)
            BodyPlace(
                torso = last.place.torso + share * (raw.torso - last.place.torso),
                hipY = last.place.hipY + share * (raw.hipY - last.place.hipY)
            )
        }
        seen += Seen(nowMs, place)
        while (nowMs - seen.first().ms > MEMORY_MS) seen.removeFirst()
    }

    /** Where the body was at [ms]. */
    fun at(ms: Long): BodyPlace? = (seen.lastOrNull { it.ms <= ms } ?: seen.firstOrNull())?.place

    /** The highest the hips have been lately, but not before [sinceMs]. That is standing upright. */
    fun standingHipY(sinceMs: Long): Double? = seen.filter { it.ms >= sinceMs }.minOfOrNull { it.place.hipY }

    /** Whether the body was in view for the last second before [ms] and stayed the same size. */
    fun settledBefore(ms: Long): Boolean {
        val before = seen.filter { it.ms in ms - SETTLED_MS..ms }
        if (before.isEmpty() || ms - before.first().ms < SETTLED_MS - MAX_GAP_MS) return false
        if (before.zipWithNext { a, b -> b.ms - a.ms }.any { it > MAX_GAP_MS }) return false
        return before.maxOf { it.place.torso } <= before.minOf { it.place.torso } * MAX_SETTLED_CHANGE
    }

    private companion object {
        const val MEMORY_MS = 2_000L
        const val SETTLED_MS = 1_000L

        /** 1.14 at most in the second before a real curl, 1.19 and up when just arriving. */
        const val MAX_SETTLED_CHANGE = 1.17
    }
}

/** One trip away from the straight position and back. */
private class Movement(val startMs: Long, places: PlaceTracker, lastRepEndMs: Long) {
    private val startPlace = places.at(startMs)
    private val standingHipY = places.standingHipY(sinceMs = lastRepEndMs)
    private val settled = places.settledBefore(startMs)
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
     * False if this was walking to or from the phone, or tapping it: that bends the knees and
     * swings the arms as well. Always true if it isn't known where the body was.
     */
    fun isOnTheSpot(check: StrayCheck): Boolean {
        val start = startPlace ?: return true
        val end = endPlace ?: return true
        val size = maxOf(start.torso, end.torso)
        val sameSize = size <= minOf(start.torso, end.torso) * MAX_SIZE_CHANGE
        return when (check) {
            StrayCheck.NOT_NEEDED -> true
            StrayCheck.STANDS_STILL_FIRST -> sameSize && settled
            StrayCheck.HIPS_GO_DOWN -> sameSize && size <= MAX_STANDING_TORSO && durationMs >= MIN_SQUAT_MS &&
                longestGapMs <= MAX_GAP_MS && hipsWentDown(start)
        }
    }

    /** In a squat the hips go down, as far as the knees bend. In a step they stay up. */
    private fun hipsWentDown(start: BodyPlace): Boolean {
        val expected = start.torso * LEG_TO_TORSO * (1 - sin(Math.toRadians(minAngle / 2)))
        return lowestHipY - (standingHipY ?: start.hipY) >= expected * MIN_HIP_DROP_SHARE
    }

    private companion object {
        const val MIN_GOOD_FORM_SHARE = 0.5
        const val TOGETHER_SHARE = 0.5

        // The limits below lie between real reps and everything else on the recorded sets, at 7 to
        // 30 frames per second. Check them against RecordedSetsTest before changing any.

        /**
         * The upper body fills at most 0.28 of the picture's height in a real squat. Much closer
         * to the phone than that, someone standing doesn't fit into the picture. Stray movements
         * next to the phone start at 0.34.
         */
        const val MAX_STANDING_TORSO = 0.31

        /** A straight leg is about this many times as long as the upper body, hip to shoulder. */
        const val LEG_TO_TORSO = 1.7

        /** 0.5 and up in a squat, around 0 in most steps. */
        const val MIN_HIP_DROP_SHARE = 0.4

        /** 590 ms and up in a squat. A step bends the knee for about 400. */
        const val MIN_SQUAT_MS = 450L
    }
}

/** 1.18 at most from start to end of a rep. Walking to the phone is mostly 1.23 and up. */
private const val MAX_SIZE_CHANGE = 1.2

/** Joints are never out of sight for more than 400 ms during a real rep. */
private const val MAX_GAP_MS = 450L

/** How quickly smoothed values follow measured ones. */
private const val SMOOTHING_MS = 77.0

/** Exponential smoothing by elapsed time, so the result doesn't depend on frame rate. */
private fun smoothingShare(elapsedMs: Long): Double = 1.0 - exp(-elapsedMs.coerceAtLeast(0L) / SMOOTHING_MS)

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
    private var lastRepEndMs = 0L
    private var crossedFrames = 0
    private var crossedAtMs = 0L

    /** Returns the movement if this frame finished one that was deep enough to be a rep. */
    fun update(
        rawAngle: Double,
        places: PlaceTracker,
        nowMs: Long,
        running: Boolean,
        formOk: Boolean,
        thresholds: RepThresholds
    ): Movement? {
        val gapMs = if (started) nowMs - lastFrameMs else 0L
        smooth(rawAngle, nowMs)
        val depth = thresholds.depthOf(angle)

        // Time spent straight isn't part of a rep.
        if (!inRep && depth < STRAIGHT_BELOW) {
            current = null
            lastStraightMs = nowMs
        } else {
            val m = current ?: Movement(lastStraightMs, places, lastRepEndMs).also { current = it }
            m.follow(places.latest)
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
        lastRepEndMs = nowMs
        return done
    }

    private fun smooth(rawAngle: Double, nowMs: Long) {
        if (started) {
            angle += smoothingShare(nowMs - lastFrameMs) * (rawAngle - angle)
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
