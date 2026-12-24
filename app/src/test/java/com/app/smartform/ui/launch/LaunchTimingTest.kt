package com.app.smartform.ui.launch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchTimingTest {

    @Test
    fun everythingIsDrawn_beforeTheLogoOpens() {
        for (part in LaunchTiming.drawing) assertTrue("${part.end}", part.end < LaunchTiming.OPEN)
        assertTrue("short enough to see every day", LaunchTiming.END <= 1500f)
    }

    @Test
    fun partsStartAtNothing_andEndComplete() {
        for (part in LaunchTiming.drawing) {
            assertEquals(0f, part.at(0f), 0f)
            assertEquals(1f, part.at(LaunchTiming.OPEN), 0f)
        }
        assertEquals(0f, easeOut(0f), 1e-4f)
        assertEquals(1f, easeOut(1f), 1e-4f)
        assertEquals(0f, overshoot(0f), 1e-4f)
        assertEquals(1f, overshoot(1f), 1e-4f)
    }

    @Test
    fun jointsAppear_whenTheirLineArrives() = with(LaunchTiming) {
        val pairs = listOf(shoulders to shoulderDots, arms to handDots, pelvis to hipDots, legs to footDots)
        for ((line, dot) in pairs) assertTrue(dot.start in line.start..line.end)
    }
}
