package com.app.smartform.reps

import com.app.smartform.exercise.ExerciseMode.CURL
import com.app.smartform.exercise.ExerciseMode.PUSHUP
import com.app.smartform.exercise.ExerciseMode.SQUAT
import org.junit.Assert.assertEquals
import org.junit.Test

class CalibrationProfileTest {

    @Test
    fun defaultThresholdsAreStable() {
        val p = CalibrationProfile()
        assertEquals(RepThresholds(straight = 150.0, bent = 70.0), p.forMode(CURL))
        assertEquals(RepThresholds(straight = 165.0, bent = 115.0), p.forMode(SQUAT))
        assertEquals(RepThresholds(straight = 165.0, bent = 100.0), p.forMode(PUSHUP))
    }

    @Test
    fun calibratingOneExercise_leavesTheOthersAlone() {
        val own = RepThresholds(straight = 140.0, bent = 60.0)
        val p = CalibrationProfile().with(CURL, own)
        assertEquals(own, p.forMode(CURL))
        assertEquals(SQUAT.defaultRange, p.forMode(SQUAT))
        assertEquals(PUSHUP.defaultRange, p.forMode(PUSHUP))
        assertEquals(CalibrationProfile(), p.without(CURL))
    }
}
