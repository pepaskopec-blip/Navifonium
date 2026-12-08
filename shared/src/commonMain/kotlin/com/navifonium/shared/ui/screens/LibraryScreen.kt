package com.navifonium.shared.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.navifonium.shared.domain.model.*
import com.navifonium.shared.state.NavifoniumController
import com.navifonium.shared.state.NavifoniumUiState
import com.navifonium.shared.ui.components.ArtworkBox
import com.navifonium.shared.ui.components.TrackRow
import com.navifonium.shared.ui.components.trackTextInputFocus
import com.navifonium.shared.ui.i18n.AppStrings

private enum class LibraryTab {
    ALBUMS, ARTISTS, TRACKS, PLAYLISTS, GENRES, MOODS, YEARS, COMPOSERS, RADIO, LOCAL
}

@Composable
fun LibraryScreen(
    state: NavifoniumUiState,
    strings: AppStrings,
    controller: NavifoniumController,
    selectedAlbum: Album?,
    onSelectAlbum: (Album?) -> Unit
) {
    var activeTab by remember { mutableStateOf(LibraryTab.ALBUMS) }
    var searchQuery by remember { mutableStateOf("") }
    var showAddRadioDialog by remember { mutableStateOf(false) }

    if (selectedAlbum != null) {
        AlbumDetailView(
            album = selectedAlbum,
            tracks = state.tracks.filter { it.albumId == selectedAlbum.id }.sortedWith(compareBy({ it.discNumber }, { it.trackNumber })),
            state = state,
            strings = strings,
            controller = controller,
            onBack = { onSelectAlbum(null) }
        )
        return
    }

    val offlineOnly = state.appSettings.offlineOnlyFilter || state.isEffectiveOffline
    val filteredTracks = remember(state.tracks, searchQuery, offlineOnly) {
        state.tracks.filter { t ->
            (!offlineOnly || t.isOfflineAvailable) &&
                (searchQuery.isBlank() ||
                    t.title.contains(searchQuery, true) ||
                    t.artist.contains(searchQuery, true) ||
                    t.album.contains(searchQuery, true) ||
                    t.genre.contains(searchQuery, true) ||
                    t.mood.contains(searchQuery, true) ||
                    t.composer.contains(searchQuery, true))
        }
    }
    val filteredAlbums = remember(state.albums, searchQuery, filteredTracks, offlineOnly) {
        val offlineAlbumIds = if (offlineOnly) filteredTracks.map { it.albumId }.toSet() else null
        state.albums.filter { a ->
            (offlineAlbumIds == null || a.id in offlineAlbumIds) &&
                (searchQuery.isBlank() || a.name.contains(searchQuery, true) || a.artist.contains(searchQuery, true) || a.genre.contains(searchQuery, true))
        }
    }

    val tracksById = remember(state.tracks) { state.tracks.associateBy { it.id } }
    val tracksByArtistId = remember(filteredTracks) { filteredTracks.groupBy { it.artistId } }
    val tracksByArtistName = remember(filteredTracks) { filteredTracks.groupBy { it.artist.lowercase() } }

    Column(modifier = Modifier.fillMaxSize()) {
        // Search & Action Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(strings.searchHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Rounded.Close, null) }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).trackTextInputFocus()
            )
            FilterChip(
                selected = state.appSettings.offlineOnlyFilter,
                onClick = { controller.updateAppSettings { it.copy(offlineOnlyFilter = !it.offlineOnlyFilter) } },
                label = { Text(strings.offlineOnly) },
                leadingIcon = { Icon(Icons.Rounded.OfflinePin, null, modifier = Modifier.size(16.dp)) }
            )
            IconButton(onClick = { controller.syncServer() }, enabled = !state.isSyncing) {
                if (state.isSyncing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(Icons.Rounded.Sync, contentDescription = strings.syncNow)
            }
        }

        // Category Tabs
        val tabs = listOf(
            LibraryTab.ALBUMS to strings.tabAlbums,
            LibraryTab.ARTISTS to strings.tabArtists,
            LibraryTab.TRACKS to strings.tabTracks,
            LibraryTab.PLAYLISTS to strings.tabPlaylists,
            LibraryTab.GENRES to strings.tabGenres,
            LibraryTab.MOODS to strings.tabMoods,
            LibraryTab.YEARS to strings.tabYears,
            LibraryTab.COMPOSERS to strings.tabComposers,
            LibraryTab.RADIO to strings.tabRadio,
            LibraryTab.LOCAL to strings.tabLocal
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            items(tabs) { (tab, label) ->
                FilterChip(
                    selected = activeTab == tab,
                    onClick = { activeTab = tab },
                    label = { Text(label) }
                )
            }
        }

        // Tab Body
        when (activeTab) {
            LibraryTab.ALBUMS -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 152.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 110.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(filteredAlbums, key = { it.id }) { album ->
                        Column(modifier = Modifier.clickable { onSelectAlbum(album) }) {
                            ArtworkBox(album.name, album.coverArtUrl, album.accentHex, size = 152.dp, cornerRadius = 14.dp, modifier = Modifier.fillMaxWidth().aspectRatio(1f))
                            Spacer(Modifier.height(6.dp))
                            Text(album.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${album.artist} • ${if (album.year > 0) album.year else album.genre}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
            }

            LibraryTab.ARTISTS -> {
                val artists = remember(state.artists, searchQuery) {
                    state.artists.filter { searchQuery.isBlank() || it.name.contains(searchQuery, true) }
                }
                LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
                    items(artists, key = { it.id }) { artist ->
                        val artistTracks = tracksByArtistId[artist.id].orEmpty()
                            .ifEmpty { tracksByArtistName[artist.name.lowercase()].orEmpty() }
                        ListItem(
                            headlineContent = { Text(artist.name, fontWeight = FontWeight.SemiBold) },
                            supportingContent = { Text("${artist.albumCount} ${strings.albumsLabel} • ${artistTracks.size} ${strings.tracksLabel}") },
                            leadingContent = { ArtworkBox(artist.name, artist.coverArtUrl, size = 48.dp, cornerRadius = 24.dp) },
                            trailingContent = {
                                FilledTonalIconButton(onClick = { controller.playTracks(artistTracks, 0) }) {
                                    Icon(Icons.Rounded.PlayArrow, null)
                                }
                            },
                            modifier = Modifier.clickable { controller.playTracks(artistTracks, 0) }
                        )
                    }
                }
            }

            LibraryTab.TRACKS -> {
                LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
                    item {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilledTonalButton(onClick = { controller.playTracks(filteredTracks, 0, false) }) {
                                Icon(Icons.Rounded.PlayArrow, null)
                                Spacer(Modifier.width(4.dp))
                                Text(strings.playAll)
                            }
                            OutlinedButton(onClick = { controller.playTracks(filteredTracks, 0, true) }) {
                                Icon(Icons.Rounded.Shuffle, null)
                                Spacer(Modifier.width(4.dp))
                                Text(strings.shuffle)
                            }
                        }
                    }
                    itemsIndexed(filteredTracks, key = { _, t -> t.id }) { idx, track ->
                        TrackRow(
                            track = track,
                            isPlaying = state.currentTrack?.id == track.id,
                            showTechBadge = state.appSettings.showTechBadge,
                            strings = strings,
                            onClick = { controller.playTracks(filteredTracks, idx) },
                            onToggleStar = { controller.toggleTrackStarred(track) },
                            onPlayNext = { controller.playNext(track) },
                            onAddToQueue = { controller.addToQueue(track) },
                            onInstantMix = { controller.playPersonalMix(PersonalMixType.INSTANT_MIX, track) },
                            onDownloadOffline = { controller.downloadTrackOffline(track) }
                        )
                    }
                }
            }

            LibraryTab.PLAYLISTS -> {
                LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
                    items(state.playlists, key = { it.id }) { pl ->
                        val plTracks = remember(pl.trackIds, tracksById) {
                            pl.trackIds.mapNotNull { id -> tracksById[id] }
                        }
                        ListItem(
                            headlineContent = { Text(pl.name, fontWeight = FontWeight.SemiBold) },
                            supportingContent = { Text("${plTracks.size} ${strings.tracksLabel}${if (pl.comment.isNotBlank()) " • ${pl.comment}" else ""}") },
                            leadingContent = { ArtworkBox(pl.name, pl.coverArtUrl, size = 48.dp, cornerRadius = 10.dp) },
                            trailingContent = {
                                Row {
                                    IconButton(onClick = { controller.downloadTracksOffline(plTracks) }) {
                                        Icon(Icons.Rounded.DownloadForOffline, null)
                                    }
                                    FilledTonalIconButton(onClick = { controller.playTracks(plTracks, 0) }) {
                                        Icon(Icons.Rounded.PlayArrow, null)
                                    }
                                }
                            },
                            modifier = Modifier.clickable { controller.playTracks(plTracks, 0) }
                        )
                    }
                }
            }

            LibraryTab.GENRES -> GroupedTrackBrowser(filteredTracks.groupBy { it.genre.ifBlank { "Unknown" } }, Icons.Rounded.MusicNote, strings, controller)
            LibraryTab.MOODS -> GroupedTrackBrowser(filteredTracks.groupBy { it.mood.ifBlank { "Untagged" } }, Icons.Rounded.Mood, strings, controller)
            LibraryTab.YEARS -> {
                val sortedYears = filteredTracks
                    .groupBy { if (it.year > 0) it.year.toString() else "Unknown" }
                    .toList()
                    .sortedWith(compareByDescending<Pair<String, List<Track>>> { it.first.toIntOrNull() ?: Int.MIN_VALUE })
                    .toMap()
                GroupedTrackBrowser(sortedYears, Icons.Rounded.CalendarMonth, strings, controller)
            }
            LibraryTab.COMPOSERS -> GroupedTrackBrowser(filteredTracks.groupBy { it.composer.ifBlank { "Unknown" } }, Icons.Rounded.Person, strings, controller)

            LibraryTab.RADIO -> {
                LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
                    item {
                        FilledTonalButton(
                            onClick = { showAddRadioDialog = true },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Add, null)
                            Spacer(Modifier.width(6.dp))
                            Text(strings.addRadio)
                        }
                    }
                    items(state.radioStations, key = { it.id }) { station ->
                        ListItem(
                            headlineContent = { Text(station.name, fontWeight = FontWeight.SemiBold) },
                            supportingContent = { Text("${station.genre} • ${station.bitrateKbps} kbps • ${station.streamUrl}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingContent = { Icon(Icons.Rounded.Radio, null, tint = MaterialTheme.colorScheme.primary) },
                            trailingContent = {
                                FilledTonalIconButton(onClick = { controller.playRadioStation(station) }) {
                                    Icon(Icons.Rounded.PlayArrow, null)
                                }
                            },
                            modifier = Modifier.clickable { controller.playRadioStation(station) }
                        )
                    }
                }
            }

            LibraryTab.LOCAL -> {
                val localOnly = filteredTracks.filter { it.sourceType == SourceType.LOCAL }
                LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
                    item {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { controller.scanLocalAudio() }, enabled = !state.isScanningLocal) {
                                Icon(Icons.Rounded.FolderOpen, null)
                                Spacer(Modifier.width(6.dp))
                                Text(strings.scanLocal)
                            }
                            if (state.isScanningLocal) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        }
                    }
                    if (localOnly.isEmpty()) {
                        item {
                            Text(
                                "No local files scanned yet. Tap '${strings.scanLocal}' to scan device storage / Music folder.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    } else {
                        itemsIndexed(localOnly, key = { _, t -> t.id }) { idx, track ->
                            TrackRow(
                                track = track,
                                isPlaying = state.currentTrack?.id == track.id,
                                showTechBadge = state.appSettings.showTechBadge,
                                strings = strings,
                                onClick = { controller.playTracks(localOnly, idx) },
                                onToggleStar = { controller.toggleTrackStarred(track) },
                                onPlayNext = { controller.playNext(track) },
                                onAddToQueue = { controller.addToQueue(track) },
                                onInstantMix = { controller.playPersonalMix(PersonalMixType.INSTANT_MIX, track) },
                                onDownloadOffline = {}
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddRadioDialog) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("https://") }
        var genre by remember { mutableStateOf("Electronic") }
        AlertDialog(
            onDismissRequest = { showAddRadioDialog = false },
            title = { Text(strings.addRadio) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Station Name") }, singleLine = true, modifier = Modifier.fillMaxWidth().trackTextInputFocus())
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Stream URL (MP3/AAC/OGG/HLS)") }, singleLine = true, modifier = Modifier.fillMaxWidth().trackTextInputFocus())
                    OutlinedTextField(value = genre, onValueChange = { genre = it }, label = { Text("Genre") }, singleLine = true, modifier = Modifier.fillMaxWidth().trackTextInputFocus())
                }
            },
            confirmButton = {
                Button(onClick = {
                    controller.addRadioStation(name, url, genre)
                    showAddRadioDialog = false
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showAddRadioDialog = false }) { Text(strings.cancel) } }
        )
    }
}

@Composable
private fun GroupedTrackBrowser(
    grouped: Map<String, List<Track>>,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    strings: AppStrings,
    controller: NavifoniumController
) {
    LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
        items(grouped.entries.toList(), key = { it.key }) { (groupName, tracks) ->
            ListItem(
                headlineContent = { Text(groupName, fontWeight = FontWeight.SemiBold) },
                supportingContent = { Text("${tracks.size} ${strings.tracksLabel}") },
                leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
                trailingContent = {
                    Row {
                        IconButton(onClick = { controller.playTracks(tracks, 0, shuffle = true) }) { Icon(Icons.Rounded.Shuffle, null) }
                        FilledTonalIconButton(onClick = { controller.playTracks(tracks, 0) }) { Icon(Icons.Rounded.PlayArrow, null) }
                    }
                },
                modifier = Modifier.clickable { controller.playTracks(tracks, 0) }
            )
        }
    }
}

@Composable
private fun AlbumDetailView(
    album: Album,
    tracks: List<Track>,
    state: NavifoniumUiState,
    strings: AppStrings,
    controller: NavifoniumController,
    onBack: () -> Unit
) {
    LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
                Text(album.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ArtworkBox(album.name, album.coverArtUrl, album.accentHex, size = 128.dp, cornerRadius = 16.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(album.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(album.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    Text("${album.genre} • ${if (album.year > 0) album.year else ""} • ${tracks.size} ${strings.tracksLabel}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { controller.playTracks(tracks, 0) }) {
                            Icon(Icons.Rounded.PlayArrow, null)
                            Spacer(Modifier.width(4.dp))
                            Text(strings.playAll)
                        }
                        FilledTonalIconButton(onClick = { controller.playTracks(tracks, 0, shuffle = true) }) {
                            Icon(Icons.Rounded.Shuffle, null)
                        }
                        FilledTonalIconButton(onClick = { controller.downloadTracksOffline(tracks) }) {
                            Icon(Icons.Rounded.DownloadForOffline, null)
                        }
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
        }
        itemsIndexed(tracks, key = { _, t -> t.id }) { idx, track ->
            TrackRow(
                track = track,
                isPlaying = state.currentTrack?.id == track.id,
                showTechBadge = state.appSettings.showTechBadge,
                strings = strings,
                onClick = { controller.playTracks(tracks, idx) },
                onToggleStar = { controller.toggleTrackStarred(track) },
                onPlayNext = { controller.playNext(track) },
                onAddToQueue = { controller.addToQueue(track) },
                onInstantMix = { controller.playPersonalMix(PersonalMixType.INSTANT_MIX, track) },
                onDownloadOffline = { controller.downloadTrackOffline(track) }
            )
        }
    }
}
