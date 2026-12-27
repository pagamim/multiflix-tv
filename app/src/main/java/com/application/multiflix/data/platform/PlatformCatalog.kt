package com.application.multiflix.data.platform

import android.content.res.AssetManager
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.Normalizer
import java.util.Locale

/** Streaming services of the public platform catalog (pobreflixtv.productions/plataforma/<slug>). */
enum class PlatformService(val slug: String, val label: String) {
    NETFLIX("netflix", "Netflix"),
    PRIME_VIDEO("prime-video", "Prime Video"),
    DISNEY_PLUS("disney-plus", "Disney+"),
    HBO_MAX("hbo-max", "HBO Max"),
    APPLE_TV("apple-tv", "Apple TV+");

    companion object {
        fun fromSlug(slug: String): PlatformService? = entries.firstOrNull { it.slug == slug }
    }
}

/** One title of a service catalog, before it is resolved to the active source. */
data class PlatformItem(
    val service: PlatformService,
    /** Site path without the leading slash, for example "filme/dando-o-troco". */
    val path: String,
    val title: String,
    /** Release date exposed by the site (yyyy from the card date). */
    val year: Int?,
    val posterUrl: String?,
    val type: MediaType
) {
    /** Synthetic id; the "platform:" prefix keeps it apart from active-source canonical ids. */
    val id: String get() = "platform:${service.slug}:$path"

    fun toMediaItem(): MediaItem = MediaItem(
        id = id,
        title = title,
        type = type,
        posterUrl = posterUrl,
        year = year
    )
}

/** Service index bundled with the app (generated from the public platform pages). */
class PlatformCatalog(
    val generatedAt: String,
    private val itemsByService: Map<PlatformService, List<PlatformItem>>
) {
    fun items(service: PlatformService): List<PlatformItem> = itemsByService[service].orEmpty()
}

/** Text normalization and filtering shared by the service catalog and title matching. */
object PlatformCatalogFilter {
    private val nonAlphanumeric = Regex("[^a-z0-9]+")
    private val marks = Regex("\\p{M}+")

    /** Lowercase, no accents, punctuation and repeated spaces collapsed to single spaces. */
    fun normalize(raw: String): String {
        val plain = Normalizer.normalize(raw, Normalizer.Form.NFD).replace(marks, "")
        return nonAlphanumeric.replace(plain.lowercase(Locale.ROOT), " ").trim()
    }

    /** All query words must appear in the title (accent and case insensitive). */
    fun matchesQuery(title: String, normalizedQuery: String): Boolean {
        if (normalizedQuery.isEmpty()) return true
        val normalizedTitle = normalize(title)
        return normalizedQuery.split(' ').all { token -> normalizedTitle.contains(token) }
    }

    fun matchesType(itemType: MediaType, typeFilter: MediaType?): Boolean =
        typeFilter == null || itemType == typeFilter

    fun filter(
        catalog: PlatformCatalog,
        service: PlatformService,
        query: String,
        typeFilter: MediaType?
    ): List<PlatformItem> {
        val normalizedQuery = normalize(query)
        return catalog.items(service).filter { item ->
            matchesType(item.type, typeFilter) && matchesQuery(item.title, normalizedQuery)
        }
    }
}

/** Loads and caches the bundled platform index asset. */
class PlatformCatalogRepository(
    private val assets: AssetManager,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    @Volatile
    private var cached: PlatformCatalog? = null

    suspend fun load(): PlatformCatalog {
        cached?.let { return it }
        return mutex.withLock {
            cached ?: withContext(ioDispatcher) { readAsset() }.also { cached = it }
        }
    }

    private fun readAsset(): PlatformCatalog {
        val text = assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val file = json.decodeFromString<IndexFile>(text)
        val byService = mutableMapOf<PlatformService, List<PlatformItem>>()
        for (entry in file.services) {
            val service = PlatformService.fromSlug(entry.slug) ?: continue
            val items = ArrayList<PlatformItem>(entry.items.size)
            val seen = HashSet<String>(entry.items.size)
            for (row in entry.items) {
                if (row.size < 4) continue
                val path = row[0]
                if (!seen.add(path)) continue
                val type = when {
                    path.startsWith("filme/") -> MediaType.MOVIE
                    path.startsWith("serie/") -> MediaType.SERIES
                    else -> continue
                }
                items += PlatformItem(
                    service = service,
                    path = path,
                    title = row[1].trim(),
                    year = row[2].take(4).toIntOrNull(),
                    posterUrl = posterUrl(row[3]),
                    type = type
                )
            }
            byService[service] = items
        }
        return PlatformCatalog(file.generatedAt, byService)
    }

    private fun posterUrl(raw: String): String? = when {
        raw.startsWith("tmdb:") -> TMDB_BASE + raw.removePrefix("tmdb:")
        raw.startsWith("url:") -> raw.removePrefix("url:").takeIf { it.startsWith("https://") }
        raw.startsWith("https://") -> raw
        else -> null
    }

    @Serializable
    private data class IndexFile(
        val generatedAt: String = "",
        val services: List<ServiceFile> = emptyList()
    )

    @Serializable
    private data class ServiceFile(
        val slug: String = "",
        val label: String = "",
        val items: List<List<String>> = emptyList()
    )

    companion object {
        const val ASSET_NAME = "platforms.json"
        private const val TMDB_BASE = "https://image.tmdb.org/t/p/w342/"
    }
}
