package com.navifonium.shared.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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

@Composable
fun SmartPlaylistsScreen(
    state: NavifoniumUiState,
    strings: AppStrings,
    controller: NavifoniumController
) {
    var editingPlaylist by remember { mutableStateOf<SmartPlaylist?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(strings.smartTitle, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                FilledTonalButton(onClick = {
                    editingPlaylist = SmartPlaylist(
                        id = "sp_${currentTimeMillis()}",
                        name = "New Smart Mix",
                        rules = listOf(SmartRule(SmartRuleField.GENRE, SmartRuleOperator.CONTAINS, "Synth"))
                    )
                }) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.smartNew)
                }
            }
        }

        // Dynamic Personal Mixes
        item {
            Text(strings.homeMixes, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(PersonalMixType.entries) { mix ->
                    ElevatedCard(
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.width(170.dp).clickable { controller.playPersonalMix(mix, state.currentTrack) }
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(8.dp))
                            Text(mix.name.replace('_', ' '), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        item {
            Text(strings.homeSmart, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }

        items(state.smartPlaylists, key = { it.id }) { sp ->
            val matched = remember(sp, state.tracks) { controller.evaluateSmartPlaylist(sp) }
            ElevatedCard(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(sp.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "${matched.size} ${strings.tracksLabel} • ${sp.matchMode.name} • ${sp.sortBy.name}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (sp.description.isNotBlank()) {
                                Text(sp.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(onClick = { editingPlaylist = sp }) { Icon(Icons.Rounded.Edit, null) }
                        IconButton(onClick = { controller.downloadTracksOffline(matched) }) { Icon(Icons.Rounded.DownloadForOffline, null) }
                        FilledTonalIconButton(onClick = { controller.playTracks(matched, 0) }) { Icon(Icons.Rounded.PlayArrow, null) }
                    }
                    if (sp.rules.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        sp.rules.forEach { r ->
                            Text(
                                "• ${r.field.name} ${r.operator.name} \"${r.value}\"",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    editingPlaylist?.let { initial ->
        SmartPlaylistEditorDialog(
            initial = initial,
            strings = strings,
            onSave = {
                controller.saveSmartPlaylist(it)
                editingPlaylist = null
            },
            onDelete = {
                controller.deleteSmartPlaylist(initial.id)
                editingPlaylist = null
            },
            onDismiss = { editingPlaylist = null }
        )
    }
}

@Composable
private fun SmartPlaylistEditorDialog(
    initial: SmartPlaylist,
    strings: AppStrings,
    onSave: (SmartPlaylist) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var matchMode by remember(initial.id) { mutableStateOf(initial.matchMode) }
    var sortBy by remember(initial.id) { mutableStateOf(initial.sortBy) }
    var limitStr by remember(initial.id) { mutableStateOf(initial.limit.toString()) }
    var rules by remember(initial.id) { mutableStateOf(initial.rules) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.smartNew) },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().trackTextInputFocus()
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = matchMode == SmartMatchMode.ALL, onClick = { matchMode = SmartMatchMode.ALL }, label = { Text("AND (All)") })
                        FilterChip(selected = matchMode == SmartMatchMode.ANY, onClick = { matchMode = SmartMatchMode.ANY }, label = { Text("OR (Any)") })
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = limitStr,
                            onValueChange = { limitStr = it.filter { c -> c.isDigit() } },
                            label = { Text("Limit") },
                            singleLine = true,
                            modifier = Modifier.width(100.dp).trackTextInputFocus()
                        )
                        var sortExpanded by remember { mutableStateOf(false) }
                        Box(Modifier.weight(1f)) {
                            OutlinedButton(onClick = { sortExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                                Text("Sort: ${sortBy.name}", maxLines = 1)
                            }
                            DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
                                SmartSortBy.entries.forEach { s ->
                                    DropdownMenuItem(text = { Text(s.name) }, onClick = { sortBy = s; sortExpanded = false })
                                }
                            }
                        }
                    }
                }
                items(rules.indices.toList()) { idx ->
                    val rule = rules.getOrNull(idx) ?: return@items
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                var fExp by remember { mutableStateOf(false) }
                                Box {
                                    AssistChip(onClick = { fExp = true }, label = { Text(rule.field.name) })
                                    DropdownMenu(expanded = fExp, onDismissRequest = { fExp = false }) {
                                        SmartRuleField.entries.forEach { f ->
                                            DropdownMenuItem(text = { Text(f.name) }, onClick = {
                                                rules = rules.toMutableList().also { list ->
                                                    if (idx in list.indices) list[idx] = list[idx].copy(field = f)
                                                }
                                                fExp = false
                                            })
                                        }
                                    }
                                }
                                var oExp by remember { mutableStateOf(false) }
                                Box {
                                    AssistChip(onClick = { oExp = true }, label = { Text(rule.operator.name) })
                                    DropdownMenu(expanded = oExp, onDismissRequest = { oExp = false }) {
                                        SmartRuleOperator.entries.forEach { op ->
                                            DropdownMenuItem(text = { Text(op.name) }, onClick = {
                                                rules = rules.toMutableList().also { list ->
                                                    if (idx in list.indices) list[idx] = list[idx].copy(operator = op)
                                                }
                                                oExp = false
                                            })
                                        }
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = {
                                    rules = rules.toMutableList().also { list ->
                                        if (idx in list.indices) list.removeAt(idx)
                                    }
                                }) {
                                    Icon(Icons.Rounded.Close, null)
                                }
                            }
                            if (rule.operator != SmartRuleOperator.IS_TRUE && rule.operator != SmartRuleOperator.IS_FALSE) {
                                OutlinedTextField(
                                    value = rule.value,
                                    onValueChange = { v ->
                                        rules = rules.toMutableList().also { list ->
                                            if (idx in list.indices) list[idx] = list[idx].copy(value = v)
                                        }
                                    },
                                    label = { Text("Value") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().trackTextInputFocus()
                                )
                            }
                        }
                    }
                }
                item {
                    OutlinedButton(
                        onClick = { rules = rules + SmartRule(SmartRuleField.RATING, SmartRuleOperator.GREATER_THAN, "3") },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Add, null)
                        Spacer(Modifier.width(6.dp))
                        Text(strings.smartAddRule)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    initial.copy(
                        name = name.ifBlank { "Smart Playlist" },
                        matchMode = matchMode,
                        sortBy = sortBy,
                        limit = limitStr.toIntOrNull() ?: 50,
                        rules = rules
                    )
                )
            }) { Text(strings.save) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text(strings.delete, color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text(strings.cancel) }
            }
        }
    )
}
