package com.navifonium.shared.dsp

import com.navifonium.shared.domain.model.*
import kotlin.math.*

/**
 * 64-bit double-precision Direct Form II Transposed Biquad Filter (RBJ Audio EQ Cookbook).
 * Runs identically across Android Media3, Desktop JVM Sound, and iOS AVAudioEngine.
 */
class BiquadFilter64(
    val sampleRate: Double,
    val band: EqBand
) {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0

    // Per-channel state (supports up to 8 channels)
    private val z1 = DoubleArray(8)
    private val z2 = DoubleArray(8)

    init {
        computeCoefficients()
    }

    private fun computeCoefficients() {
        if (!band.enabled || (band.filterType in listOf(EqFilterType.PEAKING, EqFilterType.LOW_SHELF, EqFilterType.HIGH_SHELF) && abs(band.gainDb) < 0.01)) {
            b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0
            return
        }
        val freq = band.frequencyHz.coerceIn(10.0, sampleRate * 0.48)
        val q = band.q.coerceIn(0.1, 20.0)
        val w0 = 2.0 * PI * freq / sampleRate
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2.0 * q)
        val a = 10.0.pow(band.gainDb / 40.0)

        var rawB0: Double
        var rawB1: Double
        var rawB2: Double
        var rawA0: Double
        var rawA1: Double
        var rawA2: Double

        when (band.filterType) {
            EqFilterType.PEAKING -> {
                rawB0 = 1.0 + alpha * a
                rawB1 = -2.0 * cosW0
                rawB2 = 1.0 - alpha * a
                rawA0 = 1.0 + alpha / a
                rawA1 = -2.0 * cosW0
                rawA2 = 1.0 - alpha / a
            }
            EqFilterType.LOW_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                rawB0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
                rawB1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
                rawB2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
                rawA0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
                rawA1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
                rawA2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha
            }
            EqFilterType.HIGH_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                rawB0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
                rawB1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
                rawB2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
                rawA0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
                rawA1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
                rawA2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha
            }
            EqFilterType.LOW_PASS -> {
                rawB0 = (1.0 - cosW0) / 2.0
                rawB1 = 1.0 - cosW0
                rawB2 = (1.0 - cosW0) / 2.0
                rawA0 = 1.0 + alpha
                rawA1 = -2.0 * cosW0
                rawA2 = 1.0 - alpha
            }
            EqFilterType.HIGH_PASS -> {
                rawB0 = (1.0 + cosW0) / 2.0
                rawB1 = -(1.0 + cosW0)
                rawB2 = (1.0 + cosW0) / 2.0
                rawA0 = 1.0 + alpha
                rawA1 = -2.0 * cosW0
                rawA2 = 1.0 - alpha
            }
        }

        b0 = rawB0 / rawA0
        b1 = rawB1 / rawA0
        b2 = rawB2 / rawA0
        a1 = rawA1 / rawA0
        a2 = rawA2 / rawA0
    }

    fun copyStateFrom(other: BiquadFilter64) {
        other.z1.copyInto(z1)
        other.z2.copyInto(z2)
    }

    fun processSample(input: Double, channel: Int): Double {
        val ch = channel.coerceIn(0, 7)
        val out = b0 * input + z1[ch]
        z1[ch] = b1 * input - a1 * out + z2[ch]
        z2[ch] = b2 * input - a2 * out
        return out
    }

    fun reset() {
        z1.fill(0.0)
        z2.fill(0.0)
    }

    fun magnitudeDbAt(freqHz: Double): Double {
        val w = 2.0 * PI * freqHz / sampleRate
        val cosW = cos(w)
        val cos2W = cos(2.0 * w)
        val num = b0 * b0 + b1 * b1 + b2 * b2 + 2.0 * (b0 * b1 + b1 * b2) * cosW + 2.0 * b0 * b2 * cos2W
        val den = 1.0 + a1 * a1 + a2 * a2 + 2.0 * (a1 + a1 * a2) * cosW + 2.0 * a2 * cos2W
        val ratio = (num / den.coerceAtLeast(1e-18)).coerceAtLeast(1e-18)
        return 10.0 * log10(ratio)
    }
}

/**
 * Full 64-bit audiophile DSP chain:
 * ReplayGain -> Preamp -> Multi-band Parametric/Graphic EQ -> Crossfeed -> Mono/Balance -> Soft Peak Limiter.
 */
class DspPipeline64 {
    private class ConfigSnapshot(
        val sampleRate: Double,
        val settings: DspSettings,
        val filters: List<BiquadFilter64>,
        val replayGainLinear: Double,
        val preampLinear: Double
    )

    @kotlin.concurrent.Volatile
    private var config: ConfigSnapshot = ConfigSnapshot(
        sampleRate = 44100.0,
        settings = DspSettings(),
        filters = emptyList(),
        replayGainLinear = 1.0,
        preampLinear = 1.0
    )

    // Low-pass filter state for headphone crossfeed (audio thread only)
    private var crossfeedLpLeft = 0.0
    private var crossfeedLpRight = 0.0
    private var frameScratch = DoubleArray(8)

    fun configure(sampleRateHz: Int, newSettings: DspSettings, currentTrack: Track? = null) {
        val sr = sampleRateHz.coerceAtLeast(8000).toDouble()
        val prev = config
        val newFilters = if (newSettings.enabled) {
            val enabledBands = newSettings.bands.filter { it.enabled }
            enabledBands.mapIndexed { idx, band ->
                BiquadFilter64(sr, band).also { fresh ->
                    // Preserve biquad delay state when tweaking existing band gains to avoid audible pops
                    val old = prev.filters.getOrNull(idx)
                    if (old != null && prev.sampleRate == sr && old.band.frequencyHz == band.frequencyHz && old.band.filterType == band.filterType) {
                        fresh.copyStateFrom(old)
                    }
                }
            }
        } else {
            emptyList()
        }
        val preampLin = if (newSettings.enabled) dbToLinear(newSettings.preampDb) else 1.0
        val rgLin = computeReplayGainLinear(newSettings, currentTrack)
        config = ConfigSnapshot(
            sampleRate = sr,
            settings = newSettings,
            filters = newFilters,
            replayGainLinear = rgLin,
            preampLinear = preampLin
        )
    }

    fun reset() {
        config.filters.forEach { it.reset() }
        crossfeedLpLeft = 0.0
        crossfeedLpRight = 0.0
    }

    fun computeReplayGainDb(dsp: DspSettings, track: Track?): Double {
        if (dsp.replayGainMode == ReplayGainMode.OFF || track == null) return 0.0
        val gain = when (dsp.replayGainMode) {
            ReplayGainMode.OFF -> 0.0
            ReplayGainMode.TRACK -> track.replayGainTrackDb?.toDouble() ?: dsp.replayGainFallbackDb.toDouble()
            ReplayGainMode.ALBUM -> track.replayGainAlbumDb?.toDouble() ?: track.replayGainTrackDb?.toDouble() ?: dsp.replayGainFallbackDb.toDouble()
            ReplayGainMode.AUTO -> track.replayGainAlbumDb?.toDouble() ?: track.replayGainTrackDb?.toDouble() ?: dsp.replayGainFallbackDb.toDouble()
        }
        return gain.coerceIn(-18.0, 12.0)
    }

    private fun computeReplayGainLinear(dsp: DspSettings, track: Track?): Double {
        val db = computeReplayGainDb(dsp, track)
        var linear = dbToLinear(db)
        val useAlbumPeak = when (dsp.replayGainMode) {
            ReplayGainMode.ALBUM, ReplayGainMode.AUTO -> track?.replayGainAlbumDb != null
            else -> false
        }
        val peak = if (useAlbumPeak) {
            track?.replayGainAlbumPeak ?: track?.replayGainTrackPeak
        } else {
            track?.replayGainTrackPeak ?: track?.replayGainAlbumPeak
        }
        if (peak != null && peak > 0f && linear * peak > 0.99) {
            linear = 0.99 / peak.toDouble()
        }
        return linear
    }

    private fun processFrameInPlace(
        frameSamples: DoubleArray,
        channelCount: Int,
        cfg: ConfigSnapshot,
        totalGain: Double,
        leftGain: Double,
        rightGain: Double,
        crossfeedAlpha: Double,
        crossfeedMix: Double
    ) {
        val filters = cfg.filters
        val settings = cfg.settings
        for (ch in 0 until channelCount) {
            var sample = frameSamples[ch] * totalGain
            for (i in filters.indices) {
                sample = filters[i].processSample(sample, ch)
            }
            frameSamples[ch] = sample
        }

        if (channelCount >= 2) {
            var l = frameSamples[0]
            var r = frameSamples[1]

            if (settings.crossfeedEnabled) {
                crossfeedLpLeft += crossfeedAlpha * (l - crossfeedLpLeft)
                crossfeedLpRight += crossfeedAlpha * (r - crossfeedLpRight)
                val newL = l * (1.0 - crossfeedMix * 0.5) + crossfeedLpRight * crossfeedMix
                val newR = r * (1.0 - crossfeedMix * 0.5) + crossfeedLpLeft * crossfeedMix
                l = newL
                r = newR
            }

            if (settings.monoDownmix) {
                val mono = 0.5 * (l + r)
                l = mono
                r = mono
            }

            frameSamples[0] = l * leftGain
            frameSamples[1] = r * rightGain
        }

        for (ch in 0 until channelCount) {
            frameSamples[ch] = if (settings.limiterEnabled) softLimit(frameSamples[ch]) else frameSamples[ch].coerceIn(-1.0, 1.0)
        }
    }

    /**
     * Processes interleaved 16-bit signed little-endian PCM in place using 64-bit internal arithmetic.
     */
    fun processPcm16LeInPlace(buffer: ByteArray, lengthBytes: Int, channelCount: Int) {
        val cfg = config
        if (!cfg.settings.enabled || lengthBytes <= 0 || channelCount <= 0) return
        val frameSize = channelCount * 2
        val frameCount = lengthBytes / frameSize
        val totalGain = cfg.preampLinear * cfg.replayGainLinear

        val balance = cfg.settings.balance.toDouble().coerceIn(-1.0, 1.0)
        val leftGain = if (balance > 0.0) 1.0 - balance else 1.0
        val rightGain = if (balance < 0.0) 1.0 + balance else 1.0

        val crossfeedAlpha = if (cfg.settings.crossfeedEnabled) {
            val cutoff = 700.0
            (2.0 * PI * cutoff / cfg.sampleRate).coerceIn(0.01, 0.5)
        } else 0.0
        val crossfeedMix = cfg.settings.crossfeedStrength.toDouble().coerceIn(0.0, 0.6)

        if (frameScratch.size < channelCount) frameScratch = DoubleArray(channelCount)
        val frameSamples = frameScratch

        for (f in 0 until frameCount) {
            val frameOffset = f * frameSize
            for (ch in 0 until channelCount) {
                val byteIdx = frameOffset + ch * 2
                val lo = buffer[byteIdx].toInt() and 0xFF
                val hi = buffer[byteIdx + 1].toInt()
                val s16 = (hi shl 8) or lo
                frameSamples[ch] = s16 / 32768.0
            }

            processFrameInPlace(frameSamples, channelCount, cfg, totalGain, leftGain, rightGain, crossfeedAlpha, crossfeedMix)

            for (ch in 0 until channelCount) {
                val out16 = (frameSamples[ch] * 32767.0).roundToInt().coerceIn(-32768, 32767)
                val byteIdx = frameOffset + ch * 2
                buffer[byteIdx] = (out16 and 0xFF).toByte()
                buffer[byteIdx + 1] = ((out16 shr 8) and 0xFF).toByte()
            }
        }
    }

    /**
     * Processes interleaved 32-bit float samples (range -1.0..1.0) in place using 64-bit internal arithmetic.
     * Used for Hi-Res 24-bit, 32-bit, and float PCM pipelines (e.g., Android Media3 Hi-Res FLAC).
     */
    fun processFloatInterleavedInPlace(samples: FloatArray, sampleCount: Int, channelCount: Int) {
        val cfg = config
        if (!cfg.settings.enabled || sampleCount <= 0 || channelCount <= 0) return
        val frameCount = sampleCount / channelCount
        val totalGain = cfg.preampLinear * cfg.replayGainLinear

        val balance = cfg.settings.balance.toDouble().coerceIn(-1.0, 1.0)
        val leftGain = if (balance > 0.0) 1.0 - balance else 1.0
        val rightGain = if (balance < 0.0) 1.0 + balance else 1.0

        val crossfeedAlpha = if (cfg.settings.crossfeedEnabled) {
            val cutoff = 700.0
            (2.0 * PI * cutoff / cfg.sampleRate).coerceIn(0.01, 0.5)
        } else 0.0
        val crossfeedMix = cfg.settings.crossfeedStrength.toDouble().coerceIn(0.0, 0.6)

        if (frameScratch.size < channelCount) frameScratch = DoubleArray(channelCount)
        val frameSamples = frameScratch

        for (f in 0 until frameCount) {
            val frameOffset = f * channelCount
            for (ch in 0 until channelCount) {
                frameSamples[ch] = samples[frameOffset + ch].toDouble()
            }

            processFrameInPlace(frameSamples, channelCount, cfg, totalGain, leftGain, rightGain, crossfeedAlpha, crossfeedMix)

            for (ch in 0 until channelCount) {
                samples[frameOffset + ch] = frameSamples[ch].toFloat()
            }
        }
    }

    fun combinedResponseDbAt(freqHz: Double): Double {
        val cfg = config
        if (!cfg.settings.enabled) return 0.0
        var sumDb = cfg.settings.preampDb
        for (filter in cfg.filters) {
            sumDb += filter.magnitudeDbAt(freqHz)
        }
        return sumDb
    }

    private fun softLimit(x: Double): Double {
        val threshold = 0.92
        val absX = abs(x)
        if (absX <= threshold) return x
        val excess = absX - threshold
        val compressed = threshold + (1.0 - threshold) * tanh(excess / (1.0 - threshold))
        return if (x >= 0.0) compressed else -compressed
    }

    companion object {
        fun dbToLinear(db: Double): Double = 10.0.pow(db / 20.0)

        fun buildSignalPath(
            track: Track?,
            dsp: DspSettings,
            outputType: AudioOutputType,
            outputDeviceName: String,
            isBitPerfect: Boolean,
            transcodeProfile: TranscodeProfile? = null
        ): AudioSignalPath {
            val nodes = mutableListOf<SignalPathNode>()
            if (track != null) {
                val srcLabel = when (track.sourceType) {
                    SourceType.NAVIDROME -> "Navidrome Server"
                    SourceType.OPENSUBSONIC -> "OpenSubsonic Server"
                    SourceType.LOCAL -> "Local Storage"
                    SourceType.RADIO -> "Internet Radio"
                    SourceType.DEMO -> "Demo Synthesizer"
                }
                nodes += SignalPathNode(
                    stage = "SOURCE",
                    title = srcLabel,
                    detail = if (track.isOfflineAvailable && track.sourceType != SourceType.DEMO) "Offline Cache • ${track.techBadge}" else track.techBadge,
                    isLossless = track.format.uppercase() in listOf("FLAC", "WAV", "ALAC", "DSD", "DSF", "AIFF")
                )
                if (transcodeProfile != null && transcodeProfile.format != TranscodeFormat.ORIGINAL) {
                    nodes += SignalPathNode(
                        stage = "TRANSCODE",
                        title = "Server Transcode → ${transcodeProfile.format.name}",
                        detail = if (transcodeProfile.maxBitrateKbps > 0) "${transcodeProfile.maxBitrateKbps} kbps" else "VBR",
                        isLossless = false
                    )
                }
            }

            if (dsp.enabled && !isBitPerfect && dsp.replayGainMode != ReplayGainMode.OFF && track != null) {
                val rg = DspPipeline64().computeReplayGainDb(dsp, track)
                val formatted = ((rg * 10.0).roundToInt() / 10.0)
                nodes += SignalPathNode(
                    stage = "REPLAYGAIN",
                    title = "ReplayGain (${dsp.replayGainMode.name})",
                    detail = "${if (formatted >= 0) "+" else ""}$formatted dB",
                    isLossless = true
                )
            }

            if (dsp.enabled && !isBitPerfect) {
                val activeBands = dsp.bands.count { it.enabled && abs(it.gainDb) >= 0.05 }
                val extras = buildList {
                    if (activeBands > 0) add("${dsp.eqMode.name} ($activeBands bands)")
                    if (dsp.crossfeedEnabled) add("Crossfeed")
                    if (dsp.monoDownmix) add("Mono")
                    if (dsp.skipSilence) add("Skip Silence")
                    if (abs(dsp.playbackSpeed - 1f) > 0.01f) add("${dsp.playbackSpeed}x Speed")
                    if (dsp.limiterEnabled) add("Soft Limiter")
                }
                nodes += SignalPathNode(
                    stage = "DSP",
                    title = "64-bit Float DSP Engine",
                    detail = if (extras.isEmpty()) "Transparent 64-bit pass-through" else extras.joinToString(" • "),
                    isLossless = true
                )
            }

            nodes += SignalPathNode(
                stage = "OUTPUT",
                title = outputDeviceName,
                detail = if (isBitPerfect) "Bit-Perfect USB Direct" else "${outputType.name} Audio Output",
                isLossless = isBitPerfect || outputType == AudioOutputType.USB_DAC || outputType == AudioOutputType.WIRED
            )

            return AudioSignalPath(
                nodes = nodes,
                outputType = outputType,
                outputDeviceName = outputDeviceName,
                isBitPerfect = isBitPerfect
            )
        }
    }
}
