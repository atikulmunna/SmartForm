package com.app.smartform.calibration

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import com.app.smartform.exercise.ExerciseMode
import com.app.smartform.reps.CalibrationProfile
import com.app.smartform.reps.RepThresholds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "calibration_store")

class CalibrationStore(private val context: Context) {

    val profileFlow: Flow<CalibrationProfile> =
        context.dataStore.data
            .catch { emit(emptyPreferences()) }
            .map { Calibrator.repair(it.readProfile()) }

    suspend fun saveProfile(profile: CalibrationProfile) {
        context.dataStore.edit { it.write(profile) }
    }
}

// Saved as "curl_down" and "curl_up", by where the hands or hips are. For a curl "down" is
// the straight end, for a squat or push-up it is the bent one.
private val ExerciseMode.downKey get() = doublePreferencesKey("${key}_down")
private val ExerciseMode.upKey get() = doublePreferencesKey("${key}_up")
private val ExerciseMode.straightKey get() = if (bendsUpwards) downKey else upKey
private val ExerciseMode.bentKey get() = if (bendsUpwards) upKey else downKey

internal fun Preferences.readProfile(): CalibrationProfile =
    ExerciseMode.entries.fold(CalibrationProfile()) { profile, mode ->
        val straight = this[mode.straightKey]
        val bent = this[mode.bentKey]
        if (straight == null || bent == null) profile else profile.with(mode, RepThresholds(straight, bent))
    }

internal fun MutablePreferences.write(profile: CalibrationProfile) {
    for (mode in ExerciseMode.entries) {
        val range = profile.forMode(mode)
        this[mode.straightKey] = range.straight
        this[mode.bentKey] = range.bent
    }
}
