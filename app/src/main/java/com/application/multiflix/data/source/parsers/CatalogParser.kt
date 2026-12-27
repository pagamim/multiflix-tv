package com.application.multiflix.data.source.parsers

import com.application.multiflix.i18n.l
import com.application.multiflix.data.source.SourceParseException
import com.application.multiflix.data.source.SourceUrl
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.domain.model.PagedResult
import okhttp3.HttpUrl
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.util.Locale

object CatalogParser {
    private val pageOfRegex = Regex("Página\\s+(\\d+)\\s+de\\s+(\\d+)", RegexOption.IGNORE_CASE)
    private val yearOnlyRegex = Regex("^(?:19|20)\\d{2}$")

    fun parseListing(baseUrl: HttpUrl, html: String, requestedPage: Int = 1): PagedResult<MediaItem> {
        val doc = Jsoup.parse(html, baseUrl.toString())
        if (ParseUtil.isNotFound(doc)) throw SourceParseException(l("Página de catálogo não encontrada na fonte.", "Catalog page not found on the source."))

        val cards = doc.select("article.item.movies, article.item.tvshows")
        val hasContainer = doc.selectFirst("div.items, #archive-content, .doo-colitems") != null
        if (cards.isEmpty() && !hasContainer) {
            throw SourceParseException(l("A página de catálogo não corresponde ao formato esperado.", "The catalog page does not match the expected format."))
        }
        val items = cards.mapNotNull { parseCard(it, baseUrl) }.distinctBy { it.id }

        var current = requestedPage.coerceAtLeast(1)
        var totalPages: Int? = null
        val pagination = doc.selectFirst("div.pagination")
        if (pagination != null) {
            // Jsoup joins adjacent inline spans without spaces in text(), so read the
            // "Página X de Y" span first to avoid "642" + "1" + "2" + "3" -> "642123".
            val pageInfo = pagination.select("span")
                .map { it.text() }
                .firstOrNull { pageOfRegex.containsMatchIn(it) }
                ?: pagination.text()
            pageOfRegex.find(pageInfo)?.let { match ->
                current = match.groupValues[1].toIntOrNull() ?: current
                totalPages = match.groupValues[2].toIntOrNull()
            }
        }
        val hasNextByArrow = pagination?.selectFirst("#nextpagination") != null
        val hasNextByTotal = totalPages?.let { current < it } ?: false
        val hasNext = hasNextByArrow || hasNextByTotal
        return PagedResult(items = items, page = current, hasMore = hasNext, totalPages = totalPages)
    }

    fun parseCard(card: Element, baseUrl: HttpUrl): MediaItem? {
        val link = card.selectFirst("div.data h3 a")
            ?: card.selectFirst("a[href*=/filmes/], a[href*=/series/]")
            ?: return null
        val href = link.absUrl("href").ifBlank { link.attr("href") }
        val path = SourceUrl.canonicalPath(baseUrl, href) ?: return null
        val img = card.selectFirst("div.poster img") ?: card.selectFirst("img")
        val title = ParseUtil.cleanText(link.text())
            ?: ParseUtil.cleanText(img?.attr("alt"))
            ?: return null
        val type = if (card.hasClass("tvshows") || path.startsWith("series/")) MediaType.SERIES else MediaType.MOVIE
        val rating = ParseUtil.parseRating(card.selectFirst("div.poster .rating")?.text())
            ?: ParseUtil.parseRating(card.selectFirst(".imdb")?.text())
        val dateText = card.selectFirst("div.data > span")?.text()
        val releaseDate = ParseUtil.parseDateToIso(dateText)
        val year = card.select("div.metadata span")
            .mapNotNull { span -> span.text().trim().takeIf { yearOnlyRegex.matches(it) }?.toIntOrNull() }
            .firstOrNull()
            ?: releaseDate?.take(4)?.toIntOrNull()
        val minutes = ParseUtil.parseMinutes(card.selectFirst("div.metadata")?.text())
            ?: ParseUtil.parseMinutes(card.selectFirst(".dtinfo .metadata")?.text())
        val synopsis = ParseUtil.cleanText(card.selectFirst("div.texto")?.text())
        val genres = card.select("div.genres a")
            .mapNotNull { ParseUtil.cleanText(it.text()) }
            .filter { it.isNotBlank() }
            .distinct()
        val badge = ParseUtil.cleanText(card.selectFirst("span.mnew")?.text())
            ?.takeIf { it.isNotBlank() }
        return MediaItem(
            id = path,
            title = title,
            type = type,
            url = SourceUrl.absolute(baseUrl, path).orEmpty(),
            posterUrl = ParseUtil.imageUrl(img, baseUrl),
            year = year,
            rating = rating,
            genres = genres,
            synopsis = synopsis,
            releaseDate = releaseDate,
            durationMinutes = minutes,
            badge = badge
        )
    }
}
