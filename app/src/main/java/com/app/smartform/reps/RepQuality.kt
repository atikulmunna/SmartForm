package com.app.smartform.reps

data class RepQuality(
    val depthPct: Int,          // 0..100 (how deep the rep went)
    val tempoMs: Long,          // time under tension: the bent part of the rep, without rest
    val score: Int,             // 0..100
    val verdict: String,        // "GOOD", "SHALLOW", "TOO FAST", etc.
    val tips: String            // short guidance
)

object RepQualityEvaluator {

    fun evaluate(
        mode: ExerciseMode,
        repAngleMin: Double?,
        thresholds: RepThresholds,
        tempoMs: Long
    ): RepQuality {

        // The most bent point of the rep, as a share of the target depth.
        val depthPct = if (repAngleMin == null) {
            0
        } else {
            (thresholds.depthOf(repAngleMin) * 100.0).coerceIn(0.0, 100.0).toInt()
        }

        // Shortest controlled rep. The time covers bending past a quarter of the target depth
        // and back (see RepCounter), about two thirds of what a stopwatch would show, so
        // these limits match full reps of roughly 1.6s, 1.4s, and 1.1s.
        val minTempoMs = when (mode) {
            ExerciseMode.SQUAT -> 1100L
            ExerciseMode.PUSHUP -> 900L
            ExerciseMode.CURL -> 700L
        }

        val hasTempo = tempoMs > 0L
        val tooFast = hasTempo && tempoMs < minTempoMs
        val okTempo = !hasTempo || !tooFast

        // Reps count from about half depth (see RepCounter), so anything clearly short of the
        // target is flagged. The small allowance covers measurement error.
        val deepEnough = depthPct >= 90
        val excellentDepth = depthPct >= 100

        val score = buildScore(depthPct = depthPct, okTempo = okTempo, tooFast = tooFast)

        val verdict = when {
            repAngleMin == null -> "NO DATA"
            tooFast && !deepEnough -> "TOO FAST + SHALLOW"
            tooFast -> "TOO FAST"
            !deepEnough -> "SHALLOW"
            excellentDepth && okTempo -> "EXCELLENT"
            deepEnough && okTempo -> "GOOD"
            else -> "GOOD"
        }

        val tips = when (verdict) {
            "NO DATA" -> "Keep more joints in frame."
            "TOO FAST + SHALLOW" -> "You're going too fast — slow down and go deeper."
            "TOO FAST" -> "You're going too fast — slow the tempo."
            "SHALLOW" -> "Go deeper for a full rep."
            "EXCELLENT" -> "Perfect rep — keep it controlled."
            else -> "Nice rep — keep it controlled."
        }

        return RepQuality(
            depthPct = depthPct,
            tempoMs = tempoMs,
            score = score,
            verdict = verdict,
            tips = tips
        )
    }

    private fun buildScore(depthPct: Int, okTempo: Boolean, tooFast: Boolean): Int {
        var s = depthPct

        // Strong penalty so fast reps don't look "perfect"
        if (!okTempo) s -= 45
        if (tooFast) s -= 15

        // Small bonus for very deep reps (won't override tempo penalties)
        if (depthPct >= 90) s += 5

        return s.coerceIn(0, 100)
    }
}