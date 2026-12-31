package com.aura.music.playback

import com.aura.music.data.AuraSettings
import com.aura.music.domain.AudioAnalysis

data class EqProfile(
    val subbassDb: Float,
    val bassDb: Float,
    val trebleDb: Float,
)

/**
 * Adapts only the bass band from decoded playback energy. The enhanced preset's maximum
 * sub-bass and +10 dB treble remain under the user's control instead of being changed by
 * the analyser. The calculation is pure so it can be tested without an Android audio session.
 */
object BassIntelligence {
    fun profile(settings: AuraSettings, analysis: AudioAnalysis?): EqProfile {
        if (!settings.bassIntelligenceEnabled || analysis == null || !analysis.available) {
            return EqProfile(settings.subbassDb, settings.bassDb, settings.trebleDb)
        }
        val low = analysis.low.coerceIn(0f, 1f)
        val high = analysis.high.coerceIn(0f, 1f)
        val balance = low - high
        return EqProfile(
            subbassDb = settings.subbassDb,
            bassDb = (settings.bassDb + balance * 4f).coerceIn(-12f, 12f),
            trebleDb = settings.trebleDb,
        )
    }
}
