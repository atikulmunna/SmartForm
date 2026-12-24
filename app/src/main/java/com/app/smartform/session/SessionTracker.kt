package com.app.smartform.session

import com.app.smartform.reps.ExerciseMode
import com.app.smartform.reps.RepQuality
import com.app.smartform.reps.RepQualityEvaluator
import com.app.smartform.reps.RepThresholds

/**
 * Pure, Android-free accumulator for per-session rep quality. Owns everything the
 * summary needs (rep count, verdict tallies, running score, recent timeline) so the logic
 * can be unit-tested on the host JVM without a ViewModel, clock, or DataStore.
 */
class SessionTracker {

    private var scoreSum = 0

    var reps = 0; private set
    var good = 0; private set
    var shallow = 0; private set
    var fast = 0; private set
    var lastQuality: RepQuality? = null; private set

    private val _timeline = ArrayList<RepQuality>()
    val timeline: List<RepQuality> get() = _timeline

    val avgScore: Int get() = if (reps == 0) 0 else scoreSum / reps

    fun reset() {
        reps = 0
        scoreSum = 0
        good = 0
        shallow = 0
        fast = 0
        lastQuality = null
        _timeline.clear()
    }

    /** Scores a counted rep and adds it to the session. */
    fun addRep(mode: ExerciseMode, minAngle: Double, thresholds: RepThresholds, tempoMs: Long) {
        val q = RepQualityEvaluator.evaluate(mode, minAngle, thresholds, tempoMs)
        reps += 1
        lastQuality = q
        scoreSum += q.score
        when (q.verdict) {
            "GOOD", "EXCELLENT" -> good += 1
            "SHALLOW" -> shallow += 1
            "TOO FAST" -> fast += 1
            "TOO FAST + SHALLOW" -> {
                fast += 1
                shallow += 1
            }
        }

        _timeline.add(q)
        if (_timeline.size > 60) _timeline.removeAt(0)
    }

    fun snapshot(): SessionStats = SessionStats(
        reps = reps,
        avgScore = avgScore,
        good = good,
        shallow = shallow,
        fast = fast,
        repTimeline = _timeline.toList()
    )
}
