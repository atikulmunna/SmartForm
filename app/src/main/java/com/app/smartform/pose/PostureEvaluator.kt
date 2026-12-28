package com.app.smartform.pose

import com.app.smartform.reps.ExerciseMode
import com.google.mlkit.vision.pose.PoseLandmark
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** What is wrong with a pose, so the screen can say it briefly and mark the right body part. */
enum class FormIssue { OUT_OF_VIEW, SHOULDERS_UNEVEN, HIPS_UNEVEN, SWINGING, NOT_IN_PUSHUP_POSITION, LEGS_NOT_STRETCHED }

data class PostureFeedback(
    val status: String,
    val details: String,
    val score: Int,
    /** The first thing to fix, or null if there is nothing to fix or nothing known yet. */
    val issue: FormIssue? = null
) {
    val isGood: Boolean get() = status == "Good form"

    /** The body is visible but [details] says what's wrong, rather than what can't be seen. */
    val needsFixing: Boolean get() = status == "Adjust form"
}

object PostureEvaluator {

    // Backward-compatible default (if anything still calls the old signature)
    fun evaluate(frame: PoseFrame?): PostureFeedback = evaluate(frame, ExerciseMode.SQUAT)

    fun evaluate(frame: PoseFrame?, mode: ExerciseMode): PostureFeedback {
        if (frame == null) return PostureFeedback("Detecting...", "Hold still for a moment", 0)

        // Conservative visibility gate (prevents “OK” with partial body)
        val minLik = 0.55f

        fun p(i: Int) = frame.points[i]?.takeIf { it.inFrameLikelihood >= minLik }

        val ls = p(PoseLandmark.LEFT_SHOULDER) ?: return outOfView("Need shoulders")
        val rs = p(PoseLandmark.RIGHT_SHOULDER) ?: return outOfView("Need shoulders")
        val lh = p(PoseLandmark.LEFT_HIP) ?: return outOfView("Need hips")
        val rh = p(PoseLandmark.RIGHT_HIP) ?: return outOfView("Need hips")

        val midShoulderX = (ls.x + rs.x) / 2f
        val midShoulderY = (ls.y + rs.y) / 2f
        val midHipX = (lh.x + rh.x) / 2f
        val midHipY = (lh.y + rh.y) / 2f

        val issues = mutableListOf<Pair<FormIssue, String>>()
        levelIssue(ls, rs, lh, rh)?.let { issues += it }

        // ---- Mode-specific “READY stance” gates ----
        fun kneeAngle(right: Boolean): Double? {
            val hip = p(if (right) PoseLandmark.RIGHT_HIP else PoseLandmark.LEFT_HIP) ?: return null
            val knee = p(if (right) PoseLandmark.RIGHT_KNEE else PoseLandmark.LEFT_KNEE) ?: return null
            val ankle = p(if (right) PoseLandmark.RIGHT_ANKLE else PoseLandmark.LEFT_ANKLE) ?: return null
            return PoseMath.angleDeg(hip.x, hip.y, knee.x, knee.y, ankle.x, ankle.y)
        }

        fun elbowAngle(right: Boolean): Double? {
            val sh = p(if (right) PoseLandmark.RIGHT_SHOULDER else PoseLandmark.LEFT_SHOULDER) ?: return null
            val el = p(if (right) PoseLandmark.RIGHT_ELBOW else PoseLandmark.LEFT_ELBOW) ?: return null
            val wr = p(if (right) PoseLandmark.RIGHT_WRIST else PoseLandmark.LEFT_WRIST) ?: return null
            return PoseMath.angleDeg(sh.x, sh.y, el.x, el.y, wr.x, wr.y)
        }

        fun torsoUpright(): Boolean {
            // Upright torso => shoulders above hips and roughly vertical alignment
            val dy = (midHipY - midShoulderY)
            val dx = abs(midHipX - midShoulderX)
            if (dy <= 0f) return false
            val leanRatio = dx / dy.coerceAtLeast(1f)
            return leanRatio < 0.35f
        }

        when (mode) {
            ExerciseMode.SQUAT -> {
                // Presence only: a squat naturally bends the knees and hinges the
                // torso forward, so we must NOT gate on knee angle or torso lean —
                // that would flip to "not OK" at the bottom of every rep and pause
                // counting. Form here means "squarely visible + level" (symmetry
                // issues were already added above).
                val rk = kneeAngle(true)
                val lk = kneeAngle(false)
                if (rk == null && lk == null) return outOfView("Need knees + ankles")

                val score = when {
                    issues.isEmpty() -> 95
                    issues.size == 1 -> 80
                    else -> 65
                }

                return if (issues.isEmpty()) {
                    PostureFeedback("Good form", "Good squat posture", score)
                } else {
                    adjust(issues, score)
                }
            }

            ExerciseMode.CURL -> {
                val re = elbowAngle(true)
                val le = elbowAngle(false)
                if (re == null && le == null) return outOfView("Need elbows + wrists")

                // Phase-independent gate: do NOT require arms extended — the whole
                // point of a curl is to flex, and gating on that pauses counting
                // mid-rep. We only flag swinging the torso (a common way to cheat).
                if (!torsoUpright()) issues += FormIssue.SWINGING to "Keep your back still"

                val score = when {
                    issues.isEmpty() -> 95
                    issues.size == 1 -> 80
                    else -> 65
                }

                return if (issues.isEmpty()) {
                    PostureFeedback("Good form", "Good curl posture", score)
                } else {
                    adjust(issues, score)
                }
            }

            ExerciseMode.PUSHUP -> {
                // Require hips + shoulders (already have), plus at least one ankle.
                val ra = p(PoseLandmark.RIGHT_ANKLE)
                val la = p(PoseLandmark.LEFT_ANKLE)
                if (ra == null && la == null) return outOfView("Need ankles")

                val ankleX = listOfNotNull(ra?.x, la?.x).average().toFloat()
                val ankleY = listOfNotNull(ra?.y, la?.y).average().toFloat()

                // Body should look more horizontal: shoulder-hip line should not be vertical.
                val dx = abs(midHipX - midShoulderX)
                val dy = abs(midHipY - midShoulderY)
                val notVertical = (dx / dy.coerceAtLeast(1f)) > 0.35f

                // The whole body should be stretched out along the floor. Bending over or
                // squatting also tips the torso, but keeps the ankles below the shoulders.
                val stretchedOut = abs(ankleX - midShoulderX) > abs(ankleY - midShoulderY)

                // From the front the body points at the camera and looks upright. But hands on the
                // floor are level with the feet or lower, which they never are when standing.
                val wrists = listOfNotNull(p(PoseLandmark.LEFT_WRIST), p(PoseLandmark.RIGHT_WRIST))
                val bodySize = maxOf(hypot(dx, dy), hypot(ls.x - rs.x, ls.y - rs.y))
                val handsOnFloor = wrists.isNotEmpty() &&
                    wrists.map { it.y }.average() >= ankleY - bodySize * FLOOR_TOLERANCE

                if (handsOnFloor) Unit
                else if (!notVertical) issues += FormIssue.NOT_IN_PUSHUP_POSITION to "Get into push-up position"
                else if (!stretchedOut) issues += FormIssue.LEGS_NOT_STRETCHED to "Stretch your legs out behind you"

                val score = when {
                    issues.isEmpty() -> 95
                    issues.size == 1 -> 80
                    issues.size == 2 -> 65
                    else -> 50
                }

                return if (issues.isEmpty()) {
                    PostureFeedback("Good form", "Ready for push-ups", score)
                } else {
                    adjust(issues, score)
                }
            }
        }
    }

    private fun outOfView(details: String) =
        PostureFeedback("Detecting...", details, 0, FormIssue.OUT_OF_VIEW)

    private fun adjust(issues: List<Pair<FormIssue, String>>, score: Int) =
        PostureFeedback("Adjust form", issues.joinToString(" • ") { it.second }, score, issues.first().first)

    /**
     * Checks that the shoulders are level with the hips, or returns null if they are (or if
     * this view can't tell).
     *
     * Shoulders are compared with the hips rather than with the screen, so a phone that leans
     * tilts both lines equally and cancels out. From the side, left and right overlap and any
     * slope between them is just noise and perspective, so there is nothing to compare.
     */
    private fun levelIssue(ls: PosePoint, rs: PosePoint, lh: PosePoint, rh: PosePoint): Pair<FormIssue, String>? {
        val shoulderWidth = hypot(ls.x - rs.x, ls.y - rs.y)
        val torsoLength = hypot(
            (ls.x + rs.x) / 2f - (lh.x + rh.x) / 2f,
            (ls.y + rs.y) / 2f - (lh.y + rh.y) / 2f
        ).coerceAtLeast(1f)
        if (shoulderWidth / torsoLength < MIN_FRONTAL_WIDTH_RATIO) return null

        val shoulderTilt = tiltDeg(ls, rs)
        val hipTilt = tiltDeg(lh, rh)
        val uneven = shoulderTilt - hipTilt
        if (abs(uneven) <= MAX_UNEVEN_DEG) return null

        // Name whichever line is further from level.
        return if (abs(shoulderTilt) >= abs(hipTilt)) {
            FormIssue.SHOULDERS_UNEVEN to if (uneven > 0) "Right shoulder higher" else "Left shoulder higher"
        } else {
            FormIssue.HIPS_UNEVEN to if (uneven > 0) "Left hip higher" else "Right hip higher"
        }
    }

    /** Slope of a left-right joint pair in degrees. Positive when the left one is lower. */
    private fun tiltDeg(left: PosePoint, right: PosePoint): Double =
        Math.toDegrees(atan2((left.y - right.y).toDouble(), abs(left.x - right.x).toDouble()))

    /**
     * Shoulder width over torso length below which the body counts as turned away. Facing the
     * camera it is about 0.7, and it shrinks towards 0 as the person turns side-on.
     */
    private const val MIN_FRONTAL_WIDTH_RATIO = 0.6f

    /** How much higher than the feet hands on the floor may look, as a share of the body's size. */
    private const val FLOOR_TOLERANCE = 0.25f

    /** Largest shoulder-to-hip slope difference that still counts as level. */
    private const val MAX_UNEVEN_DEG = 10.0
}
