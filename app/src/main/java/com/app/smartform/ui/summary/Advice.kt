package com.app.smartform.ui.summary

import com.app.smartform.reps.ExerciseMode
import com.app.smartform.reps.RepQuality
import com.app.smartform.reps.RepRating
import com.app.smartform.ui.workout.CueTone

/** The one thing to take away from a set: a [title] in large print and a sentence or two. */
data class Advice(val title: String, val text: String, val tone: CueTone)

fun adviceFor(reps: List<RepQuality>, mode: ExerciseMode): Advice {
    val fast = reps.count { it.rating == RepRating.TOO_FAST }
    val shallow = reps.count { it.rating == RepRating.SHALLOW }
    if (fast + shallow == 0) {
        val perfect = reps.isNotEmpty() && reps.all { it.verdict == "EXCELLENT" }
        val what = if (reps.size == 1) "rep" else "set"
        return Advice(
            title = if (perfect) "Perfect $what" else "Good $what",
            text = "Deep and controlled${if (reps.size > 1) " all the way" else ""}. Next time, add a rep or two.",
            tone = CueTone.GOOD
        )
    }

    // Slowing down comes first, because a slower rep usually gets deeper by itself.
    val rushed = fast >= shallow
    strongReps(reps)?.let { strong ->
        return Advice(
            title = "Strong for $strong reps",
            text = "After that they got ${if (rushed) "faster" else "shallower"}. " +
                "Rest a little longer before your next set.",
            tone = CueTone.PLAIN
        )
    }
    val advice = if (rushed) {
        Advice(
            title = "Slow down",
            text = "${share(fast, reps.size, "was", "were")} too fast. Take about two seconds for each rep.",
            tone = CueTone.FIX
        )
    } else {
        val how = when (mode) {
            ExerciseMode.SQUAT -> "Sit lower"
            ExerciseMode.PUSHUP -> "Lower your chest"
            ExerciseMode.CURL -> "Curl up"
        }
        Advice(
            title = if (mode == ExerciseMode.CURL) "Curl higher" else "Go lower",
            text = "${share(shallow, reps.size)} stopped short. $how until the bar on the screen is full.",
            tone = CueTone.FIX
        )
    }
    val fewSlips = (fast + shallow) * 5 <= reps.size
    return if (fewSlips) advice.copy(title = "Nearly perfect", tone = CueTone.GOOD) else advice
}

/** How many good reps came before the form faded, or null if that isn't what happened. */
private fun strongReps(reps: List<RepQuality>): Int? {
    val strong = reps.indexOfFirst { it.rating != RepRating.GOOD }
    val rest = reps.drop(strong)
    val flawed = rest.count { it.rating != RepRating.GOOD }
    return strong.takeIf { it >= 4 && flawed >= 2 && flawed * 3 >= rest.size * 2 }
}

private fun share(count: Int, total: Int, one: String = "", many: String = ""): String = when {
    total == 1 -> "That rep $one"
    total == 2 && count == 2 -> "Both reps $many"
    count == total -> "All $total reps $many"
    else -> "$count of $total reps ${if (count == 1) one else many}"
}.trim()

/** "squats", or "squat" for one. */
fun exerciseNoun(mode: ExerciseMode, count: Int): String = when (mode) {
    ExerciseMode.SQUAT -> "squat"
    ExerciseMode.PUSHUP -> "push-up"
    ExerciseMode.CURL -> "curl"
} + if (count == 1) "" else "s"
