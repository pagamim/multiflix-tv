package com.application.multiflix.data.platform

import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.domain.repository.ContentRepository
import java.util.concurrent.ConcurrentHashMap

/**
 * Maps a title shown in a service catalog (bundled new-site index) to the same title in the
 * active source. Details, watchlist and playback keep using the active source's canonical ids;
 * the service catalog only decides which titles are listed.
 */
class PlatformItemResolver(private val content: ContentRepository) {
    private val cache = ConcurrentHashMap<String, MediaItem>()

    /** Returns the active-source item for [item], or null when the active source does not have it. */
    suspend fun resolve(item: MediaItem): MediaItem? {
        cache[item.id]?.let { return it }
        val results = content.search(item.title)
        val match = PlatformTitleMatcher.pick(item.title, item.type, results) ?: return null
        cache[item.id] = match
        return match
    }
}

/** Title matching between the service catalog and the active source search results. */
object PlatformTitleMatcher {
    private val trailingYear = Regex("\\(\\s*(?:19|20)\\d{2}\\s*\\)\\s*$")
    private const val MIN_PARTIAL_LENGTH = 8

    /** Active-source titles often carry the release year, for example "Lamb (2021)". */
    fun normalizeTitle(raw: String): String =
        PlatformCatalogFilter.normalize(trailingYear.replace(raw, " "))

    fun pick(title: String, type: MediaType, candidates: List<MediaItem>): MediaItem? {
        val query = normalizeTitle(title)
        if (query.isEmpty()) return null
        val normalized = candidates.map { it to normalizeTitle(it.title) }
        normalized.firstOrNull { (item, norm) -> norm == query && item.type == type }?.let { return it.first }
        normalized.firstOrNull { (_, norm) -> norm == query }?.let { return it.first }
        if (query.length >= MIN_PARTIAL_LENGTH) {
            val suffix = " $query"
            normalized.firstOrNull { (item, norm) -> item.type == type && norm.endsWith(suffix) }?.let { return it.first }
            normalized.firstOrNull { (_, norm) -> norm.endsWith(suffix) }?.let { return it.first }
        }
        return null
    }
}
