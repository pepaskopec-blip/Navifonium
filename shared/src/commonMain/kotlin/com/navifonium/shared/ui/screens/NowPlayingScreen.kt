package com.navifonium.shared.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.navifonium.shared.domain.lyrics.LyricsParser
import com.navifonium.shared.domain.model.PersonalMixType
import com.navifonium.shared.state.NavifoniumController
import com.navifonium.shared.state.NavifoniumUiState
import com.navifonium.shared.state.RepeatMode
import com.navifonium.shared.ui.components.ArtworkBox
import com.navifonium.shared.ui.components.SignalPathDialog
import com.navifonium.shared.ui.components.SleepTimerDialog
import com.navifonium.shared.ui.components.trackTextInputFocus
import com.navifonium.shared.ui.i18n.AppStrings

private enum class NowPlayingTab { PLAYER, LYRICS, QUEUE, BOOKMARKS }

@Composable
fun NowPlayingScreen(
    state: NavifoniumUiState,
    strings: AppStrings,
    controller: NavifoniumController,
    onClose: () -> Unit,
    onOpenDsp: () -> Unit,
    onOpenCast: () -> Unit
) {
    val track = state.currentTrack
    var tab by remember { mutableStateOf(NowPlayingTab.PLAYER) }
    var showSignalPath by remember { mutableStateOf(false) }
    var showSleepTimer by remember { mutableStateOf(false) }
    var showSaveSnapshot by remember { mutableStateOf(false) }

    val albumAccent = remember(track?.albumId, state.albums) {
        state.albums.find { it.id == track?.albumId }?.accentHex ?: state.appSettings.customAccentArgb
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(albumAccent).copy(alpha = 0.30f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
    ) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Close") }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(strings.nowPlaying, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (track != null) {
                        Text(track.album, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                IconButton(onClick = { showSignalPath = true }) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = strings.signalPath, tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onOpenCast) {
                    Icon(
                        if (state.activeCastDevice != null) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                        contentDescription = strings.castOutput
                    )
                }
            }

            // Tab selector (Player | Lyrics | Queue | Bookmarks)
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                val items = listOf(
                    NowPlayingTab.PLAYER to strings.nowPlaying,
                    NowPlayingTab.LYRICS to strings.lyrics,
                    NowPlayingTab.QUEUE to "${strings.queue} (${state.queue.size})",
                    NowPlayingTab.BOOKMARKS to strings.bookmarks
                )
                items.forEachIndexed { index, (t, label) ->
                    SegmentedButton(
                        selected = tab == t,
                        onClick = { tab = t },
                        shape = SegmentedButtonDefaults.itemShape(index, items.size),
                        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            if (track == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Select a track to start listening", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                when (tab) {
                    NowPlayingTab.PLAYER -> {
                        val duration = state.playback.durationMs.coerceAtLeast(track.durationMs).coerceAtLeast(1L)
                        val position = state.playback.positionMs.coerceIn(0L, duration)
                        var isSeeking by remember(track.id) { mutableStateOf(false) }
                        var seekPreviewMs by remember(track.id) { mutableStateOf(position) }
                        val displayedPos = if (isSeeking) seekPreviewMs.coerceIn(0L, duration) else position

                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val artworkSize = (maxHeight * 0.36f).coerceIn(140.dp, 260.dp)
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 24.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
                            ) {
                                ArtworkBox(
                                    title = track.album,
                                    imageUrl = track.coverArtUrl,
                                    accentArgb = albumAccent,
                                    size = artworkSize,
                                    cornerRadius = 24.dp
                                )

                                // Track title, artist, tech badge & 5-star rating
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = track.title,
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        IconButton(onClick = { controller.toggleTrackStarred(track) }) {
                                            Icon(
                                                if (track.starred) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                null,
                                                tint = if (track.starred) Color(0xFFF43F5E) else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(track.artist, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.height(6.dp))
                                    // Interactive 5-star rating + tech badge
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.clickable { showSignalPath = true }
                                        ) {
                                            Text(
                                                text = "${track.techBadge}${if (state.dspSettings.enabled) " • 64-bit DSP" else ""}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                        Row {
                                            for (star in 1..5) {
                                                Icon(
                                                    imageVector = if (star <= track.rating) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                                    contentDescription = "Rate $star",
                                                    tint = Color(0xFFF59E0B),
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clickable { controller.setTrackRating(track, if (track.rating == star) 0 else star) }
                                                )
                                            }
                                        }
                                    }
                                }

                                // Seek bar (only commits seek on drag release to avoid spamming ffmpeg/ExoPlayer/UPnP)
                                Column(Modifier.fillMaxWidth()) {
                                    Slider(
                                        value = displayedPos.toFloat().coerceIn(0f, duration.toFloat()),
                                        onValueChange = { v ->
                                            isSeeking = true
                                            seekPreviewMs = v.toLong().coerceIn(0L, duration)
                                        },
                                        onValueChangeFinished = {
                                            val target = seekPreviewMs
                                            isSeeking = false
                                            controller.seekTo(target)
                                        },
                                        valueRange = 0f..duration.toFloat()
                                    )
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(NavifoniumController.formatMs(displayedPos), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(NavifoniumController.formatMs(duration), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }

                                // Primary transport controls
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { controller.toggleShuffle() }) {
                                        Icon(
                                            Icons.Rounded.Shuffle,
                                            null,
                                            tint = if (state.shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { controller.previousTrack() }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Rounded.SkipPrevious, null, modifier = Modifier.size(34.dp))
                                    }
                                    FilledIconButton(
                                        onClick = { controller.togglePlayPause() },
                                        modifier = Modifier.size(68.dp)
                                    ) {
                                        Icon(
                                            if (state.playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            null,
                                            modifier = Modifier.size(36.dp)
                                        )
                                    }
                                    IconButton(onClick = { controller.nextTrack() }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Rounded.SkipNext, null, modifier = Modifier.size(34.dp))
                                    }
                                    IconButton(onClick = { controller.cycleRepeatMode() }) {
                                        Icon(
                                            imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                            contentDescription = "Repeat",
                                            tint = if (state.repeatMode != RepeatMode.OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                // Secondary Symfonium action row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    IconButton(onClick = onOpenDsp) {
                                        Icon(Icons.Rounded.Equalizer, contentDescription = strings.dspEq, tint = if (state.dspSettings.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { showSleepTimer = true }) {
                                        Icon(Icons.Rounded.Bedtime, contentDescription = strings.sleepTimer, tint = if (state.sleepTimerRemainingSec != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { controller.saveBookmark() }) {
                                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = strings.addBookmark)
                                    }
                                    IconButton(onClick = { controller.playPersonalMix(PersonalMixType.INSTANT_MIX, track) }) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = strings.instantMix)
                                    }
                                    IconButton(onClick = { controller.downloadTrackOffline(track) }) {
                                        Icon(
                                            if (track.isOfflineAvailable) Icons.Rounded.OfflinePin else Icons.Rounded.DownloadForOffline,
                                            contentDescription = strings.downloadOffline,
                                            tint = if (track.isOfflineAvailable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    NowPlayingTab.LYRICS -> {
                        val lyrics = state.currentLyrics
                        if (lyrics == null || !lyrics.hasContent) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(strings.noLyrics, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else if (lyrics.isSynced) {
                            val activeIdx = LyricsParser.activeLineIndex(lyrics.syncedLines, state.playback.positionMs)
                            val listState = rememberLazyListState()
                            LaunchedEffect(activeIdx) {
                                if (activeIdx >= 0) listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
                            }
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(24.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(lyrics.syncedLines) { i, line ->
                                    val isCurrent = i == activeIdx
                                    Text(
                                        text = line.text.ifBlank { "♪" },
                                        style = if (isCurrent) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { controller.seekTo(line.timeMs) }
                                            .padding(vertical = 4.dp)
                                    )
                                }
                            }
                        } else {
                            LazyColumn(contentPadding = PaddingValues(24.dp), modifier = Modifier.fillMaxSize()) {
                                item {
                                    Text(lyrics.plainText, style = MaterialTheme.typography.bodyLarge, lineHeight = MaterialTheme.typography.headlineSmall.lineHeight)
                                }
                            }
                        }
                    }

                    NowPlayingTab.QUEUE -> {
                        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(strings.queueSnapshots, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    FilledTonalButton(onClick = { showSaveSnapshot = true }) {
                                        Icon(Icons.Rounded.Save, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(strings.saveSnapshot)
                                    }
                                }
                            }
                            if (state.queueSnapshots.isNotEmpty()) {
                                items(state.queueSnapshots, key = { it.id }) { snap ->
                                    ElevatedCard(Modifier.fillMaxWidth().clickable { controller.restoreQueueSnapshot(snap) }) {
                                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Restore, null, tint = MaterialTheme.colorScheme.primary)
                                            Spacer(Modifier.width(10.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(snap.name, fontWeight = FontWeight.SemiBold)
                                                Text("${snap.trackIds.size} ${strings.tracksLabel}", style = MaterialTheme.typography.labelSmall)
                                            }
                                            IconButton(onClick = { controller.deleteQueueSnapshot(snap.id) }) {
                                                Icon(Icons.Rounded.Delete, null)
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                                Text("${strings.queue} (${state.queue.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }
                            itemsIndexed(state.queue, key = { idx, t -> "${t.id}_$idx" }) { idx, item ->
                                val isCur = idx == state.queueIndex
                                ListItem(
                                    headlineContent = {
                                        Text(item.title, fontWeight = if (isCur) FontWeight.Bold else FontWeight.Normal, color = if (isCur) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                    },
                                    supportingContent = { Text(item.artist) },
                                    trailingContent = {
                                        Row {
                                            IconButton(onClick = { controller.moveQueueItem(idx, idx - 1) }, enabled = idx > 0) { Icon(Icons.Rounded.ArrowUpward, null) }
                                            IconButton(onClick = { controller.moveQueueItem(idx, idx + 1) }, enabled = idx < state.queue.lastIndex) { Icon(Icons.Rounded.ArrowDownward, null) }
                                            IconButton(onClick = { controller.removeFromQueue(idx) }) { Icon(Icons.Rounded.Close, null) }
                                        }
                                    },
                                    modifier = Modifier.clickable { controller.jumpToQueueIndex(idx) }
                                )
                            }
                        }
                    }

                    NowPlayingTab.BOOKMARKS -> {
                        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                Button(onClick = { controller.saveBookmark() }, modifier = Modifier.fillMaxWidth()) {
                                    Icon(Icons.Rounded.BookmarkAdd, null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("${strings.addBookmark} (${NavifoniumController.formatMs(state.playback.positionMs)})")
                                }
                            }
                            items(state.bookmarks, key = { it.id }) { bm ->
                                ElevatedCard(Modifier.fillMaxWidth().clickable { controller.jumpToBookmark(bm) }) {
                                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Bookmark, null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(bm.trackTitle, fontWeight = FontWeight.SemiBold)
                                            Text("${NavifoniumController.formatMs(bm.positionMs)} • ${bm.comment}", style = MaterialTheme.typography.labelSmall)
                                        }
                                        IconButton(onClick = { controller.deleteBookmark(bm.id) }) {
                                            Icon(Icons.Rounded.Delete, null)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSignalPath) {
        SignalPathDialog(state.signalPath, strings) { showSignalPath = false }
    }
    if (showSleepTimer) {
        SleepTimerDialog(state.sleepTimerRemainingSec, strings, { controller.startSleepTimer(it) }) { showSleepTimer = false }
    }
    if (showSaveSnapshot) {
        var snapName by remember { mutableStateOf("Queue ${state.queue.size} tracks") }
        AlertDialog(
            onDismissRequest = { showSaveSnapshot = false },
            title = { Text(strings.saveSnapshot) },
            text = { OutlinedTextField(value = snapName, onValueChange = { snapName = it }, singleLine = true, modifier = Modifier.trackTextInputFocus()) },
            confirmButton = {
                Button(onClick = { controller.saveQueueSnapshot(snapName); showSaveSnapshot = false }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showSaveSnapshot = false }) { Text(strings.cancel) } }
        )
    }
}
