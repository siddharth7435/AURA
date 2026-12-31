package com.aura.music

import com.aura.music.data.AuraHttpClient
import com.aura.music.data.JioSaavnProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test

class JioSaavnProviderTest {
    private val provider = JioSaavnProvider(AuraHttpClient(OkHttpClient()))

    @Test fun `nested artist and duration metadata produce a track`() {
        val value = Json.parseToJsonElement(
            """
            {
              "id": "nested-song",
              "title": "Example Song",
              "subtitle": "",
              "image": "https://images.example/song.jpg",
              "more_info": {
                "music": "Nested Artist, Second Artist",
                "album": "Example Album",
                "duration": "162",
                "artistMap": {
                  "primary_artists": [{"name": "Nested Artist"}, {"name": "Second Artist"}]
                }
              }
            }
            """.trimIndent(),
        ).jsonObject

        val track = provider.parseTrack(value)!!
        assertEquals("Nested Artist, Second Artist", track.artist)
        assertEquals("Example Album", track.album)
        assertEquals(162_000L, track.durationMs)
        assertEquals("https://images.example/song.jpg", track.artworkUrl)
    }
}
