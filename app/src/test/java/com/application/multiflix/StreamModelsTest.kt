package com.application.multiflix

import com.application.multiflix.playback.EmbedMediaEvent
import com.application.multiflix.playback.EmbedStatus
import com.application.multiflix.playback.ResolvedStream
import com.application.multiflix.playback.SeekClickState
import com.application.multiflix.playback.StreamKind
import com.application.multiflix.playback.StreamLanguage
import com.application.multiflix.playback.StreamOptionsState
import com.application.multiflix.playback.StreamResult
import com.application.multiflix.playback.EmbedExtraAction
import com.application.multiflix.playback.EmbedTrack
import com.application.multiflix.playback.EmbedTracks
import com.application.multiflix.playback.allowsAutoStartTap
import com.application.multiflix.playback.embedExtraActions
import com.application.multiflix.playback.formatClock
import com.application.multiflix.playback.isSubbedLanguage
import com.application.multiflix.playback.nextSeekClick
import com.application.multiflix.playback.parseEmbedMediaEvent
import com.application.multiflix.playback.parseEmbedStatus
import com.application.multiflix.playback.parseEmbedTracks
import com.application.multiflix.playback.parseFrameMessage
import com.application.multiflix.playback.resolvedStreamFrom
import com.application.multiflix.playback.streamKindOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamModelsTest {

    @Test
    fun hlsUrlsAreDetected() {
        assertEquals(StreamKind.HLS, streamKindOf("https://cdn.example/live/master.m3u8?token=abc"))
        assertEquals(StreamKind.HLS, streamKindOf("https://cdn.example/HLS/abc/playlist"))
    }

    @Test
    fun mp4UrlsAreDetected() {
        assertEquals(StreamKind.MP4, streamKindOf("https://cdn.example/video/file.mp4"))
    }

    @Test
    fun externalEmbedLinksAreKeptForTheInAppSourcePlayer() {
        val message = parseFrameMessage(
            """{"type":"stream","id":"dyn:movie:1:vidsrc","url":"https://vidsrc.example/embed/tt1","caption":null}"""
        )
        assertNotNull(message)
        val result = resolvedStreamFrom(message!!)
        assertTrue(result is StreamResult.Success)
        result as StreamResult.Success
        assertEquals(StreamKind.EMBED, result.stream.kind)
        assertEquals("https://vidsrc.example/embed/tt1", result.stream.url)
    }

    @Test
    fun invalidAddressesAreRejected() {
        val message = parseFrameMessage(
            """{"type":"stream","id":"c1","url":"not a url","caption":null}"""
        )
        val result = resolvedStreamFrom(message!!)
        assertTrue(result is StreamResult.Failure)
    }

    @Test
    fun nonHttpsStreamsAreRejected() {
        val message = parseFrameMessage(
            """{"type":"stream","id":"c1","url":"http://cdn.example/live/master.m3u8","caption":null}"""
        )
        val result = resolvedStreamFrom(message!!)
        assertTrue(result is StreamResult.Failure)
    }

    @Test
    fun httpsHlsStreamWithCaptionIsAccepted() {
        val message = parseFrameMessage(
            """{"type":"stream","id":"c1","url":"https://cdn.example/live/master.m3u8","caption":"https://plenoflu.com/app/caption/movie/693134.vtt"}"""
        )
        val result = resolvedStreamFrom(message!!)
        assertTrue(result is StreamResult.Success)
        result as StreamResult.Success
        assertEquals(ResolvedStream("https://cdn.example/live/master.m3u8", "https://plenoflu.com/app/caption/movie/693134.vtt", StreamKind.HLS), result.stream)
    }

    @Test
    fun nonHttpsCaptionIsDropped() {
        val message = parseFrameMessage(
            """{"type":"stream","id":"c1","url":"https://cdn.example/video/file.mp4","caption":"http://plenoflu.com/app/caption.vtt"}"""
        )
        val result = resolvedStreamFrom(message!!)
        assertTrue(result is StreamResult.Success)
        result as StreamResult.Success
        assertNull(result.stream.captionUrl)
        assertEquals(StreamKind.MP4, result.stream.kind)
    }

    @Test
    fun optionsMessageKeepsLanguagesAndChannels() {
        val raw = """
            {"type":"options","languages":[
              {"id":"1","label":"Dublado","channels":[{"id":"dyn:movie:1:a","label":"Canal 1"},{"id":"dyn:movie:1:b","label":"Canal 2"}]},
              {"id":"2","label":"Legendado","channels":[{"id":"dyn:movie:1:c","label":"Canal 1"}]}
            ]}
        """.trimIndent()
        val message = parseFrameMessage(raw)
        assertNotNull(message)
        assertEquals("options", message!!.type)
        assertEquals(2, message.languages.size)
        assertEquals("Legendado", message.languages[1].label)
        assertEquals(2, message.languages[0].channels.size)
        assertEquals("Canal 2", message.languages[0].channels[1].label)
    }

    @Test
    fun errorMessagesParseSafely() {
        val message = parseFrameMessage(
            """{"type":"stream-error","id":"c1","message":"Acesso proibido."}"""
        )
        assertNotNull(message)
        assertEquals("stream-error", message!!.type)
        assertEquals("Acesso proibido.", message.message)
        assertNull(parseFrameMessage("not json"))
    }

    @Test
    fun subbedLanguageIsDetectedByIdOrLabel() {
        assertTrue(isSubbedLanguage(StreamLanguage("2", "Legendado")))
        assertTrue(isSubbedLanguage(StreamLanguage("x", "Legendado")))
        assertFalse(isSubbedLanguage(StreamLanguage("1", "Dublado")))
    }

    @Test
    fun optionsStateCarriesLanguages() {
        val state: StreamOptionsState = StreamOptionsState.Ready(listOf(StreamLanguage("1", "Dublado")))
        assertTrue(state is StreamOptionsState.Ready)
    }

    @Test
    fun embedMediaEventsAcceptMainVideoAndIgnoreAds() {
        assertEquals(
            EmbedMediaEvent(playing = true, durationSeconds = 3234.0),
            parseEmbedMediaEvent("""{"pft":"media","state":"playing","dur":3234}""")
        )
        assertEquals(
            EmbedMediaEvent(playing = false, durationSeconds = 120.0),
            parseEmbedMediaEvent("""{"pft":"media","state":"ended","dur":120}""")
        )
        assertNull(parseEmbedMediaEvent("""{"pft":"media","state":"playing","dur":15}"""))
        assertNull(parseEmbedMediaEvent("""{"pft":"media","state":"ended","dur":-1}"""))
        assertNull(parseEmbedMediaEvent("""{"pft":"media","state":"buffering","dur":3234}"""))
        assertNull(parseEmbedMediaEvent("""{"pft":"other","state":"playing","dur":3234}"""))
        assertNull(parseEmbedMediaEvent("not json"))
    }

    @Test
    fun autoStartTapSkipsTurnstileProviders() {
        assertTrue(allowsAutoStartTap("https://vaiquecol.com/e/abc"))
        assertTrue(allowsAutoStartTap("https://vidsrc.sh/embed/tt1"))
        assertFalse(allowsAutoStartTap("https://streambetter.example/embed/x"))
        assertFalse(allowsAutoStartTap("https://cloudflare.example/challenge"))
        assertFalse(allowsAutoStartTap("not a url"))
    }

    @Test
    fun embedStatusAcceptsMainVideoOnly() {
        assertEquals(
            EmbedStatus(positionSeconds = 125.5, durationSeconds = 3234.0, paused = false),
            parseEmbedStatus("""{"pft":"media","state":"status","time":125.5,"dur":3234,"paused":false}""")
        )
        assertEquals(
            EmbedStatus(positionSeconds = 3234.0, durationSeconds = 3234.0, paused = true),
            parseEmbedStatus("""{"pft":"media","state":"status","time":9999,"dur":3234,"paused":true}""")
        )
        assertNull(parseEmbedStatus("""{"pft":"media","state":"status","time":5,"dur":15,"paused":false}"""))
        assertNull(parseEmbedStatus("""{"pft":"media","state":"status","time":-1,"dur":3234,"paused":false}"""))
        assertNull(parseEmbedStatus("""{"pft":"media","state":"status","time":10,"dur":3234}"""))
        assertNull(parseEmbedStatus("""{"pft":"media","state":"playing","dur":3234}"""))
        assertNull(parseEmbedStatus("not json"))
    }

    @Test
    fun seekClicksStackInTheSameDirection() {
        val first = nextSeekClick(SeekClickState(), 1, 1_000L)
        assertEquals(10, first.second)
        assertEquals(1, first.first.count)

        val second = nextSeekClick(first.first, 1, 1_600L)
        assertEquals(20, second.second)
        assertEquals(2, second.first.count)

        val third = nextSeekClick(second.first, 1, 3_000L)
        assertEquals(30, third.second)

        // Direction change resets the count.
        val back = nextSeekClick(third.first, -1, 3_700L)
        assertEquals(-10, back.second)
        assertEquals(1, back.first.count)

        val backTwice = nextSeekClick(back.first, -1, 4_000L)
        assertEquals(-20, backTwice.second)

        // A pause longer than the window starts a new count.
        val afterPause = nextSeekClick(backTwice.first, -1, 4_000L + 1_501L)
        assertEquals(-10, afterPause.second)
        assertEquals(1, afterPause.first.count)
    }

    @Test
    fun embedTracksAreParsedFromPlayerMessages() {
        val parsed = parseEmbedTracks(
            """{"pft":"media","state":"tracks","text":[{"index":0,"label":"Português","active":true},{"index":1,"label":"English"}],"audio":[{"index":0,"label":"Dublado","active":false},{"index":1,"label":"Original","active":true}]}"""
        )
        assertNotNull(parsed)
        assertEquals(listOf("Português", "English"), parsed!!.text.map { it.label })
        assertEquals(listOf(0, 1), parsed.text.map { it.index })
        assertEquals(listOf(true, false), parsed.text.map { it.active })
        assertEquals(listOf("Dublado", "Original"), parsed.audio.map { it.label })
        assertEquals(listOf(false, true), parsed.audio.map { it.active })

        // Player messages can carry extra fields (e.g. the provider row key); they are ignored.
        val providerKeys = parseEmbedTracks(
            """{"pft":"media","state":"tracks","text":[{"index":0,"key":"os:https://example.test/sub/1","label":"The.Trust.srt","active":true}],"audio":[{"index":1,"label":"English"}]}"""
        )
        assertNotNull(providerKeys)
        assertEquals("The.Trust.srt", providerKeys!!.text.first().label)
        assertTrue(providerKeys.text.first().active)
        assertEquals(1, providerKeys.audio.first().index)
        assertFalse(providerKeys.audio.first().active)

        val fallback = parseEmbedTracks("""{"pft":"media","state":"tracks","text":[{"label":"Sem índice"},{"label":"  "}],"audio":[]}""")
        assertNotNull(fallback)
        assertEquals(1, fallback!!.text.size)
        assertEquals(0, fallback.text.first().index)
        assertTrue(fallback.audio.isEmpty())
        assertNull(parseEmbedTracks("""{"pft":"media","state":"status"}"""))
        assertNull(parseEmbedTracks("not json"))
    }

    @Test
    fun embedExtraActionsOnlyListsRealTracks() {
        assertTrue(embedExtraActions(EmbedTracks()).isEmpty())
        assertEquals(
            listOf(EmbedExtraAction.TEXT),
            embedExtraActions(EmbedTracks(text = listOf(EmbedTrack(0, "Português", true))))
        )
        assertEquals(
            listOf(EmbedExtraAction.AUDIO),
            embedExtraActions(EmbedTracks(audio = listOf(EmbedTrack(0, "Original", true))))
        )
        assertEquals(
            listOf(EmbedExtraAction.TEXT, EmbedExtraAction.AUDIO),
            embedExtraActions(
                EmbedTracks(
                    text = listOf(EmbedTrack(0, "Português", true)),
                    audio = listOf(EmbedTrack(0, "Original", true))
                )
            )
        )
    }

    @Test
    fun clockFormatting() {
        assertEquals("00:00", formatClock(0))
        assertEquals("00:59", formatClock(59_000))
        assertEquals("01:05", formatClock(65_400))
        assertEquals("1:01:05", formatClock(3_665_000))
        assertEquals("00:00", formatClock(-500))
    }
}
