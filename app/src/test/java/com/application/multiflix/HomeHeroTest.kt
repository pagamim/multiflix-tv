package com.application.multiflix

import com.application.multiflix.domain.model.HomeData
import com.application.multiflix.domain.model.HomeRow
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.ui.home.buildHero
import com.application.multiflix.ui.home.heroPrimaryOpensDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeHeroTest {

    private fun item(
        id: String,
        type: MediaType,
        badge: String? = null,
        rating: Double? = null
    ) = MediaItem(id = id, title = id, type = type, badge = badge, rating = rating)

    @Test
    fun heroPrefersNewSeriesAndMovies() {
        val popular = item("popular-movie", MediaType.MOVIE, rating = 9.5)
        val newMovie = item("new-movie", MediaType.MOVIE, badge = "Novo", rating = 6.0)
        val oldSeries = item("old-series", MediaType.SERIES, rating = 9.9)
        val newSeries = item("new-series", MediaType.SERIES, badge = "Novo", rating = 7.0)
        val data = HomeData(
            featured = listOf(item("featured", MediaType.MOVIE)),
            rows = listOf(
                HomeRow("popular", "Mais assistidos", listOf(popular, oldSeries, newSeries, newMovie)),
                HomeRow("other", "Ação", listOf(item("other-series", MediaType.SERIES)))
            )
        )
        val hero = buildHero(data)
        assertEquals("new-series", hero.first().id)
        assertTrue(hero.take(4).any { it.id == "new-series" })
        assertTrue(hero.any { it.id == "new-movie" })
    }

    @Test
    fun heroFallsBackToPopularWhenThereAreNoNewTitles() {
        val first = item("first", MediaType.SERIES, rating = 7.0)
        val second = item("second", MediaType.SERIES, rating = 8.5)
        val third = item("third", MediaType.SERIES, rating = 6.0)
        val movieA = item("movie-a", MediaType.MOVIE, rating = 5.0)
        val movieB = item("movie-b", MediaType.MOVIE, rating = 9.0)
        val data = HomeData(
            rows = listOf(
                HomeRow("top", "Top 10", listOf(first, movieA, second, movieB)),
                HomeRow("rest", "Outros", listOf(third))
            )
        )
        val hero = buildHero(data)
        assertEquals(
            listOf("first", "second", "third", "movie-a", "movie-b"),
            hero.map { it.id }
        )
    }

    @Test
    fun heroSkipsLatestEpisodeCards() {
        val series = item("series/amor-sob-contrato/", MediaType.SERIES, badge = "Novo")
        val episode = MediaItem(
            id = "episodios/amor-sob-contrato-t1-e1/",
            title = "Amor Sob Contrato",
            type = MediaType.SERIES,
            badge = "Novo",
            episodeLabel = "Episódio 1"
        )
        val data = HomeData(
            rows = listOf(
                HomeRow("source:ultimos-episodios", "Últimos episódios", listOf(episode)),
                HomeRow("source:series-online", "Séries Online", listOf(series))
            )
        )
        assertEquals(listOf(series), buildHero(data))
    }

    @Test
    fun heroSeriesOpensEpisodeMenuWhileMoviesPlayDirectly() {
        assertTrue(heroPrimaryOpensDetails(item("series", MediaType.SERIES)))
        assertFalse(heroPrimaryOpensDetails(item("movie", MediaType.MOVIE)))
    }

    @Test
    fun heroFallsBackToSourceHighlightsWhenThereAreNoRows() {
        val featured = item("featured", MediaType.MOVIE)
        assertEquals(listOf(featured), buildHero(HomeData(featured = listOf(featured))))
        assertEquals(emptyList<MediaItem>(), buildHero(null))
    }
}
