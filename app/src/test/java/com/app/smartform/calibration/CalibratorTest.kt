package com.app.smartform.calibration

import com.app.smartform.reps.CalibrationProfile
import com.app.smartform.exercise.ExerciseMode
import com.app.smartform.exercise.ExerciseMode.CURL
import com.app.smartform.exercise.ExerciseMode.PUSHUP
import com.app.smartform.exercise.ExerciseMode.SQUAT
import com.app.smartform.reps.RepCounter
import com.app.smartform.reps.RepThresholds
import com.app.smartform.testing.angleAt
import com.app.smartform.testing.repCurve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalibratorTest {

    /** Reps counted, and the shallowest depth, for 3 reps between the two angles. */
    private fun perform(mode: ExerciseMode, t: RepThresholds, straight: Double, bent: Double): Pair<Int, Double> {
        var clock = 1_000L
        val counter = RepCounter { clock }
        val depths = mutableListOf<Double>()
        for (frame in 0 until 30 * 11) {
            clock = 1_000L + frame * 1000L / 30
            val time = frame / 30.0 - 1.0
            val curve = if (time in 0.0..9.0) repCurve((time % 3.0) / 3.0) else 0.0
            counter.updateWithAngles(mode, listOf(angleAt(curve, straight, bent)), true, t)
                .counted.forEach { depths += t.depthOf(it.minAngle) }
        }
        return depths.size to (depths.minOrNull() ?: 0.0)
    }

    @Test
    fun everyCalibrationThatSaves_countsItsOwnMovementAtFullDepth() {
        var saved = 0
        for (mode in ExerciseMode.entries) for (straight in 90..180 step 5) for (bent in 10..175 step 5) {
            val result = Calibrator.calibrate(mode, straight.toDouble(), bent.toDouble())
            if (result !is CalibrationResult.Usable) continue
            saved++
            val (reps, depth) = perform(mode, result.thresholds, maxOf(straight, bent).toDouble(), minOf(straight, bent).toDouble())
            assertEquals("$mode $straight/$bent -> ${result.thresholds}", 3, reps)
            assertTrue("$mode $straight/$bent only reached $depth", depth >= 0.9)
        }
        assertTrue("only $saved combinations were usable", saved > 500)
    }

    @Test
    fun samePoseTwice_isRejected() {
        for (mode in ExerciseMode.entries) {
            val result = Calibrator.calibrate(mode, 172.0, 160.0)
            assertEquals(CalibrationResult.TooSimilar(12.0), result)
        }
    }

    @Test
    fun twoBentPoses_areRejected() {
        assertEquals(CalibrationResult.NeverStraight, Calibrator.calibrate(SQUAT, 110.0, 60.0))
    }

    @Test
    fun poseOrder_doesNotMatter() {
        for (mode in ExerciseMode.entries) {
            assertEquals(Calibrator.calibrate(mode, 170.0, 60.0), Calibrator.calibrate(mode, 60.0, 170.0))
        }
    }

    @Test
    fun repair_resetsOnlyBrokenThresholds() {
        val goodCurl = RepThresholds(straight = 152.0, bent = 63.0)
        val profile = CalibrationProfile()
            .with(CURL, goodCurl)
            .with(SQUAT, RepThresholds(straight = 169.75, bent = 160.0)) // 1.0.2, standing twice
            .with(PUSHUP, RepThresholds(straight = 100.0, bent = 150.0)) // wrong way round
        val repaired = Calibrator.repair(profile)
        assertEquals(goodCurl, repaired.forMode(CURL))
        assertEquals(SQUAT.defaultRange, repaired.forMode(SQUAT))
        assertEquals(PUSHUP.defaultRange, repaired.forMode(PUSHUP))
    }

    @Test
    fun repair_keepsDefaultsAndEveryNewCalibration() {
        assertEquals(CalibrationProfile(), Calibrator.repair(CalibrationProfile()))
        for (mode in ExerciseMode.entries) for (straight in 120..180 step 5) for (bent in 10..140 step 5) {
            val result = Calibrator.calibrate(mode, straight.toDouble(), bent.toDouble())
            if (result !is CalibrationResult.Usable) continue
            val profile = CalibrationProfile().with(mode, result.thresholds)
            assertEquals("$mode $straight/$bent", profile, Calibrator.repair(profile))
        }
    }
}
