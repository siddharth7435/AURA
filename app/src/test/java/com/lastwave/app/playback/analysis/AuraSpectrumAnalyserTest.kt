/*
 * Copyright (C) 2026 AURA Music Contributors
 *
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of AURA Music, a derivative work of LastWave.
 */

package com.lastwave.app.playback.analysis

import androidx.media3.common.C
import androidx.media3.common.Format
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Numerical tests for the bubble's spectrum analysis.
 *
 * These assert that real band energy lands in the real band: a 1 kHz tone must
 * light the mid band and nothing else. Without this, a broken FFT would still
 * produce plausible-looking motion in the visualiser, which is exactly the
 * failure mode the project rules forbid.
 */
class AuraSpectrumAnalyserTest {

    private val sampleRate = 44_100

    private val stereo16 = Format.Builder()
        .setSampleRate(sampleRate)
        .setChannelCount(2)
        .setPcmEncoding(C.ENCODING_PCM_16BIT)
        .build()

    @After
    fun tearDown() {
        AuraSpectrumAnalyser.isRequested = false
        AuraSpectrumAnalyser.reset()
    }

    /** Builds [frames] stereo frames of a sine and feeds them as one buffer. */
    private fun feedTone(
        frequency: Double,
        amplitude: Double = 0.5,
        frames: Int = 4096,
        format: Format = stereo16,
    ): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val value = (amplitude * Short.MAX_VALUE * sin(2.0 * PI * frequency * i / sampleRate))
                .roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
            buffer.putShort(value)
            buffer.putShort(value)
        }
        buffer.flip()
        AuraSpectrumAnalyser.analyze(
            buffer = buffer,
            format = format,
            presentationTimeUs = 0L,
            positionUs = { 0L },
            playbackSpeed = { 1f },
        )
        return buffer
    }

    private fun dominantBand(): Int {
        val spectrum = AuraSpectrumAnalyser.snapshot()
        val bands = floatArrayOf(
            spectrum.bass,
            spectrum.lowMid,
            spectrum.mid,
            spectrum.highMid,
            spectrum.treble,
        )
        var best = 0
        for (i in 1 until bands.size) if (bands[i] > bands[best]) best = i
        return best
    }

    @Test
    fun `bass tone lands in the bass band`() {
        AuraSpectrumAnalyser.isRequested = true
        feedTone(60.0)
        assertEquals(0, dominantBand())
        assertTrue("bass should be energetic", AuraSpectrumAnalyser.snapshot().bass > 0.3f)
    }

    @Test
    fun `one kilohertz tone lands in the mid band`() {
        AuraSpectrumAnalyser.isRequested = true
        feedTone(1_000.0)
        assertEquals(2, dominantBand())
        val spectrum = AuraSpectrumAnalyser.snapshot()
        assertTrue("mid should be energetic", spectrum.mid > 0.3f)
        assertTrue("bass must stay quiet", spectrum.bass < 0.2f)
    }

    @Test
    fun `ten kilohertz tone lands in the treble band`() {
        AuraSpectrumAnalyser.isRequested = true
        feedTone(10_000.0)
        assertEquals(4, dominantBand())
        assertTrue(AuraSpectrumAnalyser.snapshot().treble > 0.3f)
    }

    @Test
    fun `silence measures as silence, not as motion`() {
        AuraSpectrumAnalyser.isRequested = true
        feedTone(0.0, amplitude = 0.0)
        val spectrum = AuraSpectrumAnalyser.snapshot()
        assertEquals(0f, spectrum.bass, 0f)
        assertEquals(0f, spectrum.mid, 0f)
        assertEquals(0f, spectrum.treble, 0f)
        assertEquals(0f, spectrum.rms, 0f)
    }

    @Test
    fun `no analysis is performed while the visualiser is closed`() {
        AuraSpectrumAnalyser.isRequested = false
        feedTone(1_000.0)
        assertEquals(AuraSpectrum.SILENT, AuraSpectrumAnalyser.snapshot())
    }

    @Test
    fun `analysis never consumes the caller's buffer`() {
        AuraSpectrumAnalyser.isRequested = true
        val buffer = feedTone(1_000.0)
        // The sink retries the same ByteBuffer object until it is consumed, so
        // analysis must leave position/limit untouched.
        assertEquals(0, buffer.position())
        assertTrue(buffer.remaining() > 0)
    }

    @Test
    fun `float output is analysed the same way as 16-bit`() {
        AuraSpectrumAnalyser.isRequested = true
        val floatFormat = Format.Builder()
            .setSampleRate(sampleRate)
            .setChannelCount(2)
            .setPcmEncoding(C.ENCODING_PCM_FLOAT)
            .build()
        val frames = 4096
        val buffer = ByteBuffer.allocateDirect(frames * 8).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val value = (0.5 * sin(2.0 * PI * 1_000.0 * i / sampleRate)).toFloat()
            buffer.putFloat(value)
            buffer.putFloat(value)
        }
        buffer.flip()
        AuraSpectrumAnalyser.analyze(
            buffer = buffer,
            format = floatFormat,
            presentationTimeUs = 0L,
            positionUs = { 0L },
            playbackSpeed = { 1f },
        )
        assertEquals(2, dominantBand())
    }
}
