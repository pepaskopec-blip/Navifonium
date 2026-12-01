package com.navifonium.shared.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.navifonium.shared.domain.model.Album
import com.navifonium.shared.state.NavifoniumController
import com.navifonium.shared.ui.components.CastPickerDialog
import com.navifonium.shared.ui.components.MiniPlayerBar
import com.navifonium.shared.ui.i18n.Localizations
import com.navifonium.shared.ui.screens.*
import com.navifonium.shared.ui.theme.NavifoniumTheme

private enum class MainTab { HOME, LIBRARY, SMART, OFFLINE, SETTINGS }

@Composable
fun NavifoniumRoot(
    controller: NavifoniumController,
    dynamicDarkScheme: ColorScheme? = null,
    dynamicLightScheme: ColorScheme? = null
) {
    val state by controller.uiState.collectAsState()
    val strings = remember(state.appSettings.languageCode) {
        Localizations.forCode(state.appSettings.languageCode)
    }

    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    var selectedAlbum by remember { mutableStateOf<Album?>(null) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var showDspScreen by remember { mutableStateOf(false) }
    var showCastDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            controller.clearStatusMessage()
        }
    }

    val currentAlbumAccent = remember(state.currentTrack?.albumId, state.albums) {
        state.albums.find { it.id == state.currentTrack?.albumId }?.accentHex
    }

    NavifoniumTheme(
        appSettings = state.appSettings,
        albumAccentArgb = currentAlbumAccent,
        dynamicDarkScheme = dynamicDarkScheme,
        dynamicLightScheme = dynamicLightScheme
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideScreen = maxWidth >= 820.dp
            val navItems = listOf(
                Triple(MainTab.HOME, strings.navHome, Icons.Rounded.Home),
                Triple(MainTab.LIBRARY, strings.navLibrary, Icons.Rounded.LibraryMusic),
                Triple(MainTab.SMART, strings.navSmart, Icons.Rounded.AutoAwesome),
                Triple(MainTab.OFFLINE, strings.navOffline, Icons.Rounded.OfflinePin),
                Triple(MainTab.SETTINGS, strings.navSettings, Icons.Rounded.Settings)
            )

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!isWideScreen && !showNowPlaying && !showDspScreen) {
                        Column {
                            MiniPlayerBar(
                                state = state,
                                onOpenNowPlaying = { showNowPlaying = true },
                                onTogglePlay = { controller.togglePlayPause() },
                                onNext = { controller.nextTrack() },
                                onOpenCast = { showCastDialog = true }
                            )
                            NavigationBar {
                                navItems.forEach { (tab, label, icon) ->
                                    NavigationBarItem(
                                        selected = currentTab == tab,
                                        onClick = { currentTab = tab; selectedAlbum = null },
                                        icon = { Icon(icon, contentDescription = label) },
                                        label = { Text(label, maxLines = 1) }
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isWideScreen && !showNowPlaying) {
                        NavigationRail(
                            header = {
                                IconButton(onClick = { showDspScreen = !showDspScreen }) {
                                    Icon(
                                        Icons.Rounded.Equalizer,
                                        contentDescription = strings.dspEq,
                                        tint = if (showDspScreen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        ) {
                            navItems.forEach { (tab, label, icon) ->
                                NavigationRailItem(
                                    selected = !showDspScreen && currentTab == tab,
                                    onClick = { showDspScreen = false; currentTab = tab; selectedAlbum = null },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        if (showDspScreen) {
                            DspEqScreen(
                                state = state,
                                strings = strings,
                                controller = controller,
                                onBack = { showDspScreen = false }
                            )
                        } else {
                            when (currentTab) {
                                MainTab.HOME -> HomeScreen(
                                    state = state,
                                    strings = strings,
                                    controller = controller,
                                    onOpenAlbum = { album -> selectedAlbum = album; currentTab = MainTab.LIBRARY },
                                    onOpenDsp = { showDspScreen = true },
                                    onOpenCast = { showCastDialog = true },
                                    onOpenSettings = { currentTab = MainTab.SETTINGS }
                                )
                                MainTab.LIBRARY -> LibraryScreen(
                                    state = state,
                                    strings = strings,
                                    controller = controller,
                                    selectedAlbum = selectedAlbum,
                                    onSelectAlbum = { selectedAlbum = it }
                                )
                                MainTab.SMART -> SmartPlaylistsScreen(state, strings, controller)
                                MainTab.OFFLINE -> OfflineScreen(state, strings, controller)
                                MainTab.SETTINGS -> SettingsScreen(
                                    state = state,
                                    strings = strings,
                                    controller = controller,
                                    onOpenDsp = { showDspScreen = true }
                                )
                            }
                        }

                        // Desktop/Tablet bottom MiniPlayer overlay
                        if (isWideScreen && !showNowPlaying) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp)
                            ) {
                                MiniPlayerBar(
                                    state = state,
                                    onOpenNowPlaying = { showNowPlaying = true },
                                    onTogglePlay = { controller.togglePlayPause() },
                                    onNext = { controller.nextTrack() },
                                    onOpenCast = { showCastDialog = true }
                                )
                            }
                        }
                    }
                }
            }

            // Full-screen Now Playing overlay
            AnimatedVisibility(
                visible = showNowPlaying,
                enter = slideInVertically { it },
                exit = slideOutVertically { it }
            ) {
                NowPlayingScreen(
                    state = state,
                    strings = strings,
                    controller = controller,
                    onClose = { showNowPlaying = false },
                    onOpenDsp = { showNowPlaying = false; showDspScreen = true },
                    onOpenCast = { showCastDialog = true }
                )
            }

            if (showCastDialog) {
                CastPickerDialog(
                    state = state,
                    strings = strings,
                    onScan = { controller.scanCastDevices() },
                    onSelect = { controller.selectCastDevice(it) },
                    onDismiss = { showCastDialog = false }
                )
            }
        }
    }
}
