package com.app.smartform.pose

import com.app.smartform.reps.ExerciseMode
import com.google.mlkit.vision.pose.PoseLandmark
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot

/** The parts of the body that are drawn as one line each. */
enum class BodyPart { ARMS, LEGS, SPINE, SHOULDERS, HIPS }

/** The limbs that do the work in this exercise. */
val ExerciseMode.workingPart: BodyPart
    get() = if (this == ExerciseMode.SQUAT) BodyPart.LEGS else BodyPart.ARMS

/** The part to mark when something is wrong, or null if it isn't about one part. */
val FormIssue.part: BodyPart?
    get() = when (this) {
        FormIssue.SWINGING -> BodyPart.SPINE
        FormIssue.SHOULDERS_UNEVEN -> BodyPart.SHOULDERS
        FormIssue.HIPS_UNEVEN -> BodyPart.HIPS
        FormIssue.LEGS_NOT_STRETCHED -> BodyPart.LEGS
        FormIssue.OUT_OF_VIEW, FormIssue.NOT_IN_PUSHUP_POSITION -> null
    }

/**
 * Joint positions for drawing. The pose model reports about 15 to 30 jittery frames a second;
 * this glides between them at the screen's own rate, and fades joints in and out instead of
 * letting them blink. Only for looks: reps are counted from the original positions.
 */
class BodyLines {

    class Joint {
        var x = 0f; internal set
        var y = 0f; internal set

        /** 0 = hidden, 1 = fully drawn. */
        var alpha = 0f; internal set

        internal var targetX = 0f
        internal var targetY = 0f
        internal var visible = false
    }

    private val joints = DRAWN.associateWith { Joint() }
    private var imageHeight = 1f

    /**
     * From the side both limbs of a pair nearly overlap, so only one is drawn. This is how
     * visible the left (0) and right (1) ones are.
     */
    private val sideAlpha = floatArrayOf(1f, 1f)
    private var sideOn = false
    private var nearSide = 0

    fun joint(type: Int): Joint = joints.getValue(type)

    fun sideAlpha(right: Boolean): Float = sideAlpha[if (right) 1 else 0]

    /** Takes the newest positions. [step] then moves towards them. */
    fun setTarget(frame: PoseFrame) {
        imageHeight = frame.imageHeight.toFloat().coerceAtLeast(1f)
        for ((type, joint) in joints) {
            val p = frame.points[type]
            joint.visible = p != null && p.inFrameLikelihood >= if (joint.visible) HIDE_BELOW else SHOW_ABOVE
            if (p == null || !joint.visible) continue
            joint.targetX = p.x
            joint.targetY = p.y
            // Coming back into view: appear in the right place, don't fly in from the old one.
            if (joint.alpha < 0.05f) {
                joint.x = p.x
                joint.y = p.y
            }
        }
        findNearSide(frame)
    }

    /** Moves everything on by [elapsedMs]. Returns false once nothing changes any more. */
    fun step(elapsedMs: Float): Boolean {
        var changed = false
        val fade = share(elapsedMs, FADE_MS)
        for (j in joints.values) {
            val dx = j.targetX - j.x
            val dy = j.targetY - j.y
            val distance = hypot(dx, dy) / imageHeight
            if (distance > SETTLED) {
                // Small differences are mostly jitter, large ones are real movement.
                val speed = (distance / FAST_DISTANCE).coerceAtMost(1f)
                val move = share(elapsedMs, SLOW_MS + (FAST_MS - SLOW_MS) * speed)
                j.x += dx * move
                j.y += dy * move
                if (j.alpha > 0f) changed = true
            }
            val goal = if (j.visible) 1f else 0f
            if (j.alpha != goal) {
                j.alpha = approach(j.alpha, goal, fade)
                changed = true
            }
        }
        for (side in 0..1) {
            val goal = if (sideOn && side != nearSide) 0f else 1f
            if (sideAlpha[side] != goal) {
                sideAlpha[side] = approach(sideAlpha[side], goal, fade)
                changed = true
            }
        }
        return changed
    }

    private fun findNearSide(frame: PoseFrame) {
        fun p(type: Int) = frame.points[type]
        val ls = p(PoseLandmark.LEFT_SHOULDER) ?: return
        val rs = p(PoseLandmark.RIGHT_SHOULDER) ?: return
        val lh = p(PoseLandmark.LEFT_HIP) ?: return
        val rh = p(PoseLandmark.RIGHT_HIP) ?: return
        val shoulders = hypot(ls.x - rs.x, ls.y - rs.y)
        val torso = hypot((ls.x + rs.x - lh.x - rh.x) / 2f, (ls.y + rs.y - lh.y - rh.y) / 2f).coerceAtLeast(1f)
        sideOn = shoulders / torso < if (sideOn) FACING_ABOVE else SIDE_ON_BELOW

        fun certainty(types: List<Int>) = types.map { p(it)?.inFrameLikelihood ?: 0f }.average()
        val left = certainty(LEFT)
        val right = certainty(RIGHT)
        // Only swaps for a clear difference, otherwise the line would jump between the limbs.
        if (abs(left - right) > CLEARLY_NEARER) nearSide = if (left > right) 0 else 1
    }

    private fun approach(value: Float, goal: Float, share: Float): Float {
        val next = value + (goal - value) * share
        return if (abs(goal - next) < 0.02f) goal else next
    }

    private fun share(elapsedMs: Float, timeMs: Float): Float = 1f - exp(-elapsedMs / timeMs)

    companion object {
        val LEFT = listOf(
            PoseLandmark.LEFT_SHOULDER, PoseLandmark.LEFT_ELBOW, PoseLandmark.LEFT_WRIST,
            PoseLandmark.LEFT_HIP, PoseLandmark.LEFT_KNEE, PoseLandmark.LEFT_ANKLE
        )
        val RIGHT = LEFT.map { it + 1 } // ML Kit numbers each right joint one after its left one
        private val DRAWN = LEFT + RIGHT

        private const val SHOW_ABOVE = 0.55f
        private const val HIDE_BELOW = 0.4f
        private const val FADE_MS = 90f

        /** Distances are shares of the image height, so the camera's resolution doesn't matter. */
        private const val SETTLED = 0.0005f
        private const val FAST_DISTANCE = 0.03f
        private const val SLOW_MS = 90f
        private const val FAST_MS = 22f

        /** Shoulder width over torso length. Facing the camera it is about 0.7. */
        private const val SIDE_ON_BELOW = 0.3f
        private const val FACING_ABOVE = 0.4f
        private const val CLEARLY_NEARER = 0.1
    }
}
