package com.aura.music.playback

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.playbackDataStore by preferencesDataStore(name = "aura_playback")

data class StoredPlayback(val trackKey: String?, val positionMs: Long, val queueKeys: List<String>)

class PlaybackStateStore(context: Context) {
    private val appContext = context.applicationContext
    private val trackKey = stringPreferencesKey("last_track_key")
    private val position = longPreferencesKey("last_position_ms")
    private val queue = stringPreferencesKey("queue_keys")

    suspend fun save(trackKeyValue: String?, positionMs: Long, queueKeys: List<String>) {
        appContext.playbackDataStore.edit { preferences ->
            preferences[trackKey] = trackKeyValue.orEmpty()
            preferences[position] = positionMs.coerceAtLeast(0)
            preferences[queue] = queueKeys.joinToString("\n")
        }
    }

    suspend fun load(): StoredPlayback {
        val preferences = appContext.playbackDataStore.data.first()
        return StoredPlayback(
            trackKey = preferences[trackKey]?.takeIf { it.isNotBlank() },
            positionMs = preferences[position] ?: 0L,
            queueKeys = preferences[queue].orEmpty().split('\n').filter { it.isNotBlank() },
        )
    }
}
