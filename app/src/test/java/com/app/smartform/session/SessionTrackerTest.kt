package com.app.smartform.session

import com.app.smartform.exercise.ExerciseMode
import com.app.smartform.reps.RepThresholds
import com.app.smartform.reps.Verdict
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionTrackerTest {

    private val t = RepThresholds(straight = 160.0, bent = 100.0)

    @Test
    fun freshTracker_isEmpty() {
        val s = SessionTracker()
        assertEquals(0, s.good)
        assertEquals(0, s.shallow)
        assertEquals(0, s.fast)
        assertEquals(0, s.timeline.size)
        assertEquals(0, s.avgScore)
    }

    @Test
    fun deepControlledRep_countsAsGood() {
        val s = SessionTracker()
        s.addRep(ExerciseMode.SQUAT, minAngle = 100.0, thresholds = t, tempoMs = 3000L) // full depth

        assertEquals(1, s.reps)
        assertEquals(1, s.good)
        assertEquals(Verdict.PERFECT, s.lastQuality?.verdict)
        assertEquals(1, s.timeline.size)
    }

    @Test
    fun shallowRep_countsAsShallow() {
        val s = SessionTracker()
        s.addRep(ExerciseMode.SQUAT, minAngle = 150.0, thresholds = t, tempoMs = 3000L) // (160-150)/60 = 16%
        assertEquals(1, s.shallow)
        assertEquals(Verdict.SHALLOW, s.lastQuality?.verdict)
    }

    @Test
    fun fastRep_countsAsFast() {
        val s = SessionTracker()
        s.addRep(ExerciseMode.SQUAT, minAngle = 100.0, thresholds = t, tempoMs = 500L) // below squat minimum tempo
        assertEquals(1, s.fast)
        assertEquals(Verdict.TOO_FAST, s.lastQuality?.verdict)
    }

    @Test
    fun avgScore_averagesAcrossReps() {
        val s = SessionTracker()
        s.addRep(ExerciseMode.SQUAT, minAngle = 100.0, thresholds = t, tempoMs = 3000L) // excellent -> 100
        s.addRep(ExerciseMode.SQUAT, minAngle = 145.0, thresholds = t, tempoMs = 3000L) // shallow 25% -> 25
        assertEquals((100 + 25) / 2, s.avgScore)
    }

    @Test
    fun timeline_keepsEveryRepOfALongSet() {
        val s = SessionTracker()
        s.addRep(ExerciseMode.SQUAT, minAngle = 150.0, thresholds = t, tempoMs = 3000L)
        repeat(99) { s.addRep(ExerciseMode.SQUAT, minAngle = 100.0, thresholds = t, tempoMs = 3000L) }
        assertEquals(100, s.timeline.size)
        assertEquals(Verdict.SHALLOW, s.timeline.first().verdict)
    }

    @Test
    fun aRepThatIsBothFastAndShallow_countsOnce() {
        val s = SessionTracker()
        s.addRep(ExerciseMode.SQUAT, minAngle = 130.0, thresholds = t, tempoMs = 500L)
        s.addRep(ExerciseMode.SQUAT, minAngle = 130.0, thresholds = t, tempoMs = 3000L)
        s.addRep(ExerciseMode.SQUAT, minAngle = 100.0, thresholds = t, tempoMs = 3000L)
        assertEquals(Verdict.TOO_FAST_AND_SHALLOW, s.timeline.first().verdict)
        assertEquals(listOf(1, 1, 1), listOf(s.good, s.shallow, s.fast))
        assertEquals(s.reps, s.good + s.shallow + s.fast)
    }

    @Test
    fun snapshot_reflectsTallies() {
        val s = SessionTracker()
        s.addRep(ExerciseMode.SQUAT, minAngle = 100.0, thresholds = t, tempoMs = 3000L) // good
        s.addRep(ExerciseMode.SQUAT, minAngle = 150.0, thresholds = t, tempoMs = 3000L) // shallow

        val snap = s.snapshot()
        assertEquals(2, snap.reps)
        assertEquals(1, snap.good)
        assertEquals(1, snap.shallow)
        assertEquals(0, snap.fast)
        assertEquals(2, snap.repTimeline.size)
    }

    @Test
    fun reset_clearsEverything() {
        val s = SessionTracker()
        s.addRep(ExerciseMode.SQUAT, minAngle = 100.0, thresholds = t, tempoMs = 3000L)
        s.reset()
        assertEquals(0, s.good)
        assertEquals(0, s.timeline.size)
        assertEquals(0, s.avgScore)
        assertEquals(null, s.lastQuality)
    }
}
