package com.app.smartform.session

import com.app.smartform.pose.PostureFeedback
import org.junit.Assert.assertEquals
import org.junit.Test

class SteadyPostureTest {

    private val good = PostureFeedback("Good form", "ok", 95)
    private val leftHigh = PostureFeedback("Adjust form", "Left shoulder higher", 80)
    private val rightHigh = PostureFeedback("Adjust form", "Right shoulder higher", 80)

    @Test
    fun firstMessage_showsImmediately() {
        assertEquals(leftHigh, SteadyPosture().update(leftHigh, 0))
    }

    @Test
    fun briefChange_isNotShown() {
        val steady = SteadyPosture(holdMs = 400)
        steady.update(good, 0)
        assertEquals(good, steady.update(leftHigh, 100))
        assertEquals(good, steady.update(leftHigh, 400))
        assertEquals(good, steady.update(good, 450))
        // The clock starts again after an interruption.
        assertEquals(good, steady.update(leftHigh, 500))
        assertEquals(good, steady.update(leftHigh, 850))
    }

    @Test
    fun lastingChange_isShown() {
        val steady = SteadyPosture(holdMs = 400)
        steady.update(good, 0)
        steady.update(leftHigh, 100)
        assertEquals(leftHigh, steady.update(leftHigh, 500))
    }

    @Test
    fun flippingBetweenMessages_keepsTheCurrentOne() {
        val steady = SteadyPosture(holdMs = 400)
        steady.update(good, 0)
        for (i in 1..50) {
            assertEquals(good, steady.update(if (i % 2 == 0) leftHigh else rightHigh, i * 100L))
        }
    }

    @Test
    fun reset_forgetsTheOldMessage() {
        val steady = SteadyPosture()
        steady.update(good, 0)
        steady.reset()
        assertEquals(leftHigh, steady.update(leftHigh, 10))
    }
}
