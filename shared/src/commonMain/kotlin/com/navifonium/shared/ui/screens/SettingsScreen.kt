package com.navifonium.shared.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.navifonium.shared.domain.model.*
import com.navifonium.shared.platform.currentTimeMillis
import com.navifonium.shared.platform.platformName
import com.navifonium.shared.state.NavifoniumController
import com.navifonium.shared.state.NavifoniumUiState
import com.navifonium.shared.ui.i18n.AppStrings
import com.navifonium.shared.ui.theme.AccentPaletteSwatches

@Composable
fun SettingsScreen(
    state: NavifoniumUiState,
    strings: AppStrings,
    controller: NavifoniumController,
    onOpenDsp: () -> Unit
) {
    var showAddServer by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(strings.navSettings, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Navifonium KMP • ${platformName()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }

        // Media Servers (Multi-server Navidrome / OpenSubsonic)
        item {
            ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(strings.settingsServers, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        FilledTonalButton(onClick = { showAddServer = true }) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.settingsAddServer)
                        }
                    }

                    if (state.servers.isEmpty()) {
                        Text(
                            "No Navidrome or OpenSubsonic server connected yet. Add one or use Demo Mode.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        state.servers.forEach { srv ->
                            ListItem(
                                headlineContent = { Text(srv.name, fontWeight = FontWeight.SemiBold) },
                                supportingContent = { Text("${srv.baseUrl} • ${srv.username} ${if (srv.serverVersion.isNotBlank()) "(${srv.serverVersion})" else ""}") },
                                leadingContent = { Icon(Icons.Rounded.Dns, null, tint = MaterialTheme.colorScheme.primary) },
                                trailingContent = {
                                    Row {
                                        IconButton(onClick = { controller.syncServer(srv.id) }) { Icon(Icons.Rounded.Sync, null) }
                                        IconButton(onClick = { controller.deleteServer(srv.id) }) { Icon(Icons.Rounded.Delete, null) }
                                    }
                                }
                            )
                        }
                    }

                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Built-in Demo Library", fontWeight = FontWeight.Medium)
                            Text("Synthesized Hi-Res demo tracks & LRC lyrics", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = state.appSettings.demoModeEnabled,
                            onCheckedChange = { v -> controller.updateAppSettings { it.copy(demoModeEnabled = v) } }
                        )
                    }
                }
            }
        }

        // Quick jump to 64-bit DSP
        item {
            ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenDsp)) {
                ListItem(
                    headlineContent = { Text(strings.dspEq, fontWeight = FontWeight.Bold) },
                    supportingContent = { Text("5–31 Band / Parametric EQ, AutoEQ, ReplayGain, Crossfade, Bit-Perfect USB DAC") },
                    leadingContent = { Icon(Icons.Rounded.Equalizer, null, tint = MaterialTheme.colorScheme.primary) },
                    trailingContent = { Icon(Icons.Rounded.ChevronRight, null) }
                )
            }
        }

        // Appearance, Themes & Language
        item {
            ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.settingsAppearance, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

                    // Theme Mode
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.appSettings.themeMode == mode,
                                onClick = { controller.updateAppSettings { it.copy(themeMode = mode) } },
                                label = { Text(mode.name) }
                            )
                        }
                    }

                    // Accent Color Swatches
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Accent:", style = MaterialTheme.typography.bodySmall)
                        AccentPaletteSwatches.forEach { argb ->
                            val selected = state.appSettings.customAccentArgb == argb
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(if (selected) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    .clickable {
                                        controller.updateAppSettings {
                                            it.copy(accentSource = AccentSource.CUSTOM, customAccentArgb = argb)
                                        }
                                    }
                            )
                        }
                    }

                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Adaptive Accent from Album Art", modifier = Modifier.weight(1f))
                        Switch(
                            checked = state.appSettings.accentSource == AccentSource.ALBUM_ART,
                            onCheckedChange = { v ->
                                controller.updateAppSettings { it.copy(accentSource = if (v) AccentSource.ALBUM_ART else AccentSource.CUSTOM) }
                            }
                        )
                    }

                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Show Audiophile Tech Badges (FLAC / kHz / BPM)", modifier = Modifier.weight(1f))
                        Switch(
                            checked = state.appSettings.showTechBadge,
                            onCheckedChange = { v -> controller.updateAppSettings { it.copy(showTechBadge = v) } }
                        )
                    }

                    HorizontalDivider()

                    // Language Switcher CZ / EN
                    Text(strings.settingsLanguage, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.appSettings.languageCode == "cs",
                            onClick = { controller.updateAppSettings { it.copy(languageCode = "cs") } },
                            label = { Text("Čeština (CZ)") }
                        )
                        FilterChip(
                            selected = state.appSettings.languageCode == "en",
                            onClick = { controller.updateAppSettings { it.copy(languageCode = "en") } },
                            label = { Text("English (EN)") }
                        )
                    }
                }
            }
        }

        // JSON Backup & Restore
        item {
            ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.settingsBackup, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("Export or restore all themes, home layout, EQ/AutoEQ profiles, smart playlists & auto-cache rules.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = { showBackupDialog = true }) {
                        Icon(Icons.Rounded.Backup, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("${strings.settingsExport} / ${strings.settingsImport}")
                    }
                }
            }
        }
    }

    if (showAddServer) {
        AddServerDialog(
            strings = strings,
            controller = controller,
            onDismiss = { showAddServer = false }
        )
    }

    if (showBackupDialog) {
        var jsonText by remember { mutableStateOf(controller.exportBackupJson(includePasswords = false)) }
        var feedback by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showBackupDialog = false },
            title = { Text(strings.settingsBackup) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = jsonText,
                        onValueChange = { jsonText = it },
                        label = { Text("Settings JSON") },
                        minLines = 8,
                        maxLines = 12,
                        modifier = Modifier.fillMaxWidth()
                    )
                    feedback?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val res = controller.importBackupJson(jsonText)
                    feedback = if (res.isSuccess) "Imported successfully!" else "Error: ${res.exceptionOrNull()?.message}"
                }) { Text(strings.settingsImport) }
            },
            dismissButton = { TextButton(onClick = { showBackupDialog = false }) { Text("OK") } }
        )
    }
}

@Composable
private fun AddServerDialog(
    strings: AppStrings,
    controller: NavifoniumController,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("My Navidrome") }
    var url by remember { mutableStateOf("https://music.example.com") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var sourceType by remember { mutableStateOf(SourceType.NAVIDROME) }
    var testStatus by remember { mutableStateOf<String?>(null) }

    fun buildConfig() = ServerConfig(
        id = "srv_${currentTimeMillis()}",
        name = name.ifBlank { "Navidrome" },
        baseUrl = url,
        username = username,
        password = password,
        apiKey = apiKey,
        sourceType = sourceType,
        isEnabled = true,
        isPrimary = true
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.settingsAddServer) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = sourceType == SourceType.NAVIDROME, onClick = { sourceType = SourceType.NAVIDROME }, label = { Text("Navidrome") })
                    FilterChip(selected = sourceType == SourceType.OPENSUBSONIC, onClick = { sourceType = SourceType.OPENSUBSONIC }, label = { Text("OpenSubsonic") })
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Server Name") }, singleLine = true)
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Server URL (http/https)") }, singleLine = true)
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username") }, singleLine = true)
                OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password (MD5+Salt auth)") }, singleLine = true)
                OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("OpenSubsonic API Key (optional)") }, singleLine = true)
                OutlinedButton(
                    onClick = {
                        testStatus = "Testing…"
                        controller.testServerConnection(buildConfig()) { res ->
                            testStatus = res.fold(
                                onSuccess = { "Connected: $it" },
                                onFailure = { "Failed: ${it.message}" }
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(strings.testConnection) }
                testStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
            }
        },
        confirmButton = {
            Button(onClick = {
                controller.addOrUpdateServer(buildConfig(), syncImmediately = true)
                onDismiss()
            }) { Text(strings.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}
