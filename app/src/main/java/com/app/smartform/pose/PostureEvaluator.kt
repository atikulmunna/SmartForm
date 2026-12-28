package com.app.smartform.pose

import com.app.smartform.exercise.ExerciseMode
import kotlin.math.abs
import kotlin.math.atan2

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

/** Checks the form on one frame: level shoulders and hips, and the rules of the exercise. */
object PostureEvaluator {

    fun evaluate(frame: PoseFrame, mode: ExerciseMode): PostureFeedback {
        val body = BodyView.of(frame) ?: return outOfView("Need shoulders + hips")
        val problems = listOfNotNull(levelProblem(body)) + mode.formRules.mapNotNull { it.check(body) }
        problems.firstOrNull { it.issue == FormIssue.OUT_OF_VIEW }?.let { return outOfView(it.text) }

        val first = problems.firstOrNull() ?: return PostureFeedback("Good form", "Nothing to fix", 95)
        val score = if (problems.size == 1) 80 else 65
        return PostureFeedback("Adjust form", problems.joinToString(" • ") { it.text }, score, first.issue)
    }

    private fun outOfView(details: String) =
        PostureFeedback("Detecting...", details, 0, FormIssue.OUT_OF_VIEW)

    /**
     * Checks that the shoulders are level with the hips, or returns null if they are (or if
     * this view can't tell).
     *
     * Shoulders are compared with the hips rather than with the screen, so a phone that leans
     * tilts both lines equally and cancels out. From the side, left and right overlap and any
     * slope between them is just noise and perspective, so there is nothing to compare.
     */
    private fun levelProblem(body: BodyView): FormProblem? {
        if (body.shoulderWidth / body.torsoLength.coerceAtLeast(1f) < MIN_FRONTAL_WIDTH_RATIO) return null

        val shoulderTilt = tiltDeg(body.leftShoulder, body.rightShoulder)
        val hipTilt = tiltDeg(body.leftHip, body.rightHip)
        val uneven = shoulderTilt - hipTilt
        if (abs(uneven) <= MAX_UNEVEN_DEG) return null

        // Name whichever line is further from level.
        return if (abs(shoulderTilt) >= abs(hipTilt)) {
            FormProblem(FormIssue.SHOULDERS_UNEVEN, if (uneven > 0) "Right shoulder higher" else "Left shoulder higher")
        } else {
            FormProblem(FormIssue.HIPS_UNEVEN, if (uneven > 0) "Left hip higher" else "Right hip higher")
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

    /** Largest shoulder-to-hip slope difference that still counts as level. */
    private const val MAX_UNEVEN_DEG = 10.0
}
