package com.application.multiflix.data.source

import org.jsoup.Jsoup

/**
 * True when the page title or the Open Graph site name contains one of the configured
 * identity markers. Used to confirm that a redirect to another host still points to the
 * real source before the app adopts the new address.
 */
internal fun confirmsSourceIdentity(html: String, identityMarkers: List<String>): Boolean {
    val markers = identityMarkers
        .map { it.trim().lowercase() }
        .filter { it.isNotEmpty() }
        .ifEmpty { listOf("pobreflix") }
    val doc = runCatching { Jsoup.parse(html) }.getOrNull() ?: return false
    val title = doc.title().lowercase()
    val ogSite = doc.selectFirst("meta[property=og:site_name]")?.attr("content").orEmpty().lowercase()
    val identityText = "$title $ogSite"
    return markers.any { identityText.contains(it) }
}
