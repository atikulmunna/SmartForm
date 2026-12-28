package com.app.smartform.gesture

import com.app.smartform.gesture.GestureHold.Action
import org.junit.Assert.assertEquals
import org.junit.Test

class GestureHoldTest {

    private val hold = GestureHold()
    private var clockMs = 1_000L

    /** Shows [gesture] for [ms], at 20 frames per second, and returns what it triggered. */
    private fun show(gesture: Gesture, ms: Long): List<Action> {
        val end = clockMs + ms
        val actions = mutableListOf<Action>()
        while (clockMs < end) {
            hold.update(gesture, clockMs)?.let { actions += it }
            clockMs += 50
        }
        return actions
    }

    @Test
    fun heldGestures_triggerOnce() {
        assertEquals(listOf(Action.PINCH), show(Gesture.Pinch, 1_500))
        show(Gesture.None, 2_000)
        assertEquals(listOf(Action.PALM), show(Gesture.OpenPalm, 1_500))
    }

    @Test
    fun briefGestures_doNothing() {
        assertEquals(emptyList<Action>(), show(Gesture.Pinch, 900))
        show(Gesture.None, 100)
        assertEquals(emptyList<Action>(), show(Gesture.OpenPalm, 700))
    }

    @Test
    fun interruptedHold_startsAgain() {
        for (interruption in listOf(Gesture.None, Gesture.OpenPalm)) {
            assertEquals(emptyList<Action>(), show(Gesture.Pinch, 800))
            assertEquals(emptyList<Action>(), show(interruption, 50))
            assertEquals(emptyList<Action>(), show(Gesture.Pinch, 800))
            show(Gesture.None, 100)
        }
    }

    @Test
    fun openingTheHandAfterAPinch_doesNotAlsoCountAsAPalm() {
        assertEquals(listOf(Action.PINCH), show(Gesture.Pinch, 1_050))
        assertEquals(emptyList<Action>(), show(Gesture.OpenPalm, 1_000))
    }

    @Test
    fun progress_fillsWhileHeld_andEmptiesAfterwards() {
        hold.update(Gesture.Pinch, 1_000)
        assertEquals(0f, hold.progress(1_000), 0f)
        hold.update(Gesture.Pinch, 1_500)
        assertEquals(0.5f, hold.progress(1_500), 0.01f)
        assertEquals(Action.PINCH, hold.update(Gesture.Pinch, 2_000))
        assertEquals("done", 0f, hold.progress(2_000), 0f)

        clockMs = 5_000
        show(Gesture.OpenPalm, 400)
        hold.update(Gesture.None, clockMs)
        assertEquals("let go", 0f, hold.progress(clockMs), 0f)
    }

    @Test
    fun handThatWasNotSeenForAWhile_startsAgain() {
        hold.update(Gesture.Pinch, 1_000)
        assertEquals("a glance now and then is enough", null, hold.update(Gesture.Pinch, 1_500))
        assertEquals("seen again after a gap", null, hold.update(Gesture.Pinch, 2_500))
        assertEquals(null, hold.update(Gesture.Pinch, 3_000))
        assertEquals(Action.PINCH, hold.update(Gesture.Pinch, 3_500))
    }

    @Test
    fun tappingHand_isNotAPinch() {
        // The hand looks like a pinch before, while and after it taps Start.
        assertEquals(emptyList<Action>(), show(Gesture.Pinch, 900))
        hold.touched(clockMs)
        assertEquals(emptyList<Action>(), show(Gesture.Pinch, 1_500))

        // A real pinch afterwards still works.
        show(Gesture.None, 200)
        assertEquals(listOf(Action.PINCH), show(Gesture.Pinch, 1_500))
    }
}
