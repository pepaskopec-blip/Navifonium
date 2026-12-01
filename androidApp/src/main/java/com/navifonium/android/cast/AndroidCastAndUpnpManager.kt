package com.navifonium.android.cast

import android.content.Context
import android.net.wifi.WifiManager
import androidx.mediarouter.media.MediaControlIntent
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionProvider
import com.navifonium.shared.cast.UpnpProtocol
import com.navifonium.shared.domain.model.Track
import com.navifonium.shared.platform.CastDevice
import com.navifonium.shared.platform.CastProtocol
import kotlinx.coroutines.Dispatchers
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

    suspend fun discoverAllDevices(): List<CastDevice> = withContext(Dispatchers.IO) {
        val found = mutableListOf<CastDevice>()

        // 1. Discover Chromecast routes via MediaRouter
        withContext(Dispatchers.Main) {
            runCatching {
                val router = MediaRouter.getInstance(context)
                val selector = MediaRouteSelector.Builder()
                    .addControlCategory(CastMediaControlIntent.categoryForCast(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID))
                    .addControlCategory(MediaControlIntent.CATEGORY_REMOTE_PLAYBACK)
                    .build()
                router.routes.filter { !it.isDefault && it.matchesSelector(selector) }.forEach { route ->
                    found += CastDevice(
                        id = "chromecast:${route.id}",
                        name = route.name,
                        protocol = CastProtocol.CHROMECAST,
                        manufacturer = route.description.orEmpty()
                    )
                }
            }
        }

        // 2. Discover UPnP / DLNA AVTransport renderers via SSDP multicast
        found += discoverUpnpDevices()
        found.distinctBy { it.id }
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
                    val xml = URL(loc).readText()
                    UpnpProtocol.parseDeviceDescription(loc, xml)?.let { results += it }
                }
            }
        } catch (_: Exception) {
            // Network multicast unavailable on emulator or restricted Wi-Fi
        } finally {
            runCatching { if (lock?.isHeld == true) lock.release() }
        }
        return results
    }

    suspend fun castTrackToDevice(device: CastDevice, track: Track, streamUrl: String): Boolean =
        withContext(Dispatchers.IO) {
            when (device.protocol) {
                CastProtocol.UPNP_DLNA -> {
                    val setUriOk = sendUpnpSoap(
                        device.controlUrl,
                        "SetAVTransportURI",
                        UpnpProtocol.buildSetAvTransportUriSoap(streamUrl, track.title, track.artist)
                    )
                    if (setUriOk) sendUpnpSoap(device.controlUrl, "Play", UpnpProtocol.buildPlaySoap()) else false
                }
                CastProtocol.CHROMECAST -> {
                    withContext(Dispatchers.Main) {
                        runCatching {
                            val session = CastContext.getSharedInstance(context).sessionManager.currentCastSession ?: return@runCatching false
                            val meta = MediaMetadata(MediaMetadata.MEDIA_TYPE_MUSIC_TRACK).apply {
                                putString(MediaMetadata.KEY_TITLE, track.title)
                                putString(MediaMetadata.KEY_ARTIST, track.artist)
                                putString(MediaMetadata.KEY_ALBUM_TITLE, track.album)
                            }
                            val mediaInfo = MediaInfo.Builder(streamUrl)
                                .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
                                .setContentType("audio/flac")
                                .setMetadata(meta)
                                .build()
                            session.remoteMediaClient?.load(MediaLoadRequestData.Builder().setMediaInfo(mediaInfo).setAutoplay(true).build())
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
        return runCatching {
            val conn = (URL(controlUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
                setRequestProperty("SOAPACTION", "\"urn:schemas-upnp-org:service:AVTransport:1#$action\"")
            }
            conn.outputStream.use { it.write(soapBody.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            conn.disconnect()
            code in 200..299
        }.getOrDefault(false)
    }
}
