package com.app.smartform.update

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.io.IOException

private val Context.updateStore by preferencesDataStore(name = "update_store")

class UpdateStore(private val context: Context) {

    private val lastCheck = longPreferencesKey("last_check")
    private val putOff = stringPreferencesKey("put_off")
    private val putOffAt = longPreferencesKey("put_off_at")

    suspend fun load(): UpdateSchedule {
        val stored = context.updateStore.data.catch { emit(emptyPreferences()) }.first()
        return UpdateSchedule(stored[lastCheck] ?: 0, stored[putOff], stored[putOffAt] ?: 0)
    }

    suspend fun save(schedule: UpdateSchedule) {
        try {
            context.updateStore.edit {
                it[lastCheck] = schedule.lastCheckMs
                if (schedule.putOff == null) it.remove(putOff) else it[putOff] = schedule.putOff
                it[putOffAt] = schedule.putOffMs
            }
        } catch (_: IOException) {
            // Storage is full or broken. It will look again the next time the app opens.
        }
    }
}
