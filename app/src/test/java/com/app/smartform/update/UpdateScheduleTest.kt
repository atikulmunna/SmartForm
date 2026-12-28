package com.app.smartform.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateScheduleTest {

    private val hour = 60 * 60 * 1000L
    private val now = 1_800_000_000_000L

    @Test
    fun checksOnceADay() {
        assertTrue(UpdateSchedule().checkIsDue(now))
        assertFalse(UpdateSchedule(lastCheckMs = now - 23 * hour).checkIsDue(now))
        assertTrue(UpdateSchedule(lastCheckMs = now - 24 * hour).checkIsDue(now))
    }

    @Test
    fun later_meansAFewDays_andOnlyForThatVersion() {
        val schedule = UpdateSchedule(putOff = "2.1.0", putOffMs = now)
        assertFalse(schedule.mayOffer("2.1.0", now + 71 * hour))
        assertTrue(schedule.mayOffer("2.1.0", now + 72 * hour))
        assertTrue(schedule.mayOffer("2.1.1", now + hour))
    }

    @Test
    fun clockThatWasTurnedBack_doesNotStopTheChecks() {
        assertTrue(UpdateSchedule(lastCheckMs = now + 1000 * hour).checkIsDue(now))
        assertTrue(UpdateSchedule(putOff = "2.1.0", putOffMs = now + 1000 * hour).mayOffer("2.1.0", now))
    }
}
