package com.aura.music.playback

import com.aura.music.domain.AudioAnalysis
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.sqrt

/** Real-time, allocation-conscious radix-2 spectrum analysis of decoded PCM samples. */
class SpectrumAnalyzer {
    private val windowSize = 1024
    private val window = FloatArray(windowSize)
    private val real = FloatArray(windowSize)
    private val imaginary = FloatArray(windowSize)
    private var fill = 0
    private var sampleRate = 44_100
    private var lastAnalysisNs = 0L
    private var previousAmplitude = 0f
    private val _analysis = MutableStateFlow(AudioAnalysis())
    val analysis: StateFlow<AudioAnalysis> = _analysis.asStateFlow()

    fun configure(sampleRateHz: Int) {
        sampleRate = sampleRateHz.coerceAtLeast(8_000)
        reset()
    }

    fun addSample(sample: Float) {
        if (!sample.isFinite()) return
        window[fill++] = sample.coerceIn(-1f, 1f)
        if (fill < windowSize) return
        fill = 0
        val now = System.nanoTime()
        if (lastAnalysisNs != 0L && now - lastAnalysisNs < 50_000_000L) return
        lastAnalysisNs = now
        val result = analyzeWindow(window, sampleRate, previousAmplitude)
        previousAmplitude = result.amplitude
        _analysis.value = result
    }

    fun reset() {
        fill = 0
        lastAnalysisNs = 0L
        previousAmplitude = 0f
        _analysis.value = AudioAnalysis()
    }

    companion object {
        /** Pure function kept separate so synthetic tones can be tested without Android. */
        fun analyzeWindow(samples: FloatArray, sampleRateHz: Int, previousAmplitude: Float = 0f): AudioAnalysis {
            val size = samples.size
            if (size < 2 || size and (size - 1) != 0) throw IllegalArgumentException("FFT size must be a power of two")
            val real = FloatArray(size)
            val imaginary = FloatArray(size)
            var sumSquares = 0.0
            for (index in samples.indices) {
                val sample = samples[index].coerceIn(-1f, 1f)
                sumSquares += sample.toDouble() * sample.toDouble()
                val hann = 0.5f - 0.5f * kotlin.math.cos(2.0 * Math.PI * index / (size - 1)).toFloat()
                real[index] = sample * hann
            }
            fft(real, imaginary)
            val amplitude = sqrt(sumSquares / size).toFloat()
            val low = bandEnergy(real, imaginary, sampleRateHz, 30.0, 250.0)
            val mid = bandEnergy(real, imaginary, sampleRateHz, 250.0, 2_000.0)
            val high = bandEnergy(real, imaginary, sampleRateHz, 2_000.0, minOf(12_000.0, sampleRateHz / 2.0))
            val onset = (amplitude - previousAmplitude * 1.15f).coerceAtLeast(0f)
            val beat = if (amplitude > 0.04f) (onset * 2.5f).coerceIn(0f, 1f) else 0f
            return AudioAnalysis(
                available = true,
                low = low,
                mid = mid,
                high = high,
                amplitude = amplitude.coerceIn(0f, 1f),
                beat = beat,
                sampleRateHz = sampleRateHz,
            )
        }

        private fun bandEnergy(real: FloatArray, imaginary: FloatArray, sampleRate: Int, lowHz: Double, highHz: Double): Float {
            val nyquist = sampleRate / 2.0
            val upper = minOf(highHz, nyquist)
            if (upper <= lowHz) return 0f
            var energy = 0.0
            for (index in 1 until real.size / 2) {
                val frequency = index * sampleRate.toDouble() / real.size
                if (frequency < lowHz || frequency > upper) continue
                energy += real[index].toDouble() * real[index] + imaginary[index].toDouble() * imaginary[index]
            }
            return sqrt(energy / (real.size * real.size)).toFloat().coerceIn(0f, 1f)
        }

        private fun fft(real: FloatArray, imaginary: FloatArray) {
            val size = real.size
            var j = 0
            for (i in 1 until size) {
                var bit = size shr 1
                while (j and bit != 0) {
                    j = j xor bit
                    bit = bit shr 1
                }
                j = j xor bit
                if (i < j) {
                    val tempReal = real[i]
                    real[i] = real[j]
                    real[j] = tempReal
                    val tempImaginary = imaginary[i]
                    imaginary[i] = imaginary[j]
                    imaginary[j] = tempImaginary
                }
            }
            var length = 2
            while (length <= size) {
                val angle = -2.0 * Math.PI / length
                val baseReal = cos(angle).toFloat()
                val baseImaginary = sin(angle).toFloat()
                var start = 0
                while (start < size) {
                    var wr = 1f
                    var wi = 0f
                    for (offset in 0 until length / 2) {
                        val even = start + offset
                        val odd = even + length / 2
                        val tr = wr * real[odd] - wi * imaginary[odd]
                        val ti = wr * imaginary[odd] + wi * real[odd]
                        real[odd] = real[even] - tr
                        imaginary[odd] = imaginary[even] - ti
                        real[even] += tr
                        imaginary[even] += ti
                        val nextWr = wr * baseReal - wi * baseImaginary
                        wi = wr * baseImaginary + wi * baseReal
                        wr = nextWr
                    }
                    start += length
                }
                length = length shl 1
            }
        }

        private fun cos(value: Double) = kotlin.math.cos(value)
        private fun sin(value: Double) = kotlin.math.sin(value)
    }
}
