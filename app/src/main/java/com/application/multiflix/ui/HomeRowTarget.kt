package com.application.multiflix.ui

import com.application.multiflix.domain.model.HomeRowIds
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.i18n.l
import com.application.multiflix.ui.catalog.CatalogSort
import java.text.Normalizer

/** Where "Ver tudo" on a home row must land: top-menu tab, content type and selected sort. */
data class HomeRowTarget(
    val tab: NavTab,
    val contentType: MediaType,
    val sort: CatalogSort
)

/**
 * Maps a home row id/title to the matching Filmes/Séries tab and sort chip.
 *
 * Only rows that name both a content type (movies or series) and a supported sort are
 * mapped; mixed rows such as "Mais assistidos" stay without "Ver tudo". The source rows
 * "Filmes Online" / "Séries Online" keep the existing default order (Recentes).
 */
fun homeRowTarget(rowId: String, rowTitle: String): HomeRowTarget? {
    if (rowId.startsWith(HomeRowIds.CATEGORY_PREFIX)) return null
    val type: MediaType
    val sort: CatalogSort
    when (rowId) {
        HomeRowIds.MOVIES -> {
            type = MediaType.MOVIE
            sort = CatalogSort.RECENT
        }
        HomeRowIds.SERIES -> {
            type = MediaType.SERIES
            sort = CatalogSort.RECENT
        }
        else -> {
            type = mediaTypeFromHomeRowTitle(rowTitle) ?: return null
            sort = sortFromHomeRowTitle(rowTitle) ?: return null
        }
    }
    val tab = if (type == MediaType.MOVIE) NavTab.MOVIES else NavTab.SERIES
    return HomeRowTarget(tab = tab, contentType = type, sort = sort)
}

internal fun normalizeHomeRowText(value: String): String {
    val decomposed = Normalizer.normalize(value.trim().lowercase(), Normalizer.Form.NFD)
    return decomposed.replace(Regex("\\p{M}+"), "")
}

internal fun mediaTypeFromHomeRowTitle(title: String): MediaType? {
    val text = normalizeHomeRowText(title)
    val words = Regex("[a-z]+").findAll(text).map { it.value }.toSet()
    val movie = words.any { it == "filme" || it == "filmes" || it == "movie" || it == "movies" }
    val series = words.any { it == "serie" || it == "series" }
    return when {
        movie && series -> null
        movie -> MediaType.MOVIE
        series -> MediaType.SERIES
        else -> null
    }
}

internal fun sortFromHomeRowTitle(title: String): CatalogSort? {
    val text = normalizeHomeRowText(title)
    return when {
        text.contains("mais assistid") || text.contains("mais vist") ||
            text.contains("most watched") || text.contains("most viewed") ->
            CatalogSort.MOST_WATCHED
        text.contains("recentemente atualizad") || text.contains("recem atualizad") ||
            text.contains("recently updated") || text.contains("recently added") ||
            text.contains("recem adicionad") ->
            CatalogSort.UPDATED
        text.contains("mais bem avaliad") || text.contains("melhor avaliad") ||
            text.contains("melhores avaliad") || text.contains("top rated") ||
            text.contains("highest rated") || text.contains("best rated") ||
            text.contains("mais votad") -> CatalogSort.RATING
        text.contains("popular") || text.contains("em alta") ||
            text.contains("trending") || text.contains("mais procurad") ->
            CatalogSort.POPULAR
        text.contains(" online") -> CatalogSort.RECENT
        else -> null
    }
}

/** Display title of a built-in home row in the current app language; other rows keep their title. */
fun homeRowDisplayTitle(rowId: String, title: String): String = when (rowId) {
    HomeRowIds.RECENT -> l("Abertos recentemente", "Recently opened")
    HomeRowIds.FEATURED -> l("Destaques", "Featured")
    HomeRowIds.MOVIES -> l("Filmes Online", "Movies Online")
    HomeRowIds.SERIES -> l("Séries Online", "Series Online")
    else -> title
}
