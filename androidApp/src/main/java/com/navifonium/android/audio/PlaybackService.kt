package com.navifonium.android.audio

import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.navifonium.android.NavifoniumAndroidApp

/**
 * Media3 MediaLibraryService providing background playback notifications, lock-screen controls,
 * Bluetooth AVRCP metadata, AND full Android Auto browsable library & voice search.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private var mediaLibrarySession: MediaLibrarySession? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as NavifoniumAndroidApp
        val player = app.androidBridge.exoPlayer

        mediaLibrarySession = MediaLibrarySession.Builder(this, player, AutoLibraryCallback(app))
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaLibrarySession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaLibrarySession?.player
        if (player != null && !player.playWhenReady) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaLibrarySession?.release()
        mediaLibrarySession = null
        super.onDestroy()
    }

    private class AutoLibraryCallback(
        private val app: NavifoniumAndroidApp
    ) : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val rootItem = MediaItem.Builder()
                .setMediaId("root")
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle("Navifonium")
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .build()
                )
                .build()
            return Futures.immediateFuture(LibraryResult.ofItem(rootItem, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val state = app.controller.uiState.value
            val items: List<MediaItem> = when (parentId) {
                "root" -> listOf(
                    browsableItem("favorites", "Favorites"),
                    browsableItem("offline", "Offline Cached"),
                    browsableItem("albums", "Albums"),
                    browsableItem("smart", "Smart Playlists"),
                    browsableItem("radio", "Internet Radio")
                )
                "favorites" -> state.tracks.filter { it.starred }.map { playableTrack(it) }
                "offline" -> state.tracks.filter { it.isOfflineAvailable }.map { playableTrack(it) }
                "albums" -> state.albums.map { album ->
                    browsableItem("album:${album.id}", album.name, album.artist)
                }
                "smart" -> state.smartPlaylists.map { sp ->
                    browsableItem("smart:${sp.id}", sp.name, "${sp.rules.size} rules")
                }
                "radio" -> state.radioStations.map { r ->
                    MediaItem.Builder()
                        .setMediaId("radio:${r.id}")
                        .setUri(r.streamUrl)
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(r.name)
                                .setArtist(r.genre)
                                .setIsBrowsable(false)
                                .setIsPlayable(true)
                                .build()
                        ).build()
                }
                else -> when {
                    parentId.startsWith("album:") -> {
                        val albumId = parentId.removePrefix("album:")
                        state.tracks.filter { it.albumId == albumId }.map { playableTrack(it) }
                    }
                    parentId.startsWith("smart:") -> {
                        val spId = parentId.removePrefix("smart:")
                        val sp = state.smartPlaylists.find { it.id == spId }
                        if (sp != null) app.controller.evaluateSmartPlaylist(sp).map { playableTrack(it) } else emptyList()
                    }
                    else -> emptyList()
                }
            }
            return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            val state = app.controller.uiState.value
            val resolved = mediaItems.map { item ->
                val track = state.tracks.find { it.id == item.mediaId }
                if (track != null) {
                    app.controller.playTrack(track)
                    playableTrack(track)
                } else {
                    val radioId = item.mediaId.removePrefix("radio:")
                    val station = state.radioStations.find { it.id == radioId }
                    if (station != null) app.controller.playRadioStation(station)
                    item
                }
            }.toMutableList()
            return Futures.immediateFuture(resolved)
        }

        private fun browsableItem(id: String, title: String, subtitle: String = ""): MediaItem =
            MediaItem.Builder()
                .setMediaId(id)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(title)
                        .setSubtitle(subtitle)
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .build()
                ).build()

        private fun playableTrack(track: com.navifonium.shared.domain.model.Track): MediaItem =
            MediaItem.Builder()
                .setMediaId(track.id)
                .setUri(track.offlinePath ?: track.streamUrl)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setAlbumTitle(track.album)
                        .setIsBrowsable(false)
                        .setIsPlayable(true)
                        .build()
                ).build()
    }
}
