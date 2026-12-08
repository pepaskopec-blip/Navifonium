package com.navifonium.shared.state

import com.navifonium.shared.demo.DemoMediaProvider
import com.navifonium.shared.domain.lyrics.LyricsParser
import com.navifonium.shared.domain.model.*
import com.navifonium.shared.domain.smart.SmartPlaylistEngine
import com.navifonium.shared.dsp.AutoEqCatalog
import com.navifonium.shared.dsp.DspPipeline64
import com.navifonium.shared.network.OpenSubsonicClient
import com.navifonium.shared.platform.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.abs

@Serializable
enum class RepeatMode {
    OFF,
    ALL,
    ONE
}

@Serializable
data class PersistedStore(
    val appSettings: AppSettings = AppSettings(),
    val dspSettings: DspSettings = DspSettings(),
    val offlineSettings: OfflineSettings = OfflineSettings(),
    val servers: List<ServerConfig> = emptyList(),
    val smartPlaylists: List<SmartPlaylist> = SmartPlaylistEngine.defaultSmartPlaylists(),
    val autoCacheRules: List<AutoCacheRule> = listOf(
        AutoCacheRule("ac_favorites", "Favorite Tracks", AutoCacheRuleType.FAVORITES, limitCount = 50, enabled = true),
        AutoCacheRule("ac_recent", "Recent Albums", AutoCacheRuleType.RECENT_ALBUMS, limitCount = 5, enabled = false)
    ),
    val customEqProfiles: List<EqProfile> = emptyList(),
    val queueSnapshots: List<QueueSnapshot> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val customRadioStations: List<RadioStation> = emptyList(),
    val syncedArtists: List<Artist> = emptyList(),
    val syncedAlbums: List<Album> = emptyList(),
    val syncedTracks: List<Track> = emptyList(),
    val syncedPlaylists: List<Playlist> = emptyList(),
    val localTracks: List<Track> = emptyList()
)

data class NavifoniumUiState(
    val appSettings: AppSettings = AppSettings(),
    val dspSettings: DspSettings = DspSettings(),
    val offlineSettings: OfflineSettings = OfflineSettings(),
    val servers: List<ServerConfig> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val albums: List<Album> = emptyList(),
    val tracks: List<Track> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val smartPlaylists: List<SmartPlaylist> = SmartPlaylistEngine.defaultSmartPlaylists(),
    val radioStations: List<RadioStation> = emptyList(),
    val autoCacheRules: List<AutoCacheRule> = emptyList(),
    val eqProfiles: List<EqProfile> = AutoEqCatalog.builtInProfiles,
    val queueSnapshots: List<QueueSnapshot> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),

    // Active playback & queue
    val queue: List<Track> = emptyList(),
    val queueIndex: Int = -1,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val playback: EnginePlaybackState = EnginePlaybackState(),
    val currentLyrics: LyricsData? = null,
    val signalPath: AudioSignalPath = AudioSignalPath(),
    val sleepTimerRemainingSec: Int? = null,

    // Connectivity, Cache & Casting
    val network: NetworkState = NetworkState(),
    val isEffectiveOffline: Boolean = false,
    val cacheSizeBytes: Long = 0L,
    val castDevices: List<CastDevice> = emptyList(),
    val activeCastDevice: CastDevice? = null,

    // Status feedback
    val isSyncing: Boolean = false,
    val isScanningLocal: Boolean = false,
    val isScanningCast: Boolean = false,
    val statusMessage: String? = null
) {
    val currentTrack: Track? get() = queue.getOrNull(queueIndex)
}

class NavifoniumController(
    val platform: PlatformBridge,
    private val subsonicClient: OpenSubsonicClient = OpenSubsonicClient(),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val demoBundle = DemoMediaProvider.createCatalog()
    private val demoTracksFlow = MutableStateFlow(demoBundle.tracks)
    private val storeFlow = MutableStateFlow(loadPersistedStore())
    private val store: PersistedStore get() = storeFlow.value
    private val persistTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    private var sleepTimerJob: Job? = null
    private var startTrackJob: Job? = null
    private var unshuffledQueue: List<Track>? = null
    private var lastAutoSwitchedDeviceName: String? = null
    private var lastReportedPlaybackError: String? = null

    private val _uiState = MutableStateFlow(NavifoniumUiState())
    val uiState: StateFlow<NavifoniumUiState> = _uiState.asStateFlow()

    init {
        rebuildLibraryState()
        platform.updateDspSettings(store.dspSettings, null)
        platform.setOnTrackEndedListener {
            scope.launch { onTrackCompleted() }
        }

        // Single serialized persistence loop so rapid updates coalesce and never corrupt JSON on disk
        scope.launch {
            persistTrigger.collect {
                delay(120L)
                val snapshot = storeFlow.value
                runCatching {
                    platform.writeTextFile("navifonium_store_v1.json", json.encodeToString(snapshot))
                }
            }
        }

        // Observe background offline download completions (e.g., Android WorkManager)
        scope.launch {
            platform.downloadResults.collect { evt ->
                onOfflineDownloadResult(evt.trackId, evt.destinationPath, evt.success, evt.errorMessage)
            }
        }

        // Observe playback state from platform audio engine
        scope.launch {
            platform.playbackState.collect { pb ->
                val curTrack = _uiState.value.currentTrack
                // AutoEQ automatic profile switching by connected output device
                if (store.dspSettings.autoSwitchProfileByDevice && pb.audioOutputName != lastAutoSwitchedDeviceName) {
                    lastAutoSwitchedDeviceName = pb.audioOutputName
                    tryAutoSwitchEqProfile(pb.audioOutputName)
                }
                if (!pb.errorMessage.isNullOrBlank() && pb.errorMessage != lastReportedPlaybackError) {
                    lastReportedPlaybackError = pb.errorMessage
                    postStatus("Playback error: ${pb.errorMessage}")
                } else if (pb.errorMessage == null) {
                    lastReportedPlaybackError = null
                }
                val signalPath = DspPipeline64.buildSignalPath(
                    track = curTrack,
                    dsp = store.dspSettings,
                    outputType = pb.audioOutputType,
                    outputDeviceName = pb.audioOutputName,
                    isBitPerfect = pb.isBitPerfectActive,
                    transcodeProfile = resolveActiveTranscodeProfile()
                )
                _uiState.update { it.copy(playback = pb, signalPath = signalPath) }
            }
        }

        // Observe network state for automatic offline mode outside home Wi-Fi
        scope.launch {
            platform.networkState.collect { net ->
                _uiState.update { state ->
                    val effectiveOffline = computeEffectiveOffline(state.offlineSettings, net)
                    state.copy(network = net, isEffectiveOffline = effectiveOffline)
                }
            }
        }

        // Observe Cast devices
        scope.launch {
            platform.castDevices.collect { devices ->
                _uiState.update { it.copy(castDevices = devices) }
            }
        }
        scope.launch {
            platform.activeCastDevice.collect { active ->
                _uiState.update { it.copy(activeCastDevice = active) }
            }
        }
    }

    private fun computeEffectiveOffline(off: OfflineSettings, net: NetworkState): Boolean {
        if (off.forceOfflineMode) return true
        if (!net.isOnline) return true
        if (off.autoOfflineOutsideHomeWifi) {
            if (!net.isWifi) return true
            if (off.homeWifiSsids.isNotEmpty() && net.wifiSsid != null &&
                off.homeWifiSsids.none { it.equals(net.wifiSsid, ignoreCase = true) }
            ) {
                return true
            }
        }
        return false
    }

    private inline fun updateStore(transform: (PersistedStore) -> PersistedStore): PersistedStore =
        storeFlow.updateAndGet(transform)

    private fun loadPersistedStore(): PersistedStore {
        val raw = platform.readTextFile("navifonium_store_v1.json") ?: return PersistedStore()
        return runCatching { json.decodeFromString<PersistedStore>(raw) }.getOrDefault(PersistedStore())
    }

    private fun persistStore() {
        persistTrigger.tryEmit(Unit)
    }

    private fun rebuildLibraryState() {
        val curStore = store
        val includeDemo = curStore.appSettings.demoModeEnabled || (curStore.syncedTracks.isEmpty() && curStore.localTracks.isEmpty())
        val artists = buildList {
            addAll(curStore.syncedArtists)
            if (includeDemo) addAll(demoBundle.artists)
        }.distinctBy { it.id }
        val albums = buildList {
            addAll(curStore.syncedAlbums)
            if (includeDemo) addAll(demoBundle.albums)
        }.distinctBy { it.id }
        val tracks = buildList {
            addAll(curStore.syncedTracks)
            addAll(curStore.localTracks)
            if (includeDemo) addAll(demoTracksFlow.value)
        }.distinctBy { it.id }
        val playlists = buildList {
            addAll(curStore.syncedPlaylists)
            if (includeDemo) addAll(demoBundle.playlists)
        }.distinctBy { it.id }
        val radios = buildList {
            addAll(curStore.customRadioStations)
            if (includeDemo) {
                demoBundle.radioStations.forEach { d ->
                    if (none { it.id == d.id }) add(d)
                }
            }
        }.distinctBy { it.id }
        val allEqProfiles = (AutoEqCatalog.builtInProfiles + curStore.customEqProfiles).distinctBy { it.id }
        val cacheBytes = platform.totalCacheSizeBytes()
        val net = _uiState.value.network
        val effectiveOffline = computeEffectiveOffline(curStore.offlineSettings, net)
        val tracksById = tracks.associateBy { it.id }

        _uiState.update { state ->
            val currentTrack = state.currentTrack?.let { ct -> tracksById[ct.id] ?: ct }
            val updatedQueue = state.queue.map { q -> tracksById[q.id] ?: q }
            state.copy(
                appSettings = curStore.appSettings,
                dspSettings = curStore.dspSettings,
                offlineSettings = curStore.offlineSettings,
                servers = curStore.servers,
                artists = artists,
                albums = albums,
                tracks = tracks,
                playlists = playlists,
                smartPlaylists = curStore.smartPlaylists,
                radioStations = radios,
                autoCacheRules = curStore.autoCacheRules,
                eqProfiles = allEqProfiles,
                queueSnapshots = curStore.queueSnapshots,
                bookmarks = curStore.bookmarks,
                queue = updatedQueue,
                cacheSizeBytes = cacheBytes,
                isEffectiveOffline = effectiveOffline,
                signalPath = DspPipeline64.buildSignalPath(
                    track = currentTrack,
                    dsp = curStore.dspSettings,
                    outputType = state.playback.audioOutputType,
                    outputDeviceName = state.playback.audioOutputName,
                    isBitPerfect = state.playback.isBitPerfectActive,
                    transcodeProfile = resolveActiveTranscodeProfile()
                )
            )
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun postStatus(msg: String) {
        _uiState.update { it.copy(statusMessage = msg) }
    }

    // ==================== PLAYBACK & QUEUE ====================

    fun playTracks(tracks: List<Track>, startIndex: Int = 0, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        unshuffledQueue = if (shuffle) tracks else null
        val finalQueue = if (shuffle) tracks.shuffled() else tracks
        val safeIdx = if (shuffle) 0 else startIndex.coerceIn(0, finalQueue.lastIndex)
        _uiState.update { it.copy(queue = finalQueue, queueIndex = safeIdx, shuffleEnabled = shuffle) }
        startCurrentTrack(0L)
    }

    fun playTrack(track: Track) = playTracks(listOf(track), 0, false)

    fun playRadioStation(station: RadioStation) {
        val radioTrack = Track(
            id = station.id,
            serverId = station.serverId,
            remoteId = station.id,
            sourceType = SourceType.RADIO,
            title = station.name,
            artist = station.genre.ifBlank { "Internet Radio" },
            album = "Live Stream",
            albumId = "radio",
            artistId = "radio",
            bitrateKbps = station.bitrateKbps,
            format = "STREAM",
            streamUrl = station.streamUrl,
            coverArtUrl = station.coverArtUrl
        )
        playTracks(listOf(radioTrack), 0, false)
    }

    fun playNext(track: Track) {
        var startedImmediately = false
        _uiState.update { state ->
            if (state.queue.isEmpty()) {
                startedImmediately = true
                state.copy(queue = listOf(track), queueIndex = 0)
            } else {
                val list = state.queue.toMutableList()
                val insertIdx = (state.queueIndex + 1).coerceIn(0, list.size)
                list.add(insertIdx, track)
                state.copy(queue = list)
            }
        }
        if (startedImmediately) {
            unshuffledQueue = null
            startCurrentTrack(0L)
        } else {
            postStatus("Added next: ${track.title}")
        }
    }

    fun addToQueue(track: Track) {
        var startedImmediately = false
        _uiState.update { state ->
            if (state.queue.isEmpty()) {
                startedImmediately = true
                state.copy(queue = listOf(track), queueIndex = 0)
            } else {
                state.copy(queue = state.queue + track)
            }
        }
        if (startedImmediately) {
            unshuffledQueue = null
            startCurrentTrack(0L)
        } else {
            postStatus("Queued: ${track.title}")
        }
    }

    fun jumpToQueueIndex(index: Int) {
        val q = _uiState.value.queue
        if (index !in q.indices) return
        _uiState.update { it.copy(queueIndex = index) }
        startCurrentTrack(0L)
    }

    fun removeFromQueue(index: Int) {
        var wasCurrent = false
        var becameEmpty = false
        _uiState.update { state ->
            if (index !in state.queue.indices) return@update state
            wasCurrent = (index == state.queueIndex)
            val mutable = state.queue.toMutableList()
            mutable.removeAt(index)
            becameEmpty = mutable.isEmpty()
            val newIndex = when {
                mutable.isEmpty() -> -1
                index < state.queueIndex -> state.queueIndex - 1
                index == state.queueIndex -> state.queueIndex.coerceAtMost(mutable.lastIndex)
                else -> state.queueIndex
            }
            state.copy(queue = mutable, queueIndex = newIndex)
        }
        when {
            becameEmpty -> {
                startTrackJob?.cancel()
                platform.stop()
                _uiState.update { it.copy(currentLyrics = null) }
            }
            wasCurrent -> startCurrentTrack(0L)
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        _uiState.update { state ->
            if (fromIndex !in state.queue.indices || toIndex !in state.queue.indices) return@update state
            val mutable = state.queue.toMutableList()
            val item = mutable.removeAt(fromIndex)
            mutable.add(toIndex, item)
            val newCur = when (state.queueIndex) {
                fromIndex -> toIndex
                in (toIndex until fromIndex) -> state.queueIndex + 1
                in (fromIndex + 1..toIndex) -> state.queueIndex - 1
                else -> state.queueIndex
            }
            state.copy(queue = mutable, queueIndex = newCur)
        }
    }

    fun togglePlayPause() {
        val state = _uiState.value
        if (state.currentTrack == null) {
            if (state.tracks.isNotEmpty()) playTracks(state.tracks, 0)
            return
        }
        if (state.playback.isPlaying) platform.pause() else platform.resume()
    }

    fun nextTrack() {
        val state = _uiState.value
        if (state.queue.isEmpty()) return
        val nextIdx = when {
            state.queueIndex + 1 < state.queue.size -> state.queueIndex + 1
            state.repeatMode == RepeatMode.ALL -> 0
            else -> return
        }
        _uiState.update { it.copy(queueIndex = nextIdx) }
        startCurrentTrack(0L)
    }

    fun previousTrack() {
        val state = _uiState.value
        if (state.queue.isEmpty()) return
        if (state.playback.positionMs > 4000L) {
            platform.seekTo(0L)
            return
        }
        val prevIdx = if (state.queueIndex > 0) state.queueIndex - 1 else if (state.repeatMode == RepeatMode.ALL) state.queue.lastIndex else 0
        _uiState.update { it.copy(queueIndex = prevIdx) }
        startCurrentTrack(0L)
    }

    private fun onTrackCompleted() {
        val state = _uiState.value
        val finished = state.currentTrack
        if (finished != null) {
            recordTrackPlayed(finished)
        }
        if (state.repeatMode == RepeatMode.ONE) {
            startCurrentTrack(0L)
        } else {
            nextTrack()
        }
    }

    fun seekTo(positionMs: Long) = platform.seekTo(positionMs.coerceAtLeast(0L))

    fun toggleShuffle() {
        _uiState.update { state ->
            val next = !state.shuffleEnabled
            if (next && state.queue.size > 1 && state.currentTrack != null) {
                unshuffledQueue = state.queue
                val cur = state.currentTrack!!
                val rest = state.queue.filterIndexed { i, _ -> i != state.queueIndex }.shuffled()
                state.copy(shuffleEnabled = true, queue = listOf(cur) + rest, queueIndex = 0)
            } else if (!next) {
                val restored = unshuffledQueue
                unshuffledQueue = null
                if (restored != null && state.currentTrack != null) {
                    val curId = state.currentTrack!!.id
                    val idx = restored.indexOfFirst { it.id == curId }.coerceAtLeast(0)
                    state.copy(shuffleEnabled = false, queue = restored, queueIndex = idx)
                } else {
                    state.copy(shuffleEnabled = false)
                }
            } else {
                state.copy(shuffleEnabled = next)
            }
        }
    }

    fun cycleRepeatMode() {
        _uiState.update { state ->
            val next = when (state.repeatMode) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
            state.copy(repeatMode = next)
        }
    }

    fun resolveTrackPlaybackUri(track: Track): String = resolvePlayableUri(track)

    private fun startCurrentTrack(startPositionMs: Long) {
        val track = _uiState.value.currentTrack ?: return
        startTrackJob?.cancel()
        startTrackJob = scope.launch {
            val isRemoteTrack = track.sourceType == SourceType.NAVIDROME ||
                track.sourceType == SourceType.OPENSUBSONIC ||
                track.sourceType == SourceType.RADIO
            val hasLocalCache = !track.offlinePath.isNullOrBlank() && platform.fileExists(track.offlinePath)
            if (_uiState.value.isEffectiveOffline && isRemoteTrack && !hasLocalCache) {
                platform.stop()
                postStatus("Offline mode: '${track.title}' is not cached locally")
                return@launch
            }

            val resolvedUri = resolvePlayableUri(track)
            if (!isActive || _uiState.value.currentTrack?.id != track.id) return@launch
            if (resolvedUri.isBlank()) {
                postStatus("Cannot play '${track.title}': missing stream URI")
                return@launch
            }

            platform.updateDspSettings(store.dspSettings, track)
            platform.playTrack(track, resolvedUri, startPositionMs)
            loadLyricsForTrack(track)
            if (!isActive || _uiState.value.currentTrack?.id != track.id) return@launch
            // Scrobble nowPlaying & save server playQueue for Navidrome/OpenSubsonic
            if (track.sourceType == SourceType.NAVIDROME || track.sourceType == SourceType.OPENSUBSONIC) {
                val server = store.servers.find { it.id == track.serverId }
                if (server != null && !_uiState.value.isEffectiveOffline) {
                    subsonicClient.scrobble(server, track.remoteId, submission = false)
                    val remoteIds = _uiState.value.queue
                        .filter { it.serverId == server.id }
                        .map { it.remoteId }
                    subsonicClient.savePlayQueue(server, remoteIds, track.remoteId, startPositionMs)
                }
            }
        }
    }

    private fun resolveActiveTranscodeProfile(): TranscodeProfile {
        val off = store.offlineSettings
        if (_uiState.value.activeCastDevice != null) return off.castTranscode
        return if (_uiState.value.network.isWifi) off.wifiTranscode else off.cellularTranscode
    }

    private fun resolvePlayableUri(track: Track): String {
        if (!track.offlinePath.isNullOrBlank() && platform.fileExists(track.offlinePath)) {
            return track.offlinePath
        }
        if (track.sourceType == SourceType.DEMO) {
            val demoPath = platform.offlineCacheFilePath("demo_${track.remoteId}", "wav")
            if (!platform.fileExists(demoPath)) {
                val wavBytes = DemoMediaProvider.synthesizeDemoWavBytes(track)
                platform.writeBinaryFile(demoPath, wavBytes)
            }
            return demoPath
        }
        if (track.sourceType == SourceType.LOCAL || track.sourceType == SourceType.RADIO) {
            return track.streamUrl.ifBlank { track.path }
        }
        val server = store.servers.find { it.id == track.serverId }
        return if (server != null) {
            subsonicClient.buildStreamUrl(server, track.remoteId, resolveActiveTranscodeProfile())
        } else {
            track.streamUrl
        }
    }

    private suspend fun loadLyricsForTrack(track: Track) {
        if (!track.lyricsText.isNullOrBlank()) {
            val parsed = LyricsParser.parse(track.id, track.lyricsText, source = if (track.sourceType == SourceType.DEMO) "Demo LRC" else "Cached LRC")
            if (_uiState.value.currentTrack?.id == track.id) {
                _uiState.update { it.copy(currentLyrics = parsed) }
            }
            return
        }
        val server = store.servers.find { it.id == track.serverId }
        if (server != null && !_uiState.value.isEffectiveOffline) {
            val remoteLyrics = subsonicClient.fetchLyrics(server, track)
            if (remoteLyrics != null && remoteLyrics.hasContent) {
                if (_uiState.value.currentTrack?.id == track.id) {
                    _uiState.update { it.copy(currentLyrics = remoteLyrics) }
                }
                return
            }
        }
        if (_uiState.value.currentTrack?.id == track.id) {
            _uiState.update { it.copy(currentLyrics = LyricsData(track.id)) }
        }
    }

    private fun recordTrackPlayed(track: Track) {
        val now = currentTimeMillis()
        updateTrackInStore(track.id) { it.copy(playCount = it.playCount + 1, lastPlayedEpochMs = now) }
        rebuildLibraryState()

        val server = store.servers.find { it.id == track.serverId }
        if (server != null && !_uiState.value.isEffectiveOffline) {
            scope.launch { subsonicClient.scrobble(server, track.remoteId, submission = true) }
        }
    }

    // ==================== QUEUE SNAPSHOTS, BOOKMARKS & SLEEP TIMER ====================

    fun saveQueueSnapshot(name: String) {
        val state = _uiState.value
        if (state.queue.isEmpty()) return
        val snap = QueueSnapshot(
            id = "snap_${currentTimeMillis()}",
            name = name.ifBlank { "Queue (${state.queue.size} tracks)" },
            trackIds = state.queue.map { it.id },
            currentIndex = state.queueIndex.coerceAtLeast(0),
            positionMs = state.playback.positionMs
        )
        updateStore { it.copy(queueSnapshots = listOf(snap) + it.queueSnapshots) }
        persistStore()
        rebuildLibraryState()
        postStatus("Saved queue snapshot: ${snap.name}")
    }

    fun restoreQueueSnapshot(snapshot: QueueSnapshot) {
        val allById = _uiState.value.tracks.associateBy { it.id }
        val restored = snapshot.trackIds.mapNotNull { allById[it] }
        if (restored.isEmpty()) {
            postStatus("Snapshot tracks are no longer in library")
            return
        }
        val idx = snapshot.currentIndex.coerceIn(0, restored.lastIndex)
        unshuffledQueue = null
        _uiState.update { it.copy(queue = restored, queueIndex = idx, shuffleEnabled = false) }
        startCurrentTrack(snapshot.positionMs)
        postStatus("Restored queue: ${snapshot.name}")
    }

    fun deleteQueueSnapshot(id: String) {
        updateStore { it.copy(queueSnapshots = it.queueSnapshots.filterNot { s -> s.id == id }) }
        persistStore()
        rebuildLibraryState()
    }

    fun saveBookmark(comment: String = "") {
        val state = _uiState.value
        val track = state.currentTrack ?: return
        val bm = Bookmark(
            id = "bm_${currentTimeMillis()}",
            trackId = track.id,
            trackTitle = track.title,
            positionMs = state.playback.positionMs,
            comment = comment.ifBlank { "${track.artist} — ${formatMs(state.playback.positionMs)}" }
        )
        updateStore { it.copy(bookmarks = listOf(bm) + it.bookmarks) }
        persistStore()
        rebuildLibraryState()
        postStatus("Bookmark saved at ${formatMs(bm.positionMs)}")
    }

    fun jumpToBookmark(bookmark: Bookmark) {
        val track = _uiState.value.tracks.find { it.id == bookmark.trackId } ?: run {
            postStatus("Bookmarked track is not in current library")
            return
        }
        unshuffledQueue = null
        _uiState.update { it.copy(queue = listOf(track), queueIndex = 0, shuffleEnabled = false) }
        startCurrentTrack(bookmark.positionMs)
    }

    fun deleteBookmark(id: String) {
        updateStore { it.copy(bookmarks = it.bookmarks.filterNot { b -> b.id == id }) }
        persistStore()
        rebuildLibraryState()
    }

    fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _uiState.update { it.copy(sleepTimerRemainingSec = null) }
            platform.setVolume(1.0f)
            return
        }
        sleepTimerJob = scope.launch {
            var remaining = minutes * 60
            while (remaining > 0) {
                _uiState.update { it.copy(sleepTimerRemainingSec = remaining) }
                if (remaining <= 10) {
                    platform.setVolume(remaining / 10f)
                }
                delay(1000L)
                remaining--
            }
            platform.pause()
            platform.setVolume(1.0f)
            _uiState.update { it.copy(sleepTimerRemainingSec = null) }
            postStatus("Sleep timer finished — playback paused")
        }
    }

    // ==================== FAVORITES & RATINGS ====================

    fun toggleTrackStarred(track: Track) {
        val newVal = !track.starred
        updateTrackInStore(track.id) { it.copy(starred = newVal) }
        val server = store.servers.find { it.id == track.serverId }
        if (server != null && !_uiState.value.isEffectiveOffline) {
            scope.launch { subsonicClient.setStarred(server, track.remoteId, newVal) }
        }
    }

    fun setTrackRating(track: Track, rating: Int) {
        val clamped = rating.coerceIn(0, 5)
        updateTrackInStore(track.id) { it.copy(rating = clamped) }
        val server = store.servers.find { it.id == track.serverId }
        if (server != null && !_uiState.value.isEffectiveOffline) {
            scope.launch { subsonicClient.setRating(server, track.remoteId, clamped) }
        }
    }

    private fun updateTrackInStore(trackId: String, transform: (Track) -> Track) {
        updateStore { cur ->
            cur.copy(
                syncedTracks = cur.syncedTracks.map { if (it.id == trackId) transform(it) else it },
                localTracks = cur.localTracks.map { if (it.id == trackId) transform(it) else it }
            )
        }
        // Keep demo track edits (stars, ratings, play count, cache path) across rebuildLibraryState()
        demoTracksFlow.update { list -> list.map { if (it.id == trackId) transform(it) else it } }
        _uiState.update { state ->
            state.copy(
                tracks = state.tracks.map { if (it.id == trackId) transform(it) else it },
                queue = state.queue.map { if (it.id == trackId) transform(it) else it }
            )
        }
        persistStore()
    }

    // ==================== 64-BIT DSP & AUTOEQ ====================

    fun updateDspSettings(transform: (DspSettings) -> DspSettings) {
        val updated = updateStore { it.copy(dspSettings = transform(it.dspSettings)) }.dspSettings
        persistStore()
        platform.updateDspSettings(updated, _uiState.value.currentTrack)
        rebuildLibraryState()
    }

    fun applyEqProfile(profile: EqProfile) {
        updateDspSettings { cur ->
            val updatedMappings = if (cur.autoSwitchProfileByDevice) {
                cur.deviceProfileMappings + (_uiState.value.playback.audioOutputName to profile.id)
            } else cur.deviceProfileMappings
            cur.copy(
                activeProfileId = profile.id,
                preampDb = profile.preampDb,
                eqMode = profile.mode,
                bands = profile.bands,
                deviceProfileMappings = updatedMappings
            )
        }
        postStatus("Applied EQ: ${profile.name}")
    }

    fun importAutoEqProfile(name: String, rawText: String): Boolean {
        val parsed = AutoEqCatalog.parseAutoEqText(name, rawText) ?: return false
        updateStore { cur ->
            cur.copy(customEqProfiles = listOf(parsed) + cur.customEqProfiles.filterNot { it.id == parsed.id })
        }
        persistStore()
        applyEqProfile(parsed)
        return true
    }

    private fun tryAutoSwitchEqProfile(deviceName: String) {
        val curStore = store
        val allProfiles = AutoEqCatalog.builtInProfiles + curStore.customEqProfiles
        val mappedId = curStore.dspSettings.deviceProfileMappings[deviceName]
        val matched = allProfiles.find { it.id == mappedId }
            ?: allProfiles.find { p ->
                !p.deviceMatchName.isNullOrBlank() && deviceName.contains(p.deviceMatchName, ignoreCase = true)
            }
        if (matched != null && matched.id != curStore.dspSettings.activeProfileId) {
            val updatedDsp = updateStore { cur ->
                cur.copy(
                    dspSettings = cur.dspSettings.copy(
                        activeProfileId = matched.id,
                        preampDb = matched.preampDb,
                        eqMode = matched.mode,
                        bands = matched.bands
                    )
                )
            }.dspSettings
            persistStore()
            platform.updateDspSettings(updatedDsp, _uiState.value.currentTrack)
            rebuildLibraryState()
            postStatus("AutoEQ switched → ${matched.name}")
        }
    }

    // ==================== SERVERS, LOCAL SCAN & RADIO ====================

    fun addOrUpdateServer(server: ServerConfig, syncImmediately: Boolean = true) {
        val normalized = server.copy(
            name = server.name.trim().ifBlank { "Navidrome" },
            baseUrl = subsonicClient.normalizeBaseUrl(server.baseUrl),
            username = server.username.trim(),
            apiKey = server.apiKey.trim()
        )
        if (normalized.baseUrl.isBlank()) {
            postStatus("Server URL cannot be empty")
            return
        }
        updateStore { cur ->
            cur.copy(servers = cur.servers.filterNot { it.id == normalized.id } + normalized)
        }
        persistStore()
        rebuildLibraryState()
        if (syncImmediately) syncServer(normalized.id)
    }

    fun deleteServer(serverId: String) {
        val playingFromDeleted = _uiState.value.currentTrack?.serverId == serverId
        updateStore { cur ->
            cur.copy(
                servers = cur.servers.filterNot { it.id == serverId },
                syncedArtists = cur.syncedArtists.filterNot { it.serverId == serverId },
                syncedAlbums = cur.syncedAlbums.filterNot { it.serverId == serverId },
                syncedTracks = cur.syncedTracks.filterNot { it.serverId == serverId },
                syncedPlaylists = cur.syncedPlaylists.filterNot { it.serverId == serverId },
                customRadioStations = cur.customRadioStations.filterNot { it.serverId == serverId }
            )
        }
        if (playingFromDeleted) {
            startTrackJob?.cancel()
            platform.stop()
            _uiState.update { it.copy(queue = it.queue.filterNot { t -> t.serverId == serverId }, queueIndex = -1, currentLyrics = null) }
        }
        persistStore()
        rebuildLibraryState()
    }

    fun testServerConnection(server: ServerConfig, onResult: (Result<String>) -> Unit) {
        scope.launch {
            val normalized = server.copy(baseUrl = subsonicClient.normalizeBaseUrl(server.baseUrl))
            val res = if (normalized.baseUrl.isBlank()) {
                Result.failure(IllegalArgumentException("Server URL is empty"))
            } else {
                subsonicClient.ping(normalized)
            }
            withContext(Dispatchers.Main) { onResult(res) }
        }
    }

    fun syncServer(serverId: String? = null) {
        val targets = if (serverId != null) store.servers.filter { it.id == serverId } else store.servers.filter { it.isEnabled }
        if (targets.isEmpty()) {
            postStatus("No servers configured — using Demo & Local library")
            return
        }
        scope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            var totalTracks = 0
            val errors = mutableListOf<String>()
            for (srv in targets) {
                val res = subsonicClient.syncFullLibrary(srv)
                res.onSuccess { bundle ->
                    updateStore { cur ->
                        // Preserve offline paths for already cached tracks
                        val existingOffline = cur.syncedTracks.associateBy { it.id }
                        val mergedTracks = bundle.tracks.map { t ->
                            val prev = existingOffline[t.id]
                            if (prev != null && prev.offlineStatus == OfflineStatus.CACHED && !prev.offlinePath.isNullOrBlank() && platform.fileExists(prev.offlinePath)) {
                                t.copy(offlineStatus = prev.offlineStatus, offlinePath = prev.offlinePath)
                            } else t
                        }
                        totalTracks += mergedTracks.size
                        cur.copy(
                            servers = cur.servers.map {
                                if (it.id == srv.id) it.copy(lastSyncEpochMs = currentTimeMillis(), serverVersion = bundle.serverVersion) else it
                            },
                            syncedArtists = cur.syncedArtists.filterNot { it.serverId == srv.id } + bundle.artists,
                            syncedAlbums = cur.syncedAlbums.filterNot { it.serverId == srv.id } + bundle.albums,
                            syncedTracks = cur.syncedTracks.filterNot { it.serverId == srv.id } + mergedTracks,
                            syncedPlaylists = cur.syncedPlaylists.filterNot { it.serverId == srv.id } + bundle.playlists,
                            customRadioStations = cur.customRadioStations.filterNot { it.serverId == srv.id } + bundle.radioStations
                        )
                    }
                }.onFailure { err ->
                    errors += "${srv.name}: ${err.message}"
                }
            }
            persistStore()
            rebuildLibraryState()
            _uiState.update { it.copy(isSyncing = false) }
            when {
                errors.isNotEmpty() && totalTracks == 0 -> postStatus("Sync error (${errors.joinToString("; ")})")
                errors.isNotEmpty() -> postStatus("Synced $totalTracks tracks (${errors.size} server error(s))")
                else -> postStatus("Synced $totalTracks tracks from ${targets.size} server(s)")
            }
        }
    }

    fun scanLocalAudio(customFolderPath: String? = null) {
        scope.launch {
            _uiState.update { it.copy(isScanningLocal = true) }
            val scanned = runCatching { platform.scanLocalAudio(customFolderPath) }.getOrDefault(emptyList())
            updateStore { it.copy(localTracks = scanned) }
            persistStore()
            rebuildLibraryState()
            _uiState.update { it.copy(isScanningLocal = false) }
            postStatus("Scanned ${scanned.size} local audio file(s)")
        }
    }

    fun addRadioStation(name: String, streamUrl: String, genre: String) {
        if (name.isBlank() || streamUrl.isBlank()) return
        val station = RadioStation(
            id = "radio:custom:${currentTimeMillis()}",
            serverId = "local",
            name = name.trim(),
            streamUrl = streamUrl.trim(),
            genre = genre.trim().ifBlank { "Internet Radio" },
            isFavorite = true
        )
        updateStore { it.copy(customRadioStations = listOf(station) + it.customRadioStations) }
        persistStore()
        rebuildLibraryState()
        postStatus("Added radio: ${station.name}")
    }

    fun deleteRadioStation(id: String) {
        updateStore { it.copy(customRadioStations = it.customRadioStations.filterNot { r -> r.id == id }) }
        persistStore()
        rebuildLibraryState()
    }

    // ==================== SMART PLAYLISTS & PERSONAL MIXES ====================

    fun saveSmartPlaylist(sp: SmartPlaylist) {
        updateStore { it.copy(smartPlaylists = it.smartPlaylists.filterNot { existing -> existing.id == sp.id } + sp) }
        persistStore()
        rebuildLibraryState()
        postStatus("Saved Smart Playlist: ${sp.name}")
    }

    fun deleteSmartPlaylist(id: String) {
        updateStore { it.copy(smartPlaylists = it.smartPlaylists.filterNot { sp -> sp.id == id }) }
        persistStore()
        rebuildLibraryState()
    }

    fun evaluateSmartPlaylist(sp: SmartPlaylist): List<Track> =
        SmartPlaylistEngine.evaluate(sp, _uiState.value.tracks)

    fun playPersonalMix(type: PersonalMixType, seedTrack: Track? = null) {
        val tracks = SmartPlaylistEngine.generatePersonalMix(type, _uiState.value.tracks, seedTrack)
        if (tracks.isNotEmpty()) {
            playTracks(tracks, 0)
            postStatus("Playing ${type.name.replace('_', ' ')} (${tracks.size} tracks)")
        }
    }

    // ==================== OFFLINE CACHE & AUTO-RULES ====================

    fun updateOfflineSettings(transform: (OfflineSettings) -> OfflineSettings) {
        updateStore { it.copy(offlineSettings = transform(it.offlineSettings)) }
        persistStore()
        rebuildLibraryState()
    }

    fun onOfflineDownloadResult(trackId: String, destinationPath: String, success: Boolean, errorMessage: String? = null) {
        if (success && platform.fileExists(destinationPath)) {
            updateTrackInStore(trackId) { it.copy(offlineStatus = OfflineStatus.CACHED, offlinePath = destinationPath) }
            rebuildLibraryState()
            val title = _uiState.value.tracks.find { it.id == trackId }?.title ?: "Track"
            postStatus("Cached offline: $title")
        } else {
            updateTrackInStore(trackId) { it.copy(offlineStatus = OfflineStatus.FAILED) }
            rebuildLibraryState()
            if (!errorMessage.isNullOrBlank()) {
                postStatus("Offline download failed: $errorMessage")
            }
        }
    }

    fun downloadTrackOffline(track: Track) {
        scope.launch {
            if (track.sourceType == SourceType.DEMO) {
                val dest = platform.offlineCacheFilePath("demo_${track.remoteId}", "wav")
                if (!platform.fileExists(dest)) {
                    platform.writeBinaryFile(dest, DemoMediaProvider.synthesizeDemoWavBytes(track))
                }
                updateTrackInStore(track.id) { it.copy(offlineStatus = OfflineStatus.CACHED, offlinePath = dest) }
                rebuildLibraryState()
                postStatus("Cached offline: ${track.title}")
                return@launch
            }
            if (track.sourceType == SourceType.LOCAL || track.sourceType == SourceType.RADIO) {
                return@launch
            }
            val off = store.offlineSettings
            if (off.wifiOnlyDownload && !_uiState.value.network.isWifi) {
                postStatus("Wi-Fi only download is enabled — connect to Wi-Fi first")
                return@launch
            }
            val server = store.servers.find { it.id == track.serverId } ?: return@launch
            val transcode = off.cacheTranscode
            val ext = if (transcode.format == TranscodeFormat.ORIGINAL) track.format.lowercase().ifBlank { "flac" } else transcode.format.extension
            val dest = platform.offlineCacheFilePath(track.id.replace(':', '_').replace('/', '_'), ext)
            val url = subsonicClient.buildStreamUrl(server, track.remoteId, transcode)

            updateTrackInStore(track.id) { it.copy(offlineStatus = OfflineStatus.DOWNLOADING) }
            val scheduled = platform.scheduleBackgroundDownload(track, url, dest, wifiOnly = off.wifiOnlyDownload)
            if (scheduled) {
                if (platform.fileExists(dest) && platform.fileSizeBytes(dest) > 0L) {
                    updateTrackInStore(track.id) { it.copy(offlineStatus = OfflineStatus.CACHED, offlinePath = dest) }
                }
            } else {
                runCatching {
                    val bytes = subsonicClient.downloadBytes(url)
                    platform.writeBinaryFile(dest, bytes)
                    updateTrackInStore(track.id) { it.copy(offlineStatus = OfflineStatus.CACHED, offlinePath = dest) }
                    postStatus("Cached offline: ${track.title}")
                }.onFailure { err ->
                    updateTrackInStore(track.id) { it.copy(offlineStatus = OfflineStatus.FAILED) }
                    postStatus("Download failed (${track.title}): ${err.message}")
                }
            }
            rebuildLibraryState()
        }
    }

    fun downloadTracksOffline(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        if (store.offlineSettings.wifiOnlyDownload && !_uiState.value.network.isWifi && tracks.any { it.sourceType == SourceType.NAVIDROME || it.sourceType == SourceType.OPENSUBSONIC }) {
            postStatus("Wi-Fi only download is enabled — connect to Wi-Fi first")
            return
        }
        tracks.forEach { downloadTrackOffline(it) }
        postStatus("Queued ${tracks.size} track(s) for offline cache")
    }

    fun saveAutoCacheRule(rule: AutoCacheRule) {
        updateStore { it.copy(autoCacheRules = it.autoCacheRules.filterNot { r -> r.id == rule.id } + rule) }
        persistStore()
        rebuildLibraryState()
    }

    fun deleteAutoCacheRule(id: String) {
        updateStore { it.copy(autoCacheRules = it.autoCacheRules.filterNot { r -> r.id == id }) }
        persistStore()
        rebuildLibraryState()
    }

    fun runAutoCacheNow() {
        val state = _uiState.value
        val maxBytes = state.offlineSettings.maxCacheSizeMb * 1024L * 1024L
        if (state.cacheSizeBytes >= maxBytes) {
            postStatus("Cache limit reached (${state.offlineSettings.maxCacheSizeMb} MB)")
            return
        }
        val toDownload = mutableListOf<Track>()
        for (rule in state.autoCacheRules.filter { it.enabled }) {
            val matched = when (rule.type) {
                AutoCacheRuleType.FAVORITES -> state.tracks.filter { it.starred }.take(rule.limitCount)
                AutoCacheRuleType.TOP_RATED -> state.tracks.filter { it.rating >= 4 }.sortedByDescending { it.rating }.take(rule.limitCount)
                AutoCacheRuleType.RECENT_ALBUMS -> {
                    val albumIds = state.albums.sortedByDescending { it.createdEpochMs }.take(rule.limitCount).map { it.id }.toSet()
                    state.tracks.filter { it.albumId in albumIds }
                }
                AutoCacheRuleType.SMART_PLAYLIST -> {
                    val sp = state.smartPlaylists.find { it.id == rule.targetId }
                    if (sp != null) evaluateSmartPlaylist(sp).take(rule.limitCount) else emptyList()
                }
                AutoCacheRuleType.PLAYLIST -> {
                    val pl = state.playlists.find { it.id == rule.targetId }
                    val idSet = pl?.trackIds?.toSet().orEmpty()
                    state.tracks.filter { it.id in idSet }.take(rule.limitCount)
                }
            }
            toDownload += matched.filter { it.offlineStatus != OfflineStatus.CACHED || it.offlinePath == null }
        }
        val unique = toDownload.distinctBy { it.id }
        if (unique.isEmpty()) {
            postStatus("Auto-cache up to date")
        } else {
            downloadTracksOffline(unique)
        }
    }

    fun clearOfflineCache() {
        platform.clearOfflineCacheFiles()
        updateStore { cur ->
            cur.copy(
                syncedTracks = cur.syncedTracks.map { it.copy(offlineStatus = OfflineStatus.NONE, offlinePath = null) }
            )
        }
        demoTracksFlow.update { list -> list.map { it.copy(offlinePath = null) } }
        persistStore()
        rebuildLibraryState()
        postStatus("Offline cache cleared")
    }

    // ==================== CASTING ====================

    fun scanCastDevices() {
        scope.launch {
            _uiState.update { it.copy(isScanningCast = true) }
            runCatching { platform.scanCastDevices() }
            _uiState.update { it.copy(isScanningCast = false) }
        }
    }

    fun selectCastDevice(device: CastDevice?) {
        scope.launch {
            val wasPlaying = _uiState.value.playback.isPlaying
            val curTrack = _uiState.value.currentTrack
            val curPos = _uiState.value.playback.positionMs
            if (device == null || device.protocol == CastProtocol.LOCAL_DEVICE) {
                platform.disconnectCast()
                postStatus("Switched to local audio output")
                if (wasPlaying && curTrack != null) {
                    startCurrentTrack(curPos)
                }
            } else {
                platform.connectCastDevice(device)
                postStatus("Connected to ${device.name} (${device.protocol.name})")
                if (curTrack != null && (wasPlaying || _uiState.value.playback.currentTrackId != null)) {
                    startCurrentTrack(curPos)
                }
            }
        }
    }

    // ==================== APP SETTINGS, UI CUSTOMIZATION & JSON BACKUP ====================

    fun updateAppSettings(transform: (AppSettings) -> AppSettings) {
        val prevLang = store.appSettings.languageCode
        val next = updateStore { it.copy(appSettings = transform(it.appSettings)) }.appSettings
        val langChanged = next.languageCode != prevLang
        persistStore()
        if (langChanged) platform.applySystemLanguage(next.languageCode)
        rebuildLibraryState()
    }

    fun moveHomeSection(type: HomeSectionType, delta: Int) {
        updateAppSettings { cur ->
            val sorted = cur.homeSections.sortedBy { it.order }.toMutableList()
            val idx = sorted.indexOfFirst { it.type == type }
            val target = (idx + delta).coerceIn(0, sorted.lastIndex)
            if (idx >= 0 && idx != target) {
                val item = sorted.removeAt(idx)
                sorted.add(target, item)
            }
            cur.copy(homeSections = sorted.mapIndexed { i, s -> s.copy(order = i) })
        }
    }

    fun toggleHomeSection(type: HomeSectionType) {
        updateAppSettings { cur ->
            cur.copy(homeSections = cur.homeSections.map {
                if (it.type == type) it.copy(enabled = !it.enabled) else it
            })
        }
    }

    fun exportBackupJson(includePasswords: Boolean = false): String {
        val curStore = store
        val backup = FullSettingsBackup(
            appSettings = curStore.appSettings,
            dspSettings = curStore.dspSettings,
            offlineSettings = curStore.offlineSettings,
            smartPlaylists = curStore.smartPlaylists,
            autoCacheRules = curStore.autoCacheRules,
            customEqProfiles = curStore.customEqProfiles,
            radioStations = curStore.customRadioStations,
            servers = curStore.servers.map { if (includePasswords) it else it.copy(password = "", apiKey = "") }
        )
        return json.encodeToString(backup)
    }

    fun importBackupJson(rawJson: String): Result<Unit> = runCatching {
        val backup = json.decodeFromString<FullSettingsBackup>(rawJson)
        val updated = updateStore { cur ->
            cur.copy(
                appSettings = backup.appSettings,
                dspSettings = backup.dspSettings,
                offlineSettings = backup.offlineSettings,
                smartPlaylists = backup.smartPlaylists.ifEmpty { cur.smartPlaylists },
                autoCacheRules = backup.autoCacheRules,
                customEqProfiles = backup.customEqProfiles,
                customRadioStations = backup.radioStations,
                servers = if (backup.servers.isNotEmpty()) backup.servers else cur.servers
            )
        }
        persistStore()
        platform.updateDspSettings(updated.dspSettings, _uiState.value.currentTrack)
        rebuildLibraryState()
        postStatus("Settings restored from JSON backup")
    }

    companion object {
        fun formatMs(ms: Long): String {
            val totalSec = (ms / 1000L).coerceAtLeast(0L)
            val m = totalSec / 60
            val s = totalSec % 60
            return "$m:${if (s < 10) "0$s" else "$s"}"
        }
    }
}
