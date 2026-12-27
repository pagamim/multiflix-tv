package com.application.multiflix

import com.application.multiflix.domain.model.Collection
import com.application.multiflix.domain.model.Episode
import com.application.multiflix.domain.model.Genre
import com.application.multiflix.domain.model.HomeData
import com.application.multiflix.domain.model.MediaDetails
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MULTIFLIX_CAPABILITIES
import com.application.multiflix.domain.model.PagedResult
import com.application.multiflix.domain.model.PlaybackAction
import com.application.multiflix.domain.model.Season
import com.application.multiflix.domain.repository.ContentRepository
import com.application.multiflix.playback.PlaybackResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackResolverTest {
    private class StubContentRepository(private val resolvedUrl: String?) : ContentRepository {
        private fun unused(): Nothing = error("Não usado neste teste")
        override suspend fun getHome(): HomeData = unused()
        override suspend fun getMovies(page: Int): PagedResult<MediaItem> = unused()
        override suspend fun getSeries(page: Int): PagedResult<MediaItem> = unused()
        override suspend fun search(query: String): List<MediaItem> = unused()
        override suspend fun getGenres(): List<Genre> = unused()
        override suspend fun getCollections(): List<Collection> = unused()
        override suspend fun getCollection(id: String, page: Int): PagedResult<MediaItem> = unused()
        override suspend fun getCategory(slug: String, page: Int): PagedResult<MediaItem> = unused()
        override suspend fun getYear(year: Int, page: Int): PagedResult<MediaItem> = unused()
        override suspend fun getDetails(id: String): MediaDetails = unused()
        override suspend fun getSeasons(id: String): List<Season> = unused()
        override suspend fun getEpisodes(id: String, seasonNumber: Int): List<Episode> = unused()
        override fun resolvePageUrl(id: String): String? = resolvedUrl
    }

    @Test
    fun httpsWatchPageBecomesOpenSourcePageAction() {
        val url = "https://www.pobreflix.here/filmes/duna-parte-dois/"
        val action = PlaybackResolver(StubContentRepository(url)).websiteAction("filmes/duna-parte-dois/", "Duna: Parte Dois")

        assertTrue(action is PlaybackAction.OpenSourcePage)
        action as PlaybackAction.OpenSourcePage
        assertEquals(url, action.pageUri)
        assertEquals("Duna: Parte Dois", action.title)
    }

    @Test
    fun nonHttpsWatchPageIsUnavailable() {
        val action = PlaybackResolver(StubContentRepository("http://www.pobreflix.here/filmes/x/"))
            .websiteAction("filmes/x/", "Filme X")

        assertTrue(action is PlaybackAction.Unavailable)
        assertTrue((action as PlaybackAction.Unavailable).reason.contains("HTTPS"))
    }

    @Test
    fun missingWatchPageIsUnavailable() {
        val action = PlaybackResolver(StubContentRepository(null)).websiteAction("filmes/x/", "Filme X")
        assertTrue(action is PlaybackAction.Unavailable)
        assertTrue((action as PlaybackAction.Unavailable).reason.isNotBlank())
    }

    @Test
    fun defaultSourceCapabilitiesKeepNativePlaybackOff() {
        assertFalse(MULTIFLIX_CAPABILITIES.nativePlayback)
        assertTrue(MULTIFLIX_CAPABILITIES.websitePlayback)
        assertFalse(MULTIFLIX_CAPABILITIES.episodeDescriptions)
        assertTrue(MULTIFLIX_CAPABILITIES.catalogue)
        assertTrue(MULTIFLIX_CAPABILITIES.search)
    }
}
