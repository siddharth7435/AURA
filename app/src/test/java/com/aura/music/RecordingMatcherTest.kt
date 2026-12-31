package com.aura.music

import com.aura.music.domain.ProviderId
import com.aura.music.domain.RecordingMatcher
import com.aura.music.domain.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingMatcherTest {
    private fun track(title: String, artist: String, duration: Long = 210_000, version: String? = null) = Track(
        provider = ProviderId.YOUTUBE_MUSIC,
        providerId = title.hashCode().toString(),
        title = title,
        artist = artist,
        album = "Album",
        durationMs = duration,
        recordingVersion = version,
    )

    @Test fun `title and artist are required`() {
        val wanted = track("Midnight", "AURA")
        assertNull(RecordingMatcher.score(wanted, track("Midnight", "Someone Else")))
        assertNull(RecordingMatcher.score(wanted, track("Other", "AURA")))
    }

    @Test fun `compatible recording receives a score`() {
        val wanted = track("Midnight", "AURA")
        val candidate = track("Midnight", "AURA")
        assertTrue((RecordingMatcher.score(wanted, candidate) ?: 0) >= 65)
        assertEquals(candidate, RecordingMatcher.bestMatch(wanted, listOf(candidate)))
    }

    @Test fun `version and duration conflicts are rejected`() {
        val wanted = track("Midnight (Live)", "AURA")
        assertNull(RecordingMatcher.score(wanted, track("Midnight", "AURA")))
        assertNull(RecordingMatcher.score(track("Midnight", "AURA"), track("Midnight", "AURA", duration = 300_000)))
    }
}
