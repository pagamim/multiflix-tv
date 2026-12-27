package com.application.multiflix.domain.repository

import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.RecentEntry
import kotlinx.coroutines.flow.Flow

interface LibraryRepository {
    fun observeWatchlist(): Flow<List<MediaItem>>
    fun observeWatchlistIds(): Flow<Set<String>>
    fun observeRecent(): Flow<List<RecentEntry>>

    /** Returns true when the item is now saved. */
    suspend fun toggleWatchlist(item: MediaItem): Boolean
    suspend fun removeFromWatchlist(id: String)
    suspend fun recordOpened(item: MediaItem, season: Int? = null, episode: Int? = null)
}
