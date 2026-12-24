package com.example.data.repository

import com.example.data.local.WatchlistDao
import com.example.data.local.WatchlistItem
import com.example.data.model.MediaItem
import kotlinx.coroutines.flow.Flow

class WatchlistRepository(private val watchlistDao: WatchlistDao) {

    val allWatchlist: Flow<List<WatchlistItem>> = watchlistDao.getAllWatchlistItems()
    val watchlistChannels: Flow<List<WatchlistItem>> = watchlistDao.getWatchlistChannels()
    val watchlistVod: Flow<List<WatchlistItem>> = watchlistDao.getWatchlistVod()
    val watchlistCount: Flow<Int> = watchlistDao.getWatchlistCount()

    fun isWatchlisted(id: String): Flow<Boolean> = watchlistDao.isItemInWatchlist(id)

    suspend fun addToWatchlist(item: MediaItem) {
        val watchlistItem = WatchlistItem.fromMediaItem(item)
        watchlistDao.insertWatchlistItem(watchlistItem)
    }

    suspend fun removeFromWatchlist(id: String) {
        watchlistDao.deleteWatchlistItemById(id)
    }

    suspend fun toggleWatchlist(item: MediaItem): Boolean {
        val existing = watchlistDao.getWatchlistItemById(item.id)
        return if (existing != null) {
            watchlistDao.deleteWatchlistItemById(item.id)
            false
        } else {
            watchlistDao.insertWatchlistItem(WatchlistItem.fromMediaItem(item))
            true
        }
    }

    suspend fun clearAll() {
        watchlistDao.clearWatchlist()
    }
}
