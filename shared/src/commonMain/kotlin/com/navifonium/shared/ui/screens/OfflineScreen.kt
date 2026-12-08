package com.navifonium.shared.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.navifonium.shared.domain.model.*
import com.navifonium.shared.platform.currentTimeMillis
import com.navifonium.shared.state.NavifoniumController
import com.navifonium.shared.state.NavifoniumUiState
import com.navifonium.shared.ui.components.trackTextInputFocus
import com.navifonium.shared.ui.i18n.AppStrings
import kotlin.math.roundToInt

@Composable
fun OfflineScreen(
    state: NavifoniumUiState,
    strings: AppStrings,
    controller: NavifoniumController
) {
    val off = state.offlineSettings
    var showAddRule by remember { mutableStateOf(false) }
    var homeSsidInput by remember { mutableStateOf(off.homeWifiSsids.joinToString(", ")) }
    LaunchedEffect(off.homeWifiSsids) {
        val parsedLocal = homeSsidInput.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (parsedLocal != off.homeWifiSsids) {
            homeSsidInput = off.homeWifiSsids.joinToString(", ")
        }
    }

    val usedMb = (state.cacheSizeBytes / (1024.0 * 1024.0) * 10.0).roundToInt() / 10.0
    val progress = (usedMb / off.maxCacheSizeMb.coerceAtLeast(1)).toFloat().coerceIn(0f, 1f)
    val cachedTracks = remember(state.tracks) { state.tracks.filter { it.isOfflineAvailable } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(strings.offlineTitle, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }

        // Storage & Controls card
        item {
            ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Cache Storage", fontWeight = FontWeight.SemiBold)
                        Text("$usedMb MB / ${off.maxCacheSizeMb} MB", color = MaterialTheme.colorScheme.primary)
                    }
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { controller.runAutoCacheNow() }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.offlineRunNow)
                        }
                        OutlinedButton(onClick = { controller.clearOfflineCache() }) {
                            Icon(Icons.Rounded.DeleteSweep, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.offlineClear)
                        }
                    }

                    HorizontalDivider()

                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(strings.offlineForce, modifier = Modifier.weight(1f))
                        Switch(checked = off.forceOfflineMode, onCheckedChange = { v -> controller.updateOfflineSettings { it.copy(forceOfflineMode = v) } })
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(strings.offlineAutoWifi, modifier = Modifier.weight(1f))
                        Switch(checked = off.autoOfflineOutsideHomeWifi, onCheckedChange = { v -> controller.updateOfflineSettings { it.copy(autoOfflineOutsideHomeWifi = v) } })
                    }
                    if (off.autoOfflineOutsideHomeWifi) {
                        OutlinedTextField(
                            value = homeSsidInput,
                            onValueChange = {
                                homeSsidInput = it
                                val list = it.split(",").map { s -> s.trim() }.filter { s -> s.isNotEmpty() }
                                controller.updateOfflineSettings { cur -> cur.copy(homeWifiSsids = list) }
                            },
                            label = { Text("Home Wi-Fi SSIDs (comma-separated)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().trackTextInputFocus()
                        )
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Download on Wi-Fi only", modifier = Modifier.weight(1f))
                        Switch(checked = off.wifiOnlyDownload, onCheckedChange = { v -> controller.updateOfflineSettings { it.copy(wifiOnlyDownload = v) } })
                    }
                }
            }
        }

        // Transcoding Profiles
        item {
            ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.settingsTranscoding, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    TranscodeProfileSelector("Wi-Fi Stream", off.wifiTranscode) { p -> controller.updateOfflineSettings { it.copy(wifiTranscode = p) } }
                    TranscodeProfileSelector("Mobile / Cellular", off.cellularTranscode) { p -> controller.updateOfflineSettings { it.copy(cellularTranscode = p) } }
                    TranscodeProfileSelector("Offline Cache Downscale", off.cacheTranscode) { p -> controller.updateOfflineSettings { it.copy(cacheTranscode = p) } }
                    TranscodeProfileSelector("Chromecast / UPnP Cast", off.castTranscode) { p -> controller.updateOfflineSettings { it.copy(castTranscode = p) } }
                }
            }
        }

        // Auto-Offline Rules
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(strings.offlineAutoRules, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                FilledTonalButton(onClick = { showAddRule = true }) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Rule")
                }
            }
        }

        items(state.autoCacheRules, key = { it.id }) { rule ->
            ElevatedCard(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = rule.enabled,
                        onCheckedChange = { v -> controller.saveAutoCacheRule(rule.copy(enabled = v)) }
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(rule.name, fontWeight = FontWeight.SemiBold)
                        Text("${rule.type.name} • limit ${rule.limitCount}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { controller.deleteAutoCacheRule(rule.id) }) { Icon(Icons.Rounded.Delete, null) }
                }
            }
        }

        item {
            Text("Available Offline (${cachedTracks.size} ${strings.tracksLabel})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }

        items(cachedTracks.take(25), key = { it.id }) { track ->
            ListItem(
                headlineContent = { Text(track.title) },
                supportingContent = { Text("${track.artist} • ${track.techBadge}") },
                leadingContent = { Icon(Icons.Rounded.OfflinePin, null, tint = MaterialTheme.colorScheme.primary) },
                trailingContent = {
                    IconButton(onClick = { controller.playTrack(track) }) { Icon(Icons.Rounded.PlayArrow, null) }
                }
            )
        }
    }

    if (showAddRule) {
        var name by remember { mutableStateOf("Top Rated Offline") }
        var type by remember { mutableStateOf(AutoCacheRuleType.TOP_RATED) }
        var selectedTargetId by remember { mutableStateOf<String?>(null) }
        var limit by remember { mutableStateOf("50") }
        AlertDialog(
            onDismissRequest = { showAddRule = false },
            title = { Text("New Auto-Offline Rule") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Rule Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().trackTextInputFocus()
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        AutoCacheRuleType.entries.forEach { t ->
                            FilterChip(
                                selected = type == t,
                                onClick = {
                                    type = t
                                    selectedTargetId = when (t) {
                                        AutoCacheRuleType.SMART_PLAYLIST -> state.smartPlaylists.firstOrNull()?.id
                                        AutoCacheRuleType.PLAYLIST -> state.playlists.firstOrNull()?.id
                                        else -> null
                                    }
                                },
                                label = { Text(t.name.replace('_', ' ')) }
                            )
                        }
                    }
                    if (type == AutoCacheRuleType.SMART_PLAYLIST && state.smartPlaylists.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            state.smartPlaylists.forEach { sp ->
                                FilterChip(
                                    selected = selectedTargetId == sp.id,
                                    onClick = { selectedTargetId = sp.id },
                                    label = { Text(sp.name) }
                                )
                            }
                        }
                    } else if (type == AutoCacheRuleType.PLAYLIST && state.playlists.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            state.playlists.forEach { pl ->
                                FilterChip(
                                    selected = selectedTargetId == pl.id,
                                    onClick = { selectedTargetId = pl.id },
                                    label = { Text(pl.name) }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = limit,
                        onValueChange = { limit = it.filter { c -> c.isDigit() } },
                        label = { Text("Limit count") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().trackTextInputFocus()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    controller.saveAutoCacheRule(
                        AutoCacheRule(
                            id = "ac_${currentTimeMillis()}",
                            name = name.ifBlank { type.name },
                            type = type,
                            targetId = selectedTargetId,
                            limitCount = (limit.toIntOrNull() ?: 50).coerceAtLeast(1),
                            enabled = true
                        )
                    )
                    showAddRule = false
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showAddRule = false }) { Text(strings.cancel) } }
        )
    }
}

@Composable
private fun TranscodeProfileSelector(
    label: String,
    profile: TranscodeProfile,
    onChange: (TranscodeProfile) -> Unit
) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 4.dp).horizontalScroll(rememberScrollState())
        ) {
            TranscodeFormat.entries.forEach { fmt ->
                FilterChip(
                    selected = profile.format == fmt,
                    onClick = {
                        val defaultRate = when (fmt) {
                            TranscodeFormat.ORIGINAL -> 0
                            TranscodeFormat.OPUS -> 192
                            TranscodeFormat.AAC -> 256
                            TranscodeFormat.MP3 -> 320
                        }
                        onChange(TranscodeProfile(fmt, defaultRate))
                    },
                    label = { Text(if (fmt == TranscodeFormat.ORIGINAL) "Original" else "${fmt.name} ${if (profile.format == fmt && profile.maxBitrateKbps > 0) "${profile.maxBitrateKbps}k" else ""}") }
                )
            }
        }
    }
}
