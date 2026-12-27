package com.application.multiflix

import com.application.multiflix.data.live.EpgParser
import com.application.multiflix.data.live.EpgProgramme
import com.application.multiflix.data.live.LiveChannel
import com.application.multiflix.data.live.LiveGroup
import com.application.multiflix.data.live.LiveSection
import com.application.multiflix.data.live.M3uParser
import com.application.multiflix.data.live.channelsForSection
import com.application.multiflix.data.live.footballEvents
import com.application.multiflix.data.live.nowNext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.StringReader

class LiveModelsTest {

    private val m3u = """
        #EXTM3U
        #EXTINF:-1 group-title="TV" tvg-id="RTP1.pt" tvg-logo="https://cdn.example/rtp1.png",RTP 1
        #EXTVLCOPT:http-user-agent="Mozilla/5.0 Test"
        #EXTVLCOPT:http-origin=https://www.rtp.pt
        #EXTVLCOPT:http-referrer=https://www.rtp.pt/play/direto/rtp1
        https://stream.example/rtp1/manifest.mpd
        #EXTINF:-1 group-title="TV" tvg-id="RTP2.pt",RTP 2
        #KODIPROP:inputstream.adaptive.drm_legacy=org.w3.clearkey|abc:def
        https://stream.example/rtp2/manifest.mpd
        #EXTINF:-1 group-title="TV" tvg-id="CNNBrasil.br" tvg-logo="https://cdn.example/cnn.png",CNN Brasil
        https://cdn.example/cnn/index.m3u8
        #EXTINF:-1 group-title="TV" tvg-id="beINSPORTSXTRA.us",beIN Sports Xtra
        https://cdn.example/bein.m3u8
        #EXTINF:-1 group-title="TV" tvg-id="Plain.pt",Plain HTTP
        http://plain.example/live.m3u8
        #EXTINF:-1 group-title="TV" tvg-id="TVManáBrasil.pt",TV Maná Brasil
        #EXTVLCOPT:http-user-agent="TV Mana UA"
        https://cdn.example/mana.mpd
        #EXTINF:-1 group-title="Rádios" tvg-id="Radio.pt",Rádio Teste
        https://cdn.example/radio.m3u8
        #EXTINF:-1 group-title="Beachcam" tvg-id="Beach.pt",Praia Teste
        https://cdn.example/praia.m3u8
        #EXTINF:-1 group-title="IEGCQT" tvg-id="Vod.pt",IEGCQT S14E15
        https://cdn.example/vod.mpd
        #EXTINF:-1 group-title="Fallback" tvg-id="TraceBrasil.fr",Trace Brasil
        https://cdn.example/trace.m3u8
        #EXTINF:-1 group-title="Fallback" tvg-id="TraceBrasil.fr",Trace Brasil
        https://cdn2.example/trace.m3u8
        #EXTINF:-1 group-title="TV" tvg-id="NoUrl.pt",Sem URL
    """.trimIndent()

    @Test
    fun m3uParserReadsHeadersDrmAndGroups() {
        val channels = M3uParser.parse(m3u)
        // VOD group skipped, entry without URL skipped.
        assertEquals(10, channels.size)
        val rtp1 = channels.first { it.name == "RTP 1" }
        assertEquals(LiveGroup.PORTUGAL, rtp1.group)
        assertEquals("https://cdn.example/rtp1.png", rtp1.logoUrl)
        assertEquals("Mozilla/5.0 Test", rtp1.userAgent)
        assertEquals("https://www.rtp.pt", rtp1.origin)
        assertEquals("https://www.rtp.pt/play/direto/rtp1", rtp1.referrer)
        assertEquals(
            mapOf(
                "User-Agent" to "Mozilla/5.0 Test",
                "Origin" to "https://www.rtp.pt",
                "Referer" to "https://www.rtp.pt/play/direto/rtp1"
            ),
            rtp1.headers
        )
        assertTrue(rtp1.playable)
        assertTrue(rtp1.isDash)

        val rtp2 = channels.first { it.name == "RTP 2" }
        assertTrue(rtp2.drm)
        assertFalse(rtp2.playable)
        assertNotNull(rtp2.blockedReason)

        val plain = channels.first { it.name == "Plain HTTP" }
        assertFalse(plain.isHttps)
        assertFalse(plain.playable)

        val radio = channels.first { it.name == "Rádio Teste" }
        assertEquals(LiveGroup.RADIOS, radio.group)
        val beach = channels.first { it.name == "Praia Teste" }
        assertEquals(LiveGroup.BEACHCAM, beach.group)
        val fallback = channels.first { it.name == "Trace Brasil" }
        assertEquals(LiveGroup.OTHER, fallback.group)
    }

    @Test
    fun brazilAndSportsFiltersSelectTheRightChannels() {
        val channels = M3uParser.parse(m3u)
        val brazil = channelsForSection(channels, LiveSection.BRAZIL)
        assertEquals(listOf("CNN Brasil", "TV Maná Brasil", "Trace Brasil"), brazil.map { it.name })

        val sports = channelsForSection(channels, LiveSection.SPORTS)
        assertEquals(listOf("beIN Sports Xtra"), sports.map { it.name })

        val portugal = channelsForSection(channels, LiveSection.PORTUGAL)
        assertTrue(portugal.any { it.name == "RTP 1" })
        assertFalse(portugal.any { it.name == "Rádio Teste" })
        assertFalse(portugal.any { it.name == "Trace Brasil" })
    }

    @Test
    fun epgParserKeepsWindowAndDecodesEntities() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8" ?><tv date="20261226">
            <channel id="RTP1.pt"><display-name>RTP 1</display-name></channel>
            <programme start="20261226190000 +0000" stop="20261226200000 +0000" channel="RTP1.pt"><title lang="pt">Telejornal &amp; Mais</title><desc lang="pt">Not&#237;cias &lt;em direto&gt;.</desc></programme>
            <programme start="20261226200000 +0000" stop="20261226213000 +0000" channel="RTP1.pt"><title>Jogo &quot;Grande&quot;</title></programme>
            <programme start="20261226190000 +0000" stop="20261226200000 +0000" channel="Other.pt"><title>Outro canal</title></programme>
            <programme
              start="20261228000000 +0000" stop="20261228010000 +0000" channel="RTP1.pt">
              <title>Fora da janela</title>
            </programme>
        """.trimIndent()
        val now = EpgParser.parseTimestamp("20261226180000 +0000")!!
        val programmes = EpgParser.parse(
            BufferedReader(StringReader(xml)),
            keepChannelIds = setOf("RTP1.pt"),
            windowStartMs = now,
            windowEndMs = now + 6L * 60L * 60L * 1000L
        )
        assertEquals(2, programmes.size)
        assertEquals("Telejornal & Mais", programmes[0].title)
        assertEquals("Notícias <em direto>.", programmes[0].description)
        assertEquals("Jogo \"Grande\"", programmes[1].title)
        assertNull(programmes[1].description)

        val channel = LiveChannel(
            id = "RTP1.pt#1",
            name = "RTP 1",
            group = LiveGroup.PORTUGAL,
            tvgId = "RTP1.pt",
            logoUrl = null,
            url = "https://stream.example/rtp1.mpd",
            userAgent = null,
            origin = null,
            referrer = null,
            drm = false
        )
        val epg = programmes.groupBy { it.channelId }
        val at1930 = now + 90L * 60L * 1000L
        val pair = nowNext(channel, epg, at1930)
        assertEquals("Telejornal & Mais", pair.now?.title)
        assertEquals("Jogo \"Grande\"", pair.next?.title)
        val at2200 = now + 4L * 60L * 60L * 1000L
        val later = nowNext(channel, epg, at2200)
        assertNull(later.now)
        assertNull(later.next)
    }

    @Test
    fun epgTimestampParsing() {
        assertEquals(1_798_224_000_000L, EpgParser.parseTimestamp("20261225184000 +0000")!!)
        assertNull(EpgParser.parseTimestamp(""))
        assertNull(EpgParser.parseTimestamp("invalid"))
    }

    @Test
    fun footballEventsUseSportsChannelsAndFootballTitles() {
        val sports = LiveChannel(
            id = "beIN#1", name = "beIN Sports Xtra", group = LiveGroup.OTHER, tvgId = "beIN.us",
            logoUrl = null, url = "https://cdn.example/bein.m3u8", userAgent = null, origin = null,
            referrer = null, drm = false
        )
        val news = LiveChannel(
            id = "news#1", name = "News", group = LiveGroup.PORTUGAL, tvgId = "News.pt",
            logoUrl = null, url = "https://cdn.example/news.m3u8", userAgent = null, origin = null,
            referrer = null, drm = false
        )
        val now = 1_000_000L
        val hour = 60L * 60L * 1000L
        val epg = mapOf(
            "beIN.us" to listOf(
                EpgProgramme("beIN.us", now - 1000L, now + hour, "Arsenal vs Man United", null),
                EpgProgramme("beIN.us", now + hour, now + 2 * hour, "Premier Padel Tennis", null),
                EpgProgramme("beIN.us", now + 2 * hour, now + 3 * hour, "Ligue 1 -- Highlight Show", null)
            ),
            "News.pt" to listOf(
                EpgProgramme("News.pt", now, now + hour, "Futebol Total", null)
            )
        )
        val events = footballEvents(listOf(sports, news), epg, now, horizonMs = now + 24 * hour)
        assertEquals(2, events.size)
        assertTrue(events[0].isLive(now))
        assertEquals("Arsenal vs Man United", events[0].programme.title)
        assertEquals("Ligue 1 -- Highlight Show", events[1].programme.title)
    }
}
