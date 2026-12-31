package com.application.multiflix.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class MediaType {
    MOVIE,
    SERIES,
    UNKNOWN
}

@Serializable
data class MediaItem(
    /** Stable identifier: canonical path on the configured source, for example "filmes/duna-parte-dois/". */
    val id: String,
    val title: String,
    val type: MediaType,
    /** Absolute URL built with the active base URL. Never used as the identity. */
    val url: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val year: Int? = null,
    val rating: Double? = null,
    val genres: List<String> = emptyList(),
    val synopsis: String? = null,
    /** ISO yyyy-MM-dd, used only for local sorting when the source exposes a date. */
    val releaseDate: String? = null,
    val durationMinutes: Int? = null,
    /** Only values exposed by the source, such as "Novo" or "Destaque". */
    val badge: String? = null,
    /** Optional line shown instead of year/type for episode tiles, e.g. "T6 E10". */
    val episodeLabel: String? = null
)

@Serializable
data class Episode(
    /** Canonical path such as "episodios/serie-temporada-1-episodio-1/". */
    val id: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String,
    val url: String = "",
    val thumbnailUrl: String? = null,
    val airDate: String? = null,
    /** The public episode pages do not expose a synopsis today; null is shown honestly. */
    val description: String? = null,
    val badge: String? = null
)

@Serializable
data class Season(
    val number: Int,
    val title: String,
    val airDate: String? = null,
    val episodes: List<Episode> = emptyList()
)

@Serializable
data class MediaDetails(
    val item: MediaItem,
    val backdropUrl: String? = null,
    val durationMinutes: Int? = null,
    val countries: List<String> = emptyList(),
    val audioLanguages: List<String> = emptyList(),
    val directors: List<String> = emptyList(),
    val cast: List<String> = emptyList(),
    val originalTitle: String? = null,
    val tagline: String? = null,
    /** Public source page that contains the website player. */
    val watchUrl: String = "",
    val seasons: List<Season> = emptyList()
)

@Serializable
data class Genre(
    val slug: String,
    val name: String,
    val url: String = ""
)

@Serializable
data class Collection(
    /** Canonical path such as "colecao/universo-marvel-mcu/". */
    val id: String,
    val title: String,
    val url: String = "",
    val posterUrl: String? = null,
    val countLabel: String? = null
)

@Serializable
data class PagedResult<T>(
    val items: List<T>,
    val page: Int,
    val hasMore: Boolean,
    val totalPages: Int? = null
)

@Serializable
data class HomeRow(
    val id: String,
    val title: String,
    val items: List<MediaItem>
)

@Serializable
data class HomeData(
    val featured: List<MediaItem> = emptyList(),
    val rows: List<HomeRow> = emptyList()
)

data class RecentEntry(
    val item: MediaItem,
    val lastOpenedAt: Long,
    val season: Int? = null,
    val episode: Int? = null
) {
    fun episodeLabel(): String? {
        val s = season ?: return null
        val e = episode ?: return null
        return "T$s E$e"
    }
}

sealed interface PlaybackAction {
    data class NativePlayback(
        val mediaUri: String,
        val title: String
    ) : PlaybackAction

    data class OpenSourcePage(
        val pageUri: String,
        val title: String,
        val posterUrl: String? = null,
        val backdropUrl: String? = null,
        /** Active-source canonical id of the title (series or movie); used by autoplay. */
        val itemId: String? = null,
        val mediaType: MediaType? = null,
        /** Current episode of a series, when known; null for movies and series pages. */
        val seasonNumber: Int? = null,
        val episodeNumber: Int? = null
    ) : PlaybackAction

    data class Unavailable(
        val reason: String
    ) : PlaybackAction
}
