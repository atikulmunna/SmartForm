package com.app.smartform.ui.workout

import com.app.smartform.pose.FormIssue
import com.app.smartform.pose.PostureFeedback
import com.app.smartform.exercise.ExerciseMode
import com.app.smartform.reps.RepQuality
import com.app.smartform.reps.Verdict

enum class CueTone { PLAIN, GOOD, FIX }

/** The one line of coaching on screen. Short, because it is read from a few steps away. */
data class Cue(val text: String, val tone: CueTone)

/** What to say during a set: what to fix now, otherwise how the last rep went. */
fun cueDuringSet(posture: PostureFeedback, lastRep: RepQuality?, mode: ExerciseMode): Cue? {
    posture.issue?.let { return Cue(fixText(it), CueTone.FIX) }
    return when (lastRep?.verdict) {
        Verdict.PERFECT -> Cue("Perfect", CueTone.GOOD)
        Verdict.GOOD -> Cue("Good", CueTone.GOOD)
        // One thing at a time: a slower rep usually gets deeper by itself.
        Verdict.TOO_FAST, Verdict.TOO_FAST_AND_SHALLOW -> Cue("Slow down", CueTone.FIX)
        Verdict.SHALLOW -> Cue(mode.words.deeper, CueTone.FIX)
        null -> null
    }
}

/** How to start. [withHands] is false when gestures aren't available. */
fun startHint(posture: PostureFeedback, withHands: Boolean): String {
    val tooClose = posture.issue == FormIssue.OUT_OF_VIEW
    return when {
        tooClose && withHands -> "Step back, then pinch to start"
        tooClose -> "Tap start, then step back"
        withHands -> "Pinch or tap to start"
        else -> "Tap to start"
    }
}

/** Smaller print under [startHint], or null if there is nothing to add. */
fun startNote(mode: ExerciseMode, withHands: Boolean): String? = listOfNotNull(
    mode.words.startNote,
    "Hand gestures aren't available right now.".takeIf { !withHands }
).joinToString("\n").ifEmpty { null }

private fun fixText(issue: FormIssue): String = when (issue) {
    FormIssue.OUT_OF_VIEW -> "Step back into view"
    FormIssue.SHOULDERS_UNEVEN -> "Level your shoulders"
    FormIssue.HIPS_UNEVEN -> "Level your hips"
    FormIssue.SWINGING -> "Keep your back still"
    FormIssue.NOT_IN_PUSHUP_POSITION -> "Get into push-up position"
    FormIssue.LEGS_NOT_STRETCHED -> "Stretch your legs back"
}
