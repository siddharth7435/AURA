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
    val subbassDb: Float = 12f,
    val bassDb: Float = 0f,
    val trebleDb: Float = 10f,
    val visualiserEnabled: Boolean = true,
    // AURA deliberately does not apply automatic loudness normalisation.
    val automaticNormalisation: Boolean = false,
    val darkTheme: Boolean = true,
    val bassIntelligenceEnabled: Boolean = true,
)

class SettingsRepository(context: Context) {
    private val appContext = context.applicationContext
    private val subbassKey = floatPreferencesKey("subbass_db")
    private val bassKey = floatPreferencesKey("bass_db")
    private val trebleKey = floatPreferencesKey("treble_db")
    private val visualiserKey = booleanPreferencesKey("visualiser_enabled")
    private val darkThemeKey = booleanPreferencesKey("dark_theme")
    private val bassIntelligenceKey = booleanPreferencesKey("bass_intelligence_enabled")

    val settings: Flow<AuraSettings> = appContext.settingsDataStore.data.map { preferences ->
        AuraSettings(
            subbassDb = preferences[subbassKey] ?: 12f,
            bassDb = preferences[bassKey] ?: 0f,
            trebleDb = preferences[trebleKey] ?: 10f,
            visualiserEnabled = preferences[visualiserKey] ?: true,
            darkTheme = preferences[darkThemeKey] ?: true,
            bassIntelligenceEnabled = preferences[bassIntelligenceKey] ?: true,
        )
    }

    suspend fun setEq(subbassDb: Float, bassDb: Float, trebleDb: Float) {
        appContext.settingsDataStore.edit { preferences ->
            preferences[subbassKey] = subbassDb.coerceIn(-12f, 12f)
            preferences[bassKey] = bassDb.coerceIn(-12f, 12f)
            preferences[trebleKey] = trebleDb.coerceIn(-12f, 12f)
        }
    }

    /** Kept for callers of the original two-band API. */
    suspend fun setEq(bassDb: Float, trebleDb: Float) {
        setEq(subbassDb = bassDb, bassDb = bassDb, trebleDb = trebleDb)
    }

    suspend fun setVisualiserEnabled(enabled: Boolean) {
        appContext.settingsDataStore.edit { it[visualiserKey] = enabled }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        appContext.settingsDataStore.edit { it[darkThemeKey] = enabled }
    }

    suspend fun setBassIntelligenceEnabled(enabled: Boolean) {
        appContext.settingsDataStore.edit { it[bassIntelligenceKey] = enabled }
    }
}
