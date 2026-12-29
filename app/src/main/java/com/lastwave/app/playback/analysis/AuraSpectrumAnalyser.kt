/*
 * Copyright (C) 2026 AURA Music Contributors
 *
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of AURA Music, a derivative work of LastWave.
 * AURA Music is free software: you can redistribute it and/or modify it under
 * the terms of the GNU General Public License as published by the Free Software
 * Foundation, version 3 of the License.
 */

package com.lastwave.app.playback.analysis

import androidx.media3.common.C
import androidx.media3.common.Format
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Post-decode spectrum analysis for the AURA music bubble.
 *
 * This is real measurement, not animation: samples come from the same decoded
 * PCM the DAC receives, are windowed, and go through a radix-2 FFT. Each band is
 * the RMS amplitude of its bins, mapped to 0..1 on a decibel scale.
 *
 * Design constraints:
 *  - Runs on the audio thread: no allocation in the steady state (the window,
 *    FFT scratch and tables are preallocated), no locks, no logging.
 *  - Publishes one immutable [AuraSpectrum] through a volatile field, so readers
 *    on the main thread never block the player.
 *  - Does nothing until [isRequested] is set, so a closed visualiser costs zero
 *    CPU.
 *  - Full sample rate, no decimation: treble up to ~16 kHz must stay visible, and
 *    a 1024-point FFT at ~25 Hz is negligible work.
 */
object AuraSpectrumAnalyser : PcmFrameAnalyzer, AuraAnalysisSource {

    private const val FFT_SIZE = 1024
    private const val HALF = FFT_SIZE / 2
    /** Target analysis cadence in media time. */
    private const val ANALYSIS_INTERVAL_MS = 40L
    /** Beat refractory window: below ~180 ms two kicks are one beat. */
    private const val BEAT_REFRACTORY_MS = 180L

    // Band edges in Hz. Split as requested: bass / low-mid / mid / high-mid / treble.
    private val BAND_EDGES = intArrayOf(20, 120, 400, 1_500, 5_000, 16_000)

    /**
     * Per-band gain applied before the dB mapping. Treble and high-mid carry far
     * less energy than bass in almost all music, so without this the bubble would
     * only ever move on kick drums.
     */
    private val BAND_GAIN = floatArrayOf(1.0f, 1.05f, 1.25f, 1.65f, 2.3f)

    /** dB window mapped onto 0..1. Below FLOOR is silent, above CEILING is full. */
    private const val DB_FLOOR = -78.0
    private const val DB_CEILING = -18.0

    private val window = FloatArray(FFT_SIZE)
    private val hann = FloatArray(FFT_SIZE)
    private val re = DoubleArray(FFT_SIZE)
    private val im = DoubleArray(FFT_SIZE)
    private val cosTable = DoubleArray(HALF)
    private val sinTable = DoubleArray(HALF)
    private val bitReverse = IntArray(FFT_SIZE)
    private val bandStart = IntArray(5)
    private val bandEnd = IntArray(5)

    /** Set by the visualiser bridge while the bubble is on screen. */
    @Volatile
    override var isRequested: Boolean = false

    @Volatile
    private var published: AuraSpectrum = AuraSpectrum.SILENT

    /** Latest measurement. Cheap, lock-free read for the main thread. */
    override fun snapshot(): AuraSpectrum = published

    // ---- mutable analysis state, audio thread only ----
    private var head = 0
    private var filled = 0
    private var bytesPerFrame = 0
    private var channelCount = 0
    private var sampleRateHz = 0

    private var lastAnalysisUs = Long.MIN_VALUE
    private var lastBeatUs = Long.MIN_VALUE
    private var bassAverage = 0.0

    private val smoothed = FloatArray(7) // bass, lowMid, mid, highMid, treble, rms, transient
    private var beatEnvelope = 0f
    private var lastRms = 0f

    private var bandsDirty = true

    init {
        // Periodic Hann window.
        for (i in 0 until FFT_SIZE) {
            hann[i] = (0.5 - 0.5 * cos(2.0 * PI * i / (FFT_SIZE - 1))).toFloat()
        }
        // Twiddles for the iterative radix-2 transform.
        for (i in 0 until HALF) {
            val angle = -2.0 * PI * i / FFT_SIZE
            cosTable[i] = cos(angle)
            sinTable[i] = sin(angle)
        }
        // Precomputed bit-reversal permutation.
        val bits = Integer.numberOfTrailingZeros(FFT_SIZE)
        for (i in 0 until FFT_SIZE) {
            bitReverse[i] = Integer.reverse(i) ushr (32 - bits)
        }
    }

    override fun analyze(
        buffer: ByteBuffer,
        format: Format?,
        presentationTimeUs: Long,
        positionUs: () -> Long,
        playbackSpeed: () -> Float,
        bufferDepthUs: () -> Long,
    ) {
        if (!isRequested || format == null || !buffer.hasRemaining()) return
        if (!configure(format)) return
        if (bandsDirty) rebuildBands()

        val encoding = format.pcmEncoding
        // A duplicate keeps the caller's position, limit and bytes untouched.
        val data = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)

        while (data.remaining() >= bytesPerFrame) {
            var mono = 0f
            if (encoding == C.ENCODING_PCM_FLOAT) {
                for (channel in 0 until channelCount) mono += data.float
                mono /= channelCount
            } else {
                for (channel in 0 until channelCount) mono += data.short / 32768f
                mono /= channelCount
            }
            push(mono)
        }

        val due = lastAnalysisUs == Long.MIN_VALUE ||
            presentationTimeUs - lastAnalysisUs >= ANALYSIS_INTERVAL_MS * 1_000L
        if (due && filled >= FFT_SIZE) {
            lastAnalysisUs = presentationTimeUs
            analyseWindow(presentationTimeUs)
        }
    }

    /** True when the format is one this analyser can read; also tracks changes. */
    private fun configure(format: Format): Boolean {
        val encoding = format.pcmEncoding
        if (encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT) return false
        val channels = format.channelCount
        val rate = format.sampleRate
        if (channels <= 0 || rate <= 0) return false

        val bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val frameBytes = channels * bytesPerSample
        if (format == lastFormat) return true

        lastFormat = format
        channelCount = channels
        sampleRateHz = rate
        bytesPerFrame = frameBytes
        bandsDirty = true
        resetWindow()
        return true
    }

    private var lastFormat: Format? = null

    private fun rebuildBands() {
        bandsDirty = false
        val nyquist = sampleRateHz / 2
        val binHz = sampleRateHz.toDouble() / FFT_SIZE
        for (band in 0 until 5) {
            val from = min(BAND_EDGES[band], nyquist - 1).coerceAtLeast(1)
            val to = min(BAND_EDGES[band + 1], nyquist - 1).coerceAtLeast(from + 1)
            bandStart[band] = (from / binHz).toInt().coerceIn(1, HALF - 1)
            bandEnd[band] = (to / binHz).toInt().coerceIn(bandStart[band] + 1, HALF)
        }
    }

    private fun push(sample: Float) {
        window[head] = sample
        head = (head + 1) % FFT_SIZE
        if (filled < FFT_SIZE) filled++
    }

    private fun analyseWindow(presentationTimeUs: Long) {
        // Unroll the ring into chronological order, windowed.
        val oldest = if (filled == FFT_SIZE) head else 0
        var rmsSum = 0.0
        for (i in 0 until FFT_SIZE) {
            val sample = window[(oldest + i) % FFT_SIZE]
            rmsSum += sample.toDouble() * sample
            val windowed = sample * hann[i]
            re[i] = windowed.toDouble()
            im[i] = 0.0
        }
        val rms = sqrt(rmsSum / FFT_SIZE).toFloat()

        fft()

        // Band energies from normalised bin amplitudes.
        val inverse = 1.0 / FFT_SIZE
        for (band in 0 until 5) {
            var sum = 0.0
            for (bin in bandStart[band] until bandEnd[band]) {
                val amplitude = sqrt(re[bin] * re[bin] + im[bin] * im[bin]) * inverse
                sum += amplitude * amplitude
            }
            val count = (bandEnd[band] - bandStart[band]).coerceAtLeast(1)
            val meanSquare = sum / count
            // Squaring once more sharpens the response so peaks read as peaks.
            val shaped = sqrt(meanSquare).toFloat() * BAND_GAIN[band]
            smoothBand(band, toUnit(shaped))
        }

        smoothBand(5, rms)

        // Bass onset: energy well above a slowly adapting floor.
        bassAverage = bassAverage * 0.92 + smoothed[0] * 0.08
        val refractoryElapsed = lastBeatUs == Long.MIN_VALUE ||
            presentationTimeUs - lastBeatUs >= BEAT_REFRACTORY_MS * 1_000L
        val threshold = max(bassAverage * 1.30 + 0.05, 0.12)
        if (refractoryElapsed && smoothed[0] > threshold) {
            lastBeatUs = presentationTimeUs
            beatEnvelope = 1f
        } else {
            beatEnvelope *= 0.80f
        }

        // Transient = rise in level since the previous window.
        val rise = (rms - lastRms) * 5.5f
        lastRms = rms
        val transient = (max(rise, 0f) + beatEnvelope * 0.35f).coerceIn(0f, 1f)
        smoothed[6] = smoothed[6] + (transient - smoothed[6]) * 0.5f

        published = AuraSpectrum(
            bass = smoothed[0],
            lowMid = smoothed[1],
            mid = smoothed[2],
            highMid = smoothed[3],
            treble = smoothed[4],
            rms = smoothed[5],
            beat = beatEnvelope.coerceIn(0f, 1f),
            transient = smoothed[6].coerceIn(0f, 1f),
        )
    }

    /** Asymmetric smoothing: jump up fast, fall back slowly. */
    private fun smoothBand(index: Int, target: Float) {
        val current = smoothed[index]
        val rate = if (target > current) 0.62f else 0.16f
        smoothed[index] = current + (target - current) * rate
    }

    /** Decibel mapping onto 0..1; anything below the floor reads as silence. */
    private fun toUnit(amplitude: Float): Float {
        if (amplitude <= 1e-6f) return 0f
        val db = 20.0 * (ln(amplitude.toDouble()) / ln(10.0))
        val unit = ((db - DB_FLOOR) / (DB_CEILING - DB_FLOOR)).toFloat()
        return unit.coerceIn(0f, 1f)
    }

    /** In-place iterative radix-2 FFT. */
    private fun fft() {
        for (i in 0 until FFT_SIZE) {
            val j = bitReverse[i]
            if (j > i) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var size = 2
        while (size <= FFT_SIZE) {
            val halfSize = size / 2
            val step = FFT_SIZE / size
            var start = 0
            while (start < FFT_SIZE) {
                var k = 0
                for (offset in 0 until halfSize) {
                    val wr = cosTable[k]
                    val wi = sinTable[k]
                    val evenIndex = start + offset
                    val oddIndex = evenIndex + halfSize
                    val oddRe = re[oddIndex]
                    val oddIm = im[oddIndex]
                    val tRe = oddRe * wr - oddIm * wi
                    val tIm = oddRe * wi + oddIm * wr
                    re[oddIndex] = re[evenIndex] - tRe
                    im[oddIndex] = im[evenIndex] - tIm
                    re[evenIndex] += tRe
                    im[evenIndex] += tIm
                    k += step
                }
                start += size
            }
            size *= 2
        }
    }

    private fun resetWindow() {
        head = 0
        filled = 0
        lastAnalysisUs = Long.MIN_VALUE
    }

    override fun flush() {
        resetWindow()
        beatEnvelope = 0f
        lastRms = 0f
        published = AuraSpectrum.SILENT
    }

    override fun reset() {
        flush()
        lastFormat = null
        bytesPerFrame = 0
        bandsDirty = true
        for (i in smoothed.indices) smoothed[i] = 0f
        bassAverage = 0.0
        lastBeatUs = Long.MIN_VALUE
    }
}

/**
 * One measurement frame. All values are 0..1 computed from real PCM.
 *
 * @param beat onset envelope: 1.0 on a detected bass onset, decaying after.
 * @param transient level-rise envelope, used for attack visuals.
 */
data class AuraSpectrum(
    val bass: Float,
    val lowMid: Float,
    val mid: Float,
    val highMid: Float,
    val treble: Float,
    val rms: Float,
    val beat: Float,
    val transient: Float,
) {
    companion object {
        val SILENT = AuraSpectrum(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
    }
}
