package com.app.smartform.pose

import com.app.smartform.exercise.ExerciseMode
import com.app.smartform.exercise.ExerciseMode.CURL
import com.app.smartform.exercise.ExerciseMode.PUSHUP
import com.app.smartform.exercise.ExerciseMode.SQUAT
import com.app.smartform.testing.SimCamera
import com.app.smartform.testing.Vec
import com.app.smartform.testing.pushupBody
import com.app.smartform.testing.shift
import com.app.smartform.testing.squatBody
import com.google.mlkit.vision.pose.PoseLandmark.LEFT_HIP
import com.google.mlkit.vision.pose.PoseLandmark.LEFT_SHOULDER
import com.google.mlkit.vision.pose.PoseLandmark.RIGHT_SHOULDER
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PostureEvaluatorTest {

    private val standing = squatBody(0.0)

    private fun check(body: Map<Int, Vec>, mode: ExerciseMode, camera: SimCamera = SimCamera()) =
        PostureEvaluator.evaluate(camera.view(body), mode)

    @Test
    fun levelBody_isGood_howeverThePhoneLeans() {
        for (mode in listOf(SQUAT, CURL)) for (roll in listOf(-15.0, 0.0, 15.0)) {
            assertEquals("$mode, tilted $roll", "Good form", check(standing, mode, SimCamera(rollDeg = roll)).status)
        }
    }

    @Test
    fun droppedShoulder_isFlaggedOnTheRightSide_howeverThePhoneLeans() {
        val leftLow = standing.shift(Vec(0.0, -0.09, 0.0), LEFT_SHOULDER)
        val rightLow = standing.shift(Vec(0.0, -0.09, 0.0), RIGHT_SHOULDER)
        assertEquals("Right shoulder higher", check(leftLow, SQUAT).details)
        assertEquals("Left shoulder higher", check(rightLow, SQUAT).details)
        for (roll in listOf(-5.0, 5.0)) {
            assertEquals("tilted $roll", "Adjust form", check(leftLow, SQUAT, SimCamera(rollDeg = roll)).status)
        }
    }

    @Test
    fun droppedHip_isFlaggedOnTheRightSide() {
        val leftLow = standing.shift(Vec(0.0, -0.06, 0.0), LEFT_HIP)
        assertEquals("Right hip higher", check(leftLow, SQUAT).details)
    }

    @Test
    fun landmarkJitter_rarelyTripsTheCheck() {
        val camera = SimCamera(noisePx = 2.0)
        val good = (1..500).count { check(standing, SQUAT, camera).status == "Good form" }
        assertTrue("good in $good of 500 frames", good >= 450)
    }

    @Test
    fun pushupMode_acceptsAPlank_fromEitherSide() {
        for (yaw in listOf(-90.0, 90.0)) for (depth in listOf(0.0, 0.5, 1.0)) {
            val camera = SimCamera(yawDeg = yaw, heightM = 0.3)
            assertEquals("side $yaw, depth $depth", "Good form", check(pushupBody(depth), PUSHUP, camera).status)
        }
    }

    @Test
    fun pushupMode_rejectsEverythingElse() {
        val side = SimCamera(yawDeg = 90.0)
        val bentOver = standing.shift(Vec(0.0, -0.45, 0.45), LEFT_SHOULDER, RIGHT_SHOULDER)
        assertEquals("standing", "Adjust form", check(standing, PUSHUP, side).status)
        assertEquals("standing, front", "Adjust form", check(standing, PUSHUP).status)
        assertEquals("bent over", "Adjust form", check(bentOver, PUSHUP, side).status)
        assertEquals("bent over, front", "Adjust form", check(bentOver, PUSHUP).status)
        for (depth in listOf(0.25, 0.5, 0.75, 1.0)) {
            assertEquals("squat $depth", "Adjust form", check(squatBody(depth), PUSHUP, side).status)
        }
    }
}
