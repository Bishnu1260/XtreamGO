package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class MediaType {
    MOVIE, SHORT_DRAMA, LIVE_TV
}

enum class VideoSourceType(val label: String) {
    DIRECT_URL("Direct Video URL"),
    WEB_EMBED("Website / Web Embed URL"),
    EXTERNAL_APP("External App / Deep Link");

    companion object {
        fun fromName(raw: String?): VideoSourceType {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == clean } ?: DIRECT_URL
        }
    }
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class FastDownloadItem(
    val id: String = "",
    val mediaId: String = "",
    val title: String = "",
    val seriesTitle: String = "",
    val episodeId: String = "",
    val episodeNumber: Int = 0,
    val episodeTitle: String = "",
    val totalEpisodesInSeries: Int = 0,
    val type: MediaType = MediaType.MOVIE,
    val posterUrl: String = "",
    val sourceUrl: String = "",
    val localFilePath: String = "",
    val quality: String = "1080p Full HD",
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progressPercent: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val activeConnections: Int = 24,
    val errorMessage: String = "",
    val workId: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

data class Episode(
    val id: String = "",
    val episodeNumber: Int = 1,
    val seasonNumber: Int = 1,
    val title: String = "",
    val duration: String = "24m",
    val streamUrl: String = "",
    val thumbnail: String = ""
)

data class CastMember(
    val name: String = "",
    val role: String = "",
    val imageUrl: String = ""
)

data class RelatedVideo(
    val id: String = "",
    val key: String = "",
    val name: String = "",
    val site: String = "YouTube",
    val type: String = "Trailer",
    val official: Boolean = true,
    val thumbnailUrl: String = "",
    val watchUrl: String = ""
)

enum class CategoryScope(val label: String) {
    ALL("Movies & Live TV"),
    MOVIE("Movies"),
    SHORT_DRAMA("Short Dramas"),
    LIVE_TV("Live TV");

    companion object {
        fun fromName(raw: String?): CategoryScope {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == clean } ?: ALL
        }
    }
}

data class CategoryItem(
    val id: String = "",
    val name: String = "",
    val scope: CategoryScope = CategoryScope.ALL,
    val order: Int = 0,
    val isDeleted: Boolean = false,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
)

data class MediaItem(
    val id: String = "",
    val tmdbId: Int? = null,
    val title: String = "",
    val type: MediaType = MediaType.MOVIE,
    val posterUrl: String = "",
    val cleanPosterUrl: String = "",
    val backdropUrl: String = "",
    val rating: Double = 8.5,
    val year: String = "2026",
    val releaseDate: String = "",
    val duration: String = "2h 15m",
    val synopsis: String = "",
    val genres: List<String> = emptyList(),
    val categories: List<String> = emptyList(),
    val director: String = "",
    val producers: List<String> = emptyList(),
    val cast: List<String> = emptyList(),
    val castMembers: List<CastMember> = emptyList(),
    val relatedVideos: List<RelatedVideo> = emptyList(),
    val videoUrl: String = "",
    val externalWatchUrl: String = "",
    val sourceType: VideoSourceType = VideoSourceType.DIRECT_URL,
    val externalPackageName: String = "",
    val fallbackUrl: String = "",
    val episodes: List<Episode> = emptyList(),
    val isLive: Boolean = false,
    val country: String = "IN",
    val channelNumber: String = "",
    val language: String = "Hindi",
    val viewerCount: String = "124K",
    val currentShow: String = "Live Broadcast",
    val nextShow: String = "Upcoming Program",
    val provider: String = "", // Disney+, Netflix, Prime Video, Xtream, IPTV-Org
    val showFirstOnHome: Boolean = false,
    val homePriority: Long = 0L,
    val pinSection: String = "HERO", // "HERO" or "SPOTLIGHT"
    val pinOrder: Int = 0,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val userAgent: String = "",
    val referrer: String = "",
    val streamSource: String = "",
    val networkOwner: String = "",
    val mediaKind: String = "movie" // "movie" or "tv"
) {
    /** Offline downloads are permitted ONLY for direct authorized MP4/HLS streams, never for third-party iframe embeds. */
    val supportsOfflineDownload: Boolean
        get() = !isLive &&
            sourceType == VideoSourceType.DIRECT_URL &&
            (videoUrl.isNotBlank() || episodes.any { it.streamUrl.isNotBlank() })
}

@IgnoreExtraProperties
data class UserProfile(
    val userId: String = "",
    val displayName: String = "Xtream User",
    val email: String = "",
    val avatarUrl: String = "",
    val bio: String = "",
    val membership: String = "XtreamGO Elite",
    val streamingQuality: String = "1080p Full HD",
    val audioLanguage: String = "English / Hindi",
    val parentalControlsEnabled: Boolean = false,
    val parentalPin: String = "0000",
    val isActivated: Boolean = true,
    val emailVerified: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class FavoriteItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = "movie",
    val posterUrl: String = "",
    val rating: Double = 8.0,
    val year: String = "2026",
    val genre: String = "Action",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class WatchHistory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val itemId: String = "",
    val title: String = "",
    val category: String = "movie",
    val posterUrl: String = "",
    val playbackPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val episodeTitle: String = "",
    val seasonNumber: Int = 1,
    val episodeNumber: Int = 1,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class DownloadRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val itemId: String = "",
    val title: String = "",
    val quality: String = "1080p Full HD",
    val sizeBytes: Long = 1420000000L,
    val status: String = "completed",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class SystemMetrics(
    val activeStreams: Int = 54,
    val cdnLatencyMs: Int = 26,
    val uptimePercentage: Double = 99.98,
    val totalUsers: Int = 28410,
    val serverHealth: String = "OPTIMAL"
)

data class Announcement(
    val id: String = "announcement_1",
    val title: String = "",
    val message: String = "",
    val active: Boolean = false,
    val timestamp: Long = 0L
)

data class AppNotification(
    val id: String = "",
    val subject: String = "",
    val salutation: String = "Dear XtreamGO Viewer,",
    val mainBody: String = "",
    val endingLines: String = "Warm regards,\nXtreamGO Developer\nXtreamGO 4K OTT & Live TV",
    val senderName: String = "XtreamGO Developer",
    val timestampMs: Long = System.currentTimeMillis(),
    val active: Boolean = true
)

