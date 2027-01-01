package com.application.multiflix.data.source.parsers

import com.application.multiflix.i18n.l
import com.application.multiflix.data.source.JsonCodec
import com.application.multiflix.data.source.SourceParseException
import com.application.multiflix.data.source.SourceUrl
import com.application.multiflix.domain.model.Episode
import com.application.multiflix.domain.model.MediaDetails
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.domain.model.Season
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

object DetailsParser {
    private val backdropRegex = Regex(
        "#dt_contenedor\\s*\\{[^}]*background-image\\s*:\\s*url\\(\\s*['\"]?([^'\")]+)['\"]?\\s*\\)",
        RegexOption.DOT_MATCHES_ALL
    )
    private val seasonNumberRegex = Regex("Temporada\\s+(\\d+)", RegexOption.IGNORE_CASE)
    private val episodeCodeRegex = Regex("T(\\d+)\\s*E(\\d+)", RegexOption.IGNORE_CASE)
    private val durationTextRegex = Regex("Duração:\\s*</strong>\\s*(\\d+)\\s*minutos", RegexOption.IGNORE_CASE)

    fun parse(baseUrl: HttpUrl, html: String, canonicalPath: String): MediaDetails {
        val doc = Jsoup.parse(html, baseUrl.toString())
        if (ParseUtil.isNotFound(doc)) throw SourceParseException(l("Título não encontrado na fonte.", "Title not found on the source."))
        val header = doc.selectFirst(".sheader") ?: doc.selectFirst("#single") ?: doc.selectFirst("#info")
            ?: throw SourceParseException(l("A página de detalhes não corresponde ao formato esperado.", "The details page does not match the expected format."))

        val heroTitle = doc.selectFirst(".sheader .data h1") ?: doc.selectFirst("h1")
        val posterImg = doc.selectFirst(".sheader .poster img") ?: doc.selectFirst(".poster img")
        val title = ParseUtil.cleanTitle(heroTitle?.text())
            .ifBlank { ParseUtil.cleanText(posterImg?.attr("alt")).orEmpty() }
            .ifBlank { doc.title().substringBefore(" - ").trim() }
        if (title.isBlank()) throw SourceParseException(l("Não foi possível ler o título na página de detalhes.", "Could not read the title on the details page."))

        val type = when {
            canonicalPath.startsWith("series/") -> MediaType.SERIES
            canonicalPath.startsWith("filmes/") -> MediaType.MOVIE
            doc.selectFirst("#episodes") != null -> MediaType.SERIES
            else -> MediaType.UNKNOWN
        }
        val dateRaw = doc.selectFirst(".sheader .extra .date")?.text()?.trim()
        val releaseDate = ParseUtil.parseDateToIso(dateRaw)
        val year = releaseDate?.take(4)?.toIntOrNull()
            ?: ParseUtil.parseYear(doc.selectFirst(".sheader .extra")?.text())
            ?: ParseUtil.parseYear(doc.selectFirst("#info .wp-content")?.text())
        val runtime = ParseUtil.parseMinutes(doc.selectFirst(".sheader .extra .runtime")?.text())
            ?: durationTextRegex.find(doc.selectFirst("#info .wp-content")?.html().orEmpty())
                ?.groupValues?.get(1)?.toIntOrNull()
        val genres = doc.select(".sheader .sgeneros a")
            .mapNotNull { ParseUtil.cleanText(it.text()) }
            .filter { it.isNotBlank() }
            .distinct()
        val synopsis = ParseUtil.cleanText(doc.selectFirst("#info .wp-content > p")?.text())
            ?: ParseUtil.cleanText(doc.selectFirst("meta[name=description]")?.attr("content"))
        val rating = parseImdbRating(doc)
            ?: parseTmdbRating(doc)
            ?: parseSchemaRating(doc)
        val tagline = ParseUtil.cleanText(doc.selectFirst(".sheader .tagline")?.text())
        val countries = parseCustomField(doc, "País de produção")?.let { listOf(it) }
            ?: listOfNotNull(ParseUtil.cleanText(doc.selectFirst(".sheader .extra .country")?.text()))
                .filter { it != "—" && it.isNotBlank() }
        val originalTitle = parseCustomField(doc, "Título original")
        val audioLanguages = doc.select(".dooplay_player .flag img").mapNotNull { flag ->
            ParseUtil.cleanText(flag.attr("title")) ?: ParseUtil.cleanText(flag.attr("alt"))
        }.distinct()
        val directors = collectPeople(doc, listOf("Direção", "Criação", "Criador"))
        val cast = collectPeople(doc, listOf("Elenco"))
        val backdropUrl = backdropRegex.find(html)?.groupValues?.get(1)
            ?.let { ParseUtil.normalizeImageUrl(it, baseUrl) }
        val seasons = if (type == MediaType.SERIES) parseSeasons(doc, baseUrl) else emptyList()
        val watchUrl = SourceUrl.absolute(baseUrl, canonicalPath) ?: baseUrl.toString()
        val item = MediaItem(
            id = canonicalPath,
            title = title,
            type = type,
            url = watchUrl,
            posterUrl = ParseUtil.imageUrl(posterImg, baseUrl),
            backdropUrl = backdropUrl,
            year = year,
            rating = rating,
            genres = genres,
            synopsis = synopsis,
            releaseDate = releaseDate,
            durationMinutes = runtime
        )
        return MediaDetails(
            item = item,
            backdropUrl = backdropUrl,
            durationMinutes = runtime,
            countries = countries,
            audioLanguages = audioLanguages,
            directors = directors,
            cast = cast,
            originalTitle = originalTitle,
            tagline = tagline,
            watchUrl = watchUrl,
            seasons = seasons
        )
    }

    private fun parseImdbRating(doc: Document): Double? {
        val field = doc.select("div.custom_fields").firstOrNull {
            it.selectFirst("b.variante")?.text()?.contains("IMDb", ignoreCase = true) == true
        } ?: return null
        return ParseUtil.parseRating(field.selectFirst(".valor")?.text())
    }

    private fun parseTmdbRating(doc: Document): Double? {
        val field = doc.select("div.custom_fields").firstOrNull {
            it.selectFirst("b.variante")?.text()?.contains("TMDb", ignoreCase = true) == true
        } ?: return null
        return ParseUtil.parseRating(field.selectFirst(".valor")?.text())
    }

    private fun parseCustomField(doc: Document, label: String): String? {
        val field = doc.select("div.custom_fields").firstOrNull {
            it.selectFirst("b.variante")?.text()?.contains(label, ignoreCase = true) == true
        } ?: return null
        return ParseUtil.cleanText(field.selectFirst(".valor")?.text())
    }

    /** Reads aggregateRating from public JSON-LD; no hidden fields are used. */
    private fun parseSchemaRating(doc: Document): Double? {
        for (script in doc.select("script[type=application/ld+json]")) {
            val raw = script.data().ifBlank { script.html() }
            val root = runCatching { JsonCodec.json.parseToJsonElement(raw) }.getOrNull() ?: continue
            val nodes = mutableListOf<JsonObject>()
            fun visit(element: JsonElement) {
                when (element) {
                    is JsonObject -> {
                        val typeText = typeText(element["@type"])
                        if (typeText.contains("Movie", true) || typeText.contains("TVSeries", true) || typeText.contains("TVShow", true)) {
                            nodes += element
                        }
                        element["@graph"]?.let(::visit)
                    }
                    is JsonArray -> element.forEach(::visit)
                    else -> Unit
                }
            }
            visit(root)
            for (node in nodes) {
                val aggregate = node["aggregateRating"] as? JsonObject ?: continue
                val value = (aggregate["ratingValue"] as? JsonPrimitive)?.content
                val rating = ParseUtil.parseRating(value)
                if (rating != null) return rating
            }
        }
        return null
    }

    private fun typeText(element: JsonElement?): String = when (element) {
        is JsonPrimitive -> element.content
        is JsonArray -> element.joinToString(" ") { typeText(it) }
        else -> ""
    }

    private fun collectPeople(doc: Document, headings: List<String>): List<String> {
        val castRoot = doc.selectFirst("#cast") ?: return emptyList()
        val h2s = castRoot.select("h2")
        for (heading in headings) {
            val found = h2s.firstOrNull { it.text().contains(heading, ignoreCase = true) } ?: continue
            val names = mutableListOf<String>()
            var sibling: Element? = found.nextElementSibling()
            while (sibling != null && sibling.tagName() != "h2") {
                if (sibling.hasClass("persons")) {
                    sibling.select(".person .name a, .person .name").forEach { nameEl ->
                        ParseUtil.cleanText(nameEl.text())?.let { names += it }
                    }
                }
                sibling = sibling.nextElementSibling()
            }
            val distinct = names.distinct().take(16)
            if (distinct.isNotEmpty()) return distinct
        }
        return emptyList()
    }

    /** Reads the seasons and episodes list from any public source page that contains it. */
    fun parseSeasonsOnly(baseUrl: HttpUrl, html: String): List<Season> {
        val doc = Jsoup.parse(html, baseUrl.toString())
        if (ParseUtil.isNotFound(doc)) return emptyList()
        return parseSeasons(doc, baseUrl)
    }

    private fun parseSeasons(doc: Document, baseUrl: HttpUrl): List<Season> {
        val seasons = doc.select("#seasons .se-c").mapIndexedNotNull { seasonIndex, block ->
            val titleEl = block.selectFirst(".se-q .title")
            val headingText = titleEl?.text().orEmpty()
            val number = block.selectFirst(".se-q .se-t")?.text()?.trim()?.toIntOrNull()
                ?: seasonNumberRegex.find(headingText)?.groupValues?.get(1)?.toIntOrNull()
                ?: (seasonIndex + 1)
            val airDate = ParseUtil.parseDateToIso(titleEl?.selectFirst("i")?.text())
            val episodes = block.select("ul.episodios > li").mapIndexedNotNull { epIndex, li ->
                val link = li.selectFirst(".episodiotitle a") ?: return@mapIndexedNotNull null
                val href = link.absUrl("href").ifBlank { link.attr("href") }
                val path = SourceUrl.canonicalPath(baseUrl, href) ?: return@mapIndexedNotNull null
                val img = li.selectFirst(".imagen img")
                val code = li.selectFirst(".numerando")?.text().orEmpty()
                val codeMatch = episodeCodeRegex.find(code)
                val seasonNo = codeMatch?.groupValues?.get(1)?.toIntOrNull() ?: number
                val episodeNo = codeMatch?.groupValues?.get(2)?.toIntOrNull() ?: (epIndex + 1)
                val episodeTitle = ParseUtil.cleanText(link.text())
                    ?: ParseUtil.cleanText(img?.attr("alt"))
                    ?: l("Episódio $episodeNo", "Episode $episodeNo")
                val newBadge = li.selectFirst(".mnew")
                val badge = if (newBadge != null && !newBadge.hasAttr("hidden")) {
                    ParseUtil.cleanText(newBadge.text()) ?: "Novo"
                } else null
                Episode(
                    id = path,
                    seasonNumber = seasonNo,
                    episodeNumber = episodeNo,
                    title = episodeTitle,
                    url = SourceUrl.absolute(baseUrl, path).orEmpty(),
                    thumbnailUrl = ParseUtil.imageUrl(img, baseUrl),
                    airDate = ParseUtil.parseDateToIso(li.selectFirst(".date")?.text()),
                    description = null,
                    badge = badge
                )
            }
            Season(
                number = number,
                title = l("Temporada $number", "Season $number"),
                airDate = airDate,
                episodes = episodes
            )
        }
        return seasons.filter { it.episodes.isNotEmpty() }.sortedBy { it.number }
    }
}
