package com.application.multiflix.data.source

import com.application.multiflix.domain.model.Collection
import com.application.multiflix.domain.model.Episode
import com.application.multiflix.domain.model.Genre
import com.application.multiflix.domain.model.HomeData
import com.application.multiflix.domain.model.MediaDetails
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.PagedResult
import com.application.multiflix.domain.model.Season
import com.application.multiflix.domain.model.SourceCapabilities
import com.application.multiflix.domain.model.SourceHealth

/**
 * Clean source contract. Capabilities are explicit so unsupported operations are never
 * advertised. Signatures follow the real public MultiFlix pages (ids are canonical paths).
 */
interface ContentSource {
    val capabilities: SourceCapabilities

    suspend fun getHome(): HomeData
    suspend fun getMovies(page: Int): PagedResult<MediaItem>
    suspend fun getSeries(page: Int): PagedResult<MediaItem>
    suspend fun search(query: String): List<MediaItem>
    suspend fun getGenres(): List<Genre>
    suspend fun getCollections(): List<Collection>
    suspend fun getCollection(id: String, page: Int): PagedResult<MediaItem>
    suspend fun getCategory(slug: String, page: Int): PagedResult<MediaItem>
    suspend fun getYear(year: Int, page: Int): PagedResult<MediaItem>
    suspend fun getDetails(id: String): MediaDetails
    suspend fun getSeasons(id: String): List<Season>
    suspend fun getEpisodes(id: String, seasonNumber: Int): List<Episode>
    suspend fun checkHealth(): SourceHealth
    fun resolvePageUrl(id: String): String?
}
