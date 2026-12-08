package com.navifonium.shared.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.navifonium.shared.domain.model.*
import com.navifonium.shared.dsp.DspPipeline64
import com.navifonium.shared.state.NavifoniumController
import com.navifonium.shared.state.NavifoniumUiState
import com.navifonium.shared.ui.components.trackTextInputFocus
import com.navifonium.shared.ui.i18n.AppStrings
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun DspEqScreen(
    state: NavifoniumUiState,
    strings: AppStrings,
    controller: NavifoniumController,
    onBack: (() -> Unit)? = null
) {
    val dsp = state.dspSettings
    var showAutoEqImport by remember { mutableStateOf(false) }

    val pipelineForCurve = remember(dsp) {
        DspPipeline64().apply { configure(48000, dsp, state.currentTrack) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                if (onBack != null) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
                }
                Text(strings.dspEq, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Switch(
                    checked = dsp.enabled,
                    onCheckedChange = { enabled -> controller.updateDspSettings { it.copy(enabled = enabled) } }
                )
            }
        }

        // Live 64-bit Frequency Response Graph
        item {
            val primaryColor = MaterialTheme.colorScheme.primary
            val gridColor = MaterialTheme.colorScheme.outlineVariant
            ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("64-bit Biquad Frequency Response", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Text("Preamp: ${formatDb(dsp.preampDb)}", style = MaterialTheme.typography.labelMedium, color = primaryColor)
                    }
                    Spacer(Modifier.height(8.dp))
                    Canvas(modifier = Modifier.fillMaxWidth().height(130.dp)) {
                        val w = size.width
                        val h = size.height
                        val midY = h / 2f
                        // 0 dB center line & +-6 dB lines
                        drawLine(gridColor, Offset(0f, midY), Offset(w, midY), strokeWidth = 1.5f)
                        drawLine(gridColor.copy(alpha = 0.4f), Offset(0f, h * 0.25f), Offset(w, h * 0.25f), strokeWidth = 1f)
                        drawLine(gridColor.copy(alpha = 0.4f), Offset(0f, h * 0.75f), Offset(w, h * 0.75f), strokeWidth = 1f)

                        val path = Path()
                        val minLog = ln(20.0)
                        val maxLog = ln(20000.0)
                        val steps = 80
                        for (i in 0..steps) {
                            val t = i.toFloat() / steps
                            val freq = kotlin.math.exp(minLog + t * (maxLog - minLog))
                            val db = pipelineForCurve.combinedResponseDbAt(freq).coerceIn(-15.0, 15.0)
                            val x = t * w
                            val y = (midY - (db / 15.0) * (h * 0.46)).toFloat()
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, color = primaryColor, style = Stroke(width = 4f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf("20Hz", "100Hz", "500Hz", "2kHz", "8kHz", "20kHz").forEach {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // EQ Mode Selector (5 / 10 / 15 / 31 / Parametric)
        item {
            Text("EQ Topology", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EqPresetMode.entries) { mode ->
                    FilterChip(
                        selected = dsp.eqMode == mode,
                        onClick = {
                            controller.updateDspSettings { cur ->
                                cur.copy(eqMode = mode, bands = DspSettings.bandsForMode(mode))
                            }
                        },
                        label = { Text(mode.name.replace("BANDS_", "") + if (mode == EqPresetMode.PARAMETRIC) "" else " Bands") }
                    )
                }
            }
        }

        // Preamp + Band Sliders
        item {
            ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Preamp Gain", fontWeight = FontWeight.SemiBold)
                        Text(formatDb(dsp.preampDb), color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(
                        value = dsp.preampDb.toFloat().coerceIn(-18f, 18f),
                        onValueChange = { v -> controller.updateDspSettings { it.copy(preampDb = (v * 10f).roundToInt() / 10.0) } },
                        valueRange = -18f..18f
                    )
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    dsp.bands.forEachIndexed { idx, band ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            val freqLabel = if (band.frequencyHz >= 1000) "${(band.frequencyHz / 100.0).roundToInt() / 10.0}k" else "${band.frequencyHz.roundToInt()}"
                            Text(freqLabel, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(46.dp))
                            Slider(
                                value = band.gainDb.toFloat().coerceIn(-18f, 18f),
                                onValueChange = { g ->
                                    controller.updateDspSettings { cur ->
                                        val updated = cur.bands.toMutableList()
                                        if (idx in updated.indices) {
                                            updated[idx] = updated[idx].copy(gainDb = (g * 10f).roundToInt() / 10.0)
                                        }
                                        cur.copy(bands = updated, activeProfileId = "custom")
                                    }
                                },
                                valueRange = -18f..18f,
                                modifier = Modifier.weight(1f)
                            )
                            Text(formatDb(band.gainDb), style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(50.dp))
                        }
                    }
                }
            }
        }

        // AutoEQ Profiles & Importer
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(strings.dspAutoEq, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                FilledTonalButton(onClick = { showAutoEqImport = true }) {
                    Icon(Icons.Rounded.FileUpload, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.dspImportAutoEq)
                }
            }
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.eqProfiles, key = { it.id }) { profile ->
                    val selected = dsp.activeProfileId == profile.id
                    FilterChip(
                        selected = selected,
                        onClick = { controller.applyEqProfile(profile) },
                        label = { Text(profile.name) },
                        leadingIcon = if (profile.isAutoEq) {
                            { Icon(Icons.Rounded.Headphones, null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                }
            }
        }

        // Audiophile DSP Processing Controls
        item {
            ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // ReplayGain
                    Text(strings.dspReplayGain, fontWeight = FontWeight.SemiBold)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        ReplayGainMode.entries.forEach { mode ->
                            FilterChip(
                                selected = dsp.replayGainMode == mode,
                                onClick = { controller.updateDspSettings { it.copy(replayGainMode = mode) } },
                                label = { Text(mode.name) }
                            )
                        }
                    }

                    // Crossfade
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(strings.dspCrossfade, fontWeight = FontWeight.SemiBold)
                        Text("${dsp.crossfadeMs / 1000}s", color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(
                        value = (dsp.crossfadeMs / 1000f).coerceIn(0f, 12f),
                        onValueChange = { s -> controller.updateDspSettings { it.copy(crossfadeMs = s.roundToInt() * 1000) } },
                        valueRange = 0f..12f,
                        steps = 11
                    )

                    // Playback Speed & Pitch
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${strings.dspSpeedPitch} (Speed)", fontWeight = FontWeight.SemiBold)
                        Text("${(dsp.playbackSpeed * 100).roundToInt() / 100.0}x", color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(
                        value = dsp.playbackSpeed.coerceIn(0.5f, 2.5f),
                        onValueChange = { v -> controller.updateDspSettings { it.copy(playbackSpeed = (v * 20f).roundToInt() / 20f) } },
                        valueRange = 0.5f..2.5f
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Pitch", fontWeight = FontWeight.SemiBold)
                        Text("${(dsp.playbackPitch * 100).roundToInt() / 100.0}x", color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(
                        value = dsp.playbackPitch.coerceIn(0.5f, 2.0f),
                        onValueChange = { v -> controller.updateDspSettings { it.copy(playbackPitch = (v * 20f).roundToInt() / 20f) } },
                        valueRange = 0.5f..2.0f
                    )

                    // L/R Balance
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(strings.dspBalance, fontWeight = FontWeight.SemiBold)
                        Text("${(dsp.balance * 100).roundToInt()}%", color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(
                        value = dsp.balance.coerceIn(-1f, 1f),
                        onValueChange = { v -> controller.updateDspSettings { it.copy(balance = v) } },
                        valueRange = -1f..1f
                    )

                    // Toggles
                    DspToggleRow(strings.dspCrossfeed, dsp.crossfeedEnabled) { v -> controller.updateDspSettings { it.copy(crossfeedEnabled = v) } }
                    DspToggleRow(strings.dspSkipSilence, dsp.skipSilence) { v -> controller.updateDspSettings { it.copy(skipSilence = v) } }
                    DspToggleRow(strings.dspMono, dsp.monoDownmix) { v -> controller.updateDspSettings { it.copy(monoDownmix = v) } }
                    DspToggleRow(strings.dspLimiter, dsp.limiterEnabled) { v -> controller.updateDspSettings { it.copy(limiterEnabled = v) } }
                    DspToggleRow("Auto-switch AutoEQ by Output Device", dsp.autoSwitchProfileByDevice) { v -> controller.updateDspSettings { it.copy(autoSwitchProfileByDevice = v) } }
                    DspToggleRow(strings.dspBitPerfect, dsp.usbBitPerfectEnabled) { v -> controller.updateDspSettings { it.copy(usbBitPerfectEnabled = v) } }
                }
            }
        }
    }

    if (showAutoEqImport) {
        var profileName by remember { mutableStateOf("My Headphones (AutoEQ)") }
        var rawText by remember {
            mutableStateOf(
                """
                Preamp: -5.2 dB
                Filter 1: ON LSC Fc 105 Hz Gain 4.5 dB Q 0.71
                Filter 2: ON PK Fc 180 Hz Gain -2.1 dB Q 1.20
                Filter 3: ON PK Fc 2400 Hz Gain 3.0 dB Q 2.10
                Filter 4: ON HSC Fc 10000 Hz Gain 1.5 dB Q 0.71
                """.trimIndent()
            )
        }
        var importError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showAutoEqImport = false },
            title = { Text(strings.dspImportAutoEq) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = profileName,
                        onValueChange = { profileName = it },
                        label = { Text("Profile Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().trackTextInputFocus()
                    )
                    OutlinedTextField(
                        value = rawText,
                        onValueChange = { rawText = it; importError = null },
                        label = { Text("ParametricEQ.txt") },
                        minLines = 5,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth().trackTextInputFocus()
                    )
                    importError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (controller.importAutoEqProfile(profileName, rawText)) {
                        showAutoEqImport = false
                    } else {
                        importError = "No valid AutoEQ 'Filter N: ON PK/LSC/HSC ...' lines found."
                    }
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showAutoEqImport = false }) { Text(strings.cancel) } }
        )
    }
}

@Composable
private fun DspToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun formatDb(v: Double): String {
    val r = (v * 10.0).roundToInt() / 10.0
    return "${if (r > 0) "+" else ""}$r dB"
}
