package com.aura.music.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Pass-through PCM processor: it observes audio without changing the samples sent to the output. */
@OptIn(UnstableApi::class)
class AuraAnalysisAudioProcessor(private val analyzer: SpectrumAnalyzer) : BaseAudioProcessor() {
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding !in supportedEncodings) return AudioProcessor.AudioFormat.NOT_SET
        analyzer.configure(inputAudioFormat.sampleRate)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val byteCount = inputBuffer.remaining()
        if (byteCount == 0) return
        val source = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val start = source.position()
        val frameSize = inputAudioFormat.bytesPerFrame
        val frames = source.remaining() / frameSize
        repeat(frames) {
            val sample = when (inputAudioFormat.encoding) {
                C.ENCODING_PCM_16BIT -> source.short.toFloat() / 32_768f
                C.ENCODING_PCM_24BIT -> readPcm24(source) / 8_388_608f
                C.ENCODING_PCM_32BIT -> source.int.toFloat() / 2_147_483_648f
                C.ENCODING_PCM_FLOAT -> source.float
                else -> 0f
            }
            analyzer.addSample(sample)
            repeat(inputAudioFormat.channelCount - 1) {
                when (inputAudioFormat.encoding) {
                    C.ENCODING_PCM_16BIT -> source.short
                    C.ENCODING_PCM_24BIT -> readPcm24(source)
                    C.ENCODING_PCM_32BIT -> source.int
                    C.ENCODING_PCM_FLOAT -> source.float
                }
            }
        }
        source.position(start)
        inputBuffer.position(inputBuffer.limit())
        val output = replaceOutputBuffer(byteCount).order(ByteOrder.LITTLE_ENDIAN)
        output.put(source)
        output.flip()
    }

    private fun readPcm24(source: ByteBuffer): Float {
        val b0 = source.get().toInt() and 0xff
        val b1 = source.get().toInt() and 0xff
        val b2 = source.get().toInt()
        val value = (b0 or (b1 shl 8) or (b2 shl 16))
        return (if (value and 0x800000 != 0) value or 0xff000000.toInt() else value).toFloat()
    }

    private companion object {
        val supportedEncodings = setOf(
            C.ENCODING_PCM_16BIT,
            C.ENCODING_PCM_24BIT,
            C.ENCODING_PCM_32BIT,
            C.ENCODING_PCM_FLOAT,
        )
    }
}
