package com.application.multiflix

import com.application.multiflix.i18n.AppLanguage
import com.application.multiflix.i18n.AppStrings
import com.application.multiflix.domain.model.HomeData
import com.application.multiflix.domain.model.HomeRow
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.ui.catalog.CatalogSort
import com.application.multiflix.ui.catalog.CatalogSortSignals
import com.application.multiflix.ui.catalog.catalogSortSignalsFromHome
import com.application.multiflix.ui.catalog.needsHomeSignals
import com.application.multiflix.ui.catalog.sortCatalogItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogSortingTest {
    private fun item(
        id: String,
        type: MediaType = MediaType.MOVIE,
        rating: Double? = null,
        year: Int? = null,
        releaseDate: String? = null,
        badge: String? = null
    ) = MediaItem(
        id = id,
        title = id,
        type = type,
        rating = rating,
        year = year,
        releaseDate = releaseDate,
        badge = badge
    )

    private fun home(): HomeData = HomeData(
        rows = listOf(
            HomeRow("source:filmes-populares", "Filmes Populares", listOf(item("c"), item("a"))),
            HomeRow(
                "source:mais-assistidos",
                "Mais assistidos",
                listOf(item("a"), item("sx", type = MediaType.SERIES), item("b"))
            )
        )
    )

    @Test
    fun buildsPopularAndMostWatchedRanksForContentType() {
        val signals = catalogSortSignalsFromHome(home(), MediaType.MOVIE)
        assertEquals(mapOf("a" to 0, "b" to 1), signals.mostWatched)
        assertEquals(mapOf("c" to 0, "a" to 1, "b" to 2), signals.popular)
    }

    @Test
    fun mostWatchedFollowsSourceRankThenPopularity() {
        val signals = catalogSortSignalsFromHome(home(), MediaType.MOVIE)
        val items = listOf(item("d", rating = 9.0), item("b"), item("c"), item("a"))
        assertEquals(listOf("a", "b", "c", "d"), sortCatalogItems(items, CatalogSort.MOST_WATCHED, signals).map { it.id })
    }

    @Test
    fun popularFollowsSourceRowsThenRatingFallback() {
        val signals = catalogSortSignalsFromHome(home(), MediaType.MOVIE)
        val items = listOf(item("d", rating = 9.0), item("b"), item("a"), item("c"))
        assertEquals(listOf("c", "a", "b", "d"), sortCatalogItems(items, CatalogSort.POPULAR, signals).map { it.id })
        val withoutSignals = sortCatalogItems(items, CatalogSort.POPULAR, CatalogSortSignals())
        assertEquals(listOf("d", "b", "a", "c"), withoutSignals.map { it.id })
    }

    @Test
    fun updatedPutsNewBadgeFirstThenReleaseDate() {
        val items = listOf(
            item("old", releaseDate = "2024-01-01", year = 2024),
            item("newest", releaseDate = "2026-12-26", year = 2026),
            item("badge", releaseDate = "2025-05-05", year = 2025, badge = "Novo"),
            item("nodate", year = 2020)
        )
        assertEquals(
            listOf("badge", "newest", "old", "nodate"),
            sortCatalogItems(items, CatalogSort.UPDATED).map { it.id }
        )
    }

    @Test
    fun recentKeepsSourceOrderAndExistingSortsWork() {
        val items = listOf(
            item("b", rating = 5.0, year = 2020),
            item("a", rating = 8.0, year = 2019),
            item("c", rating = 8.0, year = 2024)
        )
        assertEquals(listOf("b", "a", "c"), sortCatalogItems(items, CatalogSort.RECENT).map { it.id })
        assertEquals(listOf("c", "a", "b"), sortCatalogItems(items, CatalogSort.RATING).map { it.id })
        assertEquals(listOf("c", "b", "a"), sortCatalogItems(items, CatalogSort.YEAR).map { it.id })
        assertEquals(listOf("a", "b", "c"), sortCatalogItems(items, CatalogSort.TITLE).map { it.id })
    }

    @Test
    fun sortIsReappliedWhenNewPageItemsAreMerged() {
        val signals = catalogSortSignalsFromHome(home(), MediaType.MOVIE)
        val firstPage = sortCatalogItems(listOf(item("b"), item("d", rating = 9.0)), CatalogSort.MOST_WATCHED, signals)
        val merged = sortCatalogItems(firstPage + listOf(item("a"), item("c")), CatalogSort.MOST_WATCHED, signals)
        assertEquals(listOf("a", "b", "c", "d"), merged.map { it.id })
    }

    @Test
    fun onlyPopularitySortsNeedHomeSignals() {
        assertTrue(CatalogSort.POPULAR.needsHomeSignals)
        assertTrue(CatalogSort.MOST_WATCHED.needsHomeSignals)
        assertFalse(CatalogSort.RECENT.needsHomeSignals)
        assertFalse(CatalogSort.UPDATED.needsHomeSignals)
        assertFalse(CatalogSort.RATING.needsHomeSignals)
    }

    @Test
    fun sortLabelsSwitchLanguage() {
        try {
            AppStrings.language = AppLanguage.PT
            assertEquals("Mais popular", CatalogSort.POPULAR.label)
            assertEquals("Mais visto", CatalogSort.MOST_WATCHED.label)
            assertEquals("Recentemente atualizado", CatalogSort.UPDATED.label)
            assertEquals("Recentes", CatalogSort.RECENT.label)
            AppStrings.language = AppLanguage.EN
            assertEquals("Most popular", CatalogSort.POPULAR.label)
            assertEquals("Most watched", CatalogSort.MOST_WATCHED.label)
            assertEquals("Recently updated", CatalogSort.UPDATED.label)
            assertEquals("Recent", CatalogSort.RECENT.label)
            AppStrings.language = AppLanguage.PT
            assertEquals("Mais popular", CatalogSort.POPULAR.label)
        } finally {
            AppStrings.language = AppLanguage.PT
        }
    }
}
