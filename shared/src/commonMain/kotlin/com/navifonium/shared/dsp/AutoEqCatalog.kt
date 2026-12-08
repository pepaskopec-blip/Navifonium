package com.navifonium.shared.dsp

import com.navifonium.shared.domain.model.EqBand
import com.navifonium.shared.domain.model.EqFilterType
import com.navifonium.shared.domain.model.EqPresetMode
import com.navifonium.shared.domain.model.EqProfile

object AutoEqCatalog {

    val builtInProfiles: List<EqProfile> = listOf(
        EqProfile(
            id = "flat_10",
            name = "Studio Flat (Reference)",
            preampDb = 0.0,
            mode = EqPresetMode.BANDS_10,
            bands = com.navifonium.shared.domain.model.DspSettings.default10Bands(),
            isAutoEq = false,
            manufacturer = "Reference"
        ),
        EqProfile(
            id = "autoeq_hd650",
            name = "Sennheiser HD 650 (AutoEQ Harman)",
            preampDb = -6.2,
            mode = EqPresetMode.PARAMETRIC,
            isAutoEq = true,
            manufacturer = "Sennheiser",
            deviceMatchName = "HD 650",
            bands = listOf(
                EqBand(31.0, 5.8, 0.71, EqFilterType.LOW_SHELF),
                EqBand(62.0, 3.2, 1.41, EqFilterType.PEAKING),
                EqBand(125.0, -1.4, 1.2, EqFilterType.PEAKING),
                EqBand(250.0, -1.8, 1.1, EqFilterType.PEAKING),
                EqBand(500.0, 0.4, 1.41, EqFilterType.PEAKING),
                EqBand(1000.0, -0.5, 1.8, EqFilterType.PEAKING),
                EqBand(2000.0, 0.8, 1.6, EqFilterType.PEAKING),
                EqBand(4000.0, 2.6, 2.2, EqFilterType.PEAKING),
                EqBand(8000.0, 1.9, 1.8, EqFilterType.PEAKING),
                EqBand(14000.0, 2.5, 0.71, EqFilterType.HIGH_SHELF)
            )
        ),
        EqProfile(
            id = "autoeq_xm5",
            name = "Sony WH-1000XM5 (AutoEQ)",
            preampDb = -5.4,
            mode = EqPresetMode.PARAMETRIC,
            isAutoEq = true,
            manufacturer = "Sony",
            deviceMatchName = "WH-1000XM5",
            bands = listOf(
                EqBand(31.0, -2.5, 0.8, EqFilterType.LOW_SHELF),
                EqBand(62.0, -3.4, 1.1, EqFilterType.PEAKING),
                EqBand(125.0, -4.1, 1.0, EqFilterType.PEAKING),
                EqBand(250.0, -1.6, 1.2, EqFilterType.PEAKING),
                EqBand(500.0, 1.5, 1.4, EqFilterType.PEAKING),
                EqBand(1000.0, 2.1, 1.6, EqFilterType.PEAKING),
                EqBand(2000.0, 3.4, 1.9, EqFilterType.PEAKING),
                EqBand(4000.0, 4.2, 2.1, EqFilterType.PEAKING),
                EqBand(8000.0, 1.8, 1.7, EqFilterType.PEAKING),
                EqBand(16000.0, 2.0, 0.71, EqFilterType.HIGH_SHELF)
            )
        ),
        EqProfile(
            id = "autoeq_airpods_pro2",
            name = "Apple AirPods Pro 2 (AutoEQ)",
            preampDb = -3.8,
            mode = EqPresetMode.PARAMETRIC,
            isAutoEq = true,
            manufacturer = "Apple",
            deviceMatchName = "AirPods Pro",
            bands = listOf(
                EqBand(31.0, 1.8, 0.71, EqFilterType.LOW_SHELF),
                EqBand(62.0, 0.4, 1.2, EqFilterType.PEAKING),
                EqBand(125.0, -1.9, 1.1, EqFilterType.PEAKING),
                EqBand(250.0, -1.4, 1.3, EqFilterType.PEAKING),
                EqBand(500.0, 0.2, 1.4, EqFilterType.PEAKING),
                EqBand(1000.0, 0.7, 1.6, EqFilterType.PEAKING),
                EqBand(2000.0, 2.4, 1.8, EqFilterType.PEAKING),
                EqBand(4000.0, 1.2, 2.2, EqFilterType.PEAKING),
                EqBand(8000.0, -1.5, 2.5, EqFilterType.PEAKING),
                EqBand(16000.0, 3.1, 0.71, EqFilterType.HIGH_SHELF)
            )
        ),
        EqProfile(
            id = "autoeq_dt770",
            name = "Beyerdynamic DT 770 Pro 80Ω (AutoEQ)",
            preampDb = -5.8,
            mode = EqPresetMode.PARAMETRIC,
            isAutoEq = true,
            manufacturer = "Beyerdynamic",
            deviceMatchName = "DT 770",
            bands = listOf(
                EqBand(31.0, 3.2, 0.71, EqFilterType.LOW_SHELF),
                EqBand(62.0, 1.4, 1.2, EqFilterType.PEAKING),
                EqBand(125.0, -1.1, 1.4, EqFilterType.PEAKING),
                EqBand(250.0, 2.4, 1.8, EqFilterType.PEAKING),
                EqBand(500.0, 0.6, 1.4, EqFilterType.PEAKING),
                EqBand(1000.0, -0.4, 1.6, EqFilterType.PEAKING),
                EqBand(2000.0, 2.2, 2.0, EqFilterType.PEAKING),
                EqBand(4000.0, 4.1, 2.5, EqFilterType.PEAKING),
                EqBand(8300.0, -6.2, 3.8, EqFilterType.PEAKING),
                EqBand(16000.0, -1.5, 0.71, EqFilterType.HIGH_SHELF)
            )
        ),
        EqProfile(
            id = "autoeq_sundara",
            name = "HiFiMAN Sundara (AutoEQ)",
            preampDb = -5.5,
            mode = EqPresetMode.PARAMETRIC,
            isAutoEq = true,
            manufacturer = "HiFiMAN",
            deviceMatchName = "Sundara",
            bands = listOf(
                EqBand(31.0, 5.2, 0.71, EqFilterType.LOW_SHELF),
                EqBand(62.0, 2.4, 1.2, EqFilterType.PEAKING),
                EqBand(125.0, 0.6, 1.3, EqFilterType.PEAKING),
                EqBand(250.0, -0.4, 1.4, EqFilterType.PEAKING),
                EqBand(500.0, -0.6, 1.4, EqFilterType.PEAKING),
                EqBand(1000.0, -1.2, 1.6, EqFilterType.PEAKING),
                EqBand(2000.0, 3.1, 2.1, EqFilterType.PEAKING),
                EqBand(4000.0, 0.8, 2.0, EqFilterType.PEAKING),
                EqBand(8000.0, -2.4, 3.0, EqFilterType.PEAKING),
                EqBand(14000.0, -1.8, 0.71, EqFilterType.HIGH_SHELF)
            )
        ),
        EqProfile(
            id = "autoeq_ath_m50x",
            name = "Audio-Technica ATH-M50x (AutoEQ)",
            preampDb = -4.6,
            mode = EqPresetMode.PARAMETRIC,
            isAutoEq = true,
            manufacturer = "Audio-Technica",
            deviceMatchName = "M50x",
            bands = listOf(
                EqBand(31.0, 2.1, 0.71, EqFilterType.LOW_SHELF),
                EqBand(62.0, -0.8, 1.2, EqFilterType.PEAKING),
                EqBand(125.0, -2.8, 1.1, EqFilterType.PEAKING),
                EqBand(250.0, -1.0, 1.4, EqFilterType.PEAKING),
                EqBand(500.0, 1.9, 1.5, EqFilterType.PEAKING),
                EqBand(1000.0, 0.8, 1.7, EqFilterType.PEAKING),
                EqBand(2000.0, 2.7, 2.0, EqFilterType.PEAKING),
                EqBand(4000.0, -2.9, 2.8, EqFilterType.PEAKING),
                EqBand(8000.0, 1.5, 2.2, EqFilterType.PEAKING),
                EqBand(16000.0, 1.2, 0.71, EqFilterType.HIGH_SHELF)
            )
        ),
        EqProfile(
            id = "preset_warm_bass",
            name = "Warm Audiophile Bass",
            preampDb = -3.5,
            mode = EqPresetMode.BANDS_10,
            isAutoEq = false,
            manufacturer = "Navifonium",
            bands = listOf(
                EqBand(31.0, 4.0), EqBand(62.0, 3.5), EqBand(125.0, 2.0), EqBand(250.0, 0.5),
                EqBand(500.0, 0.0), EqBand(1000.0, 0.0), EqBand(2000.0, 0.5), EqBand(4000.0, 1.0),
                EqBand(8000.0, 1.5), EqBand(16000.0, 1.0)
            )
        ),
        EqProfile(
            id = "preset_vocal_clarity",
            name = "Vocal & Acoustic Clarity",
            preampDb = -2.5,
            mode = EqPresetMode.BANDS_10,
            isAutoEq = false,
            manufacturer = "Navifonium",
            bands = listOf(
                EqBand(31.0, -1.5), EqBand(62.0, -1.0), EqBand(125.0, -0.5), EqBand(250.0, 0.5),
                EqBand(500.0, 1.5), EqBand(1000.0, 2.5), EqBand(2000.0, 3.0), EqBand(4000.0, 2.0),
                EqBand(8000.0, 1.0), EqBand(16000.0, 0.5)
            )
        )
    )

    /**
     * Parses standard AutoEQ / EqualizerAPO ParametricEQ.txt format:
     * Preamp: -6.2 dB
     * Filter 1: ON PK Fc 105 Hz Gain 3.4 dB Q 0.70
     * Filter 2: ON LSC Fc 105 Hz Gain 4.5 dB Q 0.71
     */
    fun parseAutoEqText(name: String, rawText: String, id: String = "custom_${name.hashCode()}"): EqProfile? {
        var preamp = 0.0
        val bands = mutableListOf<EqBand>()
        val preampRegex = Regex("""Preamp:\s*([+-]?\d+(?:[.,]\d+)?)\s*dB""", RegexOption.IGNORE_CASE)
        val filterRegex = Regex(
            """Filter\s+\d+:\s+(ON|OFF)\s+(PK|LSC|LS|HSC|HS|LPQ|LP|HPQ|HP)\s+Fc\s+(\d+(?:[.,]\d+)?)\s*Hz(?:\s+Gain\s+([+-]?\d+(?:[.,]\d+)?)\s*dB)?(?:\s+Q\s+(\d+(?:[.,]\d+)?))?""",
            RegexOption.IGNORE_CASE
        )

        rawText.lineSequence().forEach { line ->
            preampRegex.find(line)?.let { m ->
                preamp = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: preamp
            }
            filterRegex.find(line)?.let { m ->
                val enabled = m.groupValues[1].equals("ON", ignoreCase = true)
                val code = m.groupValues[2].uppercase()
                val type = when (code) {
                    "LSC", "LS" -> EqFilterType.LOW_SHELF
                    "HSC", "HS" -> EqFilterType.HIGH_SHELF
                    "LP", "LPQ" -> EqFilterType.LOW_PASS
                    "HP", "HPQ" -> EqFilterType.HIGH_PASS
                    else -> EqFilterType.PEAKING
                }
                val fc = m.groupValues[3].replace(',', '.').toDoubleOrNull() ?: return@forEach
                val gain = m.groupValues[4].replace(',', '.').toDoubleOrNull() ?: 0.0
                val defaultQ = if (type == EqFilterType.PEAKING) 1.41 else 0.71
                val q = m.groupValues[5].replace(',', '.').toDoubleOrNull() ?: defaultQ
                bands += EqBand(frequencyHz = fc, gainDb = gain, q = q, filterType = type, enabled = enabled)
            }
        }

        if (bands.isEmpty()) return null
        return EqProfile(
            id = id,
            name = name.ifBlank { "Imported AutoEQ" },
            preampDb = preamp,
            mode = EqPresetMode.PARAMETRIC,
            bands = bands,
            isAutoEq = true,
            manufacturer = "Imported"
        )
    }
}
