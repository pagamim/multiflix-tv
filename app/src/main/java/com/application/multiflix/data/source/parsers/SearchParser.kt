package com.application.multiflix.data.source.parsers

import com.application.multiflix.i18n.l
import com.application.multiflix.data.source.SourceParseException
import com.application.multiflix.data.source.SourceUrl
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import okhttp3.HttpUrl
import org.jsoup.Jsoup

object SearchParser {
    fun parse(baseUrl: HttpUrl, html: String): List<MediaItem> {
        val doc = Jsoup.parse(html, baseUrl.toString())
        if (ParseUtil.isNotFound(doc)) throw SourceParseException(l("Página de busca não encontrada na fonte.", "Search page not found on the source."))

        val results = doc.select("div.result-item")
        if (results.isEmpty()) {
            val hasSearchContext = doc.selectFirst("h1")?.text()?.contains("Resultados", ignoreCase = true) == true ||
                doc.selectFirst(".search-results, #searchresults, .module .content") != null
            if (!hasSearchContext) {
                throw SourceParseException(l("A página de busca não corresponde ao formato esperado.", "The search page does not match the expected format."))
            }
            return emptyList()
        }

        return results.mapNotNull { el ->
            val link = el.selectFirst(".details .title a") ?: el.selectFirst(".thumbnail a") ?: return@mapNotNull null
            val href = link.absUrl("href").ifBlank { link.attr("href") }
            val path = SourceUrl.canonicalPath(baseUrl, href) ?: return@mapNotNull null
            val img = el.selectFirst(".thumbnail img")
            val title = ParseUtil.cleanText(link.text())
                ?: ParseUtil.cleanText(img?.attr("alt"))
                ?: return@mapNotNull null
            val type = when {
                el.selectFirst(".thumbnail .tvshows") != null -> MediaType.SERIES
                el.selectFirst(".thumbnail .movies") != null -> MediaType.MOVIE
                path.startsWith("series/") -> MediaType.SERIES
                else -> MediaType.MOVIE
            }
            val rating = ParseUtil.parseRating(el.selectFirst(".meta .rating")?.text())
            val year = el.selectFirst(".meta .year")?.text()?.trim()?.toIntOrNull()
                ?: ParseUtil.parseYear(el.selectFirst(".meta")?.text())
            val synopsis = ParseUtil.cleanText(el.selectFirst(".contenido p")?.text())
            MediaItem(
                id = path,
                title = title,
                type = type,
                url = SourceUrl.absolute(baseUrl, path).orEmpty(),
                posterUrl = ParseUtil.imageUrl(img, baseUrl),
                year = year,
                rating = rating,
                synopsis = synopsis
            )
        }.distinctBy { it.id }
    }
}
