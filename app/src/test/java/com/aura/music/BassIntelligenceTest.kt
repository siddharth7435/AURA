package com.aura.music

import com.aura.music.data.AuraSettings
import com.aura.music.domain.AudioAnalysis
import com.aura.music.playback.BassIntelligence
import org.junit.Assert.assertEquals
import org.junit.Test

class BassIntelligenceTest {
    @Test fun `requested defaults preserve maximum subbass and ten db treble`() {
        val profile = BassIntelligence.profile(AuraSettings(), null)
        assertEquals(12f, profile.subbassDb, 0.001f)
        assertEquals(0f, profile.bassDb, 0.001f)
        assertEquals(10f, profile.trebleDb, 0.001f)
    }

    @Test fun `decoded energy adapts bass and treble without changing subbass`() {
        val settings = AuraSettings(
            subbassDb = 12f,
            bassDb = 0f,
            trebleDb = 10f,
            bassIntelligenceEnabled = true,
        )
        val analysis = AudioAnalysis(available = true, low = 0.8f, high = 0.2f)
        val profile = BassIntelligence.profile(settings, analysis)
        assertEquals(12f, profile.subbassDb, 0.001f)
        assertEquals(2.4f, profile.bassDb, 0.001f)
        assertEquals(8.8f, profile.trebleDb, 0.001f)
    }

    @Test fun `disabled intelligence preserves user eq`() {
        val settings = AuraSettings(
            subbassDb = 8f,
            bassDb = -2f,
            trebleDb = 4f,
            bassIntelligenceEnabled = false,
        )
        val profile = BassIntelligence.profile(
            settings,
            AudioAnalysis(available = true, low = 1f, high = 0f),
        )
        assertEquals(8f, profile.subbassDb, 0.001f)
        assertEquals(-2f, profile.bassDb, 0.001f)
        assertEquals(4f, profile.trebleDb, 0.001f)
    }
}
