package com.application.multiflix

import com.application.multiflix.playback.IntroDbParser
import com.application.multiflix.playback.IntroDbRepository
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class IntroDbRepositoryTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun parsesPublicIdsFromJsonLdAndLinks() {
        val jsonLd = """<script type="application/ld+json">{"@type":"TVSeries","sameAs":"https://www.imdb.com/title/tt0944947/"}</script>"""
        assertEquals("tt0944947", IntroDbParser.parseIds(jsonLd)?.imdbId)
        val escaped = """<script type="application/ld+json" class="yoast-schema-graph">{"sameAs":"https:\/\/www.imdb.com\/title\/tt37379455\/"}</script>"""
        assertEquals("tt37379455", IntroDbParser.parseIds(escaped)?.imdbId)
        val escapedTmdb = """<script type="application/ld+json">{"url":"https:\/\/www.themoviedb.org\/tv\/1399-game-of-thrones"}</script>"""
        assertEquals("1399", IntroDbParser.parseIds(escapedTmdb)?.tmdbId)
        assertEquals("1399", IntroDbParser.parseIds("""<a href="https://www.themoviedb.org/tv/1399-game-of-thrones">TMDB</a>""")?.tmdbId)
        assertNull(IntroDbParser.parseIds("<html><body>no ids</body></html>"))
    }

    @Test
    fun acceptsConfidentPlausibleIntroAndRejectsWeakOrMissingSegments() {
        val ok = IntroDbParser.parseSegment("""{"intro":{"start_sec":6,"end_sec":105,"confidence":1}}""")
        assertNotNull(ok)
        assertEquals(6.0, ok!!.startSeconds, 0.0)
        assertEquals(105.0, ok.endSeconds, 0.0)
        assertNull(IntroDbParser.parseSegment("""{"intro":null}"""))
        assertNull(IntroDbParser.parseSegment("""{"intro":{"start_sec":0,"end_sec":100,"confidence":0.2}}"""))
        assertNull(IntroDbParser.parseSegment("""{"intro":{"start_sec":10,"end_sec":11,"confidence":1}}"""))
        assertNull(IntroDbParser.parseSegment("""{"intro":{"start_sec":0,"end_sec":900,"confidence":1}}"""))
    }

    @Test
    fun lookupFetchesEpisodeSegmentUsingImdbId() = runBlocking {
        server.enqueue(MockResponse().setBody("""<script type="application/ld+json">{"sameAs":"https://www.imdb.com/title/tt0944947/"}</script>"""))
        server.enqueue(MockResponse().setBody("""{"intro":{"start_sec":6,"end_sec":105,"confidence":1}}"""))
        val repo = IntroDbRepository(OkHttpClient(), server.url("/").toString().trimEnd('/'))
        val segment = repo.lookup(server.url("/episodios/got-t1-e2/").toString(), season = 1, episode = 2)
        assertNotNull(segment)
        val pageReq = server.takeRequest()
        assertEquals("/episodios/got-t1-e2/", pageReq.path)
        val apiReq = server.takeRequest()
        assertEquals("/segments?imdb_id=tt0944947&season=1&episode=2", apiReq.path)
    }

    @Test
    fun lookupSkipsSeriesWithoutSeasonEpisodeAndFallsBackToSeriesPage() = runBlocking {
        server.enqueue(MockResponse().setBody("<html>no id on episode page</html>"))
        server.enqueue(MockResponse().setBody("""<a href="https://www.themoviedb.org/tv/1399-game-of-thrones">TMDB</a>"""))
        server.enqueue(MockResponse().setBody("""{"intro":{"start_sec":6,"end_sec":105,"confidence":1}}"""))
        val repo = IntroDbRepository(OkHttpClient(), server.url("/").toString().trimEnd('/'))
        val episodePage = server.url("/episodios/got-t1-e2/").toString()
        val seriesPage = server.url("/series/game-of-thrones/").toString()
        val segment = repo.lookup(episodePage, seriesPage, season = 1, episode = 2)
        assertNotNull(segment)
        server.takeRequest()
        val fallback = server.takeRequest()
        assertEquals("/series/game-of-thrones/", fallback.path)
        val apiReq = server.takeRequest()
        assertEquals("/segments?tmdb_id=1399&season=1&episode=2", apiReq.path)

        assertNull(repo.lookup(episodePage, season = null, episode = null))
    }
}
