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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.navifonium.shared.domain.model.*
import com.navifonium.shared.state.NavifoniumController
import com.navifonium.shared.state.NavifoniumUiState
import com.navifonium.shared.ui.components.ArtworkBox
import com.navifonium.shared.ui.components.NavifoniumLogo
import com.navifonium.shared.ui.i18n.AppStrings

@Composable
fun HomeScreen(
    state: NavifoniumUiState,
    strings: AppStrings,
    controller: NavifoniumController,
    onOpenAlbum: (Album) -> Unit,
    onOpenDsp: () -> Unit,
    onOpenCast: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var showCustomizeDialog by remember { mutableStateOf(false) }
    val orderedSections = remember(state.appSettings.homeSections) {
        state.appSettings.homeSections.filter { it.enabled }.sortedBy { it.order }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Header bar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NavifoniumLogo(size = 42.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.appName,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${state.tracks.size} ${strings.tracksLabel} • ${state.albums.size} ${strings.albumsLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onOpenDsp) {
                    Icon(Icons.Rounded.Equalizer, contentDescription = strings.dspEq, tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onOpenCast) {
                    Icon(
                        if (state.activeCastDevice != null) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                        contentDescription = strings.castOutput
                    )
                }
                IconButton(onClick = { showCustomizeDialog = true }) {
                    Icon(Icons.Rounded.DashboardCustomize, contentDescription = strings.homeCustomize)
                }
            }
        }

        // Banners (Offline / Demo)
        if (state.isEffectiveOffline) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CloudOff, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Spacer(Modifier.width(10.dp))
                        Text(strings.offlineBanner, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
        } else if (state.servers.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clickable(onClick = onOpenSettings)
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(strings.demoBanner, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Icon(Icons.Rounded.ChevronRight, null)
                    }
                }
            }
        }

        // Dynamic customizable home sections
        orderedSections.forEach { section ->
            when (section.type) {
                HomeSectionType.CONTINUE_LISTENING -> {
                    val recent = state.tracks.sortedByDescending { it.lastPlayedEpochMs }.take(6)
                    if (recent.isNotEmpty()) {
                        item(key = "sec_continue") {
                            SectionHeader(strings.homeContinue, onAction = { controller.playTracks(recent, 0) }, actionLabel = strings.playAll)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(recent, key = { it.id }) { track ->
                                    ElevatedCard(
                                        modifier = Modifier.width(180.dp).clickable { controller.playTrack(track) },
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            ArtworkBox(track.album, track.coverArtUrl, size = 46.dp, cornerRadius = 8.dp)
                                            Spacer(Modifier.width(10.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(track.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(track.artist, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HomeSectionType.QUICK_MIXES -> {
                    item(key = "sec_mixes") {
                        SectionHeader(strings.homeMixes)
                        val mixes = listOf(
                            PersonalMixType.INSTANT_MIX to ("Instant Mix" to Icons.Rounded.AutoAwesome),
                            PersonalMixType.MOST_LOVED to ("Most Loved" to Icons.Rounded.Favorite),
                            PersonalMixType.FORGOTTEN_GEMS to ("Forgotten Gems" to Icons.Rounded.History),
                            PersonalMixType.HIGH_ENERGY to ("High Energy" to Icons.Rounded.Bolt),
                            PersonalMixType.CHILL_MOOD to ("Chill & Ambient" to Icons.Rounded.NightsStay),
                            PersonalMixType.TIME_CAPSULE to ("Time Capsule" to Icons.Rounded.Schedule)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(mixes) { (type, meta) ->
                                FilledTonalButton(
                                    onClick = { controller.playPersonalMix(type, state.currentTrack) },
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(meta.second, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(meta.first)
                                }
                            }
                        }
                    }
                }

                HomeSectionType.RECENTLY_ADDED -> {
                    val albums = state.albums.sortedByDescending { it.createdEpochMs }.take(10)
                    if (albums.isNotEmpty()) {
                        item(key = "sec_recent") {
                            SectionHeader(strings.homeRecent)
                            AlbumCarousel(albums, onOpenAlbum)
                        }
                    }
                }

                HomeSectionType.FAVORITE_ALBUMS -> {
                    val favs = state.albums.filter { it.starred || it.rating >= 4 }.ifEmpty { state.albums.take(6) }
                    if (favs.isNotEmpty()) {
                        item(key = "sec_favs") {
                            SectionHeader(strings.homeFavorites)
                            AlbumCarousel(favs, onOpenAlbum)
                        }
                    }
                }

                HomeSectionType.SMART_PLAYLISTS -> {
                    if (state.smartPlaylists.isNotEmpty()) {
                        item(key = "sec_smart") {
                            SectionHeader(strings.homeSmart)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(state.smartPlaylists, key = { it.id }) { sp ->
                                    val matched = remember(sp, state.tracks) { controller.evaluateSmartPlaylist(sp) }
                                    ElevatedCard(
                                        modifier = Modifier
                                            .width(210.dp)
                                            .clickable { controller.playTracks(matched, 0) },
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Column(Modifier.padding(14.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Rounded.AutoFixHigh, null, tint = MaterialTheme.colorScheme.primary)
                                                Spacer(Modifier.width(8.dp))
                                                Text(sp.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Text("${matched.size} ${strings.tracksLabel} • ${sp.rules.size} rules", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HomeSectionType.GENRES -> {
                    val genres = state.tracks.mapNotNull { it.genre.takeIf { g -> g.isNotBlank() } }.distinct().sorted()
                    if (genres.isNotEmpty()) {
                        item(key = "sec_genres") {
                            SectionHeader(strings.homeGenres)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(genres) { genre ->
                                    AssistChip(
                                        onClick = {
                                            val matching = state.tracks.filter { it.genre.equals(genre, true) }
                                            controller.playTracks(matching, 0, shuffle = true)
                                        },
                                        label = { Text(genre) },
                                        leadingIcon = { Icon(Icons.Rounded.MusicNote, null, modifier = Modifier.size(16.dp)) }
                                    )
                                }
                            }
                        }
                    }
                }

                HomeSectionType.RADIO -> {
                    if (state.radioStations.isNotEmpty()) {
                        item(key = "sec_radio") {
                            SectionHeader(strings.homeRadio)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(state.radioStations, key = { it.id }) { station ->
                                    ElevatedCard(
                                        modifier = Modifier.width(200.dp).clickable { controller.playRadioStation(station) },
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Radio, null, tint = MaterialTheme.colorScheme.primary)
                                            Spacer(Modifier.width(10.dp))
                                            Column {
                                                Text(station.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${station.genre} • ${station.bitrateKbps}k", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HomeSectionType.STATS -> {
                    item(key = "sec_stats") {
                        SectionHeader(strings.homeStats)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatCard(strings.tracksLabel, state.tracks.size.toString(), Modifier.weight(1f))
                            StatCard(strings.albumsLabel, state.albums.size.toString(), Modifier.weight(1f))
                            StatCard(strings.artistsLabel, state.artists.size.toString(), Modifier.weight(1f))
                            StatCard(strings.cachedLabel, state.tracks.count { it.isOfflineAvailable }.toString(), Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (showCustomizeDialog) {
        HomeCustomizeDialog(
            sections = state.appSettings.homeSections.sortedBy { it.order },
            strings = strings,
            onToggle = { controller.toggleHomeSection(it) },
            onMoveUp = { controller.moveHomeSection(it, -1) },
            onMoveDown = { controller.moveHomeSection(it, 1) },
            onDismiss = { showCustomizeDialog = false }
        )
    }
}

@Composable
private fun SectionHeader(title: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
private fun AlbumCarousel(albums: List<Album>, onOpenAlbum: (Album) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(albums, key = { it.id }) { album ->
            Column(
                modifier = Modifier.width(138.dp).clickable { onOpenAlbum(album) }
            ) {
                ArtworkBox(
                    title = album.name,
                    imageUrl = album.coverArtUrl,
                    accentArgb = album.accentHex,
                    size = 138.dp,
                    cornerRadius = 14.dp
                )
                Spacer(Modifier.height(6.dp))
                Text(album.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${album.artist}${if (album.year > 0) " • ${album.year}" else ""}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    ElevatedCard(modifier = modifier, shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun HomeCustomizeDialog(
    sections: List<HomeSectionConfig>,
    strings: AppStrings,
    onToggle: (HomeSectionType) -> Unit,
    onMoveUp: (HomeSectionType) -> Unit,
    onMoveDown: (HomeSectionType) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.homeCustomize) },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                items(sections, key = { it.type }) { sec ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Checkbox(checked = sec.enabled, onCheckedChange = { onToggle(sec.type) })
                        Text(sec.type.name.replace('_', ' '), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        IconButton(onClick = { onMoveUp(sec.type) }) { Icon(Icons.Rounded.ArrowUpward, null) }
                        IconButton(onClick = { onMoveDown(sec.type) }) { Icon(Icons.Rounded.ArrowDownward, null) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } }
    )
}
