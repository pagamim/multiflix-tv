package com.application.multiflix.domain.repository

import com.application.multiflix.domain.model.Collection
import com.application.multiflix.domain.model.Episode
import com.application.multiflix.domain.model.Genre
import com.application.multiflix.domain.model.HomeData
import com.application.multiflix.domain.model.MediaDetails
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MULTIFLIX_CAPABILITIES
import com.application.multiflix.domain.model.PagedResult
import com.application.multiflix.domain.model.Season
import com.application.multiflix.domain.model.SourceCapabilities

interface ContentRepository {
    val capabilities: SourceCapabilities
        get() = MULTIFLIX_CAPABILITIES

    suspend fun getHome(): HomeData

    /** Last saved home page (memory or Room), without any network request. */
    suspend fun peekHome(): HomeData? = null

    /** Fetches the home page now, ignoring the cache freshness window, and updates the cache. */
    suspend fun refreshHome(): HomeData = getHome()

    /** Age in milliseconds of the cached home page, or null when no cached copy exists. */
    suspend fun homeAgeMs(): Long? = null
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

    /** Absolute page URL for the active source; used for the website handoff. */
    fun resolvePageUrl(id: String): String?
}
