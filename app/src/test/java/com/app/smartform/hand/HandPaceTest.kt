package com.app.smartform.hand

import com.app.smartform.hand.HandPace.Need
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HandPaceTest {

    private val pace = HandPace()
    private var clockMs = 0L

    /** How many of the frames of [seconds] are searched, at [fps] frames per second. */
    private fun searched(seconds: Int, fps: Int = 30, gesture: Boolean = false): Int {
        val end = clockMs + seconds * 1000
        var count = 0
        while (clockMs < end) {
            if (pace.isDue(clockMs)) {
                count++
                if (gesture) pace.sawGesture(clockMs)
            }
            clockMs += 1000 / fps
        }
        return count
    }

    @Test
    fun withoutAnyUseForGestures_nothingIsSearched() {
        assertEquals(0, searched(5))
    }

    @Test
    fun duringASet_handsAreSearchedLeast() {
        pace.need = Need.WAITING
        val waiting = searched(10)
        pace.need = Need.IN_SET
        val inSet = searched(10)
        assertTrue("$waiting while waiting", waiting in 70..85)
        assertTrue("$inSet during a set", inSet in 35..42)
    }

    @Test
    fun gesture_isFollowedClosely_untilItIsGone() {
        for (need in listOf(Need.WAITING, Need.IN_SET)) {
            pace.need = need
            searched(2)
            val following = searched(2, gesture = true)
            assertTrue("$following in 2 s, $need", following in 26..31)
            searched(1)
            assertTrue("back to normal, $need", searched(2) < 18)
        }
    }

    @Test
    fun slowPhone_searchesNoFasterThanItsFramesArrive() {
        pace.need = Need.IN_SET
        assertTrue(searched(10, fps = 5) in 24..50)
    }
}
