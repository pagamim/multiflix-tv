package com.application.multiflix

import com.application.multiflix.domain.model.HomeRowIds
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.ui.HomeRowTarget
import com.application.multiflix.ui.NavTab
import com.application.multiflix.ui.catalog.CatalogSort
import com.application.multiflix.ui.homeRowTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeRowTargetTest {
    @Test
    fun mapsConfiguredOnlineRowsToDefaultCatalog() {
        val movies = homeRowTarget(HomeRowIds.MOVIES, "Filmes Online")
        assertEquals(HomeRowTarget(NavTab.MOVIES, MediaType.MOVIE, CatalogSort.RECENT), movies)
        val series = homeRowTarget(HomeRowIds.SERIES, "Séries Online")
        assertEquals(HomeRowTarget(NavTab.SERIES, MediaType.SERIES, CatalogSort.RECENT), series)
    }

    @Test
    fun mapsPortuguesePopularMostWatchedUpdatedAndRatedRows() {
        assertEquals(
            HomeRowTarget(NavTab.MOVIES, MediaType.MOVIE, CatalogSort.POPULAR),
            homeRowTarget("source:filmes-populares", "Filmes Populares")
        )
        assertEquals(
            HomeRowTarget(NavTab.SERIES, MediaType.SERIES, CatalogSort.POPULAR),
            homeRowTarget("source:series-populares", "Séries populares")
        )
        assertEquals(
            HomeRowTarget(NavTab.MOVIES, MediaType.MOVIE, CatalogSort.MOST_WATCHED),
            homeRowTarget("source:filmes-mais-vistos", "Filmes mais vistos")
        )
        assertEquals(
            HomeRowTarget(NavTab.SERIES, MediaType.SERIES, CatalogSort.MOST_WATCHED),
            homeRowTarget("source:series-mais-vistas", "Séries mais vistas")
        )
        assertEquals(
            HomeRowTarget(NavTab.MOVIES, MediaType.MOVIE, CatalogSort.UPDATED),
            homeRowTarget("source:filmes-recentemente-atualizados", "Filmes recentemente atualizados")
        )
        assertEquals(
            HomeRowTarget(NavTab.SERIES, MediaType.SERIES, CatalogSort.UPDATED),
            homeRowTarget("source:series-recentemente-atualizadas", "Séries recentemente atualizadas")
        )
        assertEquals(
            HomeRowTarget(NavTab.MOVIES, MediaType.MOVIE, CatalogSort.RATING),
            homeRowTarget("source:filmes-mais-bem-avaliados", "Filmes mais bem avaliados")
        )
        assertEquals(
            HomeRowTarget(NavTab.SERIES, MediaType.SERIES, CatalogSort.RATING),
            homeRowTarget("source:series-mais-bem-avaliadas", "Séries mais bem avaliadas")
        )
    }

    @Test
    fun mapsEnglishRowTitles() {
        assertEquals(
            HomeRowTarget(NavTab.MOVIES, MediaType.MOVIE, CatalogSort.POPULAR),
            homeRowTarget("source:popular-movies", "Popular movies")
        )
        assertEquals(
            HomeRowTarget(NavTab.SERIES, MediaType.SERIES, CatalogSort.MOST_WATCHED),
            homeRowTarget("source:most-watched-series", "Most watched series")
        )
        assertEquals(
            HomeRowTarget(NavTab.MOVIES, MediaType.MOVIE, CatalogSort.UPDATED),
            homeRowTarget("source:recently-updated-movies", "Recently updated movies")
        )
        assertEquals(
            HomeRowTarget(NavTab.SERIES, MediaType.SERIES, CatalogSort.RATING),
            homeRowTarget("source:top-rated-series", "Top rated series")
        )
    }

    @Test
    fun mixedAndUnknownRowsHaveNoTarget() {
        assertNull(homeRowTarget("source:mais-assistidos", "Mais assistidos"))
        assertNull(homeRowTarget("source:ultimos-episodios", "Últimos episódios"))
        assertNull(homeRowTarget("source:filmes", "Filmes"))
        assertNull(homeRowTarget("source:filmes-e-series", "Filmes e séries populares"))
        assertNull(homeRowTarget(HomeRowIds.category("acao"), "Ação"))
        assertNull(homeRowTarget("source:destaques", "Destaques"))
    }
}
