package com.aura.music

import com.aura.music.data.GeneratedLyrics
import com.aura.music.domain.ProviderId
import com.aura.music.domain.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeneratedLyricsTest {
    @Test fun `fallback is original labeled lyrics with playable timings`() {
        val track = Track(
            provider = ProviderId.LOCAL,
            providerId = "local-test",
            title = "Night Drive",
            artist = "AURA",
        )
        val lyrics = GeneratedLyrics.generate(track)
        assertTrue(lyrics.isGenerated)
        assertTrue(lyrics.source.contains("generated"))
        assertTrue(lyrics.source.contains("AI-generated"))
        assertTrue(lyrics.syncedLines.isNotEmpty())
        assertEquals(0L, lyrics.syncedLines.first().startMs)
        assertTrue(lyrics.plainText.orEmpty().contains("Night Drive"))
        assertEquals(
            lyrics.syncedLines.joinToString("\n") { it.text },
            lyrics.plainText,
        )
    }
}
