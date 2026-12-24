package com.navifonium.shared.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.navifonium.shared.domain.model.*
import com.navifonium.shared.platform.CastDevice
import com.navifonium.shared.platform.CastProtocol
import com.navifonium.shared.state.NavifoniumController
import com.navifonium.shared.state.NavifoniumUiState
import com.navifonium.shared.ui.i18n.AppStrings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Tracks whether any text input currently holds focus so global keyboard shortcuts (e.g. Spacebar
 * play/pause on Desktop) never hijack typing inside search bars or dialogs.
 */
object TextInputFocusTracker {
    private var focusedCount = 0
    val isAnyTextInputFocused: Boolean get() = focusedCount > 0

    fun onFocusChange(wasFocused: Boolean, isFocused: Boolean) {
        if (!wasFocused && isFocused) focusedCount++
        else if (wasFocused && !isFocused) focusedCount = (focusedCount - 1).coerceAtLeast(0)
    }
}

@Composable
fun Modifier.trackTextInputFocus(): Modifier {
    var focused by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onDispose {
            if (focused) {
                TextInputFocusTracker.onFocusChange(wasFocused = true, isFocused = false)
                focused = false
            }
        }
    }
    return this.onFocusChanged { state ->
        val now = state.isFocused
        if (now != focused) {
            TextInputFocusTracker.onFocusChange(wasFocused = focused, isFocused = now)
            focused = now
        }
    }
}

/**
 * Crisp vector-rendered Navifonium app icon matching the Android, Desktop, and iOS launcher artwork.
 */
@Composable
fun NavifoniumLogo(
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(size * 0.24f)
    Canvas(
        modifier = modifier
            .size(size)
            .clip(shape)
            .border(
                width = (size * 0.025f).coerceAtLeast(0.75.dp),
                brush = Brush.verticalGradient(
                    listOf(
                        Color(0xFF93D7FF).copy(alpha = 0.30f),
                        Color(0xFF6366F1).copy(alpha = 0.12f)
                    )
                ),
                shape = shape
            )
    ) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        // Map master 820x820 standalone coordinate space (130..950) directly to canvas
        val scale = w / 820f
        fun sx(v: Float) = (v - 130f) * scale
        fun sy(v: Float) = (v - 130f) * scale

        // Studio midnight backdrop
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF13264B), Color(0xFF0B152C), Color(0xFF050915)),
                start = Offset.Zero,
                end = Offset(w, h)
            )
        )
        // Ambient cyan-indigo center glow
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF38BDF8).copy(alpha = 0.34f),
                    Color(0xFF6366F1).copy(alpha = 0.14f),
                    Color.Transparent
                ),
                center = Offset(cx, cy * 0.96f),
                radius = w * 0.56f
            )
        )

        // Recessed dark hi-res vinyl disc
        val discR = 288f * scale
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF1D3564).copy(alpha = 0.62f),
                    Color(0xFF0D1A35).copy(alpha = 0.62f),
                    Color(0xFF060C1A).copy(alpha = 0.85f)
                ),
                center = Offset(cx - discR * 0.25f, cy - discR * 0.30f),
                radius = discR * 1.45f
            ),
            radius = discR,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = Color(0xFFE0F2FE).copy(alpha = 0.06f),
            radius = 252f * scale,
            center = Offset(cx, cy),
            style = Stroke(width = 2f * scale)
        )

        // Outer Acoustic Resonance Halo (soft glow + crisp gradient arcs)
        val arcTopLeft = Offset(cx - discR, cy - discR)
        val arcSize = Size(discR * 2f, discR * 2f)
        drawArc(
            color = Color(0xFF38BDF8).copy(alpha = 0.24f),
            startAngle = 136f,
            sweepAngle = 132f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = 40f * scale, cap = StrokeCap.Round)
        )
        drawArc(
            color = Color(0xFF60A5FA).copy(alpha = 0.24f),
            startAngle = 316f,
            sweepAngle = 132f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = 40f * scale, cap = StrokeCap.Round)
        )
        drawArc(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFBAE6FD), Color(0xFF38BDF8), Color(0xFF6366F1)),
                start = Offset(cx - discR * 0.7f, cy - discR),
                end = Offset(cx - discR * 0.2f, cy + discR)
            ),
            startAngle = 136f,
            sweepAngle = 132f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = 24f * scale, cap = StrokeCap.Round)
        )
        drawArc(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF38BDF8), Color(0xFF60A5FA), Color(0xFFA78BFA)),
                start = Offset(cx + discR * 0.2f, cy - discR),
                end = Offset(cx + discR * 0.8f, cy + discR)
            ),
            startAngle = 316f,
            sweepAngle = 132f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = 24f * scale, cap = StrokeCap.Round)
        )

        // Centered acoustic pulse dots in the halo gaps (292° & 112°)
        val rad1 = 292.0 * PI / 180.0
        val rad2 = 112.0 * PI / 180.0
        drawCircle(
            color = Color(0xFF7DD3FC),
            radius = 14f * scale,
            center = Offset(cx + (discR * cos(rad1)).toFloat(), cy + (discR * sin(rad1)).toFloat())
        )
        drawCircle(
            color = Color(0xFF818CF8),
            radius = 14f * scale,
            center = Offset(cx + (discR * cos(rad2)).toFloat(), cy + (discR * sin(rad2)).toFloat())
        )

        // Sculpted "N" Monogram pillars
        val pillarW = 76f * scale
        val pillarH = 328f * scale
        val corner = CornerRadius(38f * scale, 38f * scale)
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.White, Color(0xFFE0F2FE), Color(0xFF7DD3FC)),
                startY = sy(376f),
                endY = sy(704f)
            ),
            topLeft = Offset(sx(380f), sy(376f)),
            size = Size(pillarW, pillarH),
            cornerRadius = corner
        )
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF93C5FD), Color(0xFF38BDF8), Color(0xFF818CF8)),
                startY = sy(376f),
                endY = sy(704f)
            ),
            topLeft = Offset(sx(624f), sy(376f)),
            size = Size(pillarW, pillarH),
            cornerRadius = corner
        )

        // Subtle shadow under diagonal ribbon
        drawLine(
            color = Color(0xFF030816).copy(alpha = 0.42f),
            start = Offset(sx(418f), sy(423f)),
            end = Offset(sx(662f), sy(675f)),
            strokeWidth = 82f * scale,
            cap = StrokeCap.Round
        )
        // Diagonal acoustic bridge ribbon
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(Color.White, Color(0xFF7DD3FC), Color(0xFF38BDF8), Color(0xFFA78BFA)),
                start = Offset(sx(418f), sy(414f)),
                end = Offset(sx(662f), sy(666f))
            ),
            start = Offset(sx(418f), sy(414f)),
            end = Offset(sx(662f), sy(666f)),
            strokeWidth = 76f * scale,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun ArtworkBox(
    title: String,
    imageUrl: String?,
    accentArgb: Long? = null,
    size: Dp = 56.dp,
    cornerRadius: Dp = 10.dp,
    modifier: Modifier = Modifier
) {
    val palette = listOf(
        Color(0xFF0EA5E9), Color(0xFF10B981), Color(0xFF8B5CF6),
        Color(0xFFF59E0B), Color(0xFFEC4899), Color(0xFF6366F1)
    )
    val baseColor = accentArgb?.let { Color(it) } ?: palette[abs(title.hashCode()) % palette.size]
    val darkColor = Color(0xFF0F172A)

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(Brush.linearGradient(listOf(baseColor.copy(alpha = 0.9f), darkColor))),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Album,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.35f),
            modifier = Modifier.size(size * 0.55f)
        )
        if (!imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun TrackRow(
    track: Track,
    isPlaying: Boolean,
    showTechBadge: Boolean,
    strings: AppStrings,
    onClick: () -> Unit,
    onToggleStar: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onInstantMix: () -> Unit,
    onDownloadOffline: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkBox(title = track.album, imageUrl = track.coverArtUrl, size = 48.dp, cornerRadius = 8.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium,
                    color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (track.isOfflineAvailable) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.OfflinePin,
                        contentDescription = "Offline",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Text(
                text = "${track.artist} • ${track.album}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showTechBadge) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = track.techBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    if (track.bpm > 0) {
                        Text(
                            text = "${track.bpm} BPM",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (track.rating > 0) {
                        Text(
                            text = "★".repeat(track.rating),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFF59E0B)
                        )
                    }
                }
            }
        }
        Text(
            text = NavifoniumController.formatMs(track.durationMs),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        IconButton(onClick = onToggleStar) {
            Icon(
                imageVector = if (track.starred) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = "Favorite",
                tint = if (track.starred) Color(0xFFF43F5E) else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "More")
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(
                    text = { Text(strings.playNext) },
                    leadingIcon = { Icon(Icons.Rounded.QueuePlayNext, null) },
                    onClick = { menuExpanded = false; onPlayNext() }
                )
                DropdownMenuItem(
                    text = { Text(strings.addToQueue) },
                    leadingIcon = { Icon(Icons.Rounded.AddToQueue, null) },
                    onClick = { menuExpanded = false; onAddToQueue() }
                )
                DropdownMenuItem(
                    text = { Text(strings.instantMix) },
                    leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null) },
                    onClick = { menuExpanded = false; onInstantMix() }
                )
                DropdownMenuItem(
                    text = { Text(strings.downloadOffline) },
                    leadingIcon = { Icon(Icons.Rounded.DownloadForOffline, null) },
                    onClick = { menuExpanded = false; onDownloadOffline() }
                )
            }
        }
    }
}

@Composable
fun MiniPlayerBar(
    state: NavifoniumUiState,
    onOpenNowPlaying: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onOpenCast: () -> Unit
) {
    val track = state.currentTrack ?: return
    val duration = state.playback.durationMs.coerceAtLeast(track.durationMs).coerceAtLeast(1L)
    val progress = (state.playback.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)

    Surface(
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .clickable(onClick = onOpenNowPlaying)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkBox(title = track.album, imageUrl = track.coverArtUrl, size = 44.dp, cornerRadius = 8.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${track.artist} • ${track.techBadge}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onOpenCast) {
                    Icon(
                        imageVector = if (state.activeCastDevice != null) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                        contentDescription = "Cast",
                        tint = if (state.activeCastDevice != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledIconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = if (state.playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause"
                    )
                }
                IconButton(onClick = onNext) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next")
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
    }
}

@Composable
fun CastPickerDialog(
    state: NavifoniumUiState,
    strings: AppStrings,
    onScan: () -> Unit,
    onSelect: (CastDevice?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Cast, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(strings.castTitle)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ListItem(
                    headlineContent = { Text(strings.castLocal) },
                    supportingContent = { Text(state.playback.audioOutputName) },
                    leadingContent = { Icon(Icons.Rounded.Speaker, null) },
                    trailingContent = {
                        if (state.activeCastDevice == null) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelect(null); onDismiss() }
                )
                HorizontalDivider()
                if (state.isScanningCast) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Scanning Chromecast & UPnP/DLNA…", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (state.castDevices.isEmpty() && !state.isScanningCast) {
                    Text(
                        "No Chromecast or UPnP/DLNA renderers found yet. Tap scan to discover devices on your LAN.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                        items(state.castDevices) { dev ->
                            val selected = state.activeCastDevice?.id == dev.id
                            ListItem(
                                headlineContent = { Text(dev.name) },
                                supportingContent = { Text("${dev.protocol.name} ${if (dev.manufacturer.isNotBlank()) "• ${dev.manufacturer}" else ""}") },
                                leadingContent = {
                                    Icon(
                                        if (dev.protocol == CastProtocol.CHROMECAST) Icons.Rounded.Cast else Icons.Rounded.Tv,
                                        null
                                    )
                                },
                                trailingContent = {
                                    if (selected) Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                                },
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelect(dev); onDismiss() }
                            )
                        }
                    }
                }
                OutlinedButton(onClick = onScan, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.castScan)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } }
    )
}

@Composable
fun SleepTimerDialog(
    remainingSec: Int?,
    strings: AppStrings,
    onSetMinutes: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.sleepTimer) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (remainingSec != null) {
                    Text(
                        "Active: ${remainingSec / 60}m ${remainingSec % 60}s (with 10s smooth fade-out)",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
                val presets = listOf(5, 15, 30, 45, 60, 90)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    presets.take(3).forEach { m ->
                        FilledTonalButton(onClick = { onSetMinutes(m); onDismiss() }, modifier = Modifier.weight(1f)) {
                            Text("${m}m")
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    presets.drop(3).forEach { m ->
                        FilledTonalButton(onClick = { onSetMinutes(m); onDismiss() }, modifier = Modifier.weight(1f)) {
                            Text("${m}m")
                        }
                    }
                }
                if (remainingSec != null) {
                    OutlinedButton(onClick = { onSetMinutes(0); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
                        Text("Turn Off Timer")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}

@Composable
fun SignalPathDialog(
    signalPath: AudioSignalPath,
    strings: AppStrings,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.GraphicEq, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(strings.signalPath)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                signalPath.nodes.forEachIndexed { i, node ->
                    Row(verticalAlignment = Alignment.Top) {
                        Box(
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(if (node.isLossless) Color(0xFF10B981) else Color(0xFFF59E0B))
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(node.stage, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(node.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(node.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (i < signalPath.nodes.lastIndex) {
                        Box(
                            modifier = Modifier
                                .padding(start = 5.dp)
                                .width(2.dp)
                                .height(12.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } }
    )
}
