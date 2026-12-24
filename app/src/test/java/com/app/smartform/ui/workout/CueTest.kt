package com.app.smartform.ui.workout

import com.app.smartform.pose.BodyPart
import com.app.smartform.pose.FormIssue
import com.app.smartform.pose.PostureEvaluator
import com.app.smartform.pose.PostureFeedback
import com.app.smartform.pose.part
import com.app.smartform.reps.CalibrationProfile
import com.app.smartform.reps.ExerciseMode
import com.app.smartform.reps.ExerciseMode.CURL
import com.app.smartform.reps.ExerciseMode.PUSHUP
import com.app.smartform.reps.ExerciseMode.SQUAT
import com.app.smartform.reps.RepQualityEvaluator
import com.app.smartform.testing.SimCamera
import com.app.smartform.testing.Vec
import com.app.smartform.testing.flatFigure
import com.app.smartform.testing.pushupBody
import com.app.smartform.testing.shift
import com.app.smartform.testing.squatBody
import com.google.mlkit.vision.pose.PoseLandmark.LEFT_HIP
import com.google.mlkit.vision.pose.PoseLandmark.LEFT_SHOULDER
import com.google.mlkit.vision.pose.PoseLandmark.RIGHT_SHOULDER
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CueTest {

    private val goodForm = PostureEvaluator.evaluate(flatFigure(), SQUAT)

    /** A rep that went to [depth] of the target in [ms]. */
    private fun rep(mode: ExerciseMode, depth: Double, ms: Long = 2_500) = CalibrationProfile().forMode(mode).let {
        val straight = maxOf(it.downThresh, it.upThresh)
        val bent = minOf(it.downThresh, it.upThresh)
        RepQualityEvaluator.evaluate(mode, straight - depth * (straight - bent), it, ms)
    }

    @Test
    fun afterARep_saysOneShortThing() {
        assertNull(cueDuringSet(goodForm, null, SQUAT))
        assertEquals(Cue("Perfect", CueTone.GOOD), cueDuringSet(goodForm, rep(SQUAT, 1.01), SQUAT))
        assertEquals(Cue("Good", CueTone.GOOD), cueDuringSet(goodForm, rep(SQUAT, 0.94), SQUAT))
        assertEquals(Cue("Go lower", CueTone.FIX), cueDuringSet(goodForm, rep(SQUAT, 0.7), SQUAT))
        assertEquals(Cue("Go lower", CueTone.FIX), cueDuringSet(goodForm, rep(PUSHUP, 0.7), PUSHUP))
        assertEquals(Cue("Curl higher", CueTone.FIX), cueDuringSet(goodForm, rep(CURL, 0.7), CURL))
        assertEquals(Cue("Slow down", CueTone.FIX), cueDuringSet(goodForm, rep(CURL, 1.01, ms = 400), CURL))
        assertEquals(Cue("Slow down", CueTone.FIX), cueDuringSet(goodForm, rep(CURL, 0.7, ms = 400), CURL))
    }

    @Test
    fun formProblem_comesBeforePraise_andMarksTheRightPart() {
        fun check(body: Map<Int, Vec>, mode: ExerciseMode, issue: FormIssue, part: BodyPart?, yaw: Double = 0.0) {
            val posture = PostureEvaluator.evaluate(SimCamera(yawDeg = yaw).view(body), mode)
            assertEquals(issue, posture.issue)
            assertEquals(part, issue.part)
            assertEquals(CueTone.FIX, cueDuringSet(posture, rep(mode, 1.01), mode)?.tone)
        }

        val standing = squatBody(0.0)
        check(standing.shift(Vec(0.0, -0.09, 0.0), LEFT_SHOULDER), SQUAT, FormIssue.SHOULDERS_UNEVEN, BodyPart.SHOULDERS)
        check(standing.shift(Vec(0.0, -0.09, 0.0), LEFT_HIP), SQUAT, FormIssue.HIPS_UNEVEN, BodyPart.HIPS)
        check(standing.shift(Vec(0.30, 0.0, 0.0), LEFT_SHOULDER, RIGHT_SHOULDER), CURL, FormIssue.SWINGING, BodyPart.SPINE)
        check(standing, PUSHUP, FormIssue.NOT_IN_PUSHUP_POSITION, null, yaw = 90.0)
        assertNull(PostureEvaluator.evaluate(SimCamera(yawDeg = 90.0).view(pushupBody(0.0)), PUSHUP).issue)
    }

    @Test
    fun partOfTheBodyMissing_asksToStepBack() {
        val noHips = flatFigure().let { it.copy(points = it.points - LEFT_HIP) }
        val posture = PostureEvaluator.evaluate(noHips, SQUAT)
        assertEquals(FormIssue.OUT_OF_VIEW, posture.issue)
        assertEquals("Step back into view", cueDuringSet(posture, null, SQUAT)?.text)
        assertEquals("Step back, then pinch to start", startHint(posture, withHands = true))
        assertEquals("Tap start, then step back", startHint(posture, withHands = false))
    }

    @Test
    fun beforeASet_neverMentionsPinching_withoutHandTracking() {
        val nothingYet = PostureFeedback("Detecting...", "Hold still for a moment", 0)
        assertEquals("Pinch or tap to start", startHint(nothingYet, withHands = true))
        assertEquals("Tap to start", startHint(goodForm, withHands = false))
        assertNull(startNote(SQUAT, withHands = true))
        assertTrue(startNote(PUSHUP, withHands = true)!!.contains("side-on"))
        assertEquals(2, startNote(PUSHUP, withHands = false)!!.lines().size)
    }
}
