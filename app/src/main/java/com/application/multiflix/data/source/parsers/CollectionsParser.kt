package com.application.multiflix.data.source.parsers

import com.application.multiflix.i18n.l
import com.application.multiflix.data.source.SourceParseException
import com.application.multiflix.data.source.SourceUrl
import com.application.multiflix.domain.model.Collection
import com.application.multiflix.domain.model.Genre
import okhttp3.HttpUrl
import org.jsoup.Jsoup

object CollectionsParser {
    fun parseList(baseUrl: HttpUrl, html: String): List<Collection> {
        val doc = Jsoup.parse(html, baseUrl.toString())
        if (ParseUtil.isNotFound(doc)) throw SourceParseException(l("Página de coleções não encontrada na fonte.", "Collections page not found on the source."))
        val cards = doc.select("article.doo-colcard")
        if (cards.isEmpty()) throw SourceParseException(l("A página de coleções não corresponde ao formato esperado.", "The collections page does not match the expected format."))

        return cards.mapNotNull { card ->
            val link = card.selectFirst("a[href]") ?: return@mapNotNull null
            val href = link.absUrl("href").ifBlank { link.attr("href") }
            val path = SourceUrl.canonicalPath(baseUrl, href) ?: return@mapNotNull null
            if (!path.startsWith("colecao/")) return@mapNotNull null
            val img = card.selectFirst("img")
            val title = ParseUtil.cleanText(card.selectFirst("h3")?.text())
                ?: ParseUtil.cleanText(img?.attr("alt"))
                ?: return@mapNotNull null
            val count = ParseUtil.cleanText(card.selectFirst("span")?.text())
            Collection(
                id = path,
                title = title,
                url = SourceUrl.absolute(baseUrl, path).orEmpty(),
                posterUrl = ParseUtil.imageUrl(img, baseUrl),
                countLabel = count
            )
        }.distinctBy { it.id }
    }
}

object GenresParser {
    fun parse(baseUrl: HttpUrl, html: String): List<Genre> {
        val doc = Jsoup.parse(html, baseUrl.toString())
        if (ParseUtil.isNotFound(doc)) throw SourceParseException(l("Página inicial não encontrada na fonte.", "Home page not found on the source."))

        val genres = doc.select("a[href*=/categorias/]").mapNotNull { link ->
            val href = link.absUrl("href").ifBlank { link.attr("href") }
            val path = SourceUrl.canonicalPath(baseUrl, href) ?: return@mapNotNull null
            if (!path.startsWith("categorias/")) return@mapNotNull null
            val slug = path.removePrefix("categorias/").trim('/').substringBefore('/')
            val name = ParseUtil.cleanText(link.text()) ?: return@mapNotNull null
            if (slug.isBlank() || name.isBlank()) return@mapNotNull null
            Genre(slug = slug, name = name, url = SourceUrl.absolute(baseUrl, path).orEmpty())
        }.distinctBy { it.slug }

        if (genres.isEmpty()) throw SourceParseException(l("Não foi possível ler os gêneros da fonte.", "Could not read the genres from the source."))
        return genres
    }
}
