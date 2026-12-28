package com.application.multiflix.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchlistDao {
    @Query("SELECT * FROM watchlist ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<WatchlistEntity>>

    @Query("SELECT id FROM watchlist")
    fun observeIds(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM watchlist WHERE id = :id)")
    suspend fun exists(id: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WatchlistEntity)

    @Query("DELETE FROM watchlist WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface RecentDao {
    @Query("SELECT * FROM recent ORDER BY lastOpenedAt DESC LIMIT 20")
    fun observeRecent(): Flow<List<RecentEntity>>

    @Query("SELECT * FROM recent WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): RecentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecentEntity)

    @Query("DELETE FROM recent WHERE id NOT IN (SELECT id FROM recent ORDER BY lastOpenedAt DESC LIMIT 20)")
    suspend fun trim()
}

@Dao
interface CatalogCacheDao {
    @Query("SELECT * FROM catalog_cache WHERE cacheKey = :key LIMIT 1")
    suspend fun get(key: String): CatalogCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: CatalogCacheEntity)

    @Query("DELETE FROM catalog_cache WHERE cachedAt < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)
}

@Dao
interface IntroSegmentDao {
    @Query("SELECT * FROM intro_segments WHERE contentKey = :contentKey LIMIT 1")
    suspend fun get(contentKey: String): IntroSegmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: IntroSegmentEntity)

    @Query("DELETE FROM intro_segments WHERE contentKey = :contentKey")
    suspend fun delete(contentKey: String)
}
