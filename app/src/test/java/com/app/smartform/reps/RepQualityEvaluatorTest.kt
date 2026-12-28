package com.app.smartform.reps

import com.app.smartform.exercise.ExerciseMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RepQualityEvaluatorTest {

    private val t = RepThresholds(straight = 160.0, bent = 100.0)

    private fun eval(min: Double, tempoMs: Long, mode: ExerciseMode = ExerciseMode.SQUAT) =
        RepQualityEvaluator.evaluate(mode, min, t, tempoMs)

    @Test
    fun fullDepth_goodTempo_isExcellent() {
        val q = eval(min = 100.0, tempoMs = 3000L) // depth = 100%
        assertEquals(100, q.depthPct)
        assertEquals(Verdict.PERFECT, q.verdict)
        assertEquals(100, q.score)
    }

    @Test
    fun nearlyFullDepth_goodTempo_isGood() {
        val q = eval(min = 104.5, tempoMs = 3000L) // (160-104.5)/60 = 92%
        assertEquals(92, q.depthPct)
        assertEquals(Verdict.GOOD, q.verdict)
    }

    @Test
    fun mediumDepth_goodTempo_isShallow_withALowerScore() {
        val q = eval(min = 115.0, tempoMs = 3000L) // (160-115)/60 = 75%
        assertEquals(75, q.depthPct)
        assertEquals(Verdict.SHALLOW, q.verdict)
        assertEquals(75, q.score)
    }

    @Test
    fun lowDepth_goodTempo_isShallow() {
        val q = eval(min = 145.0, tempoMs = 3000L) // (160-145)/60 = 25%
        assertEquals(25, q.depthPct)
        assertEquals(Verdict.SHALLOW, q.verdict)
    }

    @Test
    fun fullDepth_fastTempo_isTooFast() {
        val q = eval(min = 100.0, tempoMs = 500L) // deep but faster than 1100ms
        assertEquals(Verdict.TOO_FAST, q.verdict)
        assertTrue("fast reps must be penalised", q.score < 60)
    }

    @Test
    fun lowDepth_fastTempo_isTooFastAndShallow() {
        val q = eval(min = 145.0, tempoMs = 500L)
        assertEquals(Verdict.TOO_FAST_AND_SHALLOW, q.verdict)
    }

    @Test
    fun tempoExactlyAtMinimum_isNotTooFast() {
        // SQUAT minimum tempo is 1100ms; exactly 1100 is allowed.
        assertEquals(Verdict.PERFECT, eval(min = 100.0, tempoMs = 1100L).verdict)
        assertEquals(Verdict.TOO_FAST, eval(min = 100.0, tempoMs = 1099L).verdict)
    }

    @Test
    fun perModeTempoThreshold_curlIsMoreLenient() {
        // 800ms is TOO FAST for a squat but fine for a curl.
        val squat = RepQualityEvaluator.evaluate(ExerciseMode.SQUAT, 100.0, t, 800L)
        val curl = RepQualityEvaluator.evaluate(ExerciseMode.CURL, 100.0, t, 800L)
        assertEquals(Verdict.TOO_FAST, squat.verdict)
        assertEquals(Verdict.PERFECT, curl.verdict)
    }

    @Test
    fun curlDepth_isGradedInItsOwnRange() {
        val curl = RepThresholds(straight = 150.0, bent = 70.0)
        // Full flex to the up target -> 100%
        assertEquals(100, RepQualityEvaluator.evaluate(ExerciseMode.CURL, 70.0, curl, 3000L).depthPct)
        // Halfway (110°) -> (150-110)/80 = 50%
        assertEquals(50, RepQualityEvaluator.evaluate(ExerciseMode.CURL, 110.0, curl, 3000L).depthPct)
        // Barely moved (still extended) -> 0%
        assertEquals(0, RepQualityEvaluator.evaluate(ExerciseMode.CURL, 150.0, curl, 3000L).depthPct)
    }

    @Test
    fun scoreIsAlwaysClamped() {
        val worst = eval(min = 160.0, tempoMs = 100L) // 0% depth + fast
        assertTrue(worst.score in 0..100)
    }
}
