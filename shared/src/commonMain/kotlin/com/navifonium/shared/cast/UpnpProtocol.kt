package com.navifonium.shared.cast

import com.navifonium.shared.platform.CastDevice
import com.navifonium.shared.platform.CastProtocol

/**
 * Pure Kotlin UPnP / DLNA protocol helpers (SSDP M-SEARCH, Device Description XML parser,
 * and AVTransport:1 SOAP envelopes for SetAVTransportURI, Play, Pause, Stop, Seek).
 */
object UpnpProtocol {
    const val SSDP_MULTICAST_HOST = "239.255.255.250"
    const val SSDP_PORT = 1900

    val M_SEARCH_AVTRANSPORT: String = listOf(
        "M-SEARCH * HTTP/1.1",
        "HOST: $SSDP_MULTICAST_HOST:$SSDP_PORT",
        "MAN: \"ssdp:discover\"",
        "MX: 2",
        "ST: urn:schemas-upnp-org:service:AVTransport:1",
        "",
        ""
    ).joinToString("\r\n")

    fun extractLocationHeader(ssdpResponse: String): String? {
        return ssdpResponse.lineSequence()
            .firstOrNull { it.startsWith("LOCATION:", ignoreCase = true) }
            ?.substringAfter(":")
            ?.trim()
            ?.takeIf { it.startsWith("http", ignoreCase = true) }
    }

    fun parseDeviceDescription(locationUrl: String, xml: String): CastDevice? {
        val friendlyName = extractXmlTag(xml, "friendlyName") ?: return null
        val manufacturer = extractXmlTag(xml, "manufacturer").orEmpty()
        val udn = extractXmlTag(xml, "UDN") ?: locationUrl
        val urlBase = extractXmlTag(xml, "URLBase")?.takeIf { it.startsWith("http", ignoreCase = true) } ?: locationUrl

        // Match each <service>...</service> block individually so we never span across sibling services
        val serviceRegex = Regex(
            """<service\b[^>]*>(.*?)</service>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val avTransportBlock = serviceRegex.findAll(xml)
            .map { it.value }
            .firstOrNull { it.contains("AVTransport:1", ignoreCase = true) }
            ?: return null

        val rawControlUrl = extractXmlTag(avTransportBlock, "controlURL") ?: return null
        val resolvedControlUrl = resolveUrl(urlBase, rawControlUrl)

        return CastDevice(
            id = "upnp:$udn",
            name = friendlyName,
            protocol = CastProtocol.UPNP_DLNA,
            manufacturer = manufacturer,
            controlUrl = resolvedControlUrl
        )
    }

    fun resolveUrl(baseUrl: String, relativeOrAbsolute: String): String {
        val trimmed = relativeOrAbsolute.trim()
        if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            return trimmed
        }
        val cleanBase = baseUrl.trim().substringBefore('#').substringBefore('?')
        val schemeEnd = cleanBase.indexOf("://")
        val hostEnd = if (schemeEnd >= 0) cleanBase.indexOf('/', schemeEnd + 3) else -1
        val origin = if (hostEnd > 0) cleanBase.substring(0, hostEnd) else cleanBase.trimEnd('/')
        if (trimmed.startsWith("/")) {
            return "$origin$trimmed"
        }
        val baseDir = if (hostEnd > 0) {
            cleanBase.substring(0, cleanBase.lastIndexOf('/') + 1)
        } else {
            "$origin/"
        }
        return "$baseDir$trimmed"
    }

    private fun extractXmlTag(xml: String, tag: String): String? {
        val regex = Regex("""<$tag[^>]*>(.*?)</$tag>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        return regex.find(xml)?.groupValues?.get(1)?.trim()
    }

    fun buildSetAvTransportUriSoap(mediaUri: String, title: String, artist: String): String {
        val escapedUri = escapeXml(mediaUri)
        val didl = escapeXml(
            """<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/"><item id="0" parentID="-1" restricted="1"><dc:title>${escapeXml(title)}</dc:title><dc:creator>${escapeXml(artist)}</dc:creator><upnp:class>object.item.audioItem.musicTrack</upnp:class><res protocolInfo="http-get:*:audio/*:*">$escapedUri</res></item></DIDL-Lite>"""
        )
        return """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body>
    <u:SetAVTransportURI xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
      <InstanceID>0</InstanceID>
      <CurrentURI>$escapedUri</CurrentURI>
      <CurrentURIMetaData>$didl</CurrentURIMetaData>
    </u:SetAVTransportURI>
  </s:Body>
</s:Envelope>"""
    }

    fun buildPlaySoap(): String = """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body>
    <u:Play xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
      <InstanceID>0</InstanceID>
      <Speed>1</Speed>
    </u:Play>
  </s:Body>
</s:Envelope>"""

    fun buildPauseSoap(): String = """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body>
    <u:Pause xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
      <InstanceID>0</InstanceID>
    </u:Pause>
  </s:Body>
</s:Envelope>"""

    fun buildStopSoap(): String = """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body>
    <u:Stop xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
      <InstanceID>0</InstanceID>
    </u:Stop>
  </s:Body>
</s:Envelope>"""

    fun buildSeekSoap(positionMs: Long): String {
        val totalSec = (positionMs / 1000L).coerceAtLeast(0L)
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        val target = "${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}"
        return """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body>
    <u:Seek xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
      <InstanceID>0</InstanceID>
      <Unit>REL_TIME</Unit>
      <Target>$target</Target>
    </u:Seek>
  </s:Body>
</s:Envelope>"""
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
