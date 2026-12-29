package com.application.multiflix.data.repository

import com.application.multiflix.core.database.RecentDao
import com.application.multiflix.core.database.RecentEntity
import com.application.multiflix.core.database.WatchlistDao
import com.application.multiflix.core.database.WatchlistEntity
import com.application.multiflix.data.source.JsonCodec
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.domain.model.RecentEntry
import com.application.multiflix.domain.repository.LibraryRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

class DefaultLibraryRepository(
    private val watchlistDao: WatchlistDao,
    private val recentDao: RecentDao,
    private val clock: () -> Long = System::currentTimeMillis,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : LibraryRepository {
    private val json = JsonCodec.json
    private val mutex = Mutex()

    override fun observeWatchlist(): Flow<List<MediaItem>> =
        watchlistDao.observeAll().map { rows ->
            rows.mapNotNull { row ->
                runCatching { json.decodeFromString<MediaItem>(row.payloadJson) }.getOrNull()
            }
        }.flowOn(ioDispatcher)

    override fun observeWatchlistIds(): Flow<Set<String>> =
        watchlistDao.observeIds().map { it.toSet() }.flowOn(ioDispatcher)

    override fun observeRecent(): Flow<List<RecentEntry>> =
        recentDao.observeRecent().map { rows ->
            val parsed = rows.mapNotNull { row ->
                val item = runCatching { json.decodeFromString<MediaItem>(row.payloadJson) }.getOrNull() ?: return@mapNotNull null
                val rawSuffix = item.type == MediaType.SERIES && hasSeriesEpisodeSuffix(item.title)
                val cleanItem = if (item.type == MediaType.SERIES) item.copy(title = displaySeriesTitle(item.title)) else item
                RecentEntry(item = cleanItem, lastOpenedAt = row.lastOpenedAt, season = row.season, episode = row.episode) to rawSuffix
            }
            // The recent list shows each series once (overall), never a series plus one of its episodes.
            val grouped = LinkedHashMap<String, Pair<RecentEntry, Boolean>>()
            for ((entry, rawSuffix) in parsed) {
                val key = recentGroupKey(entry.item)
                val existing = grouped[key]
                if (existing == null) {
                    grouped[key] = entry to rawSuffix
                } else if (existing.second && !rawSuffix) {
                    grouped[key] = entry.copy(lastOpenedAt = maxOf(existing.first.lastOpenedAt, entry.lastOpenedAt)) to false
                }
            }
            grouped.values.map { it.first }
        }.flowOn(ioDispatcher)

    private fun recentGroupKey(item: MediaItem): String =
        if (item.type == MediaType.SERIES) "series:${item.title.trim().lowercase()}" else "movie:${item.id}"

    private val seriesSuffixes = listOf(
        Regex("""\s*[-–—|]?\s*(temporada|season)\s*\d+.*$""", RegexOption.IGNORE_CASE),
        Regex("""\s*[-–—|]?\s*t\d+\s*e\d+.*$""", RegexOption.IGNORE_CASE),
        Regex("""\s*[-–—|]?\s*(epis[oó]dio|episode)\s*\d+.*$""", RegexOption.IGNORE_CASE)
    )

    private fun hasSeriesEpisodeSuffix(title: String): Boolean =
        title.contains(" · ") || seriesSuffixes.any { it.containsMatchIn(title) }

    private fun displaySeriesTitle(title: String): String {
        var base = title.substringBefore(" · ").substringBefore(" - T").trim()
        for (pattern in seriesSuffixes) base = pattern.replace(base, "").trim()
        return base.ifEmpty { title.trim() }
    }

    // Writes ignore caller cancellation: a save started before a tab/language change or an app
    // update must finish even when the screen ViewModel is cleared.
    override suspend fun toggleWatchlist(item: MediaItem): Boolean = withContext(ioDispatcher + NonCancellable) {
        mutex.withLock {
            if (watchlistDao.exists(item.id)) {
                watchlistDao.deleteById(item.id)
                false
            } else {
                watchlistDao.upsert(WatchlistEntity(item.id, json.encodeToString(item), clock()))
                true
            }
        }
    }

    override suspend fun removeFromWatchlist(id: String) {
        withContext(ioDispatcher + NonCancellable) {
            mutex.withLock { watchlistDao.deleteById(id) }
        }
    }

    override suspend fun recordOpened(item: MediaItem, season: Int?, episode: Int?) {
        withContext(ioDispatcher + NonCancellable) {
            mutex.withLock {
                val existing = recentDao.getById(item.id)
                val keepSeason = season ?: existing?.season
                val keepEpisode = episode ?: existing?.episode
                recentDao.upsert(
                    RecentEntity(
                        id = item.id,
                        payloadJson = json.encodeToString(item),
                        lastOpenedAt = clock(),
                        season = keepSeason,
                        episode = keepEpisode
                    )
                )
                recentDao.trim()
            }
        }
    }
}
