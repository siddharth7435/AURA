package com.aura.music

import com.aura.music.domain.LyricsProviderId
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsProviderInventoryTest {
    @Test fun `requested source inventory is present without LastWave`() {
        val labels = LyricsProviderId.values().map { it.label }
        val requested = listOf(
            "Auto", "Irc.red", "Apple Music", "BetterLyrics", "QQ/OO Karaoke",
            "Megalobiz", "Spotify", "Genius", "YouLyPlus", "NetEase", "LRCLIB",
            "LyricsPlus", "Unison", "YouTube Captions", "YouTube Music", "Kugou",
            "Syllable-Sync",
        )
        assertTrue(labels.containsAll(requested))
        assertFalse(labels.any { it.contains("LastWave", ignoreCase = true) })
    }

    @Test fun `only verified public sources are selectable`() {
        assertTrue(LyricsProviderId.AUTO.integrated)
        assertTrue(LyricsProviderId.LRCLIB.integrated)
        assertFalse(LyricsProviderId.GENIUS.integrated)
        assertFalse(LyricsProviderId.UNISON.integrated)
    }
}
