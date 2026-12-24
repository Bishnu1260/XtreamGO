package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.CastMember
import com.example.data.model.CategoryItem
import com.example.data.model.CategoryScope
import com.example.data.model.Episode
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.data.model.RelatedVideo
import com.example.data.model.VideoSourceType
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

@Entity(tableName = "admin_catalog_items")
data class AdminCatalogEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val type: String, // MOVIE, SHORT_DRAMA, LIVE_TV
    val posterUrl: String,
    val backdropUrl: String,
    val rating: Double,
    val year: String,
    val duration: String,
    val synopsis: String,
    val genresCsv: String,
    val castCsv: String,
    val videoUrl: String,
    val episodesJson: String = "",
    val isLive: Boolean,
    val country: String,
    val channelNumber: String,
    val language: String,
    val viewerCount: String,
    val currentShow: String,
    val nextShow: String,
    val provider: String,
    val showFirstOnHome: Boolean,
    val homePriority: Long,
    val updatedAt: Long = System.currentTimeMillis(),
    val castMembersJson: String = "",
    val releaseDate: String = "",
    val director: String = "",
    val producersCsv: String = "",
    val sourceType: String = VideoSourceType.DIRECT_URL.name,
    val externalPackageName: String = "",
    val fallbackUrl: String = "",
    val relatedVideosJson: String = "",
    val categoriesCsv: String = "",
    val pinSection: String = "HERO",
    val pinOrder: Int = 0,
    val createdAtMs: Long = 0L
) {
    fun toMediaItem(): MediaItem {
        val mediaType = when (type.uppercase()) {
            "MOVIE" -> MediaType.MOVIE
            "SHORT_DRAMA" -> MediaType.SHORT_DRAMA
            "LIVE_TV" -> MediaType.LIVE_TV
            else -> if (isLive) MediaType.LIVE_TV else MediaType.MOVIE
        }
        val genresList = genresCsv.split("|").map { it.trim() }.filter { it.isNotEmpty() }
        val categoriesList = categoriesCsv.split("|").map { it.trim() }.filter { it.isNotEmpty() }
        val producersList = producersCsv.split("|").map { it.trim() }.filter { it.isNotEmpty() }
        val parsedCastMembers = deserializeCastMembers(castMembersJson)
        val parsedRelatedVideos = deserializeRelatedVideos(relatedVideosJson)
        val rawCastList = castCsv.split("|").map { it.trim() }.filter { it.isNotEmpty() }
        val castList = if (rawCastList.isNotEmpty()) {
            rawCastList
        } else {
            parsedCastMembers.map { it.name }.filter { it.isNotBlank() }
        }
        val parsedEpisodes = deserializeEpisodes(
            rawJson = episodesJson,
            fallbackIdPrefix = id,
            fallbackTitle = title,
            fallbackDuration = duration,
            fallbackStreamUrl = videoUrl,
            fallbackThumbnail = backdropUrl.ifBlank { posterUrl }
        )
        val autoEpisodes = when {
            parsedEpisodes.isNotEmpty() -> parsedEpisodes
            mediaType == MediaType.SHORT_DRAMA -> listOf(
                Episode(
                    id = "${id}_ep1",
                    episodeNumber = 1,
                    seasonNumber = 1,
                    title = "$title - Part 1",
                    duration = duration.ifBlank { "3m" },
                    streamUrl = videoUrl,
                    thumbnail = backdropUrl.ifBlank { posterUrl }
                )
            )
            else -> emptyList()
        }

        return MediaItem(
            id = id,
            title = title,
            type = mediaType,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            rating = rating,
            year = year,
            releaseDate = releaseDate.ifBlank { year },
            duration = duration,
            synopsis = synopsis,
            genres = genresList,
            categories = categoriesList,
            director = director,
            producers = producersList,
            cast = castList,
            castMembers = parsedCastMembers,
            relatedVideos = parsedRelatedVideos,
            videoUrl = videoUrl.ifBlank { autoEpisodes.firstOrNull()?.streamUrl.orEmpty() },
            sourceType = VideoSourceType.fromName(sourceType),
            externalPackageName = externalPackageName,
            fallbackUrl = fallbackUrl,
            episodes = autoEpisodes,
            isLive = isLive,
            country = country,
            channelNumber = channelNumber,
            language = language,
            viewerCount = viewerCount,
            currentShow = currentShow,
            nextShow = nextShow,
            provider = provider,
            showFirstOnHome = showFirstOnHome,
            homePriority = homePriority,
            pinSection = pinSection.ifBlank { "HERO" },
            pinOrder = pinOrder,
            createdAtMs = if (createdAtMs > 0L) createdAtMs else updatedAt,
            updatedAtMs = updatedAt,
            networkOwner = provider.ifBlank { if (isLive) "XtreamGO Broadcast Network" else "" }
        )
    }

    companion object {
        private val moshi: Moshi by lazy {
            Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()
        }

        private val episodeListAdapter by lazy {
            val type = Types.newParameterizedType(List::class.java, Episode::class.java)
            moshi.adapter<List<Episode>>(type)
        }

        private val castMemberListAdapter by lazy {
            val type = Types.newParameterizedType(List::class.java, CastMember::class.java)
            moshi.adapter<List<CastMember>>(type)
        }

        private val relatedVideoListAdapter by lazy {
            val type = Types.newParameterizedType(List::class.java, RelatedVideo::class.java)
            moshi.adapter<List<RelatedVideo>>(type)
        }

        fun serializeRelatedVideos(videos: List<RelatedVideo>): String {
            val clean = videos.filter { it.watchUrl.isNotBlank() || it.key.isNotBlank() }
            if (clean.isEmpty()) return ""
            return try {
                relatedVideoListAdapter.toJson(clean.take(10)) ?: ""
            } catch (_: Throwable) {
                ""
            }
        }

        fun deserializeRelatedVideos(rawJson: String): List<RelatedVideo> {
            if (rawJson.isBlank()) return emptyList()
            return try {
                relatedVideoListAdapter.fromJson(rawJson).orEmpty()
                    .filter { it.watchUrl.isNotBlank() || it.key.isNotBlank() }
            } catch (_: Throwable) {
                emptyList()
            }
        }

        fun serializeCastMembers(members: List<CastMember>): String {
            val clean = members.filter { it.name.isNotBlank() }
            if (clean.isEmpty()) return ""
            return try {
                castMemberListAdapter.toJson(clean) ?: ""
            } catch (_: Throwable) {
                ""
            }
        }

        fun deserializeCastMembers(rawJson: String): List<CastMember> {
            if (rawJson.isBlank()) return emptyList()
            return try {
                castMemberListAdapter.fromJson(rawJson).orEmpty()
                    .filter { it.name.isNotBlank() }
                    .map {
                        CastMember(
                            name = it.name.trim(),
                            role = it.role.trim(),
                            imageUrl = it.imageUrl.trim()
                        )
                    }
            } catch (_: Throwable) {
                emptyList()
            }
        }

        fun serializeEpisodes(episodes: List<Episode>): String {
            if (episodes.isEmpty()) return ""
            return try {
                val normalized = episodes.mapIndexed { idx, ep ->
                    ep.copy(
                        episodeNumber = if (ep.episodeNumber > 0) ep.episodeNumber else idx + 1,
                        seasonNumber = ep.seasonNumber.coerceAtLeast(1)
                    )
                }
                episodeListAdapter.toJson(normalized) ?: ""
            } catch (_: Throwable) {
                ""
            }
        }

        fun deserializeEpisodes(
            rawJson: String,
            fallbackIdPrefix: String,
            fallbackTitle: String,
            fallbackDuration: String,
            fallbackStreamUrl: String,
            fallbackThumbnail: String
        ): List<Episode> {
            if (rawJson.isBlank()) return emptyList()
            return try {
                val decoded = episodeListAdapter.fromJson(rawJson).orEmpty()
                decoded.mapIndexed { idx, ep ->
                    val epNum = if (ep.episodeNumber > 0) ep.episodeNumber else idx + 1
                    Episode(
                        id = ep.id.ifBlank { "${fallbackIdPrefix}_ep$epNum" },
                        episodeNumber = epNum,
                        seasonNumber = ep.seasonNumber.coerceAtLeast(1),
                        title = ep.title.ifBlank { "$fallbackTitle - Part $epNum" },
                        duration = ep.duration.ifBlank { fallbackDuration.ifBlank { "3m" } },
                        streamUrl = ep.streamUrl.ifBlank { fallbackStreamUrl },
                        thumbnail = ep.thumbnail.ifBlank { fallbackThumbnail }
                    )
                }.sortedBy { it.episodeNumber }
            } catch (_: Throwable) {
                emptyList()
            }
        }

        fun fromMediaItem(item: MediaItem): AdminCatalogEntity {
            val mergedCastNames = (item.cast + item.castMembers.map { it.name })
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            val now = System.currentTimeMillis()
            val safeCreatedAt = if (item.createdAtMs > 0L) item.createdAtMs else now
            val safeUpdatedAt = if (item.updatedAtMs > 0L) item.updatedAtMs else now
            return AdminCatalogEntity(
                id = item.id,
                title = item.title,
                type = item.type.name,
                posterUrl = item.posterUrl,
                backdropUrl = item.backdropUrl,
                rating = item.rating,
                year = item.year,
                duration = item.duration,
                synopsis = item.synopsis,
                genresCsv = item.genres.joinToString("|"),
                castCsv = mergedCastNames.joinToString("|"),
                videoUrl = item.videoUrl.ifBlank { item.episodes.firstOrNull()?.streamUrl.orEmpty() },
                episodesJson = serializeEpisodes(item.episodes),
                isLive = item.isLive,
                country = item.country,
                channelNumber = item.channelNumber,
                language = item.language,
                viewerCount = item.viewerCount,
                currentShow = item.currentShow,
                nextShow = item.nextShow,
                provider = item.provider,
                showFirstOnHome = item.showFirstOnHome,
                homePriority = item.homePriority,
                updatedAt = safeUpdatedAt,
                castMembersJson = serializeCastMembers(item.castMembers),
                releaseDate = item.releaseDate,
                director = item.director,
                producersCsv = item.producers.joinToString("|"),
                sourceType = item.sourceType.name,
                externalPackageName = item.externalPackageName,
                fallbackUrl = item.fallbackUrl,
                relatedVideosJson = serializeRelatedVideos(item.relatedVideos),
                categoriesCsv = item.categories.map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString("|"),
                pinSection = item.pinSection.ifBlank { "HERO" },
                pinOrder = item.pinOrder,
                createdAtMs = safeCreatedAt
            )
        }
    }
}

@Entity(tableName = "deleted_media_ids")
data class DeletedMediaEntity(
    @PrimaryKey
    val id: String,
    val deletedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "home_pin_overrides")
data class HomePinEntity(
    @PrimaryKey
    val id: String,
    val homePriority: Long
)

@Entity(tableName = "admin_categories")
data class AdminCategoryEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val scope: String = CategoryScope.ALL.name,
    val sortOrder: Int = 0,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun toCategoryItem(): CategoryItem = CategoryItem(
        id = id,
        name = name,
        scope = CategoryScope.fromName(scope),
        order = sortOrder,
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs
    )

    companion object {
        fun fromCategoryItem(item: CategoryItem): AdminCategoryEntity {
            val now = System.currentTimeMillis()
            return AdminCategoryEntity(
                id = item.id,
                name = item.name.trim(),
                scope = item.scope.name,
                sortOrder = item.order,
                createdAtMs = if (item.createdAtMs > 0L) item.createdAtMs else now,
                updatedAtMs = if (item.updatedAtMs > 0L) item.updatedAtMs else now
            )
        }
    }
}
