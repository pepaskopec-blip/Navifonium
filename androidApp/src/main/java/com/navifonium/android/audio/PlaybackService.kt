package com.navifonium.android.audio

import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.navifonium.android.NavifoniumAndroidApp
import com.navifonium.android.R
import java.io.File

/**
 * Media3 MediaLibraryService providing background playback notifications, lock-screen controls,
 * Bluetooth AVRCP metadata & skip controls, AND full Android Auto browsable library.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private var mediaLibrarySession: MediaLibrarySession? = null

    override fun onCreate() {
        super.onCreate()
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this).build().apply {
            setSmallIcon(R.drawable.ic_notification)
        }
        setMediaNotificationProvider(notificationProvider)

        val app = application as NavifoniumAndroidApp
        val basePlayer = app.androidBridge.exoPlayer
        val queuePlayer = QueueForwardingPlayer(basePlayer, app)

        mediaLibrarySession = MediaLibrarySession.Builder(this, queuePlayer, AutoLibraryCallback(app))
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

    /**
     * Bridges Media3 notification / lock-screen / Bluetooth / Android Auto skip commands
     * to NavifoniumController's multi-track queue (since ExoPlayer holds one resolved track at a time).
     */
    private class QueueForwardingPlayer(
        player: Player,
        private val app: NavifoniumAndroidApp
    ) : ForwardingPlayer(player) {

        override fun getAvailableCommands(): Player.Commands {
            return super.getAvailableCommands().buildUpon()
                .add(COMMAND_SEEK_TO_NEXT)
                .add(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .add(COMMAND_SEEK_TO_PREVIOUS)
                .add(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .build()
        }

        override fun isCommandAvailable(command: Int): Boolean = when (command) {
            COMMAND_SEEK_TO_NEXT,
            COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            COMMAND_SEEK_TO_PREVIOUS,
            COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> app.controller.uiState.value.queue.isNotEmpty()
            else -> super.isCommandAvailable(command)
        }

        override fun hasNextMediaItem(): Boolean {
            val st = app.controller.uiState.value
            return st.queue.isNotEmpty() && (st.queueIndex + 1 < st.queue.size || st.repeatMode == com.navifonium.shared.state.RepeatMode.ALL)
        }

        override fun hasPreviousMediaItem(): Boolean = app.controller.uiState.value.queue.isNotEmpty()

        override fun seekToNext() {
            app.controller.nextTrack()
        }

        override fun seekToNextMediaItem() {
            app.controller.nextTrack()
        }

        override fun seekToPrevious() {
            app.controller.previousTrack()
        }

        override fun seekToPreviousMediaItem() {
            app.controller.previousTrack()
        }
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
                    val uriStr = app.controller.resolveTrackPlaybackUri(track)
                    val uri = if (uriStr.startsWith("http", true) || uriStr.startsWith("content://", true)) {
                        Uri.parse(uriStr)
                    } else {
                        Uri.fromFile(File(uriStr))
                    }
                    playableTrack(track, uri)
                } else {
                    val radioId = item.mediaId.removePrefix("radio:")
                    val station = state.radioStations.find { it.id == radioId }
                    if (station != null) {
                        item.buildUpon().setUri(station.streamUrl).build()
                    } else {
                        item
                    }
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

        private fun playableTrack(
            track: com.navifonium.shared.domain.model.Track,
            resolvedUri: Uri? = null
        ): MediaItem {
            val builder = MediaItem.Builder()
                .setMediaId(track.id)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setAlbumTitle(track.album)
                        .setArtworkUri(track.coverArtUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse))
                        .setIsBrowsable(false)
                        .setIsPlayable(true)
                        .build()
                )
            if (resolvedUri != null) {
                builder.setUri(resolvedUri)
            } else if (!track.offlinePath.isNullOrBlank()) {
                val p = track.offlinePath!!
                builder.setUri(if (p.startsWith("content://", true)) Uri.parse(p) else Uri.fromFile(File(p)))
            } else if (track.streamUrl.isNotBlank()) {
                builder.setUri(track.streamUrl)
            }
            return builder.build()
        }
    }
}
