package com.app.smartform.calibration

import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.preferencesOf
import com.app.smartform.exercise.ExerciseMode.CURL
import com.app.smartform.exercise.ExerciseMode.PUSHUP
import com.app.smartform.exercise.ExerciseMode.SQUAT
import com.app.smartform.reps.CalibrationProfile
import com.app.smartform.reps.RepThresholds
import org.junit.Assert.assertEquals
import org.junit.Test

class CalibrationStoreTest {

    private fun key(name: String) = doublePreferencesKey(name)

    /** What 1.0 to 1.1.0 left on people's phones. It has to keep working after an update. */
    private val saved = preferencesOf(
        key("curl_down") to 152.0, key("curl_up") to 63.0,
        key("squat_down") to 98.0, key("squat_up") to 168.0,
        key("pushup_down") to 90.0, key("pushup_up") to 160.0
    )

    @Test
    fun calibrationFromOlderVersions_isRead() {
        val profile = saved.readProfile()
        assertEquals(RepThresholds(straight = 152.0, bent = 63.0), profile.forMode(CURL))
        assertEquals(RepThresholds(straight = 168.0, bent = 98.0), profile.forMode(SQUAT))
        assertEquals(RepThresholds(straight = 160.0, bent = 90.0), profile.forMode(PUSHUP))
    }

    @Test
    fun saving_writesTheSameNamesAsBefore() {
        val written = mutablePreferencesOf().apply { write(saved.readProfile()) }
        assertEquals(saved.asMap(), written.asMap())
    }

    @Test
    fun nothingSaved_meansTheDefaults() {
        assertEquals(CalibrationProfile(), emptyPreferences().readProfile())
    }
}
