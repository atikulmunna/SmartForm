package com.app.smartform.guide

import com.app.smartform.gesture.Gesture
import com.app.smartform.reps.ExerciseMode
import kotlin.math.roundToInt

/**
 * One page of the "how to" card: a short looping animation, a title and a few tips.
 *
 * @param key    names the page's pictures in assets/guide, and remembers that it was seen.
 *               Changing it shows the page to everyone again.
 * @param target the gesture this page teaches, or null for an exercise.
 */
enum class Guide(
    val key: String,
    val title: String,
    val tips: List<String>,
    val picture: String,
    val motion: GuideMotion,
    val target: Gesture? = null
) {
    PINCH(
        key = "pinch",
        title = "Pinch and hold",
        tips = listOf("Starts your set, and pauses it", "Touch thumb and first finger", "Hold until the ring is full"),
        picture = "A hand touching thumb and first finger together",
        motion = GuideMotion(frames = 18, outMs = 500, holdMs = 1500, backMs = 350, restMs = 700, ringMs = 1000),
        target = Gesture.Pinch
    ),
    PALM(
        key = "palm",
        title = "Open palm and hold",
        tips = listOf("Changes exercise before a set", "Spread your fingers wide", "Hold until the ring is full"),
        picture = "An open hand with the fingers spread wide",
        motion = GuideMotion(frames = 18, outMs = 450, holdMs = 1300, backMs = 350, restMs = 700, ringMs = 750),
        target = Gesture.OpenPalm
    ),
    CURL(
        key = "curl",
        title = "Curl",
        tips = listOf("Keep your elbows by your sides", "Curl all the way up", "Lower slowly to straight arms"),
        picture = "A person curling two dumbbells",
        motion = GuideMotion(frames = 32, outMs = 900, holdMs = 250, backMs = 1300, restMs = 350)
    ),
    SQUAT(
        key = "squat",
        title = "Squat",
        tips = listOf("Feet shoulder-width apart", "Sit back until your thighs are level", "Stand tall to finish the rep"),
        picture = "A person doing a squat",
        motion = GuideMotion(frames = 32, outMs = 1070, holdMs = 250, backMs = 800, restMs = 450)
    ),
    PUSHUP(
        key = "pushup",
        title = "Push-up",
        tips = listOf("Turn side-on to your phone", "Keep one line from head to heels", "Lower your chest, then press up"),
        picture = "A person doing a push-up",
        motion = GuideMotion(frames = 32, outMs = 1000, holdMs = 150, backMs = 750, restMs = 400)
    );

    companion object {
        fun of(mode: ExerciseMode): Guide = when (mode) {
            ExerciseMode.CURL -> CURL
            ExerciseMode.SQUAT -> SQUAT
            ExerciseMode.PUSHUP -> PUSHUP
        }

        /** What to show by itself: the gestures once, and each exercise the first time it's chosen. */
        fun due(mode: ExerciseMode, seen: Set<Guide>, withHands: Boolean): List<Guide> =
            (gestures(withHands) + of(mode)).filter { it !in seen }

        /** What the help button shows: this exercise first, then the gestures. */
        fun help(mode: ExerciseMode, withHands: Boolean): List<Guide> =
            listOf(of(mode)) + gestures(withHands)

        /**
         * What counts as seen when the card is closed on page [index]: the pages up to there, and
         * the rest of the same subject. Closing the gestures doesn't skip an exercise that comes
         * after them, so that one still opens by itself.
         */
        fun seenWhenClosed(pages: List<Guide>, index: Int): List<Guide> {
            val aboutGestures = pages[index].target != null
            return pages.filterIndexed { i, page -> i <= index || (page.target != null) == aboutGestures }
        }

        private fun gestures(withHands: Boolean) = if (withHands) listOf(PINCH, PALM) else emptyList()
    }
}

/**
 * When each picture of a movement is shown. The pictures run from the start position to the end
 * position and already speed up and slow down, so they play at an even pace. The way back uses
 * the same pictures in reverse.
 *
 * @param ringMs for gestures: how long the ring takes to fill, as in the workout itself.
 */
data class GuideMotion(
    val frames: Int,
    val outMs: Int,
    val holdMs: Int,
    val backMs: Int,
    val restMs: Int,
    val ringMs: Int = 0
) {
    val loopMs: Int get() = outMs + holdMs + backMs + restMs

    fun frameAt(timeMs: Long): Int {
        val t = (timeMs % loopMs).toInt()
        val last = frames - 1
        val share = when {
            t < outMs -> t.toFloat() / outMs
            t < outMs + holdMs -> 1f
            t < outMs + holdMs + backMs -> 1f - (t - outMs - holdMs).toFloat() / backMs
            else -> 0f
        }
        return (share * last).roundToInt()
    }

    /** How full the ring is, from 0 to 1. Zero unless the gesture is being held. */
    fun ringAt(timeMs: Long): Float {
        val held = (timeMs % loopMs).toInt() - outMs
        return if (ringMs == 0 || held < 0 || held >= holdMs) 0f else (held.toFloat() / ringMs).coerceAtMost(1f)
    }

    /** How many times the ring has been full since the start. */
    fun timesDone(timeMs: Long): Int {
        if (ringMs == 0) return 0
        val loops = (timeMs / loopMs).toInt()
        return if (timeMs % loopMs >= outMs + ringMs) loops + 1 else loops
    }
}
