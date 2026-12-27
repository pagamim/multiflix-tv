package com.application.multiflix.data.source

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Central path and URL rules. Source identities are canonical relative paths, never
 * host-specific URLs, so a domain change does not invalidate saved items.
 */
object SourceUrl {
    private val allowedPrefixes = listOf(
        "filmes/",
        "series/",
        "episodios/",
        "colecao/",
        "categorias/",
        "lancamentos/"
    )
    private val slugRegex = Regex("^[a-z0-9][a-z0-9-]{1,79}$")

    fun isAllowedPath(path: String): Boolean {
        val clean = path.trimStart('/').lowercase()
        if (clean.isEmpty()) return false
        if (clean.contains("wp-json") || clean.contains("rest_route")) return false
        if (clean == "colecoes/") return true
        return allowedPrefixes.any { clean.startsWith(it) }
    }

    fun validSlug(slug: String): Boolean = slugRegex.matches(slug)

    /**
     * Turns an href or id from any mirror into a canonical relative path.
     * Absolute URLs on an old domain keep their path, which is then resolved against
     * the currently configured base URL.
     */
    fun canonicalPath(baseUrl: HttpUrl, hrefOrPath: String?): String? {
        val raw = hrefOrPath?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val resolved = when {
            raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true) ->
                raw.toHttpUrlOrNull() ?: return null
            else -> baseUrl.resolve(raw) ?: return null
        }
        if (resolved.scheme != "https" && resolved.scheme != "http") return null
        val basePath = baseUrl.encodedPath.trim('/')
        var path = resolved.encodedPath.trimStart('/')
        if (basePath.isNotEmpty() && path.startsWith("$basePath/")) {
            path = path.removePrefix("$basePath/")
        }
        // Canonical ids always end with "/" so "/series/x" and "/series/x/" are one item.
        if (path.isNotEmpty() && !path.endsWith("/")) path = "$path/"
        if (!isAllowedPath(path)) return null
        return path
    }

    fun absolute(baseUrl: HttpUrl, canonicalPath: String): String? {
        val path = canonicalPath.trimStart('/')
        if (path.isEmpty()) return baseUrl.toString()
        if (!isAllowedPath(path)) return null
        return baseUrl.toString().trimEnd('/') + "/" + path
    }
}
