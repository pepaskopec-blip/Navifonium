package com.navifonium.shared

import com.navifonium.shared.cast.UpnpProtocol
import com.navifonium.shared.demo.DemoMediaProvider
import com.navifonium.shared.domain.lyrics.LyricsParser
import com.navifonium.shared.domain.model.*
import com.navifonium.shared.domain.smart.SmartPlaylistEngine
import com.navifonium.shared.dsp.AutoEqCatalog
import com.navifonium.shared.dsp.BiquadFilter64
import com.navifonium.shared.dsp.DspPipeline64
import com.navifonium.shared.platform.PureMd5
import kotlin.math.abs
import kotlin.test.*

class NavifoniumCoreTests {

    @Test
    fun pureMd5MatchesRfc1321Vectors() {
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", PureMd5.hex(""))
        assertEquals("900150983cd24fb0d6963f7d28e17f72", PureMd5.hex("abc"))
        assertEquals("26719a1196d2a940705a59634eb18eab", PureMd5.hex("sesamec19b2d"))
    }

    @Test
    fun biquad64BitPeakingBoostMatchesTargetGain() {
        val band = EqBand(frequencyHz = 1000.0, gainDb = 6.0, q = 1.41, filterType = EqFilterType.PEAKING)
        val filter = BiquadFilter64(sampleRate = 48000.0, band = band)
        val responseAt1k = filter.magnitudeDbAt(1000.0)
        val responseAt20Hz = filter.magnitudeDbAt(20.0)

        assertTrue(abs(responseAt1k - 6.0) < 0.05, "Expected ~+6.0 dB at 1kHz, got $responseAt1k")
        assertTrue(abs(responseAt20Hz) < 0.1, "Expected ~0 dB far from center freq, got $responseAt20Hz")
    }

    @Test
    fun dspPipeline64MonoDownmixEqualizesChannelsAndLimitsPeaks() {
        val dsp = DspPipeline64()
        dsp.configure(
            sampleRateHz = 44100,
            newSettings = DspSettings(
                enabled = true,
                preampDb = 6.0,
                monoDownmix = true,
                limiterEnabled = true,
                replayGainMode = ReplayGainMode.OFF
            )
        )
        // One stereo frame: Left = +28000, Right = 0
        val pcm = ByteArray(4)
        pcm[0] = (28000 and 0xFF).toByte()
        pcm[1] = ((28000 shr 8) and 0xFF).toByte()
        pcm[2] = 0
        pcm[3] = 0

        dsp.processPcm16LeInPlace(pcm, 4, 2)
        val outL = (pcm[1].toInt() shl 8) or (pcm[0].toInt() and 0xFF)
        val outR = (pcm[3].toInt() shl 8) or (pcm[2].toInt() and 0xFF)

        assertEquals(outL, outR, "Mono downmix must produce identical L/R samples")
        assertTrue(outL in 10000..32767, "Soft limiter must keep boosted signal within 16-bit bounds, got $outL")
    }

    @Test
    fun autoEqParserParsesStandardParametricEqTxt() {
        val sample = """
            Preamp: -6.2 dB
            Filter 1: ON LSC Fc 105 Hz Gain 4.5 dB Q 0.71
            Filter 2: ON PK Fc 2400 Hz Gain -2.3 dB Q 1.85
            Filter 3: OFF HSC Fc 12000 Hz Gain 1.5 dB Q 0.71
        """.trimIndent()
        val parsed = AutoEqCatalog.parseAutoEqText("Sennheiser HD 650", sample)
        assertNotNull(parsed)
        assertEquals(-6.2, parsed.preampDb, 0.01)
        assertEquals(3, parsed.bands.size)
        assertEquals(EqFilterType.LOW_SHELF, parsed.bands[0].filterType)
        assertEquals(2400.0, parsed.bands[1].frequencyHz, 0.01)
        assertFalse(parsed.bands[2].enabled)
    }

    @Test
    fun lyricsParserParsesLrcAndFindsActiveLine() {
        val raw = """
            [00:01.00]First line
            [00:05.50]Second line
            [00:12.25]Third line
        """.trimIndent()
        val data = LyricsParser.parse("t1", raw)
        assertTrue(data.isSynced)
        assertEquals(3, data.syncedLines.size)
        assertEquals(0, LyricsParser.activeLineIndex(data.syncedLines, 2000L))
        assertEquals(1, LyricsParser.activeLineIndex(data.syncedLines, 6000L))
        assertEquals(2, LyricsParser.activeLineIndex(data.syncedLines, 15000L))
    }

    @Test
    fun smartPlaylistEvaluatorFiltersAndSortsAccurately() {
        val catalog = DemoMediaProvider.createCatalog()
        val sp = SmartPlaylist(
            id = "test_sp",
            name = "Fast Starred FLAC",
            matchMode = SmartMatchMode.ALL,
            rules = listOf(
                SmartRule(SmartRuleField.FORMAT, SmartRuleOperator.EQUALS, "FLAC"),
                SmartRule(SmartRuleField.BPM, SmartRuleOperator.GREATER_THAN, "120"),
                SmartRule(SmartRuleField.STARRED, SmartRuleOperator.IS_TRUE, "true")
            ),
            sortBy = SmartSortBy.BPM_DESC,
            limit = 10
        )
        val result = SmartPlaylistEngine.evaluate(sp, catalog.tracks)
        assertTrue(result.isNotEmpty())
        assertTrue(result.all { it.format == "FLAC" && it.bpm > 120 && it.starred })
        assertTrue(result.zipWithNext().all { (a, b) -> a.bpm >= b.bpm })
    }

    @Test
    fun upnpProtocolParsesSsdpAndDeviceDescriptionXml() {
        val ssdp = "HTTP/1.1 200 OK\r\nLOCATION: http://192.168.1.50:49152/description.xml\r\nST: urn:schemas-upnp-org:service:AVTransport:1\r\n\r\n"
        val loc = UpnpProtocol.extractLocationHeader(ssdp)
        assertEquals("http://192.168.1.50:49152/description.xml", loc)

        val xml = """
            <root><device>
                <friendlyName>Living Room WiiM Pro</friendlyName>
                <manufacturer>Linkplay</manufacturer>
                <UDN>uuid:wiim-1234</UDN>
                <serviceList>
                    <service>
                        <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
                        <controlURL>/upnp/control/rendertransport1</controlURL>
                    </service>
                </serviceList>
            </device></root>
        """.trimIndent()
        val dev = UpnpProtocol.parseDeviceDescription(loc!!, xml)
        assertNotNull(dev)
        assertEquals("Living Room WiiM Pro", dev.name)
        assertEquals("http://192.168.1.50:49152/upnp/control/rendertransport1", dev.controlUrl)

        val soap = UpnpProtocol.buildSetAvTransportUriSoap("http://server/stream?id=1&f=flac", "Track & Roll", "Artist")
        assertTrue(soap.contains("SetAVTransportURI"))
        assertTrue(soap.contains("http://server/stream?id=1&amp;f=flac"))
        assertTrue(soap.contains("Track &amp;amp; Roll"))
    }

    @Test
    fun demoWavSynthesizerProducesValidRiffWaveAudio() {
        val track = DemoMediaProvider.createCatalog().tracks.first()
        val wav = DemoMediaProvider.synthesizeDemoWavBytes(track)
        assertTrue(wav.size > 44)
        assertEquals("RIFF", wav.sliceArray(0..3).decodeToString())
        assertEquals("WAVE", wav.sliceArray(8..11).decodeToString())
        // Ensure non-silent audio data exists
        assertTrue(wav.drop(44).take(4000).any { it.toInt() != 0 })
    }
}
