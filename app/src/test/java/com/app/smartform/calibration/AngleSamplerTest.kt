package com.app.smartform.calibration

import org.junit.Assert.assertEquals
import org.junit.Test

class AngleSamplerTest {

    private fun sampler(vararg angles: Double, stepMs: Long = 50L) = AngleSampler().apply {
        angles.forEachIndexed { i, a -> add(a, i * stepMs) }
    }

    @Test
    fun heldPose_readsTheMiddleValue() {
        assertEquals(AngleReading.Steady(171.0), sampler(170.0, 171.0, 172.0, 171.0, 170.5).read(200))
    }

    @Test
    fun oneWildFrame_isIgnored() {
        assertEquals(AngleReading.Steady(171.0), sampler(170.0, 171.0, 60.0, 172.0, 171.0).read(200))
    }

    @Test
    fun movingJoint_isNotSteady() {
        assertEquals(AngleReading.Moving, sampler(170.0, 155.0, 140.0, 125.0, 110.0, 95.0).read(250))
    }

    @Test
    fun missingOrOldAngles_areNotVisible() {
        assertEquals(AngleReading.NotVisible, AngleSampler().read(0))
        assertEquals(AngleReading.NotVisible, sampler(170.0, 170.0).read(50))
        assertEquals(AngleReading.NotVisible, sampler(170.0, 170.0, 170.0, 170.0).read(5_000))
    }

    @Test
    fun slowPhone_stillReads() {
        assertEquals(AngleReading.Steady(170.0), sampler(170.0, 171.0, 170.0, 169.0, 170.0, stepMs = 125).read(500))
    }

    @Test
    fun onlyTheLastMomentCounts() {
        val s = AngleSampler()
        for (i in 0..19) s.add(90.0, i * 50L)
        for (i in 20..35) s.add(170.0, i * 50L)
        assertEquals(AngleReading.Steady(170.0), s.read(35 * 50L))
    }
}
