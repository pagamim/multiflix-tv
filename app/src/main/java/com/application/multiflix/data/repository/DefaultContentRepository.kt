package com.application.multiflix.data.repository

import com.application.multiflix.i18n.l
import com.application.multiflix.core.database.CatalogCacheDao
import com.application.multiflix.core.database.CatalogCacheEntity
import com.application.multiflix.data.source.ContentSource
import com.application.multiflix.data.source.JsonCodec
import com.application.multiflix.data.source.SourceException
import com.application.multiflix.data.source.SourceUrl
import com.application.multiflix.domain.model.Collection
import com.application.multiflix.domain.model.Episode
import com.application.multiflix.domain.model.Genre
import com.application.multiflix.domain.model.HomeData
import com.application.multiflix.domain.model.MediaDetails
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.PagedResult
import com.application.multiflix.domain.model.Season
import com.application.multiflix.domain.model.SourceConfig
import com.application.multiflix.domain.repository.ContentRepository
import com.application.multiflix.domain.repository.SourceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Caching repository built for quick navigation with fresh content.
 *
 * - Memory cache: a page fetched from the network is served from memory within a short
 *   freshness window of at most [MAX_FRESH_MINUTES] minutes (never longer than the profile's
 *   `cacheDurationMinutes`). After that window the next read fetches from the source again.
 * - Room cache: every parsed page is also written to Room. It is the cache-first copy used
 *   by the home screen (peekHome) and the offline fallback when the network fails.
 * - Force refresh (refreshHome) skips the freshness window and updates both caches at once.
 *
 * Cache keys include the active base URL, so switching sources never mixes old pages in.
 * JSON encoding and decoding of cache payloads run on [ioDispatcher], never on the main thread.
 */
class DefaultContentRepository(
    private val sourceRepository: SourceRepository,
    private val cacheDao: CatalogCacheDao,
    private val clock: () -> Long = System::currentTimeMillis,
    private val sourceFactory: (SourceConfig) -> ContentSource,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ContentRepository {
    private val json = JsonCodec.json
    private val memory = ConcurrentHashMap<String, MemEntry>()
    private val semaphore = Semaphore(3)

    private data class MemEntry(val value: Any, val storedAt: Long)

    private suspend fun activeProfileOrThrow() = sourceRepository.activeProfile()
        ?: throw SourceException(l("Nenhuma fonte ativa. Verifique Ajustes > Fonte de conteúdo.", "No active source. Check Settings > Content source."))

    private suspend inline fun <reified T : Any> cached(
        key: String,
        forceRefresh: Boolean = false,
        crossinline fetch: suspend (ContentSource) -> T
    ): T {
        val profile = activeProfileOrThrow()
        val cacheKey = "${profile.baseUrl}|$key"
        val now = clock()
        val ttlMs = minOf(profile.cacheDurationMinutes, MAX_FRESH_MINUTES) * 60_000L
        val mem = memory[cacheKey]
        if (!forceRefresh && mem != null && now - mem.storedAt in 0..ttlMs) {
            @Suppress("UNCHECKED_CAST")
            return mem.value as T
        }
        // After a process restart the memory is empty but Room keeps the saved page. If that
        // copy is still inside the freshness window it is served at once, without a network call.
        if (!forceRefresh && mem == null) {
            val entry = try {
                cacheDao.get(cacheKey)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (entry != null && now - entry.cachedAt in 0..ttlMs) {
                val decoded = try {
                    withContext(ioDispatcher) { json.decodeFromString<T>(entry.payloadJson) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (decoded != null) {
                    if (memory.size > 250) memory.clear()
                    memory[cacheKey] = MemEntry(decoded, entry.cachedAt)
                    return decoded
                }
            }
        }

        val source = sourceFactory(profile)
        return try {
            val value = semaphore.withPermit { fetch(source) }
            val fetchedAt = clock()
            if (memory.size > 250) memory.clear()
            memory[cacheKey] = MemEntry(value, fetchedAt)
            try {
                val payload = withContext(ioDispatcher) { json.encodeToString(value) }
                cacheDao.put(CatalogCacheEntity(cacheKey, payload, fetchedAt))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // A cache write failure must not break a successful network load.
            }
            sourceRepository.recordConnectionSuccess(profile.id, profile.baseUrl)
            value
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            sourceRepository.recordConnectionFailure(profile.id, profile.baseUrl, e.message ?: l("Falha ao acessar a fonte", "Could not access the source"))
            val offline = readCachedTyped<T>(cacheKey)
            if (offline != null) {
                offline
            } else {
                throw e
            }
        }
    }

    private suspend inline fun <reified T : Any> readCachedTyped(cacheKey: String): T? {
        val entry = try {
            cacheDao.get(cacheKey)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (entry != null) {
            try {
                return withContext(ioDispatcher) { json.decodeFromString<T>(entry.payloadJson) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Fall through to memory.
            }
        }
        @Suppress("UNCHECKED_CAST")
        return memory[cacheKey]?.value as? T
    }

    /**
     * Last saved copy of [key] (memory first, then Room) without any network request.
     * The copy keeps its original fetch time, so freshness checks stay correct after a restart.
     */
    private suspend inline fun <reified T : Any> peek(key: String): T? {
        val profile = sourceRepository.activeProfile() ?: return null
        val cacheKey = "${profile.baseUrl}|$key"
        val mem = memory[cacheKey]
        if (mem != null) {
            @Suppress("UNCHECKED_CAST")
            return mem.value as? T
        }
        val entry = try {
            cacheDao.get(cacheKey)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return null
        val decoded = try {
            withContext(ioDispatcher) { json.decodeFromString<T>(entry.payloadJson) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        if (memory.size > 250) memory.clear()
        memory.putIfAbsent(cacheKey, MemEntry(decoded, entry.cachedAt))
        return decoded
    }

    private fun ageMsOf(key: String): Long? {
        val profile = sourceRepository.activeProfile() ?: return null
        val entry = memory["${profile.baseUrl}|$key"] ?: return null
        return (clock() - entry.storedAt).coerceAtLeast(0L)
    }

    override suspend fun getHome(): HomeData = cached("home") { it.getHome() }

    override suspend fun peekHome(): HomeData? = peek("home")

    override suspend fun refreshHome(): HomeData = cached("home", forceRefresh = true) { it.getHome() }

    override suspend fun homeAgeMs(): Long? = ageMsOf("home")

    override suspend fun getMovies(page: Int): PagedResult<MediaItem> =
        cached("movies:$page") { it.getMovies(page) }

    override suspend fun getSeries(page: Int): PagedResult<MediaItem> =
        cached("series:$page") { it.getSeries(page) }

    override suspend fun search(query: String): List<MediaItem> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        return cached("search:${clean.lowercase()}") { it.search(clean) }
    }

    override suspend fun getGenres(): List<Genre> = cached("genres") { it.getGenres() }

    override suspend fun getCollections(): List<Collection> = cached("collections") { it.getCollections() }

    override suspend fun getCollection(id: String, page: Int): PagedResult<MediaItem> =
        cached("collection:${id.trim().trim('/')}:$page") { it.getCollection(id, page) }

    override suspend fun getCategory(slug: String, page: Int): PagedResult<MediaItem> =
        cached("category:${slug.trim().lowercase()}:$page") { it.getCategory(slug, page) }

    override suspend fun getYear(year: Int, page: Int): PagedResult<MediaItem> =
        cached("year:$year:$page") { it.getYear(year, page) }

    override suspend fun getDetails(id: String): MediaDetails =
        cached("details:${id.trim().trim('/')}") { it.getDetails(id) }

    override suspend fun getSeasons(id: String): List<Season> = getDetails(id).seasons

    override suspend fun getEpisodes(id: String, seasonNumber: Int): List<Episode> =
        getSeasons(id).firstOrNull { it.number == seasonNumber }?.episodes.orEmpty()

    override fun resolvePageUrl(id: String): String? {
        val profile = sourceRepository.activeProfile() ?: return null
        val baseUrl = profile.baseUrl.toHttpUrlOrNull() ?: return null
        val canonical = SourceUrl.canonicalPath(baseUrl, id) ?: return null
        return SourceUrl.absolute(baseUrl, canonical)
    }

    companion object {
        /** Upper bound for how long any page may be served from memory without a network check. */
        const val MAX_FRESH_MINUTES = 5
    }
}
