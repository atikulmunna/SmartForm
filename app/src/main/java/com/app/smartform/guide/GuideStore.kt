package com.app.smartform.guide

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.io.IOException

private val Context.guideStore by preferencesDataStore(name = "guide_store")

/** Remembers which guides have been closed, so each one opens by itself only once. */
class GuideStore(private val context: Context) {

    private val seen = stringSetPreferencesKey("seen")

    suspend fun load(): Set<Guide> {
        val keys = context.guideStore.data.catch { emit(emptyPreferences()) }.first()[seen].orEmpty()
        return Guide.entries.filterTo(mutableSetOf()) { it.key in keys }
    }

    suspend fun add(guides: Collection<Guide>) {
        try {
            context.guideStore.edit { p -> p[seen] = p[seen].orEmpty() + guides.map { it.key } }
        } catch (_: IOException) {
            // Storage is full or broken. The guide will simply show again next time.
        }
    }
}
