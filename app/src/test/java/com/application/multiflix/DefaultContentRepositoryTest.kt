package com.application.multiflix

import com.application.multiflix.core.database.CatalogCacheDao
import com.application.multiflix.core.database.CatalogCacheEntity
import com.application.multiflix.data.repository.DefaultContentRepository
import com.application.multiflix.data.source.ContentSource
import com.application.multiflix.domain.model.Collection
import com.application.multiflix.domain.model.Episode
import com.application.multiflix.domain.model.Genre
import com.application.multiflix.domain.model.HomeData
import com.application.multiflix.domain.model.MediaDetails
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.domain.model.MULTIFLIX_CAPABILITIES
import com.application.multiflix.domain.model.PagedResult
import com.application.multiflix.domain.model.RemoteConfigState
import com.application.multiflix.domain.model.Season
import com.application.multiflix.domain.model.SourceBundle
import com.application.multiflix.domain.model.SourceConfig
import com.application.multiflix.domain.model.SourceHealth
import com.application.multiflix.domain.model.defaultSourceBundle
import com.application.multiflix.domain.repository.SourceRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class DefaultContentRepositoryTest {
    private class FakeContentSource(private val baseUrl: String) : ContentSource {
        override val capabilities = MULTIFLIX_CAPABILITIES
        var fail = false
        var calls = 0

        fun item() = MediaItem(
            id = "filmes/x/",
            title = "Filme X",
            type = MediaType.MOVIE,
            url = "${baseUrl}filmes/x/",
            posterUrl = "https://img.example/x.jpg"
        )

        override suspend fun getMovies(page: Int): PagedResult<MediaItem> {
            calls++
            if (fail) throw IOException("offline simulado")
            return PagedResult(items = listOf(item()), page = page, hasMore = false)
        }

        override suspend fun getHome(): HomeData {
            calls++
            if (fail) throw IOException("offline simulado")
            return HomeData(featured = listOf(item()), rows = emptyList())
        }

        private fun unused(): Nothing = error("Não usado neste teste")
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
        override suspend fun checkHealth(): SourceHealth = unused()
        override fun resolvePageUrl(id: String): String? = null
    }

    private class InMemoryCacheDao : CatalogCacheDao {
        val entries = mutableMapOf<String, CatalogCacheEntity>()
        override suspend fun get(key: String): CatalogCacheEntity? = entries[key]
        override suspend fun put(entity: CatalogCacheEntity) {
            entries[entity.cacheKey] = entity
        }

        override suspend fun deleteOlderThan(cutoff: Long) {
            entries.values.removeAll { it.cachedAt < cutoff }
        }
    }

    private class FakeSourceRepository(initial: SourceConfig) : SourceRepository {
        var profile: SourceConfig = initial
        var successes = 0
        var failures = 0
        var lastFailureMessage: String? = null

        override val bundle: StateFlow<SourceBundle> = MutableStateFlow(
            defaultSourceBundle().copy(activeSource = initial.id, sources = listOf(initial))
        )
        override val healthByUrl: StateFlow<Map<String, SourceHealth>> = MutableStateFlow(emptyMap())
        override val remoteState: StateFlow<RemoteConfigState> = MutableStateFlow(RemoteConfigState())
        override val hasPrevious: StateFlow<Boolean> = MutableStateFlow(false)

        override fun activeProfile(): SourceConfig? = profile
        override suspend fun recordConnectionSuccess(profileId: String, url: String) {
            successes++
        }

        override suspend fun autoMigrateBaseUrl(profileId: String, newBaseUrl: String) {
            if (profile.id == profileId) profile = profile.copy(baseUrl = newBaseUrl)
        }

        override suspend fun recordConnectionFailure(profileId: String, url: String, message: String) {
            failures++
            lastFailureMessage = message
        }

        private fun unused(): Nothing = error("Não usado neste teste")
        override suspend fun addProfile(name: String, baseUrl: String) = unused()
        override suspend fun deleteProfile(profileId: String) = unused()
        override suspend fun activateProfile(profileId: String) = unused()
        override suspend fun setPrimaryUrl(profileId: String, url: String) = unused()
        override suspend fun addAlternate(profileId: String, url: String) = unused()
        override suspend fun removeAlternate(profileId: String, url: String) = unused()
        override suspend fun moveAlternate(profileId: String, url: String, delta: Int) = unused()
        override suspend fun promoteAlternate(profileId: String, url: String) = unused()
        override suspend fun testProfile(profileId: String): Map<String, SourceHealth> = unused()
        override suspend fun importJson(jsonText: String): SourceBundle = unused()
        override fun exportJson(): String = unused()
        override suspend fun revertToPrevious() = unused()
        override suspend fun setRemoteConfigUrl(url: String?) = unused()
        override suspend fun refreshRemoteConfig(): SourceBundle = unused()
    }

    private val profileA = SourceConfig(
        id = "principal",
        name = "MultiFlix A",
        baseUrl = "https://a.example/",
        cacheDurationMinutes = 30
    )
    private val profileB = profileA.copy(id = "principal-b", name = "MultiFlix B", baseUrl = "https://b.example/")

    private class Fixture {
        var now = 1_000_000L
        val cache = InMemoryCacheDao()
        val repo = FakeSourceRepository(SourceConfig(id = "principal", name = "A", baseUrl = "https://a.example/"))
        val sourceA = FakeContentSource("https://a.example/")
        val sourceB = FakeContentSource("https://b.example/")
        val sources = mutableMapOf("https://a.example/" to sourceA, "https://b.example/" to sourceB)
        val content = DefaultContentRepository(
            sourceRepository = repo,
            cacheDao = cache,
            clock = { now },
            sourceFactory = { profile -> sources.getValue(profile.baseUrl) }
        )
    }

    @Test
    fun successfulFetchCachesUnderActiveDomainAndRecordsSuccess() = runTest {
        val env = Fixture()
        val result = env.content.getMovies(1)

        assertEquals("filmes/x/", result.items.single().id)
        assertEquals("https://a.example/filmes/x/", result.items.single().url)
        assertEquals(1, env.sourceA.calls)
        assertEquals(1, env.repo.successes)
        assertEquals(0, env.repo.failures)
        assertTrue(env.cache.entries.containsKey("https://a.example/|movies:1"))
        val stored = env.cache.entries.getValue("https://a.example/|movies:1")
        assertEquals(env.now, stored.cachedAt)
        assertTrue(stored.payloadJson.contains("filmes/x/"))
    }

    @Test
    fun memoryCacheServesWithinFreshWindowAndRefetchesAfterExpiry() = runTest {
        val env = Fixture()
        env.content.getMovies(1)
        env.content.getMovies(1)
        assertEquals(1, env.sourceA.calls)

        // The profile allows 30 minutes, but list freshness is capped at 5 minutes.
        env.now += 5 * 60_000L
        env.content.getMovies(1)
        assertEquals(1, env.sourceA.calls)

        env.now += 1
        env.content.getMovies(1)
        assertEquals(2, env.sourceA.calls)
    }

    @Test
    fun profileCacheDurationShorterThanTheCapIsRespected() = runTest {
        val env = Fixture()
        env.repo.profile = profileA.copy(cacheDurationMinutes = 1)
        env.content.getMovies(1)
        env.now += 60_000L
        env.content.getMovies(1)
        assertEquals(1, env.sourceA.calls)
        env.now += 1
        env.content.getMovies(1)
        assertEquals(2, env.sourceA.calls)
    }

    @Test
    fun refreshHomeBypassesTheFreshWindowAndUpdatesTheCache() = runTest {
        val env = Fixture()
        env.content.refreshHome()
        assertEquals(1, env.sourceA.calls)
        env.now += 10_000L
        assertEquals(10_000L, env.content.homeAgeMs())

        env.content.refreshHome()
        assertEquals(2, env.sourceA.calls)
        assertEquals(0L, env.content.homeAgeMs())
        val stored = env.cache.entries.getValue("https://a.example/|home")
        assertEquals(env.now, stored.cachedAt)
    }

    @Test
    fun peekHomeReturnsSavedCopyWithoutNetworkAfterAppRestart() = runTest {
        val env = Fixture()
        env.now = 5_000_000L
        env.content.refreshHome()
        assertEquals(1, env.sourceA.calls)

        // A new repository instance sharing the Room cache simulates a process restart
        // 6 minutes later, past the 5-minute freshness window.
        val restarted = DefaultContentRepository(
            sourceRepository = env.repo,
            cacheDao = env.cache,
            clock = { env.now + 6 * 60_000L },
            sourceFactory = { profile -> env.sources.getValue(profile.baseUrl) }
        )
        val peeked = restarted.peekHome()
        assertNotNull(peeked)
        assertEquals("Filme X", peeked!!.featured.single().title)
        assertEquals(1, env.sourceA.calls)
        assertEquals(6 * 60_000L, restarted.homeAgeMs())

        // The peeked copy is stale, so a normal read now fetches fresh data from the source.
        restarted.getHome()
        assertEquals(2, env.sourceA.calls)
    }

    @Test
    fun peekHomeIsNullAndAgeUnknownBeforeAnyFetch() = runTest {
        val env = Fixture()
        assertNull(env.content.peekHome())
        assertNull(env.content.homeAgeMs())
        assertEquals(0, env.sourceA.calls)
    }

    @Test
    fun failedHomeRefreshKeepsTheSavedCopy() = runTest {
        val env = Fixture()
        env.content.refreshHome()
        env.sourceA.fail = true
        env.now += 10_000L

        val result = env.content.refreshHome()
        assertEquals("Filme X", result.featured.single().title)
        assertEquals(2, env.sourceA.calls)
        assertEquals(1, env.repo.failures)
    }

    @Test
    fun switchingDomainFetchesNewDomainAndKeepsStableIds() = runTest {
        val env = Fixture()
        env.repo.profile = profileA
        val onA = env.content.getMovies(1)
        assertEquals("https://a.example/filmes/x/", onA.items.single().url)

        env.repo.profile = profileB
        val onB = env.content.getMovies(1)
        assertEquals("filmes/x/", onB.items.single().id)
        assertEquals("https://b.example/filmes/x/", onB.items.single().url)
        assertEquals(1, env.sourceB.calls)
        assertTrue(env.cache.entries.containsKey("https://b.example/|movies:1"))

        // Back to A within the TTL: the A cache entry is served, never B's cached URL.
        env.repo.profile = profileA
        val backOnA = env.content.getMovies(1)
        assertEquals("https://a.example/filmes/x/", backOnA.items.single().url)
        assertEquals(1, env.sourceA.calls)
    }

    @Test
    fun failedRefreshFallsBackToLastTypedCacheForSameDomain() = runTest {
        val env = Fixture()
        val good = env.content.getMovies(1)

        env.now += 30 * 60_000L + 1
        env.sourceA.fail = true
        val fallback = env.content.getMovies(1)

        assertEquals(good, fallback)
        assertEquals("https://a.example/filmes/x/", fallback.items.single().url)
        assertEquals(2, env.sourceA.calls)
        assertEquals(1, env.repo.failures)
        assertNotNull(env.repo.lastFailureMessage)
    }

    @Test
    fun failureWithoutCacheRethrowsTheNetworkError() = runTest {
        val env = Fixture()
        env.repo.profile = SourceConfig(id = "c", name = "C", baseUrl = "https://c.example/")
        val failing = FakeContentSource("https://c.example/").apply { fail = true }
        val content = DefaultContentRepository(
            sourceRepository = env.repo,
            cacheDao = env.cache,
            clock = { env.now },
            sourceFactory = { failing }
        )

        var thrown: IOException? = null
        try {
            content.getMovies(1)
        } catch (e: IOException) {
            thrown = e
        }
        assertNotNull(thrown)
        assertEquals("offline simulado", thrown!!.message)
        assertEquals(1, env.repo.failures)
    }

    @Test
    fun resolvePageUrlAlwaysUsesTheActiveBaseUrl() = runTest {
        val env = Fixture()
        env.repo.profile = profileA
        assertEquals("https://a.example/filmes/x/", env.content.resolvePageUrl("filmes/x/"))

        env.repo.profile = profileB
        assertEquals("https://b.example/filmes/x/", env.content.resolvePageUrl("filmes/x/"))

        assertNull(env.content.resolvePageUrl("wp-json/wp/v2/posts"))
        assertNull(env.content.resolvePageUrl(""))
    }

    @Test
    fun differentDataTypesUseDistinctCacheKeys() = runTest {
        val env = Fixture()
        val page1 = env.content.getMovies(1)
        val page1Again = env.content.getMovies(1)
        assertEquals("Filme X", page1.items.single().title)
        assertEquals(page1, page1Again)
        assertEquals(1, env.sourceA.calls)

        env.content.getHome()
        assertEquals(2, env.sourceA.calls)
        assertTrue(env.cache.entries.keys.containsAll(setOf("https://a.example/|movies:1", "https://a.example/|home")))
        assertTrue(env.cache.entries.keys.all { it.startsWith("https://a.example/") })
    }
}
