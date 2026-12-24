package com.app.smartform.gesture

import android.graphics.Rect
import com.app.smartform.hand.HandFrame
import com.app.smartform.hand.HandPoint
import com.app.smartform.hand.OneHand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class GestureDetectorTest {

    /**
     * A flat hand. [size] is the wrist-to-knuckle length as a share of the picture: about 0.12
     * at arm's length and 0.027 from 3 m.
     */
    private fun hand(size: Float, up: Boolean = true, pinched: Boolean = false, spread: Float = 0.45f, score: Float = 0.95f): OneHand {
        val points = MutableList(21) { HandPoint(0.5f, 0.5f) }
        val dir = if (up) -1f else 1f
        fun put(i: Int, x: Float, y: Float) { points[i] = HandPoint(0.5f + x * size, 0.5f + dir * y * size) }
        put(9, 0f, 1f)
        put(8, spread * 1.5f, 1.8f)
        put(12, spread * 0.5f, 2f)
        put(16, -spread * 0.5f, 1.9f)
        put(20, -spread * 1.5f, 1.6f)
        if (pinched) put(4, spread * 1.5f + 0.1f, 1.75f) else put(4, 1.1f, 0.8f)
        return OneHand("Right", score, points)
    }

    private fun frame(vararg hands: OneHand) = HandFrame(480, 640, Rect(), 0, true, 0L, hands.toList())
    private fun detect(vararg hands: OneHand) = GestureDetector.detect(frame(*hands))

    @Test
    fun `both gestures work up close and from three metres`() {
        for (size in listOf(0.12f, 0.06f, 0.025f)) {
            assertEquals("palm at $size", Gesture.OpenPalm, detect(hand(size)))
            assertEquals("pinch at $size", Gesture.Pinch, detect(hand(size, pinched = true)))
        }
    }

    @Test
    fun `an open hand hanging down is not a palm`() {
        assertEquals(Gesture.None, detect(hand(0.12f, up = false)))
    }

    @Test
    fun `fingers held together are not a palm`() {
        assertEquals(Gesture.None, detect(hand(0.12f, spread = 0.2f)))
    }

    @Test
    fun `a speck in the distance is not a palm`() {
        assertEquals(Gesture.None, detect(hand(0.015f)))
    }

    @Test
    fun `the raised hand counts, even if the other one is seen more clearly`() {
        val raised = hand(0.05f, pinched = true, score = 0.80f)
        val hanging = hand(0.05f, up = false, score = 0.98f)
        assertEquals(Gesture.Pinch, detect(hanging, raised))
        assertSame(raised, GestureDetector.activeHand(frame(hanging, raised)))
    }

    @Test
    fun `no hands or unsure hands are nothing`() {
        assertEquals(Gesture.None, GestureDetector.detect(null))
        assertEquals(Gesture.None, detect())
        assertEquals(Gesture.None, detect(hand(0.12f, score = 0.4f)))
    }
}
