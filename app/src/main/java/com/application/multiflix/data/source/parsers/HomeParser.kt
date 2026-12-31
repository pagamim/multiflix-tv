package com.application.multiflix.data.source.parsers

import com.application.multiflix.i18n.l
import com.application.multiflix.data.source.SourceParseException
import com.application.multiflix.data.source.SourceUrl
import com.application.multiflix.domain.model.HomeData
import com.application.multiflix.domain.model.HomeRow
import com.application.multiflix.domain.model.HomeRowIds
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import okhttp3.HttpUrl
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

object HomeParser {
    private val bgRegex = Regex("--bg\\s*:\\s*url\\(\\s*['\"]?([^'\")]+)['\"]?\\s*\\)")
    private val dateOnlyRegex = Regex("""\b\d{1,2}/\d{1,2}/\d{2,4}\b""")
    private const val EPISODES_ROW_ID = "source:ultimos-episodios"

    fun parse(baseUrl: HttpUrl, html: String): HomeData {
        val doc = Jsoup.parse(html, baseUrl.toString())
        if (ParseUtil.isNotFound(doc)) throw SourceParseException(l("Página inicial não encontrada na fonte.", "Home page not found on the source."))

        val featured = doc.select(".mhero-slide").mapNotNull { parseHero(it, baseUrl) }.distinctBy { it.id }
        val rows = doc.select("section.mrow").mapNotNull { parseRow(it, baseUrl) }.filter { it.items.isNotEmpty() }

        if (featured.isEmpty() && rows.isEmpty()) {
            throw SourceParseException(l("A página inicial não corresponde ao formato esperado.", "The home page does not match the expected format."))
        }
        return HomeData(featured = featured, rows = rows)
    }

    private fun parseHero(slide: Element, baseUrl: HttpUrl): MediaItem? {
        val link = slide.selectFirst(".mhero-title a") ?: slide.selectFirst(".mbtn-primary") ?: return null
        val href = link.absUrl("href").ifBlank { link.attr("href") }
        val path = SourceUrl.canonicalPath(baseUrl, href) ?: return null
        val title = ParseUtil.cleanText(link.text())
            ?: slide.selectFirst(".mhero-title")?.text()?.let(ParseUtil::cleanText)
            ?: return null
        val style = slide.attr("style")
        val backdrop = bgRegex.find(style)?.groupValues?.get(1)?.let { ParseUtil.normalizeImageUrl(it, baseUrl) }
        val kicker = slide.selectFirst(".mhero-kicker")?.text().orEmpty()
        val metaSpans = slide.select(".mhero-meta span:not(.mrate)")
        val genres = metaSpans.mapNotNull { ParseUtil.cleanText(it.text()) }
            .filter { it.isNotBlank() && !it.equals("Destaque", ignoreCase = true) }
            .distinct()
        val rating = ParseUtil.parseRating(slide.selectFirst(".mrate")?.text())
        val synopsis = ParseUtil.cleanText(slide.selectFirst(".mhero-text")?.text())
        val type = typeFromTextOrPath(slide.selectFirst(".mhero-kicker")?.text(), path)
        val badge = if (slide.selectFirst(".mfeat") != null) "Destaque" else null
        val url = SourceUrl.absolute(baseUrl, path).orEmpty()
        return MediaItem(
            id = path,
            title = title,
            type = type,
            url = url,
            posterUrl = backdrop,
            backdropUrl = backdrop,
            year = ParseUtil.parseYear(kicker),
            rating = rating,
            genres = genres,
            synopsis = synopsis,
            badge = badge
        )
    }

    private fun parseRow(section: Element, baseUrl: HttpUrl): HomeRow? {
        val heading = section.selectFirst("header.mrow-head h2")?.text()?.let(ParseUtil::cleanText) ?: return null
        val id = when (ParseUtil.slugify(heading)) {
            "destaques" -> HomeRowIds.FEATURED
            "filmes-online" -> HomeRowIds.MOVIES
            "series-online" -> HomeRowIds.SERIES
            else -> "source:${ParseUtil.slugify(heading)}"
        }
        val episodeRow = id == EPISODES_ROW_ID || section.select("article.mcard-ep").isNotEmpty()
        val cards = section.select("article.mcard")
            .mapNotNull { parseCard(it, baseUrl, episodeRow) }
            .distinctBy { it.id }
        return HomeRow(id = id, title = heading, items = cards)
    }

    private fun parseCard(card: Element, baseUrl: HttpUrl, episodeRow: Boolean = false): MediaItem? {
        val link = card.selectFirst(".mcard-link") ?: card.selectFirst("a[href]") ?: return null
        val href = link.absUrl("href").ifBlank { link.attr("href") }
        val path = SourceUrl.canonicalPath(baseUrl, href) ?: return null
        val img = card.selectFirst(".mcard-img img")
        val rawTitle = ParseUtil.cleanText(card.selectFirst(".mcard-title")?.text())
            ?: ParseUtil.cleanText(img?.attr("alt"))
            ?: return null
        val subs = card.select(".mcard-sub").mapNotNull { ParseUtil.cleanText(it.text()) }
            .filter { it.isNotBlank() }
        val sub = subs.firstOrNull().orEmpty()
        val dateText = subs.firstOrNull { dateOnlyRegex.containsMatchIn(it) }
        val year = ParseUtil.parseYear(dateText ?: sub)
        val genreText = sub.substringAfter("·", "").trim()
        val genres = if (!episodeRow && genreText.isNotEmpty()) listOf(genreText) else emptyList()
        val typeText = card.selectFirst(".mcard-type")?.text()
        val type = if (episodeRow) MediaType.SERIES else typeFromTextOrPath(typeText, path)
        val rating = ParseUtil.parseRating(card.selectFirst(".mcard-rate")?.text())
        val badge = when {
            card.selectFirst(".mnew") != null -> "Novo"
            card.selectFirst(".mfeat") != null -> "Destaque"
            else -> null
        }
        if (episodeRow) {
            val seriesName = subs.firstOrNull { it != dateText && !dateOnlyRegex.containsMatchIn(it) }
                ?: ParseUtil.cleanText(img?.attr("alt"))?.substringBefore(":")?.takeIf { it.isNotBlank() }
            val episodeLabel = ParseUtil.cleanText(card.selectFirst(".mcard-badge")?.text())
                ?.takeIf { it.isNotBlank() }
                ?: rawTitle
            return MediaItem(
                id = path,
                title = seriesName ?: rawTitle,
                type = MediaType.SERIES,
                url = SourceUrl.absolute(baseUrl, path).orEmpty(),
                posterUrl = ParseUtil.imageUrl(img, baseUrl),
                year = year,
                rating = rating,
                genres = emptyList(),
                releaseDate = dateText?.let { ParseUtil.parseDateToIso(it) },
                badge = badge,
                episodeLabel = episodeLabel
            )
        }
        return MediaItem(
            id = path,
            title = rawTitle,
            type = type,
            url = SourceUrl.absolute(baseUrl, path).orEmpty(),
            posterUrl = ParseUtil.imageUrl(img, baseUrl),
            year = year,
            rating = rating,
            genres = genres,
            badge = badge
        )
    }

    private fun typeFromTextOrPath(text: String?, path: String): MediaType = when {
        path.startsWith("series/") -> MediaType.SERIES
        path.startsWith("filmes/") -> MediaType.MOVIE
        text?.contains("Série", ignoreCase = true) == true -> MediaType.SERIES
        text?.contains("Filme", ignoreCase = true) == true -> MediaType.MOVIE
        else -> MediaType.UNKNOWN
    }
}
