package com.app.smartform.pose

import com.app.smartform.testing.SimCamera
import com.app.smartform.testing.squatBody
import com.google.mlkit.vision.pose.PoseLandmark.LEFT_KNEE
import com.google.mlkit.vision.pose.PoseLandmark.LEFT_SHOULDER
import com.google.mlkit.vision.pose.PoseLandmark.RIGHT_KNEE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BodyLinesTest {

    private val lines = BodyLines()

    /** Draws for [ms] at 60 frames a second. Returns whether it was still moving at the end. */
    private fun run(ms: Int): Boolean {
        var moving = false
        repeat(ms / 16) { moving = lines.step(16f) }
        return moving
    }

    private fun PoseFrame.with(type: Int, likelihood: Float) =
        copy(points = points + (type to points.getValue(type).copy(inFrameLikelihood = likelihood)))

    @Test
    fun linesFollowTheBody_andThenRest() {
        lines.setTarget(SimCamera().view(squatBody(0.0)))
        run(1_000)
        val low = SimCamera().view(squatBody(1.0))
        lines.setTarget(low)
        run(100)
        val hip = low.points.getValue(LEFT_SHOULDER)
        assertEquals("a big move is nearly caught up after 100ms", hip.y, lines.joint(LEFT_SHOULDER).y, 12f)
        assertFalse("nothing left to draw", run(1_500))
        assertEquals(hip.y, lines.joint(LEFT_SHOULDER).y, 1f)
    }

    @Test
    fun jitterIsSmoothedAway() {
        val still = SimCamera().view(squatBody(0.0)).points.getValue(LEFT_KNEE)
        val shaky = SimCamera(noisePx = 3.0)
        var measured = 0f
        var drawn = 0f
        repeat(200) { i ->
            val frame = shaky.view(squatBody(0.0))
            lines.setTarget(frame)
            run(48)
            if (i < 20) return@repeat
            measured += abs(frame.points.getValue(LEFT_KNEE).x - still.x)
            drawn += abs(lines.joint(LEFT_KNEE).x - still.x)
        }
        assertTrue("drawn $drawn, measured $measured", drawn < measured * 0.75f)
    }

    @Test
    fun hiddenJoints_fadeOut_andComeBackInPlace() {
        val standing = SimCamera().view(squatBody(0.0))
        lines.setTarget(standing)
        run(1_000)
        assertEquals(1f, lines.joint(LEFT_KNEE).alpha, 0f)

        lines.setTarget(standing.with(LEFT_KNEE, 0.1f))
        run(32)
        assertTrue("fades instead of blinking", lines.joint(LEFT_KNEE).alpha in 0.1f..0.95f)
        run(1_000)
        assertEquals(0f, lines.joint(LEFT_KNEE).alpha, 0f)

        val low = SimCamera().view(squatBody(1.0))
        lines.setTarget(low)
        assertEquals(low.points.getValue(LEFT_KNEE).x, lines.joint(LEFT_KNEE).x, 0f)
    }

    @Test
    fun barelyVisibleJoint_doesNotFlicker() {
        val standing = SimCamera().view(squatBody(0.0))
        lines.setTarget(standing)
        run(1_000)
        for (likelihood in listOf(0.5f, 0.45f, 0.52f, 0.42f)) {
            lines.setTarget(standing.with(LEFT_KNEE, likelihood))
            run(100)
            assertEquals(1f, lines.joint(LEFT_KNEE).alpha, 0f)
        }
    }

    @Test
    fun fromTheSide_onlyTheNearLimbsAreDrawn() {
        lines.setTarget(SimCamera().view(squatBody(0.0)))
        run(1_000)
        assertEquals(1f, lines.sideAlpha(right = false), 0f)
        assertEquals(1f, lines.sideAlpha(right = true), 0f)

        val side = SimCamera(yawDeg = 90.0).view(squatBody(0.0))
        lines.setTarget(BodyLines.LEFT.fold(side) { f, type -> f.with(type, 0.6f) })
        run(1_000)
        assertEquals("far side", 0f, lines.sideAlpha(right = false), 0f)
        assertEquals("near side", 1f, lines.sideAlpha(right = true), 0f)
        assertEquals(1f, lines.joint(RIGHT_KNEE).alpha, 0f)
    }
}
