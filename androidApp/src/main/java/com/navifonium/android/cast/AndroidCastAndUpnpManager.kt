package com.navifonium.android.cast

import android.content.Context
import android.net.Uri
import android.net.wifi.WifiManager
import androidx.mediarouter.media.MediaControlIntent
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionProvider
import com.google.android.gms.common.images.WebImage
import com.navifonium.shared.cast.UpnpProtocol
import com.navifonium.shared.domain.model.Track
import com.navifonium.shared.platform.CastDevice
import com.navifonium.shared.platform.CastProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

class NavifoniumCastOptionsProvider : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions =
        CastOptions.Builder()
            .setReceiverApplicationId(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
            .build()

    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}

/**
 * Unified Android Casting manager supporting BOTH Chromecast (Google Cast / MediaRouter)
 * and standard UPnP / DLNA AVTransport renderers (SSDP discovery + SOAP control).
 */
class AndroidCastAndUpnpManager(private val context: Context) {

    private fun buildCastSelector(): MediaRouteSelector =
        MediaRouteSelector.Builder()
            .addControlCategory(CastMediaControlIntent.categoryForCast(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID))
            .addControlCategory(MediaControlIntent.CATEGORY_REMOTE_PLAYBACK)
            .build()

    suspend fun discoverAllDevices(): List<CastDevice> = withContext(Dispatchers.IO) {
        val found = mutableListOf<CastDevice>()

        // 1. Actively scan Chromecast routes via MediaRouter
        val selector = buildCastSelector()
        var scanCallback: MediaRouter.Callback? = null
        withContext(Dispatchers.Main) {
            runCatching {
                val router = MediaRouter.getInstance(context)
                val cb = object : MediaRouter.Callback() {}
                scanCallback = cb
                router.addCallback(selector, cb, MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN)
            }
        }

        // 2. Discover UPnP / DLNA AVTransport renderers via SSDP multicast (runs in parallel with MediaRouter scan!)
        found += discoverUpnpDevices()

        // Collect discovered Chromecast routes and remove active scan callback
        withContext(Dispatchers.Main) {
            runCatching {
                val router = MediaRouter.getInstance(context)
                router.routes.filter { !it.isDefault && it.matchesSelector(selector) }.forEach { route ->
                    found += CastDevice(
                        id = "chromecast:${route.id}",
                        name = route.name,
                        protocol = CastProtocol.CHROMECAST,
                        manufacturer = route.description.orEmpty()
                    )
                }
                scanCallback?.let { router.removeCallback(it) }
            }
        }

        found.distinctBy { it.id }
    }

    suspend fun connectChromecast(device: CastDevice): Boolean = withContext(Dispatchers.Main) {
        runCatching {
            val routeId = device.id.removePrefix("chromecast:")
            val router = MediaRouter.getInstance(context)
            val route = router.routes.firstOrNull { it.id == routeId } ?: return@runCatching false
            router.selectRoute(route)
            // Wait briefly for Cast session to establish
            val castCtx = CastContext.getSharedInstance(context)
            repeat(15) {
                if (castCtx.sessionManager.currentCastSession?.isConnected == true) return@runCatching true
                delay(200L)
            }
            castCtx.sessionManager.currentCastSession != null
        }.getOrDefault(false)
    }

    suspend fun disconnectChromecast() = withContext(Dispatchers.Main) {
        runCatching {
            CastContext.getSharedInstance(context).sessionManager.endCurrentSession(true)
            val router = MediaRouter.getInstance(context)
            router.unselect(MediaRouter.UNSELECT_REASON_STOPPED)
        }
    }

    suspend fun pauseChromecast() = withContext(Dispatchers.Main) {
        runCatching {
            CastContext.getSharedInstance(context).sessionManager.currentCastSession?.remoteMediaClient?.pause()
        }
    }

    suspend fun resumeChromecast() = withContext(Dispatchers.Main) {
        runCatching {
            CastContext.getSharedInstance(context).sessionManager.currentCastSession?.remoteMediaClient?.play()
        }
    }

    suspend fun seekChromecast(positionMs: Long) = withContext(Dispatchers.Main) {
        runCatching {
            CastContext.getSharedInstance(context).sessionManager.currentCastSession?.remoteMediaClient?.seek(
                MediaSeekOptions.Builder().setPosition(positionMs.coerceAtLeast(0L)).build()
            )
        }
    }

    suspend fun setChromecastVolume(volume: Float) = withContext(Dispatchers.Main) {
        runCatching {
            CastContext.getSharedInstance(context).sessionManager.currentCastSession?.volume =
                volume.toDouble().coerceIn(0.0, 1.0)
        }
    }

    private fun discoverUpnpDevices(): List<CastDevice> {
        val results = mutableListOf<CastDevice>()
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = runCatching { wifi?.createMulticastLock("navifonium_ssdp")?.apply { setReferenceCounted(true); acquire() } }.getOrNull()

        try {
            val locations = linkedSetOf<String>()
            DatagramSocket().use { socket ->
                socket.soTimeout = 1800
                val payload = UpnpProtocol.M_SEARCH_AVTRANSPORT.toByteArray(Charsets.UTF_8)
                val group = InetAddress.getByName(UpnpProtocol.SSDP_MULTICAST_HOST)
                val packet = DatagramPacket(payload, payload.size, group, UpnpProtocol.SSDP_PORT)
                socket.send(packet)

                val buf = ByteArray(4096)
                val endAt = System.currentTimeMillis() + 2000L
                while (System.currentTimeMillis() < endAt) {
                    val resp = DatagramPacket(buf, buf.size)
                    try {
                        socket.receive(resp)
                        val text = String(resp.data, 0, resp.length, Charsets.UTF_8)
                        UpnpProtocol.extractLocationHeader(text)?.let { locations += it }
                    } catch (_: Exception) {
                        break
                    }
                }
            }
            for (loc in locations) {
                runCatching {
                    val xml = fetchUrlTextWithTimeout(loc)
                    if (xml != null) {
                        UpnpProtocol.parseDeviceDescription(loc, xml)?.let { results += it }
                    }
                }
            }
        } catch (_: Exception) {
            // Network multicast unavailable on emulator or restricted Wi-Fi
        } finally {
            runCatching { if (lock?.isHeld == true) lock.release() }
        }
        return results
    }

    private fun fetchUrlTextWithTimeout(urlStr: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 3000
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else null
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun mimeTypeForTrack(track: Track, streamUrl: String): String {
        val fmt = track.format.uppercase()
        return when {
            fmt.contains("MP3") || streamUrl.contains("format=mp3", true) -> "audio/mpeg"
            fmt.contains("OPUS") || streamUrl.contains("format=opus", true) -> "audio/ogg"
            fmt.contains("OGG") -> "audio/ogg"
            fmt.contains("AAC") || fmt.contains("M4A") || streamUrl.contains("format=aac", true) -> "audio/mp4"
            fmt.contains("WAV") -> "audio/wav"
            fmt.contains("FLAC") -> "audio/flac"
            else -> "audio/mpeg"
        }
    }

    suspend fun castTrackToDevice(device: CastDevice, track: Track, streamUrl: String, startPositionMs: Long = 0L): Boolean =
        withContext(Dispatchers.IO) {
            when (device.protocol) {
                CastProtocol.UPNP_DLNA -> {
                    val setUriOk = sendUpnpSoap(
                        device.controlUrl,
                        "SetAVTransportURI",
                        UpnpProtocol.buildSetAvTransportUriSoap(streamUrl, track.title, track.artist)
                    )
                    if (setUriOk) {
                        val played = sendUpnpSoap(device.controlUrl, "Play", UpnpProtocol.buildPlaySoap())
                        if (played && startPositionMs > 0L) {
                            sendUpnpSoap(device.controlUrl, "Seek", UpnpProtocol.buildSeekSoap(startPositionMs))
                        }
                        played
                    } else false
                }
                CastProtocol.CHROMECAST -> {
                    withContext(Dispatchers.Main) {
                        runCatching {
                            val castCtx = CastContext.getSharedInstance(context)
                            var session = castCtx.sessionManager.currentCastSession
                            if (session == null) {
                                connectChromecast(device)
                                session = castCtx.sessionManager.currentCastSession
                            }
                            if (session == null) return@runCatching false
                            val meta = MediaMetadata(MediaMetadata.MEDIA_TYPE_MUSIC_TRACK).apply {
                                putString(MediaMetadata.KEY_TITLE, track.title)
                                putString(MediaMetadata.KEY_ARTIST, track.artist)
                                putString(MediaMetadata.KEY_ALBUM_TITLE, track.album)
                                track.coverArtUrl?.takeIf { it.isNotBlank() }?.let {
                                    addImage(WebImage(Uri.parse(it)))
                                }
                            }
                            val mediaInfo = MediaInfo.Builder(streamUrl)
                                .setStreamType(
                                    if (track.sourceType == com.navifonium.shared.domain.model.SourceType.RADIO) {
                                        MediaInfo.STREAM_TYPE_LIVE
                                    } else {
                                        MediaInfo.STREAM_TYPE_BUFFERED
                                    }
                                )
                                .setContentType(mimeTypeForTrack(track, streamUrl))
                                .setMetadata(meta)
                                .build()
                            session.remoteMediaClient?.load(
                                MediaLoadRequestData.Builder()
                                    .setMediaInfo(mediaInfo)
                                    .setAutoplay(true)
                                    .setCurrentTime(startPositionMs.coerceAtLeast(0L))
                                    .build()
                            )
                            true
                        }.getOrDefault(false)
                    }
                }
                CastProtocol.LOCAL_DEVICE -> false
            }
        }

    suspend fun sendUpnpCommand(device: CastDevice, action: String, soapBody: String): Boolean =
        withContext(Dispatchers.IO) { sendUpnpSoap(device.controlUrl, action, soapBody) }

    private fun sendUpnpSoap(controlUrl: String, action: String, soapBody: String): Boolean {
        if (controlUrl.isBlank()) return false
        var conn: HttpURLConnection? = null
        return runCatching {
            val activeConn = (URL(controlUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
                setRequestProperty("SOAPACTION", "\"urn:schemas-upnp-org:service:AVTransport:1#$action\"")
            }
            conn = activeConn
            activeConn.outputStream.use { it.write(soapBody.toByteArray(Charsets.UTF_8)) }
            val code = activeConn.responseCode
            code in 200..299
        }.getOrDefault(false).also {
            conn?.disconnect()
        }
    }
}
