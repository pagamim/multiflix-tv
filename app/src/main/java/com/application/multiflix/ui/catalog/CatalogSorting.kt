package com.application.multiflix.ui.catalog

import com.application.multiflix.domain.model.HomeData
import com.application.multiflix.domain.model.HomeRow
import com.application.multiflix.domain.model.HomeRowIds
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.ui.normalizeHomeRowText

/**
 * Popularity signals taken from the source home page:
 * - [mostWatched]: rank inside the source's "Mais assistidos" / "Most watched" row.
 * - [popular]: rank from the source's popular rows, then most-watched rows, then the
 *   source's own home rows and default movie/series row order.
 */
data class CatalogSortSignals(
    val mostWatched: Map<String, Int> = emptyMap(),
    val popular: Map<String, Int> = emptyMap()
)

/** Whether this sort uses the cached source home rows (popularity signals). */
val CatalogSort.needsHomeSignals: Boolean
    get() = this == CatalogSort.POPULAR || this == CatalogSort.MOST_WATCHED

/** Builds popularity ranks from the source home page for one content type. */
fun catalogSortSignalsFromHome(home: HomeData?, contentType: MediaType?): CatalogSortSignals {
    if (home == null) return CatalogSortSignals()
    fun matchesType(item: MediaItem): Boolean =
        contentType == null || item.type == contentType || item.type == MediaType.UNKNOWN

    fun rankRows(predicate: (String) -> Boolean): Map<String, Int> {
        val ranks = LinkedHashMap<String, Int>()
        home.rows.filter { predicate(normalizeHomeRowText(it.title)) }.forEach { row ->
            row.items.filter(::matchesType).forEach { item ->
                if (item.id !in ranks) ranks[item.id] = ranks.size
            }
        }
        return ranks
    }

    val mostWatchedPredicate: (String) -> Boolean = { text ->
        text.contains("mais assistid") || text.contains("mais vist") ||
            text.contains("most watched") || text.contains("most viewed")
    }
    val mostWatched = rankRows(mostWatchedPredicate)

    val popularRanks = LinkedHashMap<String, Int>()
    fun addRows(rows: List<HomeRow>) {
        rows.forEach { row ->
            row.items.filter(::matchesType).forEach { item ->
                if (item.id !in popularRanks) popularRanks[item.id] = popularRanks.size
            }
        }
    }
    addRows(home.rows.filter {
        val text = normalizeHomeRowText(it.title)
        text.contains("popular") || text.contains("em alta") || text.contains("trending")
    })
    addRows(home.rows.filter { mostWatchedPredicate(normalizeHomeRowText(it.title)) })
    addRows(home.rows.filter {
        it.id == HomeRowIds.MOVIES || it.id == HomeRowIds.SERIES ||
            normalizeHomeRowText(it.title).contains(" online")
    })
    addRows(home.rows)

    return CatalogSortSignals(mostWatched = mostWatched, popular = popularRanks)
}

private fun isNewBadge(badge: String?): Boolean {
    val value = badge?.trim()?.lowercase() ?: return false
    return value == "novo" || value == "new"
}

/**
 * Applies a catalog sort to the items loaded so far. It is re-applied after every page load,
 * so new pages are merged into the same order. Kotlin's sortedWith is stable, which keeps the
 * source order for ties.
 */
fun sortCatalogItems(
    items: List<MediaItem>,
    sort: CatalogSort,
    signals: CatalogSortSignals = CatalogSortSignals()
): List<MediaItem> = when (sort) {
    CatalogSort.RECENT -> items
    CatalogSort.POPULAR -> items.sortedWith(
        compareBy<MediaItem> { signals.popular[it.id] ?: Int.MAX_VALUE }
            .thenByDescending { it.rating ?: -1.0 }
            .thenByDescending { it.year ?: 0 }
    )
    CatalogSort.MOST_WATCHED -> items.sortedWith(
        compareBy<MediaItem> { signals.mostWatched[it.id] ?: Int.MAX_VALUE }
            .thenBy { signals.popular[it.id] ?: Int.MAX_VALUE }
            .thenByDescending { it.rating ?: -1.0 }
            .thenByDescending { it.year ?: 0 }
    )
    CatalogSort.UPDATED -> items.sortedWith(
        compareBy<MediaItem> { if (isNewBadge(it.badge)) 0 else 1 }
            .thenByDescending { it.releaseDate ?: "" }
            .thenByDescending { it.year ?: 0 }
            .thenByDescending { it.rating ?: -1.0 }
    )
    CatalogSort.RATING -> items.sortedWith(
        compareByDescending<MediaItem> { it.rating ?: -1.0 }.thenByDescending { it.year ?: 0 }
    )
    CatalogSort.YEAR -> items.sortedWith(
        compareByDescending<MediaItem> { it.year ?: 0 }.thenBy { it.title.lowercase() }
    )
    CatalogSort.TITLE -> items.sortedBy { it.title.lowercase() }
}
