package com.navifonium.android.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.navifonium.shared.domain.model.DspSettings
import com.navifonium.shared.domain.model.Track
import com.navifonium.shared.dsp.DspPipeline64
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Real Media3 AudioProcessor bridging ExoPlayer PCM output directly through
 * the shared KMP 64-bit double-precision DSP pipeline (Parametric/Graphic EQ, AutoEQ,
 * ReplayGain, Crossfeed, Mono, Balance, Soft Limiter).
 * Supports 16-bit, 24-bit, 32-bit, and 32-bit float PCM for full Hi-Res FLAC compatibility.
 */
@OptIn(UnstableApi::class)
class NavifoniumDspAudioProcessor : BaseAudioProcessor() {

    private val pipeline = DspPipeline64()
    @Volatile private var currentSettings: DspSettings = DspSettings()
    @Volatile private var currentTrack: Track? = null
    @Volatile private var bitPerfectBypassActive: Boolean = false

    private var scratchBytes = ByteArray(0)
    private var scratchFloats = FloatArray(0)

    fun updateSettings(settings: DspSettings, track: Track?) {
        currentSettings = settings
        currentTrack = track
        if (inputAudioFormat.sampleRate > 0) {
            pipeline.configure(inputAudioFormat.sampleRate, settings, track)
        }
    }

    fun setBitPerfectBypass(active: Boolean) {
        bitPerfectBypassActive = active
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val supported = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_24BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_32BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        if (!supported) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        pipeline.configure(inputAudioFormat.sampleRate, currentSettings, currentTrack)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val shouldProcess = currentSettings.enabled && !bitPerfectBypassActive
        val encoding = inputAudioFormat.encoding
        val channels = inputAudioFormat.channelCount

        if (!shouldProcess) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                if (scratchBytes.size < remaining) scratchBytes = ByteArray(remaining)
                inputBuffer.get(scratchBytes, 0, remaining)
                pipeline.processPcm16LeInPlace(scratchBytes, remaining, channels)
                val out = replaceOutputBuffer(remaining)
                out.put(scratchBytes, 0, remaining)
                out.flip()
            }

            C.ENCODING_PCM_FLOAT -> {
                val sampleCount = remaining / 4
                if (scratchFloats.size < sampleCount) scratchFloats = FloatArray(sampleCount)
                inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
                for (i in 0 until sampleCount) {
                    scratchFloats[i] = inputBuffer.float
                }
                pipeline.processFloatInterleavedInPlace(scratchFloats, sampleCount, channels)
                val out = replaceOutputBuffer(sampleCount * 4).order(ByteOrder.LITTLE_ENDIAN)
                for (i in 0 until sampleCount) {
                    out.putFloat(scratchFloats[i])
                }
                out.flip()
            }

            C.ENCODING_PCM_24BIT -> {
                val sampleCount = remaining / 3
                if (scratchFloats.size < sampleCount) scratchFloats = FloatArray(sampleCount)
                for (i in 0 until sampleCount) {
                    val b0 = inputBuffer.get().toInt() and 0xFF
                    val b1 = inputBuffer.get().toInt() and 0xFF
                    val b2 = inputBuffer.get().toInt()
                    val s24 = (b2 shl 16) or (b1 shl 8) or b0
                    scratchFloats[i] = s24 / 8_388_608f
                }
                pipeline.processFloatInterleavedInPlace(scratchFloats, sampleCount, channels)
                val out = replaceOutputBuffer(sampleCount * 3)
                for (i in 0 until sampleCount) {
                    val v = (scratchFloats[i] * 8_388_607f).roundToInt().coerceIn(-8_388_608, 8_388_607)
                    out.put((v and 0xFF).toByte())
                    out.put(((v shr 8) and 0xFF).toByte())
                    out.put(((v shr 16) and 0xFF).toByte())
                }
                out.flip()
            }

            C.ENCODING_PCM_32BIT -> {
                val sampleCount = remaining / 4
                if (scratchFloats.size < sampleCount) scratchFloats = FloatArray(sampleCount)
                inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
                for (i in 0 until sampleCount) {
                    scratchFloats[i] = (inputBuffer.int / 2_147_483_648.0).toFloat()
                }
                pipeline.processFloatInterleavedInPlace(scratchFloats, sampleCount, channels)
                val out = replaceOutputBuffer(sampleCount * 4).order(ByteOrder.LITTLE_ENDIAN)
                for (i in 0 until sampleCount) {
                    val v = (scratchFloats[i].toDouble() * 2_147_483_647.0)
                        .coerceIn(-2_147_483_648.0, 2_147_483_647.0)
                        .toInt()
                    out.putInt(v)
                }
                out.flip()
            }

            else -> {
                val out = replaceOutputBuffer(remaining)
                out.put(inputBuffer)
                out.flip()
            }
        }
    }

    override fun onFlush() {
        pipeline.reset()
    }

    override fun onReset() {
        pipeline.reset()
        scratchBytes = ByteArray(0)
        scratchFloats = FloatArray(0)
    }
}
