package com.application.multiflix

import com.application.multiflix.data.platform.PlatformCatalog
import com.application.multiflix.data.platform.PlatformCatalogFilter
import com.application.multiflix.data.platform.PlatformItem
import com.application.multiflix.data.platform.PlatformService
import com.application.multiflix.data.platform.PlatformTitleMatcher
import com.application.multiflix.domain.model.Collection
import com.application.multiflix.domain.model.Episode
import com.application.multiflix.domain.model.Genre
import com.application.multiflix.domain.model.HomeData
import com.application.multiflix.domain.model.HomeRow
import com.application.multiflix.domain.model.MediaDetails
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.domain.model.PagedResult
import com.application.multiflix.domain.model.PlaybackAction
import com.application.multiflix.domain.model.Season
import com.application.multiflix.domain.repository.ContentRepository
import com.application.multiflix.playback.PlaybackResolver
import com.application.multiflix.playback.UpNextResolver
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceFilterAndAutoplayTest {

    // ---------------------------------------------------------------------------------------
    // Service catalog: normalization, text filter and type filter
    // ---------------------------------------------------------------------------------------

    private fun item(
        service: PlatformService,
        path: String,
        title: String,
        type: MediaType = if (path.startsWith("serie/")) MediaType.SERIES else MediaType.MOVIE
    ) = PlatformItem(
        service = service,
        path = path,
        title = title,
        year = 2026,
        posterUrl = "https://image.tmdb.org/t/p/w342/x.jpg",
        type = type
    )

    private val catalog = PlatformCatalog(
        generatedAt = "2026-12-25T13:40:00Z",
        itemsByService = mapOf(
            PlatformService.NETFLIX to listOf(
                item(PlatformService.NETFLIX, "filme/dando-o-troco", "Dando o Troco"),
                item(PlatformService.NETFLIX, "serie/alem-da-sociedade", "Além da Sociedade"),
                item(PlatformService.NETFLIX, "filme/uma-pitada-de-acucar", "Uma Pitada de Açúcar")
            ),
            PlatformService.DISNEY_PLUS to listOf(
                item(PlatformService.DISNEY_PLUS, "serie/sou-luna", "Sou Luna: De Volta à Pista")
            )
        )
    )

    @Test
    fun normalizeRemovesAccentsCaseAndPunctuation() {
        assertEquals("uma pitada de acucar", PlatformCatalogFilter.normalize("  Uma Pitada de AÇÚCAR! "))
        assertEquals("sou luna de volta a pista", PlatformCatalogFilter.normalize("Sou Luna: De Volta à Pista"))
    }

    @Test
    fun filterKeepsOnlyTheChosenService() {
        val netflix = PlatformCatalogFilter.filter(catalog, PlatformService.NETFLIX, "", null)
        assertEquals(3, netflix.size)
        assertTrue(netflix.all { it.service == PlatformService.NETFLIX })
        assertTrue(netflix.none { it.title.contains("Sou Luna") })

        val disney = PlatformCatalogFilter.filter(catalog, PlatformService.DISNEY_PLUS, "", null)
        assertEquals(listOf("Sou Luna: De Volta à Pista"), disney.map { it.title })
    }

    @Test
    fun filterMatchesWordsWithoutAccentsAndByType() {
        val movies = PlatformCatalogFilter.filter(catalog, PlatformService.NETFLIX, "", MediaType.MOVIE)
        assertEquals(listOf("Dando o Troco", "Uma Pitada de Açúcar"), movies.map { it.title })

        val series = PlatformCatalogFilter.filter(catalog, PlatformService.NETFLIX, "sociedade", MediaType.SERIES)
        assertEquals(listOf("Além da Sociedade"), series.map { it.title })

        val sugar = PlatformCatalogFilter.filter(catalog, PlatformService.NETFLIX, "acucar", null)
        assertEquals(listOf("Uma Pitada de Açúcar"), sugar.map { it.title })

        // All words are required.
        assertTrue(PlatformCatalogFilter.filter(catalog, PlatformService.NETFLIX, "pitada troco", null).isEmpty())
    }

    @Test
    fun platformItemIdsNeverCollideWithActiveSourceIds() {
        val first = item(PlatformService.NETFLIX, "filme/dando-o-troco", "Dando o Troco")
        assertEquals("platform:netflix:filme/dando-o-troco", first.id)
        assertEquals("Dando o Troco", first.toMediaItem().title)
        assertEquals(MediaType.MOVIE, first.toMediaItem().type)
    }

    // ---------------------------------------------------------------------------------------
    // Title matching between the service catalog and the active source
    // ---------------------------------------------------------------------------------------

    private fun media(id: String, title: String, type: MediaType) = MediaItem(id = id, title = title, type = type)

    @Test
    fun titleMatcherAcceptsYearSuffixAndPunctuationDifferences() {
        val results = listOf(
            media("filmes/lamb/", "Lamb (2021)", MediaType.MOVIE),
            media("series/wondla/", "WondLa – A Trilogia", MediaType.SERIES),
            media("series/widow/", "O Segredo de Widow’s Bay", MediaType.SERIES)
        )
        assertEquals("filmes/lamb/", PlatformTitleMatcher.pick("Lamb", MediaType.MOVIE, results)?.id)
        assertEquals("series/wondla/", PlatformTitleMatcher.pick("WondLa - A Trilogia", MediaType.SERIES, results)?.id)
        assertEquals("series/widow/", PlatformTitleMatcher.pick("O Segredo de Widow's Bay", MediaType.SERIES, results)?.id)
    }

    @Test
    fun titleMatcherPrefersTheSameTypeAndFallsBackToAnotherType() {
        val results = listOf(
            media("series/blink/", "Blink", MediaType.SERIES),
            media("filmes/blink/", "Blink", MediaType.MOVIE)
        )
        assertEquals("filmes/blink/", PlatformTitleMatcher.pick("Blink", MediaType.MOVIE, results)?.id)
        assertEquals("series/blink/", PlatformTitleMatcher.pick("Blink", MediaType.SERIES, results)?.id)

        val onlySeries = listOf(media("series/blink/", "Blink (2024)", MediaType.SERIES))
        assertEquals("series/blink/", PlatformTitleMatcher.pick("Blink", MediaType.MOVIE, onlySeries)?.id)
    }

    @Test
    fun titleMatcherAcceptsDistinctiveSuffixButNotShortFuzzyTitles() {
        val suffixed = listOf(media("series/westies/", "Os Westies: Donos do Oeste", MediaType.SERIES))
        assertEquals("series/westies/", PlatformTitleMatcher.pick("Donos do Oeste", MediaType.SERIES, suffixed)?.id)

        val shortQuery = listOf(media("filmes/vila/", "Moradores da Vila", MediaType.MOVIE))
        assertNull(PlatformTitleMatcher.pick("Vila", MediaType.MOVIE, shortQuery))

        val unrelated = listOf(media("filmes/outro/", "Outro Filme", MediaType.MOVIE))
        assertNull(PlatformTitleMatcher.pick("Duna", MediaType.MOVIE, unrelated))
    }

    // ---------------------------------------------------------------------------------------
    // Autoplay: next episode, last episode and "Mais assistidos" suggestion
    // ---------------------------------------------------------------------------------------

    private class FakeContentRepository(
        private val details: Map<String, MediaDetails> = emptyMap(),
        private val home: HomeData? = null
    ) : ContentRepository {
        private fun unused(): Nothing = error("Não usado neste teste")
        override suspend fun getHome(): HomeData = home ?: unused()
        override suspend fun peekHome(): HomeData? = home
        override suspend fun getMovies(page: Int): PagedResult<MediaItem> = unused()
        override suspend fun getSeries(page: Int): PagedResult<MediaItem> = unused()
        override suspend fun search(query: String): List<MediaItem> = unused()
        override suspend fun getGenres(): List<Genre> = unused()
        override suspend fun getCollections(): List<Collection> = unused()
        override suspend fun getCollection(id: String, page: Int): PagedResult<MediaItem> = unused()
        override suspend fun getCategory(slug: String, page: Int): PagedResult<MediaItem> = unused()
        override suspend fun getYear(year: Int, page: Int): PagedResult<MediaItem> = unused()
        override suspend fun getDetails(id: String): MediaDetails = details[id] ?: unused()
        override suspend fun getSeasons(id: String): List<Season> = unused()
        override suspend fun getEpisodes(id: String, seasonNumber: Int): List<Episode> = unused()
        override fun resolvePageUrl(id: String): String? = "https://www.pobreflix.here/$id"
    }

    private fun episode(seriesSlug: String, season: Int, number: Int) = Episode(
        id = "episodios/$seriesSlug-temporada-$season-episodio-$number/",
        seasonNumber = season,
        episodeNumber = number,
        title = "Episódio $number"
    )

    private fun seriesDetails(slug: String, title: String, seasons: List<Pair<Int, Int>>): MediaDetails {
        val item = MediaItem(id = "series/$slug/", title = title, type = MediaType.SERIES)
        return MediaDetails(
            item = item,
            seasons = seasons.map { (number, count) ->
                Season(
                    number = number,
                    title = "Temporada $number",
                    episodes = (1..count).map { ep -> episode(slug, number, ep) }
                )
            }
        )
    }

    @Test
    fun nextEpisodeIsTheFollowingEpisodeOfTheSeason() = runBlocking {
        val dexter = seriesDetails("dexter", "Dexter", listOf(1 to 2, 2 to 3))
        val home = HomeData(
            rows = listOf(
                HomeRow(
                    id = UpNextResolver.MOST_WATCHED_ROW_ID,
                    title = "Mais assistidos",
                    items = listOf(MediaItem(id = "filmes/outro/", title = "Outro", type = MediaType.MOVIE))
                )
            )
        )
        val repo = FakeContentRepository(details = mapOf("series/dexter/" to dexter), home = home)
        val resolver = UpNextResolver(repo, PlaybackResolver(repo))
        val current = PlaybackAction.OpenSourcePage(
            pageUri = "https://www.pobreflix.here/episodios/dexter-temporada-1-episodio-1/",
            title = "Dexter · T1 E1",
            itemId = "series/dexter/",
            mediaType = MediaType.SERIES,
            seasonNumber = 1,
            episodeNumber = 1
        )

        val next = resolver.resolve(current)
        requireNotNull(next)
        assertEquals("Próximo episódio", next.heading)
        assertEquals("Dexter · T1 E2", next.title)
        assertEquals("https://www.pobreflix.here/episodios/dexter-temporada-1-episodio-2/", next.action.pageUri)
        assertEquals("series/dexter/", next.action.itemId)
        assertEquals(MediaType.SERIES, next.action.mediaType)
        assertEquals(1, next.action.seasonNumber)
        assertEquals(2, next.action.episodeNumber)
    }

    @Test
    fun lastEpisodeOfSeasonGoesToFirstEpisodeOfNextSeason() = runBlocking {
        val dexter = seriesDetails("dexter", "Dexter", listOf(1 to 2, 2 to 2))
        val repo = FakeContentRepository(details = mapOf("series/dexter/" to dexter))
        val resolver = UpNextResolver(repo, PlaybackResolver(repo))
        val current = PlaybackAction.OpenSourcePage(
            pageUri = "https://www.pobreflix.here/episodios/dexter-temporada-1-episodio-2/",
            title = "Dexter · T1 E2",
            itemId = "series/dexter/",
            mediaType = MediaType.SERIES,
            seasonNumber = 1,
            episodeNumber = 2
        )

        val next = resolver.resolve(current)
        requireNotNull(next)
        assertEquals("Dexter · T2 E1", next.title)
        assertEquals(2, next.action.seasonNumber)
        assertEquals(1, next.action.episodeNumber)
        assertEquals("episodios/dexter-temporada-2-episodio-1/", next.action.pageUri.substringAfter("here/"))
    }

    @Test
    fun lastEpisodeOfSeriesSuggestsSeriesFromMostWatched() = runBlocking {
        val dexter = seriesDetails("dexter", "Dexter", listOf(1 to 1))
        val breakingBad = seriesDetails("breaking-bad", "Breaking Bad", listOf(1 to 3))
        val dexterItem = MediaItem(id = "series/dexter/", title = "Dexter", type = MediaType.SERIES)
        val movie = MediaItem(id = "filmes/duna/", title = "Duna", type = MediaType.MOVIE)
        val breakingItem = MediaItem(id = "series/breaking-bad/", title = "Breaking Bad", type = MediaType.SERIES)
        val home = HomeData(
            rows = listOf(
                HomeRow(
                    id = UpNextResolver.MOST_WATCHED_ROW_ID,
                    title = "Mais assistidos",
                    items = listOf(movie, dexterItem, breakingItem)
                )
            )
        )
        val repo = FakeContentRepository(
            details = mapOf("series/dexter/" to dexter, "series/breaking-bad/" to breakingBad),
            home = home
        )
        val resolver = UpNextResolver(repo, PlaybackResolver(repo))
        val current = PlaybackAction.OpenSourcePage(
            pageUri = "https://www.pobreflix.here/episodios/dexter-temporada-1-episodio-1/",
            title = "Dexter · T1 E1",
            itemId = "series/dexter/",
            mediaType = MediaType.SERIES,
            seasonNumber = 1,
            episodeNumber = 1
        )

        val next = resolver.resolve(current)
        requireNotNull(next)
        assertEquals(UpNextResolver.SUGGESTION_HEADING, next.heading)
        // Same type first (series, not the movie Duna), and never the finished title.
        assertEquals("Breaking Bad · T1 E1", next.title)
        assertEquals("series/breaking-bad/", next.action.itemId)
        assertEquals("episodios/breaking-bad-temporada-1-episodio-1/", next.action.pageUri.substringAfter("here/"))
        assertEquals(1, next.action.seasonNumber)
        assertEquals(1, next.action.episodeNumber)
    }

    @Test
    fun finishedMovieSuggestsMovieFromMostWatched() = runBlocking {
        val movieItem = MediaItem(id = "filmes/duna/", title = "Duna", type = MediaType.MOVIE)
        val seriesItem = MediaItem(id = "series/dexter/", title = "Dexter", type = MediaType.SERIES)
        val otherMovie = MediaItem(id = "filmes/dando-o-troco/", title = "Dando o Troco", type = MediaType.MOVIE)
        val home = HomeData(
            rows = listOf(
                HomeRow(
                    id = UpNextResolver.MOST_WATCHED_ROW_ID,
                    title = "Mais assistidos",
                    items = listOf(seriesItem, movieItem, otherMovie)
                )
            )
        )
        val repo = FakeContentRepository(home = home)
        val resolver = UpNextResolver(repo, PlaybackResolver(repo))
        val current = PlaybackAction.OpenSourcePage(
            pageUri = "https://www.pobreflix.here/filmes/duna/",
            title = "Duna",
            itemId = "filmes/duna/",
            mediaType = MediaType.MOVIE
        )

        val next = resolver.resolve(current)
        requireNotNull(next)
        assertEquals(UpNextResolver.SUGGESTION_HEADING, next.heading)
        assertEquals("Dando o Troco", next.title)
        assertEquals("filmes/dando-o-troco/", next.action.itemId)
        assertEquals(MediaType.MOVIE, next.action.mediaType)
        assertEquals("https://www.pobreflix.here/filmes/dando-o-troco/", next.action.pageUri)
        assertNull(next.action.seasonNumber)
    }

    @Test
    fun noHomeRowOrUnknownItemGivesNoAutoplayOffer() = runBlocking {
        val repo = FakeContentRepository(home = HomeData(rows = emptyList()))
        val resolver = UpNextResolver(repo, PlaybackResolver(repo))
        val noMetadata = PlaybackAction.OpenSourcePage(
            pageUri = "https://www.pobreflix.here/filmes/duna/",
            title = "Duna"
        )
        assertNull(resolver.resolve(noMetadata))

        val movie = PlaybackAction.OpenSourcePage(
            pageUri = "https://www.pobreflix.here/filmes/duna/",
            title = "Duna",
            itemId = "filmes/duna/",
            mediaType = MediaType.MOVIE
        )
        assertNull(resolver.resolve(movie))
    }

    @Test
    fun websiteActionKeepsAutoplayMetadata() {
        val repo = FakeContentRepository()
        val action = PlaybackResolver(repo).websiteAction(
            canonicalId = "episodios/dexter-temporada-2-episodio-3/",
            title = "Dexter · T2 E3",
            itemId = "series/dexter/",
            mediaType = MediaType.SERIES,
            seasonNumber = 2,
            episodeNumber = 3
        ) as PlaybackAction.OpenSourcePage
        assertEquals("series/dexter/", action.itemId)
        assertEquals(MediaType.SERIES, action.mediaType)
        assertEquals(2, action.seasonNumber)
        assertEquals(3, action.episodeNumber)
    }
}
