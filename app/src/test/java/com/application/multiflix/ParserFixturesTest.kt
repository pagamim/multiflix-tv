package com.application.multiflix

import com.application.multiflix.data.source.SourceParseException
import com.application.multiflix.data.source.SourceUrl
import com.application.multiflix.data.source.fallbackEpisodeCandidates
import com.application.multiflix.data.source.parsers.CatalogParser
import com.application.multiflix.data.source.parsers.CollectionsParser
import com.application.multiflix.data.source.parsers.DetailsParser
import com.application.multiflix.data.source.parsers.GenresParser
import com.application.multiflix.data.source.parsers.HomeParser
import com.application.multiflix.data.source.parsers.SearchParser
import com.application.multiflix.domain.model.HomeRowIds
import com.application.multiflix.domain.model.MediaType
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Parser tests run against real public HTML fixtures captured from the default source. */
class ParserFixturesTest {
    private val baseUrl = "https://www.pobreflix.here/".toHttpUrl()

    @Test
    fun homeParsesHeroAndExpectedRows() {
        val home = HomeParser.parse(baseUrl, TestFixtures.load("home.html"))

        assertTrue(home.featured.isNotEmpty())
        val firstHero = home.featured.first()
        assertTrue(firstHero.title.isNotBlank())
        assertTrue(firstHero.id.startsWith("filmes/") || firstHero.id.startsWith("series/"))
        assertNotNull(firstHero.backdropUrl)
        assertTrue(firstHero.backdropUrl!!.startsWith("https://"))

        val rowIds = home.rows.map { it.id }.toSet()
        assertTrue(rowIds.containsAll(setOf(HomeRowIds.FEATURED, HomeRowIds.MOVIES, HomeRowIds.SERIES)))

        val movies = home.rows.first { it.id == HomeRowIds.MOVIES }
        assertTrue(movies.items.isNotEmpty())
        assertTrue(movies.items.all { it.type == MediaType.MOVIE && it.id.startsWith("filmes/") })
        assertTrue(movies.items.all { it.url.startsWith("https://www.pobreflix.here/") })

        val series = home.rows.first { it.id == HomeRowIds.SERIES }
        assertTrue(series.items.isNotEmpty())
        assertTrue(series.items.all { it.type == MediaType.SERIES && it.id.startsWith("series/") })

        val totalItems = home.rows.sumOf { it.items.size }
        assertTrue("Expected a useful amount of home items, got $totalItems", totalItems >= 30)
        assertTrue(home.rows.flatMap { it.items }.all { it.id.isNotBlank() && !it.id.startsWith("http") })
    }

    @Test
    fun movieCatalogPagesParsePaginationAndCards() {
        val page1 = CatalogParser.parseListing(baseUrl, TestFixtures.load("movies_page1.html"), 1)
        val page2 = CatalogParser.parseListing(baseUrl, TestFixtures.load("movies_page2.html"), 2)

        assertTrue(page1.items.isNotEmpty())
        assertEquals(1, page1.page)
        assertEquals(642, page1.totalPages)
        assertTrue(page1.hasMore)
        assertTrue(page1.items.all { it.type == MediaType.MOVIE })
        assertTrue(page1.items.all { it.id.startsWith("filmes/") })
        assertEquals(page1.items.size, page1.items.map { it.id }.distinct().size)
        val first = page1.items.first()
        assertTrue(first.title.isNotBlank())
        assertNotNull(first.posterUrl)
        assertTrue(first.posterUrl!!.startsWith("https://"))

        assertTrue(page2.items.isNotEmpty())
        assertEquals(2, page2.page)
        assertEquals(642, page2.totalPages)
        assertTrue(page2.hasMore)
        assertTrue(page2.items.all { it.id.startsWith("filmes/") && it.type == MediaType.MOVIE })
    }

    @Test
    fun seriesCatalogParsesCards() {
        val page1 = CatalogParser.parseListing(baseUrl, TestFixtures.load("series_page1.html"), 1)

        assertTrue(page1.items.isNotEmpty())
        assertEquals(1, page1.page)
        assertEquals(290, page1.totalPages)
        assertTrue(page1.hasMore)
        assertTrue(page1.items.all { it.type == MediaType.SERIES })
        assertTrue(page1.items.all { it.id.startsWith("series/") })
    }

    @Test
    fun searchParsesDunaResults() {
        val results = SearchParser.parse(baseUrl, TestFixtures.load("search_duna.html"))

        assertTrue(results.isNotEmpty())
        assertTrue(results.any { it.title.contains("Duna", ignoreCase = true) })
        assertTrue(results.any { it.type == MediaType.MOVIE })
        assertTrue(results.all { it.id.startsWith("filmes/") || it.id.startsWith("series/") })
        assertEquals(results.size, results.map { it.id }.distinct().size)
        assertTrue(results.first().title.isNotBlank())
    }

    @Test
    fun genresAreReadFromPublicHomeLinks() {
        val genres = GenresParser.parse(baseUrl, TestFixtures.load("home.html"))

        assertTrue("Expected at least 20 genres, got ${genres.size}", genres.size >= 20)
        assertEquals(genres.size, genres.map { it.slug }.distinct().size)
        assertTrue(genres.all { SourceUrl.validSlug(it.slug) && it.name.isNotBlank() })
        val acao = genres.firstOrNull { it.slug == "acao" }
        assertNotNull(acao)
        assertTrue(acao!!.url.startsWith("https://www.pobreflix.here/categorias/acao/"))
    }

    @Test
    fun collectionsListParsesManyCards() {
        val collections = CollectionsParser.parseList(baseUrl, TestFixtures.load("collections.html"))

        assertTrue("Expected many public collections, got ${collections.size}", collections.size >= 50)
        assertTrue(collections.all { it.id.startsWith("colecao/") })
        assertTrue(collections.all { it.title.isNotBlank() })
        assertEquals(collections.size, collections.map { it.id }.distinct().size)
        assertNotNull(collections.first().posterUrl)
        assertTrue(collections.first().posterUrl!!.startsWith("https://"))
    }

    @Test
    fun collectionDetailParsesItsItems() {
        val result = CatalogParser.parseListing(baseUrl, TestFixtures.load("collection.html"), 1)

        assertTrue(result.items.isNotEmpty())
        assertTrue(result.items.all { it.id.startsWith("filmes/") || it.id.startsWith("series/") })
        assertTrue(result.items.all { it.title.isNotBlank() })
        assertEquals(result.items.size, result.items.map { it.id }.distinct().size)
    }

    @Test
    fun categoryAndYearListingsParse() {
        val category = CatalogParser.parseListing(baseUrl, TestFixtures.load("category_acao.html"), 1)
        assertTrue(category.items.isNotEmpty())
        assertEquals(1, category.page)
        assertEquals(79, category.totalPages)
        assertTrue(category.hasMore)
        assertTrue(category.items.all { it.id.startsWith("filmes/") || it.id.startsWith("series/") })

        val year = CatalogParser.parseListing(baseUrl, TestFixtures.load("year_2025.html"), 1)
        assertTrue(year.items.isNotEmpty())
        assertEquals(1, year.page)
        assertEquals(65, year.totalPages)
        assertTrue(year.hasMore)
        assertTrue(year.items.all { it.id.startsWith("filmes/") || it.id.startsWith("series/") })
    }

    @Test
    fun movieDetailsParseMetadataAndWatchPage() {
        val path = "filmes/duna-parte-dois/"
        val details = DetailsParser.parse(baseUrl, TestFixtures.load("movie_details.html"), path)
        val item = details.item

        assertTrue(item.title.contains("Duna", ignoreCase = true))
        assertEquals(MediaType.MOVIE, item.type)
        assertEquals(path, item.id)
        assertEquals("https://www.pobreflix.here/filmes/duna-parte-dois/", details.watchUrl)
        assertEquals(details.watchUrl, item.url)
        assertTrue(item.synopsis.orEmpty().isNotBlank())
        assertTrue(item.genres.isNotEmpty())
        assertNotNull(item.rating)
        assertTrue(item.rating!! in 0.0..10.0)
        assertTrue(item.posterUrl.orEmpty().startsWith("https://"))
        assertTrue(item.year != null)
        assertNotNull(item.durationMinutes)
        assertTrue(details.cast.isNotEmpty())
        assertTrue(details.seasons.isEmpty())
    }

    @Test
    fun seriesDetailsParseSeasonsAndEpisodesWithoutFakeSynopsis() {
        val path = "series/harry-potter/"
        val details = DetailsParser.parse(baseUrl, TestFixtures.load("series_details.html"), path)

        assertTrue(details.item.title.contains("Harry Potter", ignoreCase = true))
        assertEquals(MediaType.SERIES, details.item.type)
        assertEquals(path, details.item.id)
        assertTrue(details.seasons.isNotEmpty())
        assertEquals(details.seasons.map { it.number }.sorted(), details.seasons.map { it.number })

        val allEpisodes = details.seasons.flatMap { it.episodes }
        assertTrue(allEpisodes.isNotEmpty())
        assertTrue(allEpisodes.all { it.id.startsWith("episodios/") })
        assertTrue(allEpisodes.all { it.seasonNumber >= 1 && it.episodeNumber >= 1 })
        assertTrue(allEpisodes.all { it.description == null })
        assertTrue(allEpisodes.all { it.title.isNotBlank() })

        val first = details.seasons.first().episodes.first()
        assertEquals("episodios/harry-potter-temporada-1-episodio-1/", first.id)
        assertEquals(1, first.seasonNumber)
        assertEquals(1, first.episodeNumber)
        assertEquals("O Menino Que Sobreviveu", first.title)
        assertEquals("https://www.pobreflix.here/episodios/harry-potter-temporada-1-episodio-1/", first.url)
        assertFalse(first.thumbnailUrl.isNullOrBlank())
    }

    @Test
    fun canonicalIdsSurviveABaseUrlChange() {
        val oldHome = HomeParser.parse(baseUrl, TestFixtures.load("home.html"))
        val newBase = "https://novo-dominio.example/".toHttpUrl()
        val newHome = HomeParser.parse(newBase, TestFixtures.load("home.html"))

        val oldMovies = oldHome.rows.first { it.id == HomeRowIds.MOVIES }
        val newMovies = newHome.rows.first { it.id == HomeRowIds.MOVIES }
        assertEquals(oldMovies.items.map { it.id }, newMovies.items.map { it.id })
        assertTrue(newMovies.items.all { it.url.startsWith("https://novo-dominio.example/filmes/") })

        val oldDetails = DetailsParser.parse(baseUrl, TestFixtures.load("movie_details.html"), "filmes/duna-parte-dois/")
        val newDetails = DetailsParser.parse(newBase, TestFixtures.load("movie_details.html"), "filmes/duna-parte-dois/")
        assertEquals(oldDetails.item.id, newDetails.item.id)
        assertEquals("https://novo-dominio.example/filmes/duna-parte-dois/", newDetails.watchUrl)
    }

    @Test
    fun malformedPagesRaiseParseErrorsInsteadOfEmptyData() {
        assertThrows(SourceParseException::class.java) {
            HomeParser.parse(baseUrl, "<html><body><h1>Página sem formato</h1></body></html>")
        }
        assertThrows(SourceParseException::class.java) {
            DetailsParser.parse(baseUrl, "<html><body></body></html>", "filmes/x/")
        }
        assertThrows(SourceParseException::class.java) {
            CatalogParser.parseListing(baseUrl, "<html><body><p>nada</p></body></html>", 1)
        }
        val genresError = assertThrows(SourceParseException::class.java) {
            GenresParser.parse(baseUrl, "<html><body><p>nada</p></body></html>")
        }
        assertTrue(genresError.message.orEmpty().isNotBlank())
    }

    @Test
    fun parseSeasonsOnlyRecoversSeasonsFromEpisodePage() {
        val seasons = DetailsParser.parseSeasonsOnly(baseUrl, TestFixtures.load("episode.html"))
        assertTrue(seasons.isNotEmpty())
        assertTrue(seasons.all { it.episodes.isNotEmpty() })
        assertTrue(seasons.flatMap { it.episodes }.any { it.id.startsWith("episodios/") })
    }

    @Test
    fun fallbackEpisodeCandidatesUseSeriesSlugAndOptionalYearlessSlug() {
        assertEquals(
            listOf("episodios/turbilhao-temporada-1-episodio-1/"),
            fallbackEpisodeCandidates("series/turbilhao/")
        )
        assertEquals(
            listOf(
                "episodios/foo-2024-temporada-1-episodio-1/",
                "episodios/foo-temporada-1-episodio-1/"
            ),
            fallbackEpisodeCandidates("series/foo-2024/")
        )
        assertTrue(fallbackEpisodeCandidates("filmes/x/").isEmpty())
    }

    @Test
    fun unknownPathsAreNotParsedAsCanonicalIds() {
        assertNull(SourceUrl.canonicalPath(baseUrl, "wp-json/wp/v2/posts"))
        assertNull(SourceUrl.canonicalPath(baseUrl, "https://www.pobreflix.here/?rest_route=/wp/v2/posts"))
        assertNull(SourceUrl.canonicalPath(baseUrl, "https://www.pobreflix.here/privado/pagina/"))
    }
}
