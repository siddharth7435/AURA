package com.aura.music

import com.aura.music.playback.SpectrumAnalyzer
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpectrumAnalyzerTest {
    @Test fun `silence has zero measured energy`() {
        val result = SpectrumAnalyzer.analyzeWindow(FloatArray(1024), 44_100)
        assertEquals(0f, result.amplitude, 0.0001f)
        assertEquals(0f, result.low, 0.0001f)
        assertEquals(0f, result.mid, 0.0001f)
        assertEquals(0f, result.high, 0.0001f)
    }

    @Test fun `low tone contributes to low band`() {
        val samples = FloatArray(1024) { sin(2.0 * Math.PI * 100.0 * it / 44_100).toFloat() * 0.5f }
        val result = SpectrumAnalyzer.analyzeWindow(samples, 44_100)
        assertTrue(result.available)
        assertTrue(result.low > result.high)
        assertTrue(result.amplitude > 0.1f)
    }
}
