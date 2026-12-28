package com.app.smartform.record

import com.app.smartform.reps.CalibrationProfile
import com.app.smartform.exercise.ExerciseMode
import com.app.smartform.exercise.ExerciseMode.CURL
import com.app.smartform.exercise.ExerciseMode.PUSHUP
import com.app.smartform.exercise.ExerciseMode.SQUAT
import com.app.smartform.testing.RecordedSetFile
import com.app.smartform.testing.SimCamera
import com.app.smartform.testing.SimulatedWorkout
import com.app.smartform.testing.angleAt
import com.app.smartform.testing.flatFigure
import com.app.smartform.testing.pushupBody
import com.app.smartform.testing.squatBody
import com.google.mlkit.vision.pose.PoseLandmark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetRecorderTest {

    private val recorder = SetRecorder()

    private fun take(mode: ExerciseMode, counted: Int = 0) =
        recorder.take(mode, CalibrationProfile().forMode(mode), counted)

    private fun saved(mode: ExerciseMode, reps: Int, angle: CameraAngle, counted: Int = reps) =
        RecordedSetFile.parse(take(mode, counted)!!.encode(reps, angle))

    // ---- A replayed set must behave exactly like the set itself ----------------------------

    @Test
    fun replayedSet_givesTheSameSummary() {
        val side = SimCamera(yawDeg = 90.0, heightM = 0.3, distanceM = 2.2, noisePx = 2.0)
        val pushups = SimulatedWorkout(PUSHUP, fps = 17, recorder).reps(8, 2.4) { d, _ -> side.view(pushupBody(d)) }
        assertEquals(8, pushups.stats.reps)
        assertEquals(pushups.stats, saved(PUSHUP, 8, CameraAngle.SIDE).replay())

        // Every other rep is too shallow.
        val front = SimCamera(noisePx = 2.0)
        val squats = SimulatedWorkout(SQUAT, recorder = recorder)
        repeat(3) {
            squats.reps(1) { d, _ -> front.view(squatBody(d)) }
            squats.reps(1) { d, _ -> flatFigure(knee = angleAt(d, 175.0, 125.0)) }
        }
        assertTrue("shallow reps: ${squats.stats.shallow}", squats.stats.shallow > 0)
        assertEquals(squats.stats, saved(SQUAT, 6, CameraAngle.FRONT).replay())
    }

    @Test
    fun label_isKept() {
        SimulatedWorkout(CURL, recorder = recorder).reps(4) { d, _ -> flatFigure(leftElbow = angleAt(d, 170.0, 45.0)) }
        val set = saved(CURL, reps = 5, CameraAngle.ANGLED, counted = 4)
        assertEquals(CURL, set.mode)
        assertEquals(CameraAngle.ANGLED, set.angle)
        assertEquals(5, set.reps)
        assertEquals(4, set.counted)
        assertEquals(CURL.defaultRange, set.thresholds)
    }

    // ---- What is kept ----------------------------------------------------------------------

    @Test
    fun waitingBeforeAndAfter_isCutShort() {
        SimulatedWorkout(SQUAT, recorder = recorder)
            .play(60.0, running = false) { _, _ -> flatFigure() }
            .play(10.0) { _, _ -> flatFigure() }
            .play(20.0, running = false) { _, _ -> flatFigure() }
        val moments = saved(SQUAT, 0, CameraAngle.FRONT).moments
        assertEquals(3_000.0, moments.first { it.running }.timeMs.toDouble(), 50.0)
        assertEquals(1_000.0, moments.last().timeMs.toDouble() - moments.last { it.running }.timeMs, 50.0)
    }

    @Test
    fun pauseInTheMiddle_isKept() {
        SimulatedWorkout(SQUAT, recorder = recorder)
            .play(5.0) { _, _ -> flatFigure() }
            .play(8.0, running = false) { _, _ -> flatFigure() }
            .play(5.0) { _, _ -> flatFigure() }
        assertEquals(18_000.0, saved(SQUAT, 0, CameraAngle.FRONT).moments.last().timeMs.toDouble(), 50.0)
    }

    @Test
    fun faceIsLeftOut_andHiddenJointsStayHidden() {
        SimulatedWorkout(CURL, recorder = recorder).play(5.0) { _, _ ->
            val body = flatFigure()
            val shoulder = body.points.getValue(PoseLandmark.LEFT_SHOULDER)
            body.copy(points = body.points - PoseLandmark.LEFT_WRIST + (PoseLandmark.NOSE to shoulder))
        }
        for (m in saved(CURL, 0, CameraAngle.FRONT).moments) {
            assertFalse(PoseLandmark.NOSE in m.frame.points)
            assertFalse(PoseLandmark.LEFT_WRIST in m.frame.points)
            assertTrue(PoseLandmark.RIGHT_WRIST in m.frame.points)
        }
    }

    @Test
    fun nothingToSave_untilASetHasRun() {
        val workout = SimulatedWorkout(SQUAT, recorder = recorder)
        workout.play(5.0, running = false) { _, _ -> flatFigure() }
        assertNull(take(SQUAT))
        workout.play(1.0) { _, _ -> flatFigure() } // started by mistake
        assertNull(take(SQUAT))
        workout.play(4.0) { _, _ -> flatFigure() }
        assertNotNull(take(SQUAT))
        assertNull("the same set twice", take(SQUAT))
    }
}
