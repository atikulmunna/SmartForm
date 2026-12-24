package com.app.smartform.ui.summary

import com.app.smartform.reps.ExerciseMode
import com.app.smartform.reps.RepQualityEvaluator
import com.app.smartform.reps.RepThresholds
import com.app.smartform.ui.workout.CueTone
import org.junit.Assert.assertEquals
import org.junit.Test

class AdviceTest {

    private val thresholds = RepThresholds(downThresh = 100.0, upThresh = 160.0)

    /** One letter per rep: p perfect, g good, s shallow, f too fast, b both. */
    private fun set(letters: String) = letters.map { c ->
        val angle = when (c) { 'g' -> 104.0; 's', 'b' -> 120.0; else -> 100.0 }
        RepQualityEvaluator.evaluate(ExerciseMode.SQUAT, angle, thresholds, if (c in "fb") 500L else 2000L)
    }

    private fun advice(letters: String, mode: ExerciseMode = ExerciseMode.SQUAT) = adviceFor(set(letters), mode)

    @Test
    fun goodSets_getPraise() {
        assertEquals(
            Advice("Perfect set", "Deep and controlled all the way. Next time, add a rep or two.", CueTone.GOOD),
            advice("pppp")
        )
        assertEquals("Good set", advice("ppgp").title)
        assertEquals("Perfect rep", advice("p").title)
        assertEquals("Deep and controlled. Next time, add a rep or two.", advice("p").text)
    }

    @Test
    fun namesTheMostCommonProblem() {
        assertEquals("Go lower", advice("sspfpp").title)
        assertEquals("Slow down", advice("ffpspp").title)
    }

    @Test
    fun speedComesFirst_whenBothAreEquallyCommon() {
        assertEquals("Slow down", advice("fpsp").title)
        assertEquals("Slow down", advice("bpp").title)
    }

    @Test
    fun countsReadLikeASentence() {
        assertEquals("2 of 6 reps were too fast. Take about two seconds for each rep.", advice("fpfppp").text)
        assertEquals("1 of 4 reps was too fast. Take about two seconds for each rep.", advice("pfpp").text)
        assertEquals("All 3 reps were too fast. Take about two seconds for each rep.", advice("fff").text)
        assertEquals("That rep was too fast. Take about two seconds for each rep.", advice("f").text)
        assertEquals("That rep stopped short. Sit lower until the bar on the screen is full.", advice("s").text)
        assertEquals("Both reps stopped short. Sit lower until the bar on the screen is full.", advice("ss").text)
    }

    @Test
    fun depthAdviceFitsTheExercise() {
        assertEquals("Curl higher", advice("sp", ExerciseMode.CURL).title)
        assertEquals(
            "1 of 2 reps stopped short. Curl up until the bar on the screen is full.",
            advice("sp", ExerciseMode.CURL).text
        )
        assertEquals(
            "1 of 2 reps stopped short. Lower your chest until the bar on the screen is full.",
            advice("sp", ExerciseMode.PUSHUP).text
        )
    }

    @Test
    fun noticesWhenTheFormFades() {
        assertEquals(
            Advice(
                "Strong for 8 reps",
                "After that they got shallower. Rest a little longer before your next set.",
                CueTone.PLAIN
            ),
            advice("ppppppppsspss")
        )
        assertEquals(
            "After that they got faster. Rest a little longer before your next set.",
            advice("ppppffff").text
        )
    }

    @Test
    fun aFewSlips_areNotFading() {
        assertEquals("recovered", "Go lower", advice("ppppsspp").title)
        assertEquals("early", "Go lower", advice("ppsss").title)
    }

    @Test
    fun oneSlipInALongSet_isStillPraised() {
        assertEquals(
            Advice(
                "Nearly perfect",
                "1 of 8 reps stopped short. Sit lower until the bar on the screen is full.",
                CueTone.GOOD
            ),
            advice("ppppppps")
        )
        assertEquals("1 of 5", "Nearly perfect", advice("fpppp").title)
        assertEquals("1 of 4", "Slow down", advice("fppp").title)
    }

    @Test
    fun nouns() {
        assertEquals("1 squat", "1 ${exerciseNoun(ExerciseMode.SQUAT, 1)}")
        assertEquals("12 push-ups", "12 ${exerciseNoun(ExerciseMode.PUSHUP, 12)}")
        assertEquals("0 curls", "0 ${exerciseNoun(ExerciseMode.CURL, 0)}")
    }
}
