package com.application.multiflix.data.source.parsers

import okhttp3.HttpUrl
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

internal object ParseUtil {
    private val brDate = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale("pt", "BR"))
    private val numberRegex = Regex("(\\d+(?:[.,]\\d+)?)")
    private val yearRegex = Regex("\\b((?:19|20)\\d{2})\\b")
    private val isoDateRegex = Regex("\\b((?:19|20)\\d{2}-\\d{2}-\\d{2})\\b")
    private val zeroWidth = Regex("[\\u200B-\\u200D\\uFEFF\\u2060]")

    fun cleanText(raw: String?): String? {
        if (raw == null) return null
        val text = raw.replace('\u00A0', ' ').replace(zeroWidth, "").trim()
        return text.ifEmpty { null }
    }

    fun parseRating(raw: String?): Double? {
        val match = numberRegex.find(raw ?: return null) ?: return null
        val value = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        return value.takeIf { it > 0.0 && it <= 10.0 }
    }

    fun parseYear(raw: String?): Int? =
        yearRegex.find(raw ?: "")?.groupValues?.get(1)?.toIntOrNull()

    fun parseDateToIso(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        return try {
            LocalDate.parse(text, brDate).toString()
        } catch (_: DateTimeParseException) {
            isoDateRegex.find(text)?.groupValues?.get(1)
        }
    }

    fun parseMinutes(raw: String?): Int? {
        val match = Regex("(\\d{1,3})\\s*min", RegexOption.IGNORE_CASE).find(raw ?: return null) ?: return null
        return match.groupValues[1].toIntOrNull()?.takeIf { it in 1..999 }
    }

    fun cleanTitle(raw: String?): String {
        var title = cleanText(raw).orEmpty()
        title = title.replace(Regex("^Assistir\\s+", RegexOption.IGNORE_CASE), "")
        title = title.replace(Regex("\\s+Online(?:\\s+Grátis)?$", RegexOption.IGNORE_CASE), "")
        return title.trim()
    }

    fun slugify(raw: String): String =
        java.text.Normalizer.normalize(raw.lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifEmpty { "linha" }

    /**
     * Accepts only HTTPS images. Protocol-relative URLs are upgraded to HTTPS;
     * plain HTTP image URLs are dropped rather than mixed into the secure screen.
     */
    fun imageUrl(element: Element?, baseUrl: HttpUrl): String? {
        if (element == null) return null
        val raw = sequenceOf("src", "data-src", "data-lazy-src", "data-original")
            .map { element.attr(it).trim() }
            .firstOrNull { it.isNotEmpty() && !it.startsWith("data:") }
            ?: return null
        return normalizeImageUrl(raw, baseUrl)
    }

    fun normalizeImageUrl(raw: String, baseUrl: HttpUrl): String? {
        val value = raw.trim().trim('"', '\'')
        if (value.isEmpty() || value.startsWith("data:")) return null
        val absolute = when {
            value.startsWith("//") -> "https:$value"
            value.startsWith("https://", ignoreCase = true) || value.startsWith("http://", ignoreCase = true) -> value
            else -> baseUrl.resolve(value)?.toString() ?: return null
        }
        return absolute.takeIf { it.startsWith("https://", ignoreCase = true) }
    }

    fun isNotFound(doc: Document): Boolean {
        if (doc.selectFirst("body.error404, .error404") != null) return true
        val title = doc.title()
        if (title.contains("Não encontrado", ignoreCase = true) || title.contains("Not Found", ignoreCase = true)) return true
        val h1 = doc.selectFirst("h1")?.text().orEmpty()
        return h1.contains("não encontrado", ignoreCase = true)
    }
}
