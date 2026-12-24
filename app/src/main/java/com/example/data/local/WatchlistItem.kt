package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.MediaItem
import com.example.data.model.MediaType

@Entity(tableName = "watchlist_items")
data class WatchlistItem(
    @PrimaryKey
    val id: String,
    val title: String,
    val type: String, // MOVIE, SHORT_DRAMA, LIVE_TV
    val posterUrl: String,
    val backdropUrl: String,
    val rating: Double,
    val year: String,
    val genre: String,
    val synopsis: String,
    val isLive: Boolean,
    val videoUrl: String,
    val channelNumber: String = "",
    val addedAt: Long = System.currentTimeMillis()
) {
    fun toMediaItem(): MediaItem {
        val mediaType = when (type.uppercase()) {
            "MOVIE" -> MediaType.MOVIE
            "SHORT_DRAMA" -> MediaType.SHORT_DRAMA
            "LIVE_TV" -> MediaType.LIVE_TV
            else -> if (isLive) MediaType.LIVE_TV else MediaType.MOVIE
        }
        return MediaItem(
            id = id,
            title = title,
            type = mediaType,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            rating = rating,
            year = year,
            genres = listOf(genre),
            synopsis = synopsis,
            isLive = isLive,
            videoUrl = videoUrl,
            channelNumber = channelNumber
        )
    }

    companion object {
        fun fromMediaItem(item: MediaItem): WatchlistItem {
            return WatchlistItem(
                id = item.id,
                title = item.title,
                type = item.type.name,
                posterUrl = item.posterUrl,
                backdropUrl = item.backdropUrl,
                rating = item.rating,
                year = item.year,
                genre = item.genres.firstOrNull() ?: if (item.isLive) "Live TV" else "Entertainment",
                synopsis = item.synopsis,
                isLive = item.isLive,
                videoUrl = item.videoUrl,
                channelNumber = item.channelNumber,
                addedAt = System.currentTimeMillis()
            )
        }
    }
}
