package com.application.multiflix.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class SourceConfig(
    val id: String = "principal",
    val name: String = "Fonte principal",
    val baseUrl: String = DEFAULT_BASE_URL,
    val alternateBaseUrls: List<String> = emptyList(),
    val enabled: Boolean = true,
    val priority: Int = 0,
    val requestTimeoutSeconds: Int = 15,
    val cacheDurationMinutes: Int = 30,
    val lastSuccessfulCheck: String? = null,
    val lastKnownStatus: String? = null,
    val identityMarkers: List<String> = listOf("pobreflix")
) {
    companion object {
        /** Current address of the source. Changed silently when the source moves to a new domain. */
        const val DEFAULT_BASE_URL = "https://www.pobreflix.mba/"

        /** Old default addresses that are silently replaced by [DEFAULT_BASE_URL]. */
        val LEGACY_BASE_URLS: Set<String> = setOf("https://www.pobreflix.here/")
    }
}

@Serializable
data class SourceBundle(
    val configVersion: Int = 1,
    val updatedAt: String = "",
    val activeSource: String = "principal",
    val sources: List<SourceConfig> = listOf(SourceConfig())
)

data class RemoteConfigState(
    val url: String = "",
    val lastFetch: String? = null,
    val lastError: String? = null
)

@Serializable
data class HomeRowConfig(
    val id: String,
    val title: String,
    val enabled: Boolean = true
)

object HomeRowIds {
    const val RECENT = "local:recent"
    const val FEATURED = "source:featured"
    const val MOVIES = "source:movies"
    const val SERIES = "source:series"
    const val CATEGORY_PREFIX = "category:"
    fun category(slug: String): String = "$CATEGORY_PREFIX$slug"
}

@Serializable
data class SourceCapabilities(
    val catalogue: Boolean = true,
    val search: Boolean = true,
    val movieDetails: Boolean = true,
    val seriesDetails: Boolean = true,
    val seasons: Boolean = true,
    val episodes: Boolean = true,
    val collections: Boolean = true,
    val genres: Boolean = true,
    val episodeDescriptions: Boolean = false,
    val nativePlayback: Boolean = false,
    val websitePlayback: Boolean = true,
    val playbackNote: String = "A reprodução acontece dentro do app, com seletor de idioma, canal e legenda. Canais diretos usam o player nativo; canais que a fonte entrega como player externo abrem esse player dentro do app."
)

val MULTIFLIX_CAPABILITIES = SourceCapabilities()

enum class HealthStatus {
    AVAILABLE,
    UNREACHABLE,
    DNS_ERROR,
    TLS_ERROR,
    TIMEOUT,
    FORBIDDEN,
    NOT_FOUND,
    RATE_LIMITED,
    SERVER_ERROR,
    UNEXPECTED_REDIRECT,
    INVALID_URL,
    UNEXPECTED_CONTENT,
    HTTP_ERROR
}

@Serializable
data class SourceHealth(
    val url: String,
    val ok: Boolean,
    val status: HealthStatus,
    val message: String,
    val httpCode: Int? = null,
    val finalUrl: String? = null,
    val checkedAt: Long = 0L,
    val elapsedMs: Long = 0L
)

fun defaultSourceBundle(): SourceBundle = SourceBundle(
    configVersion = 1,
    updatedAt = "",
    activeSource = "principal",
    sources = listOf(SourceConfig())
)

val DEFAULT_HOME_ROWS: List<HomeRowConfig> = listOf(
    HomeRowConfig(HomeRowIds.RECENT, "Abertos recentemente"),
    HomeRowConfig(HomeRowIds.FEATURED, "Destaques", enabled = false),
    HomeRowConfig(HomeRowIds.MOVIES, "Filmes Online"),
    HomeRowConfig(HomeRowIds.SERIES, "Séries Online"),
    HomeRowConfig(HomeRowIds.category("acao"), "Ação"),
    HomeRowConfig(HomeRowIds.category("aventura"), "Aventura"),
    HomeRowConfig(HomeRowIds.category("comedia"), "Comédia"),
    HomeRowConfig(HomeRowIds.category("drama"), "Drama"),
    HomeRowConfig(HomeRowIds.category("ficcao-cientifica"), "Ficção científica"),
    HomeRowConfig(HomeRowIds.category("terror"), "Terror"),
    HomeRowConfig(HomeRowIds.category("animacao"), "Animação"),
    HomeRowConfig(HomeRowIds.category("thriller"), "Suspense", enabled = false),
    HomeRowConfig(HomeRowIds.category("crime"), "Crime", enabled = false),
    HomeRowConfig(HomeRowIds.category("documentario"), "Documentários", enabled = false),
    HomeRowConfig(HomeRowIds.category("romance"), "Romance", enabled = false),
    HomeRowConfig(HomeRowIds.category("fantasia"), "Fantasia", enabled = false),
    HomeRowConfig(HomeRowIds.category("faroeste"), "Faroeste", enabled = false),
    HomeRowConfig(HomeRowIds.category("guerra"), "Guerra", enabled = false),
    HomeRowConfig(HomeRowIds.category("historia"), "História", enabled = false),
    HomeRowConfig(HomeRowIds.category("misterio"), "Mistério", enabled = false),
    HomeRowConfig(HomeRowIds.category("musica"), "Música", enabled = false),
    HomeRowConfig(HomeRowIds.category("familia"), "Família", enabled = false)
)
