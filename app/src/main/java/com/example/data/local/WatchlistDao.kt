package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchlistDao {

    @Query("SELECT * FROM watchlist_items ORDER BY addedAt DESC")
    fun getAllWatchlistItems(): Flow<List<WatchlistItem>>

    @Query("SELECT * FROM watchlist_items WHERE type = :type ORDER BY addedAt DESC")
    fun getWatchlistItemsByType(type: String): Flow<List<WatchlistItem>>

    @Query("SELECT * FROM watchlist_items WHERE isLive = 1 ORDER BY addedAt DESC")
    fun getWatchlistChannels(): Flow<List<WatchlistItem>>

    @Query("SELECT * FROM watchlist_items WHERE isLive = 0 ORDER BY addedAt DESC")
    fun getWatchlistVod(): Flow<List<WatchlistItem>>

    @Query("SELECT EXISTS(SELECT 1 FROM watchlist_items WHERE id = :id)")
    fun isItemInWatchlist(id: String): Flow<Boolean>

    @Query("SELECT * FROM watchlist_items WHERE id = :id LIMIT 1")
    suspend fun getWatchlistItemById(id: String): WatchlistItem?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWatchlistItem(item: WatchlistItem)

    @Delete
    suspend fun deleteWatchlistItem(item: WatchlistItem)

    @Query("DELETE FROM watchlist_items WHERE id = :id")
    suspend fun deleteWatchlistItemById(id: String)

    @Query("DELETE FROM watchlist_items")
    suspend fun clearWatchlist()

    @Query("SELECT COUNT(*) FROM watchlist_items")
    fun getWatchlistCount(): Flow<Int>
}
