package com.application.multiflix.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "watchlist")
data class WatchlistEntity(
    @PrimaryKey val id: String,
    val payloadJson: String,
    val addedAt: Long
)

@Entity(tableName = "recent")
data class RecentEntity(
    @PrimaryKey val id: String,
    val payloadJson: String,
    val lastOpenedAt: Long,
    val season: Int?,
    val episode: Int?
)

@Entity(tableName = "catalog_cache")
data class CatalogCacheEntity(
    @PrimaryKey val cacheKey: String,
    val payloadJson: String,
    val cachedAt: Long
)

/** Cached intro segment (seconds) from IntroDB for one movie or episode content key. */
@Entity(tableName = "intro_segments")
data class IntroSegmentEntity(
    @PrimaryKey val contentKey: String,
    val startSeconds: Double,
    val endSeconds: Double,
    val source: String,
    val updatedAt: Long
)
