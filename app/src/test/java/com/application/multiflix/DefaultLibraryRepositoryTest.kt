package com.application.multiflix

import com.application.multiflix.core.database.RecentDao
import com.application.multiflix.core.database.RecentEntity
import com.application.multiflix.core.database.WatchlistDao
import com.application.multiflix.core.database.WatchlistEntity
import com.application.multiflix.data.repository.DefaultLibraryRepository
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.domain.model.RecentEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultLibraryRepositoryTest {
    private class FakeWatchlistDao : WatchlistDao {
        val rows = MutableStateFlow<List<WatchlistEntity>>(emptyList())
        override fun observeAll(): Flow<List<WatchlistEntity>> =
            rows.map { list -> list.sortedByDescending { it.addedAt } }

        override fun observeIds(): Flow<List<String>> = rows.map { list -> list.map { it.id } }

        override suspend fun exists(id: String): Boolean = rows.value.any { it.id == id }

        override suspend fun upsert(entity: WatchlistEntity) {
            rows.value = rows.value.filterNot { it.id == entity.id } + entity
        }

        override suspend fun deleteById(id: String) {
            rows.value = rows.value.filterNot { it.id == id }
        }
    }

    private class FakeRecentDao : RecentDao {
        val rows = MutableStateFlow<List<RecentEntity>>(emptyList())
        override fun observeRecent(): Flow<List<RecentEntity>> =
            rows.map { list -> list.sortedByDescending { it.lastOpenedAt }.take(20) }

        override suspend fun getById(id: String): RecentEntity? = rows.value.firstOrNull { it.id == id }

        override suspend fun upsert(entity: RecentEntity) {
            rows.value = rows.value.filterNot { it.id == entity.id } + entity
        }

        override suspend fun trim() {
            rows.value = rows.value.sortedByDescending { it.lastOpenedAt }.take(20)
        }
    }

    private fun movie(id: String, title: String = id) = MediaItem(
        id = id,
        title = title,
        type = MediaType.MOVIE,
        url = "https://example.com/$id"
    )

    private fun series(id: String, title: String = "Série $id") = MediaItem(
        id = id,
        title = title,
        type = MediaType.SERIES,
        url = "https://example.com/$id"
    )

    @Test
    fun toggleAddsRemovesAndKeepsNewestFirst() = runTest {
        var now = 100L
        val watchlist = FakeWatchlistDao()
        val recent = FakeRecentDao()
        val repo = DefaultLibraryRepository(watchlist, recent, clock = { now }, ioDispatcher = UnconfinedTestDispatcher(testScheduler))

        val first = movie("filmes/a/", "A")
        val second = movie("filmes/b/", "B")

        assertTrue(repo.toggleWatchlist(first))
        assertEquals(listOf(first), repo.observeWatchlist().first())
        assertEquals(setOf("filmes/a/"), repo.observeWatchlistIds().first())

        now = 200L
        assertTrue(repo.toggleWatchlist(second))
        assertEquals(listOf(second, first), repo.observeWatchlist().first())
        assertEquals(setOf("filmes/a/", "filmes/b/"), repo.observeWatchlistIds().first())

        assertFalse(repo.toggleWatchlist(first))
        assertEquals(listOf(second), repo.observeWatchlist().first())

        repo.removeFromWatchlist("filmes/b/")
        assertTrue(repo.observeWatchlist().first().isEmpty())
        assertTrue(repo.observeWatchlistIds().first().isEmpty())
    }

    @Test
    fun recordOpenedKeepsEpisodeInfoAndLimitsRecentToTwenty() = runTest {
        var now = 100L
        val repo = DefaultLibraryRepository(FakeWatchlistDao(), FakeRecentDao(), clock = { now }, ioDispatcher = UnconfinedTestDispatcher(testScheduler))
        val show = series("series/hp/")

        repo.recordOpened(show, season = 1, episode = 2)
        var recent = repo.observeRecent().first()
        assertEquals(1, recent.size)
        assertEquals(show.id, recent.single().item.id)
        assertEquals(1, recent.single().season)
        assertEquals(2, recent.single().episode)
        assertEquals("T1 E2", recent.single().episodeLabel())
        assertEquals(100L, recent.single().lastOpenedAt)

        // Reopening the series page without a specific episode keeps the last episode.
        now = 200L
        repo.recordOpened(show)
        recent = repo.observeRecent().first()
        assertEquals(1, recent.single().season)
        assertEquals(2, recent.single().episode)
        assertEquals(200L, recent.single().lastOpenedAt)

        // A different episode replaces the stored labels.
        now = 300L
        repo.recordOpened(show, season = 2, episode = 3)
        recent = repo.observeRecent().first()
        assertEquals(2, recent.single().season)
        assertEquals(3, recent.single().episode)
        assertEquals("T2 E3", recent.single().episodeLabel())

        for (index in 0 until 25) {
            now += 10
            repo.recordOpened(movie("filmes/f$index/", "Filme $index"))
        }
        recent = repo.observeRecent().first()
        assertEquals(20, recent.size)
        assertEquals("filmes/f24/", recent.first().item.id)
        assertEquals("filmes/f5/", recent.last().item.id)
        assertFalse(recent.any { it.item.id == show.id })
        assertFalse(recent.any { it.item.id == "filmes/f4/" })
    }

    @Test
    fun observeRecentShowsSeriesOnceWithoutEpisodeDuplicates() = runTest {
        var now = 100L
        val repo = DefaultLibraryRepository(FakeWatchlistDao(), FakeRecentDao(), clock = { now }, ioDispatcher = UnconfinedTestDispatcher(testScheduler))
        val dexter = series("series/dexter/", "Dexter")
        val dexterEpisode = series("series/dexter-t1e9/", "Dexter · T1 E9")
        val movie = movie("filmes/duna/", "Duna")
        repo.recordOpened(dexter)
        now = 200L
        repo.recordOpened(dexterEpisode, season = 1, episode = 9)
        now = 300L
        repo.recordOpened(movie)

        val entries = repo.observeRecent().first()
        assertEquals(listOf("filmes/duna/", "series/dexter/"), entries.map { it.item.id })
        assertEquals("Dexter", entries.last().item.title)
        assertEquals(1, entries.count { it.item.type == MediaType.SERIES })
    }

    @Test
    fun recentEntriesSurviveTitleUpdatesAndEpisodeLabelIsOptional() = runTest {
        var now = 50L
        val repo = DefaultLibraryRepository(FakeWatchlistDao(), FakeRecentDao(), clock = { now }, ioDispatcher = UnconfinedTestDispatcher(testScheduler))
        val original = movie("filmes/duna/", "Duna")
        repo.recordOpened(original)
        now = 60L
        repo.recordOpened(movie("filmes/duna/", "Duna: Parte Dois"))

        val recent = repo.observeRecent().first()
        assertEquals(1, recent.size)
        assertEquals("Duna: Parte Dois", recent.single().item.title)
        assertEquals("filmes/duna/", recent.single().item.id)
        assertNull(recent.single().episodeLabel())
        assertNull(RecentEntry(original, 1L, season = 1, episode = null).episodeLabel())
        assertNull(RecentEntry(original, 1L, season = null, episode = 2).episodeLabel())
    }
}
