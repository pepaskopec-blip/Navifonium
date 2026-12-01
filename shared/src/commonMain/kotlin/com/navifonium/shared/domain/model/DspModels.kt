package com.navifonium.shared.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class EqFilterType {
    PEAKING,
    LOW_SHELF,
    HIGH_SHELF,
    LOW_PASS,
    HIGH_PASS
}

@Serializable
enum class EqPresetMode(val bandCount: Int) {
    BANDS_5(5),
    BANDS_10(10),
    BANDS_15(15),
    BANDS_31(31),
    PARAMETRIC(10)
}

@Serializable
data class EqBand(
    val frequencyHz: Double,
    val gainDb: Double = 0.0,
    val q: Double = 1.41,
    val filterType: EqFilterType = EqFilterType.PEAKING,
    val enabled: Boolean = true
)

@Serializable
data class EqProfile(
    val id: String,
    val name: String,
    val preampDb: Double = 0.0,
    val mode: EqPresetMode = EqPresetMode.BANDS_10,
    val bands: List<EqBand>,
    val isAutoEq: Boolean = false,
    val manufacturer: String = "",
    val deviceMatchName: String? = null
)

@Serializable
enum class ReplayGainMode {
    OFF,
    TRACK,
    ALBUM,
    AUTO
}

@Serializable
enum class AudioOutputType {
    SPEAKER,
    WIRED,
    BLUETOOTH,
    USB_DAC,
    CAST
}

@Serializable
data class DspSettings(
    val enabled: Boolean = true,
    val activeProfileId: String = "flat_10",
    val preampDb: Double = 0.0,
    val eqMode: EqPresetMode = EqPresetMode.BANDS_10,
    val bands: List<EqBand> = default10Bands(),
    val replayGainMode: ReplayGainMode = ReplayGainMode.AUTO,
    val replayGainFallbackDb: Float = -3.0f,
    val crossfadeMs: Int = 0,
    val crossfeedEnabled: Boolean = false,
    val crossfeedStrength: Float = 0.35f,
    val skipSilence: Boolean = false,
    val monoDownmix: Boolean = false,
    val balance: Float = 0.0f,
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f,
    val limiterEnabled: Boolean = true,
    val usbBitPerfectEnabled: Boolean = false,
    val autoSwitchProfileByDevice: Boolean = true,
    val deviceProfileMappings: Map<String, String> = emptyMap()
) {
    companion object {
        fun bandsForMode(mode: EqPresetMode): List<EqBand> = when (mode) {
            EqPresetMode.BANDS_5 -> listOf(60.0, 230.0, 910.0, 3600.0, 14000.0)
            EqPresetMode.BANDS_10, EqPresetMode.PARAMETRIC -> listOf(
                31.0, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0
            )
            EqPresetMode.BANDS_15 -> listOf(
                25.0, 40.0, 63.0, 100.0, 160.0, 250.0, 400.0, 630.0,
                1000.0, 1600.0, 2500.0, 4000.0, 6300.0, 10000.0, 16000.0
            )
            EqPresetMode.BANDS_31 -> listOf(
                20.0, 25.0, 31.5, 40.0, 50.0, 63.0, 80.0, 100.0, 125.0, 160.0,
                200.0, 250.0, 315.0, 400.0, 500.0, 630.0, 800.0, 1000.0, 1250.0, 1600.0,
                2000.0, 2500.0, 3150.0, 4000.0, 5000.0, 6300.0, 8000.0, 10000.0, 12500.0, 16000.0, 20000.0
            )
        }.map { EqBand(frequencyHz = it, gainDb = 0.0, q = if (mode == EqPresetMode.BANDS_31) 4.3 else 1.41) }

        fun default10Bands(): List<EqBand> = bandsForMode(EqPresetMode.BANDS_10)
    }
}

@Serializable
data class SignalPathNode(
    val stage: String,
    val title: String,
    val detail: String,
    val isLossless: Boolean = true
)

@Serializable
data class AudioSignalPath(
    val nodes: List<SignalPathNode> = emptyList(),
    val outputType: AudioOutputType = AudioOutputType.SPEAKER,
    val outputDeviceName: String = "System Output",
    val isBitPerfect: Boolean = false
)
