package com.app.smartform.calibration

import com.app.smartform.calibration.CalibrationFlow.Outcome
import com.app.smartform.pose.PoseFrame
import com.app.smartform.pose.PostureEvaluator
import com.app.smartform.exercise.ExerciseMode
import com.app.smartform.exercise.ExerciseMode.CURL
import com.app.smartform.exercise.ExerciseMode.PUSHUP
import com.app.smartform.exercise.ExerciseMode.SQUAT
import com.app.smartform.reps.RepCounter
import com.app.smartform.testing.SimCamera
import com.app.smartform.testing.flatFigure
import com.app.smartform.testing.pushupBody
import com.app.smartform.testing.squatBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalibrationFlowTest {

    /** Someone calibrating [mode] in front of a camera at [fps]. */
    private class Run(val mode: ExerciseMode, val fps: Int = 30) {
        var clockMs = 1_000L
        val flow = CalibrationFlow(mode, clockMs)
        var outcome: Outcome? = null
        private val counter = RepCounter { clockMs }

        /** Shows [pose] for [seconds], or until the calibration ends. */
        fun show(seconds: Double, pose: (time: Double) -> PoseFrame): Run {
            for (i in 0 until (seconds * fps).toInt()) {
                if (outcome != null) return this
                val frame = pose(i.toDouble() / fps)
                flow.addFrame(counter.currentPrimaryAngle(mode, frame), PostureEvaluator.evaluate(frame, mode), clockMs)
                outcome = flow.tick(clockMs)
                clockMs += 1000L / fps
            }
            return this
        }

        val step get() = flow.progress.step
        val hint get() = flow.progress.hint
        val thresholds get() = (outcome as Outcome.Done).thresholds
    }

    private val side = SimCamera(yawDeg = 90.0, heightM = 0.3, distanceM = 2.2)
    private fun standing() = flatFigure(knee = 172.0)

    private fun assertCapturedSquat(straight: Double, bent: Double, run: Run) {
        val expected = (Calibrator.calibrate(SQUAT, straight, bent) as CalibrationResult.Usable).thresholds
        assertEquals(expected.straight, run.thresholds.straight, 0.1)
        assertEquals(expected.bent, run.thresholds.bent, 0.1)
    }

    @Test
    fun holdingBothPoses_calibratesEveryExercise() {
        for (fps in listOf(8, 30)) {
            val squat = Run(SQUAT, fps).show(9.0) { standing() }.show(4.0) { flatFigure(knee = 80.0) }
            val curl = Run(CURL, fps).show(9.0) { flatFigure() }.show(4.0) { flatFigure(leftElbow = 50.0, rightElbow = 50.0) }
            val pushup = Run(PUSHUP, fps).show(9.0) { side.view(pushupBody(0.0)) }.show(4.0) { side.view(pushupBody(1.0)) }
            for (run in listOf(squat, curl, pushup)) {
                assertTrue("${run.mode} at $fps fps ended with ${run.outcome}", run.outcome is Outcome.Done)
            }
            assertCapturedSquat(172.0, 80.0, squat)
        }
    }

    @Test
    fun countdown_givesTimeBeforeEachPose() {
        val run = Run(SQUAT)
        assertEquals(8, run.flow.progress.secondsLeft)
        run.show(7.5) { standing() }
        assertEquals(CalibrationStep.STRAIGHT, run.step)
        assertEquals(1, run.flow.progress.secondsLeft)
        run.show(1.0) { standing() }
        assertEquals(CalibrationStep.BENT, run.step)
        assertEquals(3, run.flow.progress.secondsLeft)
    }

    @Test
    fun standingAround_isNotTheTopOfAPushup() {
        // Arms are straight here too, but the person hasn't got into position yet.
        val run = Run(PUSHUP).show(20.0) { side.view(squatBody(0.0)) }
        assertEquals(CalibrationStep.STRAIGHT, run.step)
        assertEquals("Get into push-up position", run.flow.progress.formIssue)
        run.show(2.0) { side.view(pushupBody(0.0)) }
        assertEquals(CalibrationStep.BENT, run.step)
    }

    @Test
    fun poseThatIsntReady_waitsAndSaysWhy() {
        val run = Run(SQUAT).show(10.0) { flatFigure(knee = 100.0) }
        assertEquals(CalibrationHint.NOT_STRAIGHT, run.hint)
        run.show(3.0) { t -> flatFigure(knee = 130.0 + 40 * (t * 2 % 1.0)) }
        assertEquals(CalibrationHint.HOLD_STILL, run.hint)
        run.show(1.0) { standing() }
        assertEquals(CalibrationStep.BENT, run.step)
        run.show(6.0) { standing() }
        assertEquals("still standing", CalibrationHint.NOT_FAR_ENOUGH, run.hint)
        run.show(2.0) { flatFigure(knee = 145.0) }
        assertEquals("barely bent", CalibrationHint.NOT_FAR_ENOUGH, run.hint)
        run.show(2.0) { flatFigure(knee = 85.0) }
        assertCapturedSquat(172.0, 85.0, run)
    }

    @Test
    fun secondPoseStraighterThanTheFirst_isNotCaptured() {
        val run = Run(SQUAT).show(9.0) { flatFigure(knee = 125.0) }
        assertEquals(CalibrationStep.BENT, run.step)
        run.show(10.0) { flatFigure(knee = 178.0) }
        assertNull(run.outcome)
        assertEquals(CalibrationHint.NOT_FAR_ENOUGH, run.hint)
    }

    @Test
    fun walkingAway_givesUp() {
        val nobody = flatFigure().let { it.copy(points = emptyMap()) }
        assertEquals(Outcome.GaveUp, Run(SQUAT).show(60.0) { nobody }.outcome)
        val run = Run(SQUAT).show(9.0) { standing() }.show(60.0) { nobody }
        assertEquals(Outcome.GaveUp, run.outcome)
        assertEquals(CalibrationHint.NOT_IN_POSITION, run.hint)
    }
}
