package com.aura.music

import com.aura.music.domain.ProviderId
import com.aura.music.domain.RecommendationEngine
import com.aura.music.domain.Track
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class RecommendationEngineTest {
    private fun track(id: String, artist: String) = Track(ProviderId.LOCAL, id, id, artist, durationMs = 100_000)

    @Test fun `recommendations use listening affinity and exclude history`() {
        val heard = track("heard", "AURA")
        val candidate = track("candidate", "AURA")
        val other = track("other", "Someone Else")
        val result = RecommendationEngine().recommend(
            history = listOf(heard),
            favourites = emptyList(),
            candidates = listOf(other, candidate, heard),
            day = LocalDate.of(2026, 1, 1),
        )
        assertEquals(candidate, result.first())
        assertEquals(1, result.size)
    }
}
