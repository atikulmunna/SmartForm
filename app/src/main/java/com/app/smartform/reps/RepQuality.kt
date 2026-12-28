package com.app.smartform.reps

import com.app.smartform.exercise.ExerciseMode

/** What a rep counts as. Always exactly one, so the totals add up to the number of reps. */
enum class RepRating { GOOD, SHALLOW, TOO_FAST }

/** How a rep went, in more detail than its [rating]. */
enum class Verdict(val rating: RepRating) {
    PERFECT(RepRating.GOOD),
    GOOD(RepRating.GOOD),
    SHALLOW(RepRating.SHALLOW),
    TOO_FAST(RepRating.TOO_FAST),

    /** Counts as too fast: a slower rep usually gets deeper by itself. */
    TOO_FAST_AND_SHALLOW(RepRating.TOO_FAST)
}

data class RepQuality(
    val depthPct: Int,          // 0..100 (how deep the rep went)
    val tempoMs: Long,          // time under tension: the bent part of the rep, without rest
    val score: Int,             // 0..100
    val verdict: Verdict
) {
    val rating: RepRating get() = verdict.rating
}

object RepQualityEvaluator {

    /** @param minAngle the most bent point of the rep. */
    fun evaluate(mode: ExerciseMode, minAngle: Double, thresholds: RepThresholds, tempoMs: Long): RepQuality {
        val depthPct = (thresholds.depthOf(minAngle) * 100.0).coerceIn(0.0, 100.0).toInt()

        // Reps count from about half depth (see RepCounter), so anything clearly short of the
        // target is flagged. The small allowance covers measurement error.
        val deepEnough = depthPct >= DEEP_ENOUGH_PCT
        val tooFast = tempoMs < mode.minTempoMs

        val verdict = when {
            tooFast && !deepEnough -> Verdict.TOO_FAST_AND_SHALLOW
            tooFast -> Verdict.TOO_FAST
            !deepEnough -> Verdict.SHALLOW
            depthPct == 100 -> Verdict.PERFECT
            else -> Verdict.GOOD
        }
        // A strong penalty, so fast reps don't look perfect, and a small bonus for deep ones.
        val score = depthPct - (if (tooFast) 60 else 0) + (if (deepEnough) 5 else 0)
        return RepQuality(depthPct, tempoMs, score.coerceIn(0, 100), verdict)
    }

    private const val DEEP_ENOUGH_PCT = 90
}
