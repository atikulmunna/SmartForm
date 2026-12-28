package com.app.smartform.pose

import com.google.mlkit.vision.pose.PoseLandmark
import kotlin.math.abs
import kotlin.math.hypot

/** Something wrong with the form. [text] says it in full. */
data class FormProblem(val issue: FormIssue, val text: String)

/** One frame's joints, as far as they can be trusted. The shoulders and hips are always there. */
class BodyView private constructor(
    private val frame: PoseFrame,
    val leftShoulder: PosePoint,
    val rightShoulder: PosePoint,
    val leftHip: PosePoint,
    val rightHip: PosePoint
) {
    val shoulderX = (leftShoulder.x + rightShoulder.x) / 2f
    val shoulderY = (leftShoulder.y + rightShoulder.y) / 2f
    val hipX = (leftHip.x + rightHip.x) / 2f
    val hipY = (leftHip.y + rightHip.y) / 2f
    val shoulderWidth = hypot(leftShoulder.x - rightShoulder.x, leftShoulder.y - rightShoulder.y)
    val torsoLength = hypot(shoulderX - hipX, shoulderY - hipY)

    fun joint(type: Int): PosePoint? = visible(frame, type)

    /** Whether all of these joints can be seen. */
    fun sees(vararg types: Int): Boolean = types.all { joint(it) != null }

    companion object {
        /** Conservative, so that a body that is only partly in the picture never looks fine. */
        private const val MIN_LIKELIHOOD = 0.55f

        private fun visible(frame: PoseFrame, type: Int): PosePoint? =
            frame.points[type]?.takeIf { it.inFrameLikelihood >= MIN_LIKELIHOOD }

        /** Null if the shoulders or hips can't be seen. */
        fun of(frame: PoseFrame): BodyView? {
            val leftShoulder = visible(frame, PoseLandmark.LEFT_SHOULDER) ?: return null
            val rightShoulder = visible(frame, PoseLandmark.RIGHT_SHOULDER) ?: return null
            val leftHip = visible(frame, PoseLandmark.LEFT_HIP) ?: return null
            val rightHip = visible(frame, PoseLandmark.RIGHT_HIP) ?: return null
            return BodyView(frame, leftShoulder, rightShoulder, leftHip, rightHip)
        }
    }
}

/**
 * Something that has to be right all the way through an exercise, so it may not depend on how
 * far the joints are bent: a rule that fails at the bottom of a rep would stop the counting.
 */
fun interface FormRule {

    /** What is wrong, or null if nothing is. */
    fun check(body: BodyView): FormProblem?

    companion object {
        val ELBOWS_IN_VIEW = FormRule { body ->
            val seen = body.sees(PoseLandmark.LEFT_SHOULDER, PoseLandmark.LEFT_ELBOW, PoseLandmark.LEFT_WRIST) ||
                body.sees(PoseLandmark.RIGHT_SHOULDER, PoseLandmark.RIGHT_ELBOW, PoseLandmark.RIGHT_WRIST)
            if (seen) null else FormProblem(FormIssue.OUT_OF_VIEW, "Need elbows + wrists")
        }

        val KNEES_IN_VIEW = FormRule { body ->
            val seen = body.sees(PoseLandmark.LEFT_HIP, PoseLandmark.LEFT_KNEE, PoseLandmark.LEFT_ANKLE) ||
                body.sees(PoseLandmark.RIGHT_HIP, PoseLandmark.RIGHT_KNEE, PoseLandmark.RIGHT_ANKLE)
            if (seen) null else FormProblem(FormIssue.OUT_OF_VIEW, "Need knees + ankles")
        }

        /** Swinging the upper body is a common way to cheat. */
        val BACK_UPRIGHT = FormRule { body ->
            val down = body.hipY - body.shoulderY
            val upright = down > 0f && abs(body.hipX - body.shoulderX) / down.coerceAtLeast(1f) < 0.35f
            if (upright) null else FormProblem(FormIssue.SWINGING, "Keep your back still")
        }

        val PUSHUP_POSITION = FormRule { body ->
            val ankles = listOfNotNull(body.joint(PoseLandmark.LEFT_ANKLE), body.joint(PoseLandmark.RIGHT_ANKLE))
            if (ankles.isEmpty()) return@FormRule FormProblem(FormIssue.OUT_OF_VIEW, "Need ankles")
            val ankleX = ankles.map { it.x }.average().toFloat()
            val ankleY = ankles.map { it.y }.average().toFloat()

            // From the front the body points at the camera and looks upright. But hands on the
            // floor are level with the feet or lower, which they never are when standing.
            val wrists = listOfNotNull(body.joint(PoseLandmark.LEFT_WRIST), body.joint(PoseLandmark.RIGHT_WRIST))
            val bodySize = maxOf(body.torsoLength, body.shoulderWidth)
            val handsOnFloor = wrists.isNotEmpty() &&
                wrists.map { it.y }.average() >= ankleY - bodySize * FLOOR_TOLERANCE

            // Not standing or sitting upright.
            val lean = abs(body.hipX - body.shoulderX) / abs(body.hipY - body.shoulderY).coerceAtLeast(1f)

            // From the side, the body reaches from shoulders to ankles along the floor. Bending
            // over or squatting also tips the torso, but keeps the ankles below the shoulders.
            val stretchedOut = abs(ankleX - body.shoulderX) > abs(ankleY - body.shoulderY)
            when {
                handsOnFloor -> null
                lean <= 0.35f -> FormProblem(FormIssue.NOT_IN_PUSHUP_POSITION, "Get into push-up position")
                !stretchedOut -> FormProblem(FormIssue.LEGS_NOT_STRETCHED, "Stretch your legs out behind you")
                else -> null
            }
        }

        /** How much higher than the feet hands on the floor may look, as a share of the body's size. */
        private const val FLOOR_TOLERANCE = 0.25f
    }
}
