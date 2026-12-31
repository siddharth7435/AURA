package com.aura.music.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "aura_settings")

data class AuraSettings(
    val bassDb: Float = 0f,
    val trebleDb: Float = 0f,
    val visualiserEnabled: Boolean = true,
    // AURA deliberately does not apply automatic loudness normalisation.
    val automaticNormalisation: Boolean = false,
)

class SettingsRepository(context: Context) {
    private val appContext = context.applicationContext
    private val bassKey = floatPreferencesKey("bass_db")
    private val trebleKey = floatPreferencesKey("treble_db")
    private val visualiserKey = booleanPreferencesKey("visualiser_enabled")

    val settings: Flow<AuraSettings> = appContext.settingsDataStore.data.map { preferences ->
        AuraSettings(
            bassDb = preferences[bassKey] ?: 0f,
            trebleDb = preferences[trebleKey] ?: 0f,
            visualiserEnabled = preferences[visualiserKey] ?: true,
        )
    }

    suspend fun setEq(bassDb: Float, trebleDb: Float) {
        appContext.settingsDataStore.edit { preferences ->
            preferences[bassKey] = bassDb.coerceIn(-12f, 12f)
            preferences[trebleKey] = trebleDb.coerceIn(-12f, 12f)
        }
    }

    suspend fun setVisualiserEnabled(enabled: Boolean) {
        appContext.settingsDataStore.edit { it[visualiserKey] = enabled }
    }
}
