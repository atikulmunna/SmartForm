package com.app.smartform.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.io.IOException

/** What can be switched on and off in Options. */
data class Settings(val bodyLines: Boolean = true, val sounds: Boolean = true, val updateChecks: Boolean = true)

private val Context.settingsStore by preferencesDataStore(name = "settings_store")

class SettingsStore(private val context: Context) {

    private val bodyLines = booleanPreferencesKey("body_lines")
    private val sounds = booleanPreferencesKey("sounds")
    private val updateChecks = booleanPreferencesKey("update_checks")

    suspend fun load(): Settings {
        val stored = context.settingsStore.data.catch { emit(emptyPreferences()) }.first()
        val default = Settings()
        return Settings(
            bodyLines = stored[bodyLines] ?: default.bodyLines,
            sounds = stored[sounds] ?: default.sounds,
            updateChecks = stored[updateChecks] ?: default.updateChecks
        )
    }

    suspend fun save(settings: Settings) {
        try {
            context.settingsStore.edit {
                it[bodyLines] = settings.bodyLines
                it[sounds] = settings.sounds
                it[updateChecks] = settings.updateChecks
            }
        } catch (_: IOException) {
            // Storage is full or broken. The choice still holds until the app is closed.
        }
    }
}
