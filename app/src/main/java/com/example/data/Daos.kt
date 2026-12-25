package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SourceSiteDao {
    @Query("SELECT * FROM source_sites ORDER BY displayOrder ASC, name ASC")
    fun observeAll(): Flow<List<SourceSiteEntity>>

    @Query("SELECT * FROM source_sites ORDER BY displayOrder ASC, name ASC")
    suspend fun getAll(): List<SourceSiteEntity>

    @Query("SELECT * FROM source_sites WHERE isEnabled = 1 ORDER BY displayOrder ASC")
    suspend fun getEnabled(): List<SourceSiteEntity>

    @Query("SELECT * FROM source_sites WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SourceSiteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(sources: List<SourceSiteEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(source: SourceSiteEntity)

    @Update
    suspend fun update(source: SourceSiteEntity)

    @Query("UPDATE source_sites SET lastSyncStatus = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: String)

    @Query("UPDATE source_sites SET lastSyncStatus = :status, lastSyncedAt = :syncedAt, itemCount = :count WHERE id = :id")
    suspend fun updateSyncResult(id: String, status: String, syncedAt: Long, count: Int)

    @Query("UPDATE source_sites SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("DELETE FROM source_sites WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM source_sites WHERE id NOT IN (:keepIds)")
    suspend fun deleteExceptIds(keepIds: List<String>)

    @Query("SELECT COUNT(*) FROM source_sites")
    suspend fun count(): Int
}

@Dao
interface MediaItemDao {
    @Query("SELECT * FROM media_items ORDER BY discoveredAt DESC")
    fun observeAll(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE isBookmarked = 1 ORDER BY lastOpenedAt DESC, discoveredAt DESC")
    fun observeBookmarked(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE sourceId = :sourceId ORDER BY discoveredAt DESC")
    fun observeBySource(sourceId: String): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MediaItemEntity?

    @Query("SELECT * FROM media_items WHERE pageUrl = :pageUrl LIMIT 1")
    suspend fun getByPageUrl(pageUrl: String): MediaItemEntity?

    @Query("SELECT id FROM media_items WHERE sourceId = :sourceId")
    suspend fun getIdsForSource(sourceId: String): List<String>

    @Query("SELECT COUNT(*) FROM media_items WHERE sourceId = :sourceId")
    suspend fun countForSource(sourceId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnoreAll(items: List<MediaItemEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: MediaItemEntity)

    @Query("UPDATE media_items SET isBookmarked = :bookmarked WHERE id = :id")
    suspend fun setBookmarked(id: String, bookmarked: Boolean)

    @Query("UPDATE media_items SET lastOpenedAt = :timestamp, isNew = 0 WHERE id = :id")
    suspend fun markOpened(id: String, timestamp: Long)

    @Query("UPDATE media_items SET isNew = 0 WHERE sourceId = :sourceId")
    suspend fun clearNewFlags(sourceId: String)

    @Query("UPDATE media_items SET posterUrl = :posterUrl WHERE id = :id AND posterUrl = ''")
    suspend fun backfillPoster(id: String, posterUrl: String)

    @Query("DELETE FROM media_items WHERE sourceId = :sourceId AND isBookmarked = 0")
    suspend fun deleteUnbookmarkedForSource(sourceId: String)

    @Query("DELETE FROM media_items WHERE sourceId NOT IN (:keepIds)")
    suspend fun deleteAllNotFromSources(keepIds: List<String>)

    @Query("SELECT * FROM media_items")
    suspend fun getAllSnapshot(): List<MediaItemEntity>

    @Query("DELETE FROM media_items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)
}

@Dao
interface WatchHistoryDao {
    @Query("SELECT * FROM watch_history ORDER BY watchedAt DESC LIMIT 50")
    fun observeRecent(): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): WatchHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: WatchHistoryEntity)

    @Query("DELETE FROM watch_history WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM watch_history")
    suspend fun clearAll()
}
