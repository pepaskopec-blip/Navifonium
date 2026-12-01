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

/**
 * Real Media3 AudioProcessor bridging ExoPlayer PCM output directly through
 * the shared KMP 64-bit double-precision DSP pipeline (Parametric/Graphic EQ, AutoEQ,
 * ReplayGain, Crossfeed, Mono, Balance, Soft Limiter).
 */
@OptIn(UnstableApi::class)
class NavifoniumDspAudioProcessor : BaseAudioProcessor() {

    private val pipeline = DspPipeline64()
    @Volatile private var currentSettings: DspSettings = DspSettings()
    @Volatile private var currentTrack: Track? = null
    private var scratchBuffer = ByteArray(0)

    fun updateSettings(settings: DspSettings, track: Track?) {
        currentSettings = settings
        currentTrack = track
        if (inputAudioFormat.sampleRate > 0) {
            pipeline.configure(inputAudioFormat.sampleRate, settings, track)
        }
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        pipeline.configure(inputAudioFormat.sampleRate, currentSettings, currentTrack)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        if (scratchBuffer.size < remaining) {
            scratchBuffer = ByteArray(remaining)
        }
        inputBuffer.get(scratchBuffer, 0, remaining)

        if (currentSettings.enabled && !currentSettings.usbBitPerfectEnabled) {
            pipeline.processPcm16LeInPlace(scratchBuffer, remaining, inputAudioFormat.channelCount)
        }

        val out = replaceOutputBuffer(remaining)
        out.put(scratchBuffer, 0, remaining)
        out.flip()
    }

    override fun onFlush() {
        pipeline.reset()
    }

    override fun onReset() {
        pipeline.reset()
        scratchBuffer = ByteArray(0)
    }
}
