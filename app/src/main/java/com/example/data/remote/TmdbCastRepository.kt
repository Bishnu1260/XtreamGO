package com.example.data.remote

import com.example.BuildConfig
import com.example.data.model.CastMember
import com.example.data.model.Episode
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.data.model.RelatedVideo
import com.example.util.XtreamNetworkClient
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Base64
import java.util.Locale
import java.util.concurrent.TimeUnit

data class TmdbSearchMatch(
    val tmdbId: Int,
    val resolvedMediaKind: String, // "movie" or "tv"
    val matchedTitle: String,
    val releaseYear: String,
    val posterUrl: String,
    val backdropUrl: String,
    val overview: String,
    val rating: Double?,
    val releaseDate: String = "",
    val originalLanguage: String = ""
)

data class TmdbAutoFillResult(
    val tmdbId: Int,
    val matchedTitle: String,
    val releaseYear: String,
    val posterUrl: String,
    val backdropUrl: String,
    val overview: String,
    val rating: Double?,
    val castMembers: List<CastMember>,
    val releaseDate: String = "",
    val duration: String = "",
    val director: String = "",
    val producers: List<String> = emptyList(),
    val language: String = "",
    val genres: List<String> = emptyList(),
    val mediaKind: String = "movie",
    val relatedVideos: List<RelatedVideo> = emptyList()
)

data class TmdbCrewSummary(
    val directors: List<String> = emptyList(),
    val producers: List<String> = emptyList()
)

data class TmdbMovieDetailPayload(
    val tmdbId: Int,
    val title: String,
    val overview: String,
    val releaseDate: String,
    val releaseYear: String,
    val runtimeFormatted: String,
    val rating: Double,
    val genres: List<String>,
    val posterUrl: String,
    val cleanPosterUrl: String = "",
    val backdropUrl: String,
    val homepageUrl: String,
    val language: String,
    val directors: List<String> = emptyList(),
    val producers: List<String> = emptyList()
)

class TmdbCastRepository(
    private val httpClient: OkHttpClient = defaultHttpClient
) {

    @Volatile
    var testAutoFillOverride: (suspend (String, MediaType) -> TmdbAutoFillResult?)? = null

    @Volatile
    var testSearchMatchesOverride: (suspend (String, MediaType) -> List<TmdbSearchMatch>)? = null

    @Volatile
    var testTrendingOverride: (suspend (Int) -> Result<List<MediaItem>>)? = null

    @Volatile
    var testTrendingAllOverride: (suspend (Int) -> Result<List<MediaItem>>)? = null

    @Volatile
    var testSearchMoviesOverride: (suspend (String, Int) -> Result<List<MediaItem>>)? = null

    @Volatile
    var testMovieDetailOverride: (suspend (Int) -> Result<MediaItem>)? = null

    @Volatile
    var testTvDetailOverride: (suspend (Int) -> Result<MediaItem>)? = null

    @Volatile
    var testRelatedOverride: (suspend (Int, String) -> Result<List<MediaItem>>)? = null

    @Volatile
    var testNowPlayingOverride: (suspend (Int) -> Result<List<MediaItem>>)? = null

    @Volatile
    var testPopularOverride: (suspend (Int) -> Result<List<MediaItem>>)? = null

    @Volatile
    var testTopRatedOverride: (suspend (Int) -> Result<List<MediaItem>>)? = null

    @Volatile
    var testTopRatedShortDramasOverride: (suspend (Int) -> Result<List<MediaItem>>)? = null

    @Volatile
    var testUpcomingOverride: (suspend (Int) -> Result<List<MediaItem>>)? = null

    @Volatile
    var testBollywoodOverride: (suspend (Int) -> Result<List<MediaItem>>)? = null

    @Volatile
    var testHindiDubbedOverride: (suspend (Int) -> Result<List<MediaItem>>)? = null

    companion object {
        private const val TMDB_BASE_URL = "https://api.themoviedb.org/3"
        const val TMDB_IMAGE_BASE = "https://image.tmdb.org/t/p/"
        const val TMDB_PROFILE_IMAGE_BASE = "https://image.tmdb.org/t/p/w185"
        const val TMDB_POSTER_IMAGE_BASE = "https://image.tmdb.org/t/p/w780"
        const val TMDB_BACKDROP_IMAGE_BASE = "https://image.tmdb.org/t/p/w1280"

        private val moshi: Moshi by lazy { Moshi.Builder().build() }
        private val jsonMapAdapter by lazy {
            val type = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
            moshi.adapter<Map<String, Any?>>(type)
        }

        private fun parseJsonObjectMap(rawJson: String): Map<String, Any?>? {
            if (rawJson.isBlank()) return null
            return try {
                jsonMapAdapter.fromJson(rawJson)
            } catch (_: Throwable) {
                null
            }
        }

        private fun Map<*, *>.str(key: String): String = (this[key] as? String)?.trim().orEmpty()
        private fun Map<*, *>.intVal(key: String, default: Int = 0): Int = (this[key] as? Number)?.toInt() ?: default
        private fun Map<*, *>.doubleVal(key: String, default: Double = 0.0): Double = (this[key] as? Number)?.toDouble() ?: default
        private fun Map<*, *>.boolVal(key: String, default: Boolean = false): Boolean = (this[key] as? Boolean) ?: default
        private fun Map<*, *>.objList(key: String): List<Map<*, *>> =
            (this[key] as? List<*>)?.mapNotNull { it as? Map<*, *> }.orEmpty()

        private val TMDB_MOVIE_GENRE_MAP = mapOf(
            28 to "Action",
            12 to "Adventure",
            16 to "Animation",
            35 to "Comedy",
            80 to "Crime",
            99 to "Documentary",
            18 to "Drama",
            10751 to "Family",
            14 to "Fantasy",
            36 to "History",
            27 to "Horror",
            10402 to "Music",
            9648 to "Mystery",
            10749 to "Romance",
            878 to "Sci-Fi",
            10770 to "TV Movie",
            53 to "Thriller",
            10752 to "War",
            37 to "Western"
        )

        private val TMDB_TV_GENRE_MAP = mapOf(
            10759 to "Action & Adventure",
            16 to "Animation",
            35 to "Comedy",
            80 to "Crime",
            99 to "Documentary",
            18 to "Drama",
            10751 to "Family",
            10762 to "Kids",
            9648 to "Mystery",
            10763 to "News",
            10764 to "Reality",
            10765 to "Sci-Fi & Fantasy",
            10766 to "Soap",
            10767 to "Talk",
            10768 to "War & Politics",
            37 to "Western"
        )

        private val ANIME_KEYWORD_REGEX = Regex(
            "\\b(anime|shonen|seinen|isekai|crunchyroll|naruto|boruto|one piece|jujutsu kaisen|demon slayer|kimetsu|attack on titan|shingeki|dragon ball|my hero academia|chainsaw man|solo leveling|spy x family|death note|fullmetal alchemist|hunter x hunter|bleach: thousand|bleach|pokemon|pokémon|ghibli|spirited away|suzume|your name\\.|kimi no na wa|evangelion|cowboy bebop|dandadan|blue lock|frieren|kaiju no\\. 8|tokyo ghoul|mob psycho|vinland saga|haikyu)\\b",
            RegexOption.IGNORE_CASE
        )

        fun isAnimeContent(
            title: String,
            originalTitle: String = "",
            overview: String = "",
            genreIds: List<Int> = emptyList(),
            genres: List<String> = emptyList(),
            originalLanguage: String = "",
            originCountries: List<String> = emptyList()
        ): Boolean {
            val lang = originalLanguage.trim().lowercase()
            val hasAnimationGenre = 16 in genreIds ||
                10762 in genreIds && lang == "ja" ||
                genres.any { it.equals("Animation", ignoreCase = true) || it.contains("anime", ignoreCase = true) }
            val isJapaneseOrigin = lang == "ja" ||
                lang == "japanese" ||
                originCountries.any { it.equals("JP", ignoreCase = true) }
            if (genres.any { it.contains("anime", ignoreCase = true) }) return true
            if (isJapaneseOrigin && hasAnimationGenre) return true
            val combinedText = "$title $originalTitle $overview"
            return ANIME_KEYWORD_REGEX.containsMatchIn(combinedText)
        }

        fun isAnimeItem(item: MediaItem): Boolean {
            return isAnimeContent(
                title = item.title,
                overview = item.synopsis,
                genres = item.genres,
                originalLanguage = item.language,
                originCountries = listOf(item.country)
            )
        }

        private val defaultHttpClient: OkHttpClient
            get() = XtreamNetworkClient.sharedHttpClient

        fun formatRuntimeMinutes(runtimeMinutes: Int): String {
            if (runtimeMinutes <= 0) return "Feature Film"
            val hours = runtimeMinutes / 60
            val mins = runtimeMinutes % 60
            return when {
                hours > 0 && mins > 0 -> "${hours}h ${mins}m"
                hours > 0 -> "${hours}h"
                else -> "${mins}m"
            }
        }

        fun formatLanguageName(isoCode: String?): String {
            val clean = isoCode?.trim()?.lowercase().orEmpty()
            if (clean.isBlank()) return "English"
            return when (clean) {
                "en" -> "English"
                "hi" -> "Hindi"
                "ne" -> "Nepali"
                "ko" -> "Korean"
                "ja" -> "Japanese"
                "es" -> "Spanish"
                "fr" -> "French"
                "ta" -> "Tamil"
                "te" -> "Telugu"
                else -> Locale(clean).getDisplayLanguage(Locale.ENGLISH)
                    .ifBlank { clean.uppercase() }
                    .replaceFirstChar { it.uppercase() }
            }
        }

        fun buildImageUrl(path: String?, size: String = "w780"): String {
            val clean = path?.trim().orEmpty()
            if (clean.isBlank() || clean == "null") return ""
            if (clean.startsWith("http", ignoreCase = true)) return clean
            val safeSize = when (size.trim().lowercase()) {
                "w185", "w342", "w500", "w780", "w1280", "original" -> size.trim().lowercase()
                else -> "w780"
            }
            val normalized = if (clean.startsWith("/")) clean else "/$clean"
            return "$TMDB_IMAGE_BASE$safeSize$normalized"
        }

        fun buildProfileImageUrl(profilePath: String?): String =
            buildImageUrl(profilePath, size = "w185")

        fun buildPosterImageUrl(posterPath: String?, isBackdrop: Boolean = false): String =
            buildImageUrl(posterPath, size = if (isBackdrop) "w1280" else "w780")

        fun resolveTmdbExternalWatchUrl(
            tmdbId: Int,
            homepageUrl: String = "",
            relatedVideos: List<RelatedVideo> = emptyList(),
            mediaKind: String = "movie"
        ): String {
            val cleanHomepage = homepageUrl.trim()
            if (cleanHomepage.startsWith("https://", ignoreCase = true) ||
                cleanHomepage.startsWith("http://", ignoreCase = true)
            ) {
                return cleanHomepage
            }
            val firstVideo = relatedVideos.firstOrNull { it.watchUrl.startsWith("http", ignoreCase = true) }
            if (firstVideo != null) {
                return firstVideo.watchUrl
            }
            val normalizedKind = if (mediaKind.equals("tv", ignoreCase = true)) "tv" else "movie"
            return "https://www.themoviedb.org/$normalizedKind/$tmdbId/watch"
        }

        fun parseSearchMatchesJson(
            rawJson: String,
            defaultKind: String,
            limit: Int = 20
        ): List<TmdbSearchMatch> {
            val root = parseJsonObjectMap(rawJson) ?: return emptyList()
            val results = root.objList("results")
            val matches = mutableListOf<TmdbSearchMatch>()
            val seenKeys = mutableSetOf<String>()
            for (item in results) {
                val rawKind = item.str("media_type").lowercase()
                if (rawKind == "person") continue
                val kind = when (rawKind) {
                    "movie", "tv" -> rawKind
                    else -> defaultKind
                }
                val tmdbId = item.intVal("id", -1)
                if (tmdbId <= 0) continue
                val key = "${kind}_$tmdbId"
                if (!seenKeys.add(key)) continue

                val matchedTitle = item.str("title")
                    .ifBlank { item.str("name") }
                    .ifBlank { item.str("original_title") }
                    .ifBlank { item.str("original_name") }
                if (matchedTitle.isBlank()) continue

                val origTitle = item.str("original_title").ifBlank { item.str("original_name") }
                val overview = item.str("overview")
                val origLang = item.str("original_language")
                val genreIds = (item["genre_ids"] as? List<*>)
                    ?.mapNotNull { (it as? Number)?.toInt() }
                    .orEmpty()
                val originCountries = (item["origin_country"] as? List<*>)
                    ?.mapNotNull { it as? String }
                    .orEmpty()
                if (isAnimeContent(matchedTitle, origTitle, overview, genreIds, emptyList(), origLang, originCountries)) {
                    continue
                }

                val rawDate = item.str("release_date").ifBlank { item.str("first_air_date") }
                val releaseYear = rawDate.take(4).takeIf { it.length == 4 && it.all(Char::isDigit) }.orEmpty()
                val posterUrl = buildPosterImageUrl(item.str("poster_path"), isBackdrop = false)
                val backdropUrl = buildPosterImageUrl(item.str("backdrop_path"), isBackdrop = true)
                val voteAverage = item.doubleVal("vote_average", 0.0)
                    .takeIf { !it.isNaN() && it > 0.0 }
                    ?.let { (kotlin.math.round(it * 10.0) / 10.0).coerceIn(1.0, 10.0) }

                matches.add(
                    TmdbSearchMatch(
                        tmdbId = tmdbId,
                        resolvedMediaKind = kind,
                        matchedTitle = matchedTitle,
                        releaseYear = releaseYear,
                        posterUrl = posterUrl,
                        backdropUrl = backdropUrl,
                        overview = overview,
                        rating = voteAverage,
                        releaseDate = rawDate,
                        originalLanguage = origLang
                    )
                )
                if (matches.size >= limit) break
            }
            return matches
        }

        fun parseSearchMatchJson(rawJson: String, defaultKind: String): TmdbSearchMatch? {
            return parseSearchMatchesJson(rawJson, defaultKind, limit = 1).firstOrNull()
        }

        private fun mapMediaObj(obj: Map<*, *>, forcedKind: String? = null): MediaItem? {
            val rawKind = obj.str("media_type").lowercase()
            if (rawKind == "person") return null
            val kind = forcedKind ?: when {
                rawKind == "tv" -> "tv"
                rawKind == "movie" -> "movie"
                obj.str("title").isNotBlank() || obj.str("original_title").isNotBlank() -> "movie"
                obj.str("name").isNotBlank() || obj.str("original_name").isNotBlank() -> "tv"
                else -> "movie"
            }

            val id = obj.intVal("id", -1)
            if (id <= 0) return null

            val title = if (kind == "tv") {
                obj.str("name").ifBlank { obj.str("original_name") }
            } else {
                obj.str("title").ifBlank { obj.str("original_title") }
            }
            if (title.isBlank()) return null

            val originalTitle = obj.str("original_title").ifBlank { obj.str("original_name") }
            val overview = obj.str("overview")
            val originalLang = obj.str("original_language")
            val originCountries = (obj["origin_country"] as? List<*>)
                ?.mapNotNull { it as? String }
                .orEmpty()
            val genreIds = (obj["genre_ids"] as? List<*>)
                ?.mapNotNull { (it as? Number)?.toInt() }
                .orEmpty()
            val genreMap = if (kind == "tv") TMDB_TV_GENRE_MAP else TMDB_MOVIE_GENRE_MAP
            val genres = genreIds.mapNotNull { genreMap[it] ?: TMDB_MOVIE_GENRE_MAP[it] }
                .ifEmpty { listOf(if (kind == "tv") "Web Series" else "Movie") }

            if (isAnimeContent(title, originalTitle, overview, genreIds, genres, originalLang, originCountries)) {
                return null
            }

            val releaseDate = if (kind == "tv") {
                obj.str("first_air_date").ifBlank { obj.str("release_date") }
            } else {
                obj.str("release_date").ifBlank { obj.str("first_air_date") }
            }
            val releaseYear = releaseDate.take(4)
                .takeIf { it.length == 4 && it.all(Char::isDigit) }
                ?: "2026"

            val posterUrl = buildPosterImageUrl(obj.str("poster_path"), isBackdrop = false)
            val backdropUrl = buildPosterImageUrl(obj.str("backdrop_path"), isBackdrop = true)
                .ifBlank { posterUrl }
            val voteAverage = obj.doubleVal("vote_average", 0.0)
                .takeIf { !it.isNaN() && it > 0.0 }
                ?.let { (kotlin.math.round(it * 10.0) / 10.0).coerceIn(1.0, 10.0) }
                ?: 7.5

            val lang = formatLanguageName(originalLang)
            val prefix = if (kind == "tv") "tmdb_tv_" else "tmdb_movie_"
            return MediaItem(
                id = "$prefix$id",
                tmdbId = id,
                title = title,
                type = MediaType.MOVIE,
                posterUrl = posterUrl,
                backdropUrl = backdropUrl,
                rating = voteAverage,
                year = releaseYear,
                releaseDate = releaseDate.ifBlank { releaseYear },
                duration = if (kind == "tv") "Web Series" else "Feature Film",
                synopsis = overview,
                genres = genres,
                externalWatchUrl = resolveTmdbExternalWatchUrl(tmdbId = id, mediaKind = kind),
                language = lang,
                provider = "XtreamGO",
                country = originCountries.firstOrNull().orEmpty().ifBlank { "INTL" },
                mediaKind = kind
            )
        }

        fun parseMovieListJson(rawJson: String): List<MediaItem> {
            val root = parseJsonObjectMap(rawJson) ?: return emptyList()
            val results = root.objList("results")
            val movies = mutableListOf<MediaItem>()
            for (obj in results) {
                val mediaTypeRaw = obj.str("media_type").lowercase()
                if (mediaTypeRaw == "person" || mediaTypeRaw == "tv") continue
                val mapped = mapMediaObj(obj, forcedKind = "movie")
                if (mapped != null) movies += mapped
            }
            return movies.distinctBy { it.tmdbId }
        }

        fun parseTvListJson(rawJson: String): List<MediaItem> {
            val root = parseJsonObjectMap(rawJson) ?: return emptyList()
            val results = root.objList("results")
            val series = mutableListOf<MediaItem>()
            for (obj in results) {
                val mediaTypeRaw = obj.str("media_type").lowercase()
                if (mediaTypeRaw == "person" || mediaTypeRaw == "movie") continue
                val mapped = mapMediaObj(obj, forcedKind = "tv")
                if (mapped != null) series += mapped
            }
            return series.distinctBy { it.tmdbId }
        }

        fun parseTrendingAllListJson(rawJson: String): List<MediaItem> {
            val root = parseJsonObjectMap(rawJson) ?: return emptyList()
            val results = root.objList("results")
            val items = mutableListOf<MediaItem>()
            for (obj in results) {
                val mapped = mapMediaObj(obj, forcedKind = null)
                if (mapped != null) items += mapped
            }
            return items.distinctBy { "${it.mediaKind}_${it.tmdbId}" }
        }

        fun parseMovieDetailsJson(rawJson: String): TmdbMovieDetailPayload? {
            val obj = parseJsonObjectMap(rawJson) ?: return null
            val tmdbId = obj.intVal("id", -1)
            if (tmdbId <= 0) return null

            val title = obj.str("title").ifBlank { obj.str("original_title") }
            if (title.isBlank()) return null

            val overview = obj.str("overview")
            val releaseDate = obj.str("release_date")
            val releaseYear = releaseDate.take(4)
                .takeIf { it.length == 4 && it.all(Char::isDigit) }
                ?: "2026"
            val runtimeMins = obj.intVal("runtime", 0)
            val runtimeFormatted = formatRuntimeMinutes(runtimeMins)

            val voteAverage = obj.doubleVal("vote_average", 0.0)
                .takeIf { !it.isNaN() && it > 0.0 }
                ?.let { (kotlin.math.round(it * 10.0) / 10.0).coerceIn(1.0, 10.0) }
                ?: 7.5

            val genres = obj.objList("genres")
                .mapNotNull { it.str("name").takeIf { name -> name.isNotBlank() } }
                .ifEmpty { listOf("Feature Film") }

            val imagesObj = obj["images"] as? Map<*, *>
            val cleanTextlessPosterPath = extractCleanTextlessPosterPath(imagesObj)
            val rawPosterPath = obj.str("poster_path").ifBlank {
                imagesObj?.objList("posters")?.firstOrNull()?.str("file_path").orEmpty()
            }
            val rawBackdropPath = obj.str("backdrop_path").ifBlank {
                imagesObj?.objList("backdrops")?.firstOrNull()?.str("file_path").orEmpty()
            }
            val posterUrl = buildPosterImageUrl(rawPosterPath, isBackdrop = false)
            val cleanPosterUrl = buildPosterImageUrl(cleanTextlessPosterPath, isBackdrop = false)
            val backdropUrl = buildPosterImageUrl(rawBackdropPath, isBackdrop = true)
                .ifBlank { posterUrl }
            val homepage = obj.str("homepage")
            val lang = formatLanguageName(obj.str("original_language"))
            val companyProducers = obj.objList("production_companies")
                .mapNotNull { it.str("name").takeIf { name -> name.isNotBlank() } }
                .distinct()
                .take(4)

            return TmdbMovieDetailPayload(
                tmdbId = tmdbId,
                title = title,
                overview = overview,
                releaseDate = releaseDate.ifBlank { releaseYear },
                releaseYear = releaseYear,
                runtimeFormatted = runtimeFormatted,
                rating = voteAverage,
                genres = genres,
                posterUrl = posterUrl,
                cleanPosterUrl = cleanPosterUrl,
                backdropUrl = backdropUrl,
                homepageUrl = homepage,
                language = lang,
                producers = companyProducers
            )
        }

        private fun extractCleanTextlessPosterPath(imagesObj: Map<*, *>?): String {
            val posters = imagesObj?.objList("posters").orEmpty()
            if (posters.isEmpty()) return ""
            val textless = posters.filter { entry ->
                val iso = entry.str("iso_639_1").lowercase()
                val path = entry.str("file_path")
                path.isNotBlank() && (iso.isBlank() || iso == "null" || iso == "xx")
            }
            val best = textless.maxByOrNull { it.doubleVal("vote_average", 0.0) }
            return best?.str("file_path").orEmpty()
        }

        fun parseTvDetailsJson(rawJson: String): TmdbMovieDetailPayload? {
            val obj = parseJsonObjectMap(rawJson) ?: return null
            val tmdbId = obj.intVal("id", -1)
            if (tmdbId <= 0) return null

            val title = obj.str("name").ifBlank { obj.str("original_name") }
            if (title.isBlank()) return null

            val overview = obj.str("overview")
            val releaseDate = obj.str("first_air_date")
            val releaseYear = releaseDate.take(4)
                .takeIf { it.length == 4 && it.all(Char::isDigit) }
                ?: "2026"

            val epRunTimes = (obj["episode_run_time"] as? List<*>)
                ?.mapNotNull { (it as? Number)?.toInt() }
                ?.filter { it > 0 }
                .orEmpty()
            val lastEpRuntime = (obj["last_episode_to_air"] as? Map<*, *>)?.intVal("runtime", 0) ?: 0
            val seasons = obj.intVal("number_of_seasons", 0)
            val runtimeMins = epRunTimes.firstOrNull() ?: lastEpRuntime
            val runtimeFormatted = when {
                runtimeMins > 0 && seasons > 0 -> "${formatRuntimeMinutes(runtimeMins)}/ep • $seasons Season${if (seasons > 1) "s" else ""}"
                runtimeMins > 0 -> "${formatRuntimeMinutes(runtimeMins)}/ep"
                seasons > 0 -> "$seasons Season${if (seasons > 1) "s" else ""}"
                else -> "Web Series"
            }

            val voteAverage = obj.doubleVal("vote_average", 0.0)
                .takeIf { !it.isNaN() && it > 0.0 }
                ?.let { (kotlin.math.round(it * 10.0) / 10.0).coerceIn(1.0, 10.0) }
                ?: 7.8

            val genres = obj.objList("genres")
                .mapNotNull { it.str("name").takeIf { name -> name.isNotBlank() } }
                .ifEmpty { listOf("Web Series") }

            val imagesObj = obj["images"] as? Map<*, *>
            val cleanTextlessPosterPath = extractCleanTextlessPosterPath(imagesObj)
            val rawPosterPath = obj.str("poster_path").ifBlank {
                imagesObj?.objList("posters")?.firstOrNull()?.str("file_path").orEmpty()
            }
            val rawBackdropPath = obj.str("backdrop_path").ifBlank {
                imagesObj?.objList("backdrops")?.firstOrNull()?.str("file_path").orEmpty()
            }
            val posterUrl = buildPosterImageUrl(rawPosterPath, isBackdrop = false)
            val cleanPosterUrl = buildPosterImageUrl(cleanTextlessPosterPath, isBackdrop = false)
            val backdropUrl = buildPosterImageUrl(rawBackdropPath, isBackdrop = true)
                .ifBlank { posterUrl }
            val homepage = obj.str("homepage")
            val lang = formatLanguageName(obj.str("original_language"))
            val createdByDirectors = obj.objList("created_by")
                .mapNotNull { it.str("name").takeIf { name -> name.isNotBlank() } }
                .distinct()
            val companyProducers = obj.objList("production_companies")
                .mapNotNull { it.str("name").takeIf { name -> name.isNotBlank() } }
                .distinct()
                .take(4)

            return TmdbMovieDetailPayload(
                tmdbId = tmdbId,
                title = title,
                overview = overview,
                releaseDate = releaseDate.ifBlank { releaseYear },
                releaseYear = releaseYear,
                runtimeFormatted = runtimeFormatted,
                rating = voteAverage,
                genres = genres,
                posterUrl = posterUrl,
                cleanPosterUrl = cleanPosterUrl,
                backdropUrl = backdropUrl,
                homepageUrl = homepage,
                language = lang,
                directors = createdByDirectors,
                producers = companyProducers
            )
        }

        fun parseCreditsJson(rawJson: String, limit: Int = Int.MAX_VALUE): List<CastMember> {
            val root = parseJsonObjectMap(rawJson) ?: return emptyList()
            val castArray = root.objList("cast")
            val collected = mutableListOf<Pair<Int, CastMember>>()
            castArray.forEachIndexed { i, obj ->
                val name = obj.str("name").ifBlank { obj.str("original_name") }
                if (name.isBlank()) return@forEachIndexed
                val character = obj.str("character")
                    .replace(" (uncredited)", "", ignoreCase = true)
                    .trim()
                    .ifBlank { "Starring" }
                val imageUrl = buildProfileImageUrl(obj.str("profile_path"))
                val order = obj.intVal("order", i)
                collected += order to CastMember(
                    name = name,
                    role = character,
                    imageUrl = imageUrl
                )
            }
            val sorted = collected
                .sortedBy { it.first }
                .map { it.second }
                .distinctBy { it.name.lowercase() }
            return if (limit in 1 until sorted.size) sorted.take(limit) else sorted
        }

        fun parseCrewCreditsJson(rawJson: String): TmdbCrewSummary {
            val root = parseJsonObjectMap(rawJson) ?: return TmdbCrewSummary()
            val crewArray = root.objList("crew")
            if (crewArray.isEmpty()) return TmdbCrewSummary()

            val primaryDirectors = mutableListOf<String>()
            val secondaryDirectors = mutableListOf<String>()
            val primaryProducers = mutableListOf<String>()
            val executiveProducers = mutableListOf<String>()

            for (obj in crewArray) {
                val name = obj.str("name").ifBlank { obj.str("original_name") }
                if (name.isBlank()) continue
                val job = obj.str("job").trim().lowercase()
                when {
                    job == "director" -> primaryDirectors += name
                    job == "co-director" || job == "series director" -> secondaryDirectors += name
                    job == "producer" -> primaryProducers += name
                    job == "executive producer" || job == "co-producer" -> executiveProducers += name
                }
            }

            val directors = (primaryDirectors + secondaryDirectors)
                .distinctBy { it.lowercase() }
                .take(3)
            val producers = (primaryProducers + executiveProducers)
                .distinctBy { it.lowercase() }
                .take(5)
            return TmdbCrewSummary(directors = directors, producers = producers)
        }

        fun parseVideosJson(rawJson: String, limit: Int = 10): List<RelatedVideo> {
            val root = parseJsonObjectMap(rawJson) ?: return emptyList()
            val results = root.objList("results")
            val videos = mutableListOf<RelatedVideo>()
            results.forEachIndexed { i, obj ->
                val key = obj.str("key")
                if (key.isBlank()) return@forEachIndexed
                val site = obj.str("site").ifBlank { "YouTube" }
                val type = obj.str("type").ifBlank { "Clip" }
                val name = obj.str("name").ifBlank { type }
                val id = obj.str("id").ifBlank { "${key}_$i" }
                val official = obj.boolVal("official", false)

                val (thumbUrl, watchUrl) = if (site.equals("Vimeo", ignoreCase = true)) {
                    "" to "https://vimeo.com/$key"
                } else {
                    "https://img.youtube.com/vi/$key/hqdefault.jpg" to "https://www.youtube.com/watch?v=$key"
                }

                videos += RelatedVideo(
                    id = id,
                    key = key,
                    name = name,
                    site = site,
                    type = type,
                    official = official,
                    thumbnailUrl = thumbUrl,
                    watchUrl = watchUrl
                )
            }
            return videos
                .sortedWith(
                    compareByDescending<RelatedVideo> { it.type.equals("Trailer", ignoreCase = true) }
                        .thenByDescending { it.official }
                        .thenByDescending { it.type.equals("Teaser", ignoreCase = true) }
                )
                .take(limit.coerceAtLeast(1))
        }

        fun parseTvSeasonEpisodesJson(rawJson: String, tvId: Int, seasonNumber: Int): List<Episode> {
            val root = parseJsonObjectMap(rawJson) ?: return emptyList()
            val episodesRaw = root.objList("episodes")
            return episodesRaw.mapIndexedNotNull { idx, obj ->
                val epNum = obj.intVal("episode_number", idx + 1)
                val name = obj.str("name").ifBlank { "Episode $epNum" }
                val runtime = obj.intVal("runtime", 0)
                val airDate = obj.str("air_date")
                val stillUrl = buildImageUrl(obj.str("still_path"), size = "w780")
                val durationLabel = listOfNotNull(
                    if (runtime > 0) formatRuntimeMinutes(runtime) else null,
                    airDate.takeIf { it.isNotBlank() }
                ).joinToString(" • ").ifBlank { "Episode $epNum" }
                Episode(
                    id = "tv_${tvId}_s${seasonNumber}_e$epNum",
                    episodeNumber = epNum,
                    seasonNumber = seasonNumber,
                    title = name,
                    duration = durationLabel,
                    streamUrl = "",
                    thumbnail = stillUrl
                )
            }
        }

        fun parseGenreListJson(rawJson: String): Map<Int, String> {
            val root = parseJsonObjectMap(rawJson) ?: return emptyMap()
            return root.objList("genres")
                .mapNotNull { obj ->
                    val id = obj.intVal("id", -1)
                    val name = obj.str("name")
                    val excluded = id == 16 ||
                        name.equals("Animation", ignoreCase = true) ||
                        name.contains("anime", ignoreCase = true)
                    if (id > 0 && name.isNotBlank() && !excluded) id to name else null
                }
                .toMap()
        }
    }

    private fun resolveCredentials(): Pair<String, String> {
        val apiKey = try { BuildConfig.TMDB_API_KEY.trim() } catch (_: Throwable) { "" }
        val accessToken = try { BuildConfig.TMDB_ACCESS_TOKEN.trim() } catch (_: Throwable) { "" }
        return apiKey to accessToken
    }

    suspend fun fetchTrendingMovies(page: Int = 1): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        testTrendingOverride?.let { override ->
            return@withContext override(page).map { list -> list.filterNot { isAnimeItem(it) } }
        }
        fetchMovieFeed("/trending/movie/week", page)
    }

    suspend fun fetchTrendingTodayAll(page: Int = 1): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        testTrendingAllOverride?.let { override ->
            return@withContext override(page).map { list -> list.filterNot { isAnimeItem(it) } }
        }
        val (apiKey, accessToken) = resolveCredentials()
        if (apiKey.isBlank() && accessToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Catalog API credentials are not configured."))
        }
        val url = buildAuthorizedUrl(
            path = "/trending/all/day",
            extraParams = "language=en-US&page=${page.coerceAtLeast(1)}",
            apiKey = apiKey
        )
        executeGetWithResult(url, accessToken).mapCatching { body ->
            parseTrendingAllListJson(body).filterNot { isAnimeItem(it) }
        }
    }

    suspend fun fetchTrendingWeekAll(page: Int = 1): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        val (apiKey, accessToken) = resolveCredentials()
        if (apiKey.isBlank() && accessToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Catalog API credentials are not configured."))
        }
        val url = buildAuthorizedUrl(
            path = "/trending/all/week",
            extraParams = "language=en-US&page=${page.coerceAtLeast(1)}",
            apiKey = apiKey
        )
        executeGetWithResult(url, accessToken).mapCatching { body ->
            parseTrendingAllListJson(body).filterNot { isAnimeItem(it) }
        }
    }

    suspend fun fetchNowPlayingMovies(page: Int = 1): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        testNowPlayingOverride?.let { override ->
            return@withContext override(page).map { list -> list.filterNot { isAnimeItem(it) } }
        }
        fetchMovieFeed("/movie/now_playing", page)
    }

    suspend fun fetchPopularMovies(page: Int = 1): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        testPopularOverride?.let { override ->
            return@withContext override(page).map { list -> list.filterNot { isAnimeItem(it) } }
        }
        fetchMovieFeed("/movie/popular", page)
    }

    suspend fun fetchTopRatedMovies(page: Int = 1): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        testTopRatedOverride?.let { override ->
            return@withContext override(page).map { list -> list.filterNot { isAnimeItem(it) } }
        }
        fetchMovieFeed("/movie/top_rated", page)
    }

    suspend fun fetchPopularWebSeries(page: Int = 1): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        fetchTvFeed("/tv/popular", page = page)
    }

    suspend fun fetchTopRatedWebSeries(page: Int = 1): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        fetchTvFeed("/tv/top_rated", page = page)
    }

    suspend fun fetchTvOnTheAir(page: Int = 1): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        fetchTvFeed("/tv/on_the_air", page = page)
    }

    suspend fun fetchTvAiringToday(page: Int = 1): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        fetchTvFeed("/tv/airing_today", page = page)
    }

    suspend fun fetchTopRatedShortDramas(page: Int = 1): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        testTopRatedShortDramasOverride?.let { override ->
            return@withContext override(page).map { list -> list.filterNot { isAnimeItem(it) } }
        }
        val primary = fetchTvFeed(
            path = "/discover/tv",
            page = page,
            extra = "with_genres=18&without_genres=16&sort_by=vote_average.desc&vote_count.gte=120&include_adult=false"
        ).getOrElse { emptyList() }
        val fallback = if (primary.isEmpty()) {
            fetchTvFeed(path = "/tv/top_rated", page = page).getOrElse { emptyList() }
        } else {
            emptyList()
        }
        val combined = (primary + fallback)
            .filterNot { isAnimeItem(it) }
            .distinctBy { it.tmdbId ?: it.id.hashCode() }
            .sortedByDescending { it.rating }
        Result.success(combined)
    }

    suspend fun fetchUpcomingMovies(page: Int = 1): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        testUpcomingOverride?.let { override ->
            return@withContext override(page).map { list -> list.filterNot { isAnimeItem(it) } }
        }
        fetchMovieFeed("/movie/upcoming", page)
    }

    suspend fun fetchBollywoodMovies(page: Int = 1): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        testBollywoodOverride?.let { override ->
            return@withContext override(page).map { list -> list.filterNot { isAnimeItem(it) } }
        }
        fetchMovieFeed(
            path = "/discover/movie",
            page = page,
            extra = "with_original_language=hi&region=IN&sort_by=popularity.desc&include_adult=false&without_genres=16"
        )
    }

    suspend fun fetchHindiDubbedMovies(page: Int = 1): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        testHindiDubbedOverride?.let { override ->
            return@withContext override(page).map { list -> list.filterNot { isAnimeItem(it) } }
        }
        fetchMovieFeed(
            path = "/discover/movie",
            page = page,
            extra = "with_original_language=te|ta|ml|kn|en&region=IN&sort_by=popularity.desc&include_adult=false&without_genres=16&vote_count.gte=40"
        )
    }

    suspend fun fetchGenreMap(mediaKind: String = "movie"): Result<Map<Int, String>> = withContext(Dispatchers.IO) {
        val (apiKey, accessToken) = resolveCredentials()
        if (apiKey.isBlank() && accessToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Catalog API credentials are not configured."))
        }
        val path = if (mediaKind.equals("tv", ignoreCase = true)) "/genre/tv/list" else "/genre/movie/list"
        val url = buildAuthorizedUrl(path = path, extraParams = "language=en-US", apiKey = apiKey)
        executeGetWithResult(url, accessToken).map { body -> parseGenreListJson(body) }
    }

    suspend fun fetchTvSeasonEpisodes(tmdbId: Int, seasonNumber: Int = 1): Result<List<Episode>> = withContext(Dispatchers.IO) {
        if (tmdbId <= 0) return@withContext Result.success(emptyList())
        val (apiKey, accessToken) = resolveCredentials()
        if (apiKey.isBlank() && accessToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Catalog API credentials are not configured."))
        }
        val url = buildAuthorizedUrl(
            path = "/tv/$tmdbId/season/$seasonNumber",
            extraParams = "language=en-US",
            apiKey = apiKey
        )
        executeGetWithResult(url, accessToken).map { body ->
            parseTvSeasonEpisodesJson(body, tvId = tmdbId, seasonNumber = seasonNumber)
        }
    }

    suspend fun fetchRegionalLanguagePicks(
        languageCodes: String,
        page: Int = 1
    ): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        coroutineScope {
            val movieDef = async {
                fetchMovieFeed(
                    path = "/discover/movie",
                    page = page,
                    extra = "with_original_language=$languageCodes&sort_by=popularity.desc&include_adult=false&without_genres=16"
                ).getOrElse { emptyList() }
            }
            val tvDef = async {
                fetchTvFeed(
                    path = "/discover/tv",
                    page = page,
                    extra = "with_original_language=$languageCodes&sort_by=popularity.desc&include_adult=false&without_genres=16"
                ).getOrElse { emptyList() }
            }
            val combined = (movieDef.await() + tvDef.await())
                .filterNot { isAnimeItem(it) }
                .distinctBy { "${it.mediaKind}_${it.tmdbId}" }
            Result.success(combined)
        }
    }

    suspend fun fetchGenreCollection(
        movieGenreIds: String,
        tvGenreIds: String,
        page: Int = 1
    ): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        coroutineScope {
            val movieDef = async {
                fetchMovieFeed(
                    path = "/discover/movie",
                    page = page,
                    extra = "with_genres=$movieGenreIds&without_genres=16&sort_by=popularity.desc&include_adult=false"
                ).getOrElse { emptyList() }
            }
            val tvDef = async {
                fetchTvFeed(
                    path = "/discover/tv",
                    page = page,
                    extra = "with_genres=$tvGenreIds&without_genres=16&sort_by=popularity.desc&include_adult=false"
                ).getOrElse { emptyList() }
            }
            val combined = (movieDef.await() + tvDef.await())
                .filterNot { isAnimeItem(it) }
                .distinctBy { "${it.mediaKind}_${it.tmdbId}" }
            Result.success(combined)
        }
    }

    private fun fetchMovieFeed(path: String, page: Int, extra: String = ""): Result<List<MediaItem>> {
        val (apiKey, accessToken) = resolveCredentials()
        if (apiKey.isBlank() && accessToken.isBlank()) {
            return Result.failure(IllegalStateException("Catalog API credentials are not configured."))
        }
        val params = buildString {
            append("language=en-US&page=${page.coerceAtLeast(1)}")
            if (extra.isNotBlank()) {
                append("&")
                append(extra)
            }
        }
        val url = buildAuthorizedUrl(path = path, extraParams = params, apiKey = apiKey)
        val response = executeGetWithResult(url, accessToken)
        return response.mapCatching { body ->
            parseMovieListJson(body).filterNot { isAnimeItem(it) }
        }
    }

    private fun fetchTvFeed(path: String, page: Int, extra: String = ""): Result<List<MediaItem>> {
        val (apiKey, accessToken) = resolveCredentials()
        if (apiKey.isBlank() && accessToken.isBlank()) {
            return Result.failure(IllegalStateException("Catalog API credentials are not configured."))
        }
        val params = buildString {
            append("language=en-US&page=${page.coerceAtLeast(1)}")
            if (extra.isNotBlank()) {
                append("&")
                append(extra)
            }
        }
        val url = buildAuthorizedUrl(path = path, extraParams = params, apiKey = apiKey)
        val response = executeGetWithResult(url, accessToken)
        return response.mapCatching { body ->
            parseTvListJson(body).filterNot { isAnimeItem(it) }
        }
    }

    suspend fun searchTmdbMovies(query: String, page: Int = 1): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return@withContext Result.success(emptyList())

        testSearchMoviesOverride?.let { override ->
            return@withContext override(cleanQuery, page)
        }

        val (apiKey, accessToken) = resolveCredentials()
        if (apiKey.isBlank() && accessToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Catalog API credentials are not configured."))
        }

        val encodedQuery = try {
            URLEncoder.encode(cleanQuery, "UTF-8")
        } catch (_: Throwable) {
            cleanQuery.replace(" ", "%20")
        }
        val url = buildAuthorizedUrl(
            path = "/search/movie",
            extraParams = "query=$encodedQuery&include_adult=false&language=en-US&page=${page.coerceAtLeast(1)}",
            apiKey = apiKey
        )
        val response = executeGetWithResult(url, accessToken)
        response.mapCatching { body ->
            parseMovieListJson(body)
        }
    }

    suspend fun fetchMovieFullDetailsById(
        tmdbId: Int,
        fallbackItem: MediaItem? = null
    ): Result<MediaItem> = withContext(Dispatchers.IO) {
        if (tmdbId <= 0) {
            return@withContext Result.failure(IllegalArgumentException("Invalid movie ID."))
        }

        testMovieDetailOverride?.let { override ->
            return@withContext override(tmdbId)
        }

        val (apiKey, accessToken) = resolveCredentials()
        if (apiKey.isBlank() && accessToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Catalog API credentials are not configured."))
        }

        coroutineScope {
            val detailDeferred = async {
                val detailUrl = buildAuthorizedUrl(
                    path = "/movie/$tmdbId",
                    extraParams = "language=en-US&append_to_response=images&include_image_language=null,en",
                    apiKey = apiKey
                )
                executeGetWithResult(detailUrl, accessToken)
            }
            val creditsDeferred = async {
                val creditsUrl = buildAuthorizedUrl(
                    path = "/movie/$tmdbId/credits",
                    extraParams = "language=en-US",
                    apiKey = apiKey
                )
                executeGet(creditsUrl, accessToken).orEmpty()
            }
            val videosDeferred = async {
                val videosUrl = buildAuthorizedUrl(
                    path = "/movie/$tmdbId/videos",
                    extraParams = "language=en-US",
                    apiKey = apiKey
                )
                executeGet(videosUrl, accessToken).orEmpty()
            }

            val detailResult = detailDeferred.await()
            val detailRaw = detailResult.getOrElse { err ->
                return@coroutineScope Result.failure(err)
            }
            val payload = parseMovieDetailsJson(detailRaw)
                ?: return@coroutineScope Result.failure(IllegalStateException("Unable to load movie details right now."))

            val creditsRaw = creditsDeferred.await()
            val videosRaw = videosDeferred.await()

            val castMembers = parseCreditsJson(creditsRaw)
            val crewSummary = parseCrewCreditsJson(creditsRaw)
            val relatedVideos = parseVideosJson(videosRaw, limit = 10)
            val resolvedExternalUrl = resolveTmdbExternalWatchUrl(
                tmdbId = tmdbId,
                homepageUrl = payload.homepageUrl,
                relatedVideos = relatedVideos
            )

            val curatedFallback = if (fallbackItem != null &&
                !fallbackItem.id.startsWith("tmdb_movie_") &&
                !fallbackItem.id.startsWith("tmdb_tv_")
            ) fallbackItem else null
            val resolvedDirector = crewSummary.directors
                .ifEmpty { payload.directors }
                .joinToString(", ")
                .ifBlank { fallbackItem?.director.orEmpty() }
            val resolvedProducers = crewSummary.producers
                .ifEmpty { payload.producers }
                .ifEmpty { fallbackItem?.producers.orEmpty() }
            val mergedItem = (fallbackItem ?: MediaItem(id = "tmdb_movie_$tmdbId")).copy(
                tmdbId = tmdbId,
                title = curatedFallback?.title?.takeIf { it.isNotBlank() } ?: payload.title,
                type = curatedFallback?.type ?: MediaType.MOVIE,
                posterUrl = payload.posterUrl.ifBlank { fallbackItem?.posterUrl.orEmpty() },
                cleanPosterUrl = payload.cleanPosterUrl.ifBlank { fallbackItem?.cleanPosterUrl.orEmpty() },
                backdropUrl = payload.backdropUrl.ifBlank { fallbackItem?.backdropUrl.orEmpty() },
                rating = payload.rating,
                year = payload.releaseYear,
                releaseDate = payload.releaseDate,
                duration = payload.runtimeFormatted,
                synopsis = payload.overview.ifBlank {
                    curatedFallback?.synopsis.orEmpty()
                },
                genres = payload.genres.ifEmpty { fallbackItem?.genres.orEmpty() },
                director = resolvedDirector,
                producers = resolvedProducers,
                cast = castMembers.map { it.name }.ifEmpty { fallbackItem?.cast.orEmpty() },
                castMembers = castMembers.ifEmpty { fallbackItem?.castMembers.orEmpty() },
                relatedVideos = relatedVideos.ifEmpty { fallbackItem?.relatedVideos.orEmpty() },
                externalWatchUrl = fallbackItem?.externalWatchUrl?.takeIf { it.isNotBlank() } ?: resolvedExternalUrl,
                language = payload.language.ifBlank { fallbackItem?.language ?: "English" },
                provider = fallbackItem?.provider?.takeIf {
                    it.isNotBlank() && !it.contains("tmdb", ignoreCase = true)
                } ?: "XtreamGO",
                mediaKind = "movie"
            )
            Result.success(mergedItem)
        }
    }

    suspend fun fetchTvFullDetailsById(
        tmdbId: Int,
        fallbackItem: MediaItem? = null
    ): Result<MediaItem> = withContext(Dispatchers.IO) {
        if (tmdbId <= 0) {
            return@withContext Result.failure(IllegalArgumentException("Invalid series ID."))
        }

        testTvDetailOverride?.let { override ->
            return@withContext override(tmdbId)
        }

        val (apiKey, accessToken) = resolveCredentials()
        if (apiKey.isBlank() && accessToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Catalog API credentials are not configured."))
        }

        coroutineScope {
            val detailDeferred = async {
                val detailUrl = buildAuthorizedUrl(
                    path = "/tv/$tmdbId",
                    extraParams = "language=en-US&append_to_response=images&include_image_language=null,en",
                    apiKey = apiKey
                )
                executeGetWithResult(detailUrl, accessToken)
            }
            val creditsDeferred = async {
                val creditsUrl = buildAuthorizedUrl(
                    path = "/tv/$tmdbId/credits",
                    extraParams = "language=en-US",
                    apiKey = apiKey
                )
                executeGet(creditsUrl, accessToken).orEmpty()
            }
            val videosDeferred = async {
                val videosUrl = buildAuthorizedUrl(
                    path = "/tv/$tmdbId/videos",
                    extraParams = "language=en-US",
                    apiKey = apiKey
                )
                executeGet(videosUrl, accessToken).orEmpty()
            }
            val seasonOneDeferred = async {
                if (fallbackItem?.episodes.isNullOrEmpty()) {
                    val seasonUrl = buildAuthorizedUrl(
                        path = "/tv/$tmdbId/season/1",
                        extraParams = "language=en-US",
                        apiKey = apiKey
                    )
                    executeGet(seasonUrl, accessToken).orEmpty()
                } else ""
            }

            val detailResult = detailDeferred.await()
            val detailRaw = detailResult.getOrElse { err ->
                return@coroutineScope Result.failure(err)
            }
            val payload = parseTvDetailsJson(detailRaw)
                ?: return@coroutineScope Result.failure(IllegalStateException("Unable to load series details right now."))

            val creditsRaw = creditsDeferred.await()
            val videosRaw = videosDeferred.await()
            val seasonOneRaw = seasonOneDeferred.await()

            val castMembers = parseCreditsJson(creditsRaw)
            val crewSummary = parseCrewCreditsJson(creditsRaw)
            val relatedVideos = parseVideosJson(videosRaw, limit = 10)
            val seasonEpisodes = if (seasonOneRaw.isNotBlank()) {
                parseTvSeasonEpisodesJson(seasonOneRaw, tvId = tmdbId, seasonNumber = 1)
            } else {
                emptyList()
            }
            val resolvedExternalUrl = resolveTmdbExternalWatchUrl(
                tmdbId = tmdbId,
                homepageUrl = payload.homepageUrl,
                relatedVideos = relatedVideos,
                mediaKind = "tv"
            )

            val curatedFallback = if (fallbackItem != null &&
                !fallbackItem.id.startsWith("tmdb_movie_") &&
                !fallbackItem.id.startsWith("tmdb_tv_")
            ) fallbackItem else null
            val resolvedDirector = crewSummary.directors
                .ifEmpty { payload.directors }
                .joinToString(", ")
                .ifBlank { fallbackItem?.director.orEmpty() }
            val resolvedProducers = crewSummary.producers
                .ifEmpty { payload.producers }
                .ifEmpty { fallbackItem?.producers.orEmpty() }
            val mergedItem = (fallbackItem ?: MediaItem(id = "tmdb_tv_$tmdbId")).copy(
                tmdbId = tmdbId,
                title = curatedFallback?.title?.takeIf { it.isNotBlank() } ?: payload.title,
                type = curatedFallback?.type ?: MediaType.MOVIE,
                posterUrl = payload.posterUrl.ifBlank { fallbackItem?.posterUrl.orEmpty() },
                cleanPosterUrl = payload.cleanPosterUrl.ifBlank { fallbackItem?.cleanPosterUrl.orEmpty() },
                backdropUrl = payload.backdropUrl.ifBlank { fallbackItem?.backdropUrl.orEmpty() },
                rating = payload.rating,
                year = payload.releaseYear,
                releaseDate = payload.releaseDate,
                duration = payload.runtimeFormatted,
                synopsis = payload.overview.ifBlank {
                    curatedFallback?.synopsis.orEmpty()
                },
                genres = payload.genres.ifEmpty { fallbackItem?.genres.orEmpty() },
                director = resolvedDirector,
                producers = resolvedProducers,
                cast = castMembers.map { it.name }.ifEmpty { fallbackItem?.cast.orEmpty() },
                castMembers = castMembers.ifEmpty { fallbackItem?.castMembers.orEmpty() },
                episodes = fallbackItem?.episodes?.takeIf { it.isNotEmpty() } ?: seasonEpisodes,
                relatedVideos = relatedVideos.ifEmpty { fallbackItem?.relatedVideos.orEmpty() },
                externalWatchUrl = fallbackItem?.externalWatchUrl?.takeIf { it.isNotBlank() } ?: resolvedExternalUrl,
                language = payload.language.ifBlank { fallbackItem?.language ?: "English" },
                provider = fallbackItem?.provider?.takeIf {
                    it.isNotBlank() && !it.contains("tmdb", ignoreCase = true)
                } ?: "XtreamGO",
                mediaKind = "tv"
            )
            Result.success(mergedItem)
        }
    }

    suspend fun fetchRelatedContent(
        tmdbId: Int,
        mediaKind: String = "movie",
        page: Int = 1
    ): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        if (tmdbId <= 0) return@withContext Result.success(emptyList())
        val normalizedKind = if (mediaKind.equals("tv", ignoreCase = true)) "tv" else "movie"

        testRelatedOverride?.let { override ->
            return@withContext override(tmdbId, normalizedKind).map { list ->
                list.filterNot { isAnimeItem(it) || it.tmdbId == tmdbId }
            }
        }

        val (apiKey, accessToken) = resolveCredentials()
        if (apiKey.isBlank() && accessToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Catalog API credentials are not configured."))
        }

        coroutineScope {
            val recDef = async {
                val url = buildAuthorizedUrl(
                    path = "/$normalizedKind/$tmdbId/recommendations",
                    extraParams = "language=en-US&page=${page.coerceAtLeast(1)}",
                    apiKey = apiKey
                )
                executeGet(url, accessToken).orEmpty()
            }
            val simDef = async {
                val url = buildAuthorizedUrl(
                    path = "/$normalizedKind/$tmdbId/similar",
                    extraParams = "language=en-US&page=${page.coerceAtLeast(1)}",
                    apiKey = apiKey
                )
                executeGet(url, accessToken).orEmpty()
            }
            val recRaw = recDef.await()
            val simRaw = simDef.await()
            val parsedRec = if (normalizedKind == "tv") parseTvListJson(recRaw) else parseMovieListJson(recRaw)
            val parsedSim = if (normalizedKind == "tv") parseTvListJson(simRaw) else parseMovieListJson(simRaw)
            val combined = (parsedRec + parsedSim)
                .filterNot { it.tmdbId == tmdbId || isAnimeItem(it) }
                .distinctBy { "${it.mediaKind}_${it.tmdbId}" }
                .take(16)
            Result.success(combined)
        }
    }

    /**
     * Automatically fetches full catalog details, cast images/roles, trailers, and artwork
     * for any movie or series item without requiring Admin Panel usage (uses ID or searches by title).
     */
    suspend fun fetchFullDetailsAutomatically(item: MediaItem): Result<MediaItem> = withContext(Dispatchers.IO) {
        val isTvItem = item.mediaKind.equals("tv", ignoreCase = true) || item.id.startsWith("tmdb_tv_")
        val directId = item.tmdbId
        if (directId != null && directId > 0) {
            return@withContext if (isTvItem) {
                fetchTvFullDetailsById(directId, fallbackItem = item)
            } else {
                fetchMovieFullDetailsById(directId, fallbackItem = item)
            }
        }
        val cleanTitle = item.title.trim()
        if (cleanTitle.length < 2 || item.isLive) {
            return@withContext Result.failure(IllegalArgumentException("No searchable title for metadata lookup."))
        }
        val autoFilled = fetchCastAndInfoByTitle(cleanTitle, item.type)
            ?: return@withContext Result.failure(IllegalStateException("No matching entry found for $cleanTitle."))

        val detailAttempt = if (autoFilled.tmdbId > 0) {
            if (isTvItem) {
                fetchTvFullDetailsById(autoFilled.tmdbId, fallbackItem = item).getOrNull()
            } else {
                fetchMovieFullDetailsById(autoFilled.tmdbId, fallbackItem = item).getOrNull()
            }
        } else {
            null
        }
        if (detailAttempt != null) {
            return@withContext Result.success(detailAttempt)
        }

        val enriched = item.copy(
            tmdbId = autoFilled.tmdbId,
            posterUrl = autoFilled.posterUrl.ifBlank { item.posterUrl },
            backdropUrl = autoFilled.backdropUrl.ifBlank { item.backdropUrl },
            year = autoFilled.releaseYear.ifBlank { item.year },
            releaseDate = item.releaseDate.ifBlank { autoFilled.releaseDate.ifBlank { autoFilled.releaseYear } },
            duration = autoFilled.duration.ifBlank { item.duration },
            rating = autoFilled.rating ?: item.rating,
            synopsis = item.synopsis.ifBlank { autoFilled.overview },
            genres = autoFilled.genres.ifEmpty { item.genres },
            director = autoFilled.director.ifBlank { item.director },
            producers = autoFilled.producers.ifEmpty { item.producers },
            language = autoFilled.language.ifBlank { item.language },
            cast = autoFilled.castMembers.map { it.name }.ifEmpty { item.cast },
            castMembers = autoFilled.castMembers.ifEmpty { item.castMembers },
            relatedVideos = autoFilled.relatedVideos.ifEmpty { item.relatedVideos },
            externalWatchUrl = item.externalWatchUrl.ifBlank {
                resolveTmdbExternalWatchUrl(autoFilled.tmdbId, mediaKind = item.mediaKind)
            }
        )
        Result.success(enriched)
    }

    suspend fun fetchFeaturedMovieDetailsBatch(
        movies: List<MediaItem>,
        limit: Int = 6
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        val candidates = movies
            .filter { (it.tmdbId ?: 0) > 0 && !isAnimeItem(it) }
            .distinctBy { "${it.mediaKind}_${it.tmdbId}" }
            .take(limit)
        if (candidates.isEmpty()) return@withContext emptyList()
        coroutineScope {
            candidates.map { base ->
                async {
                    val id = base.tmdbId ?: return@async base
                    if (base.mediaKind.equals("tv", ignoreCase = true) || base.id.startsWith("tmdb_tv_")) {
                        fetchTvFullDetailsById(id, fallbackItem = base).getOrNull() ?: base
                    } else {
                        fetchMovieFullDetailsById(id, fallbackItem = base).getOrNull() ?: base
                    }
                }
            }.map { it.await() }
        }
    }

    suspend fun searchMatchesByTitle(
        rawTitle: String,
        mediaType: MediaType,
        limit: Int = 20
    ): List<TmdbSearchMatch> = withContext(Dispatchers.IO) {
        val cleanTitle = rawTitle.trim()
        if (cleanTitle.length < 2) return@withContext emptyList()

        testSearchMatchesOverride?.let { override ->
            return@withContext override(cleanTitle, mediaType).take(limit)
        }
        testAutoFillOverride?.let { override ->
            val single = override(cleanTitle, mediaType) ?: return@withContext emptyList()
            return@withContext listOf(
                TmdbSearchMatch(
                    tmdbId = single.tmdbId,
                    resolvedMediaKind = single.mediaKind.ifBlank { "movie" },
                    matchedTitle = single.matchedTitle,
                    releaseYear = single.releaseYear,
                    posterUrl = single.posterUrl,
                    backdropUrl = single.backdropUrl,
                    overview = single.overview,
                    rating = single.rating,
                    releaseDate = single.releaseDate,
                    originalLanguage = single.language
                )
            )
        }

        val (apiKey, accessToken) = resolveCredentials()
        if (apiKey.isBlank() && accessToken.isBlank()) {
            return@withContext emptyList()
        }

        val searchKinds = when (mediaType) {
            MediaType.SHORT_DRAMA -> listOf("tv", "movie", "multi")
            MediaType.MOVIE -> listOf("movie", "tv", "multi")
            MediaType.LIVE_TV -> return@withContext emptyList()
        }

        val encodedQuery = try {
            URLEncoder.encode(cleanTitle, "UTF-8")
        } catch (_: Throwable) {
            cleanTitle.replace(" ", "%20")
        }

        for (kind in searchKinds) {
            val queryUrl = buildAuthorizedUrl(
                path = "/search/$kind",
                extraParams = "query=$encodedQuery&include_adult=false&language=en-US&page=1",
                apiKey = apiKey
            )
            val body = executeGet(queryUrl, accessToken) ?: continue
            val candidates = parseSearchMatchesJson(
                rawJson = body,
                defaultKind = if (kind == "tv") "tv" else "movie",
                limit = limit
            )
            if (candidates.isNotEmpty()) {
                val normalizedQuery = cleanTitle.lowercase(Locale.ROOT)
                return@withContext candidates.sortedBy { candidate ->
                    val candidateTitle = candidate.matchedTitle.trim().lowercase(Locale.ROOT)
                    when {
                        candidateTitle == normalizedQuery -> 0
                        candidateTitle.startsWith(normalizedQuery) -> 1
                        else -> 2
                    }
                }
            }
        }
        emptyList()
    }

    suspend fun fetchFullAutoFillByMatch(match: TmdbSearchMatch): TmdbAutoFillResult? = withContext(Dispatchers.IO) {
        if (match.tmdbId <= 0) return@withContext null

        testAutoFillOverride?.let { override ->
            val mt = if (match.resolvedMediaKind.equals("tv", ignoreCase = true)) {
                MediaType.SHORT_DRAMA
            } else {
                MediaType.MOVIE
            }
            return@withContext override(match.matchedTitle, mt)
        }

        val (apiKey, accessToken) = resolveCredentials()
        if (apiKey.isBlank() && accessToken.isBlank()) {
            return@withContext null
        }

        val kindPath = if (match.resolvedMediaKind.equals("tv", ignoreCase = true)) "tv" else "movie"

        coroutineScope {
            val detailDeferred = async {
                val detailUrl = buildAuthorizedUrl(
                    path = "/$kindPath/${match.tmdbId}",
                    extraParams = "language=en-US&append_to_response=images&include_image_language=null,en",
                    apiKey = apiKey
                )
                executeGet(detailUrl, accessToken).orEmpty()
            }
            val creditsDeferred = async {
                val creditsUrl = buildAuthorizedUrl(
                    path = "/$kindPath/${match.tmdbId}/credits",
                    extraParams = "language=en-US",
                    apiKey = apiKey
                )
                executeGet(creditsUrl, accessToken).orEmpty()
            }
            val videosDeferred = async {
                val videosUrl = buildAuthorizedUrl(
                    path = "/$kindPath/${match.tmdbId}/videos",
                    extraParams = "language=en-US",
                    apiKey = apiKey
                )
                executeGet(videosUrl, accessToken).orEmpty()
            }

            val detailJson = detailDeferred.await()
            val creditsJson = creditsDeferred.await()
            val videosJson = videosDeferred.await()

            val detailPayload = if (detailJson.isNotBlank()) {
                if (kindPath == "tv") parseTvDetailsJson(detailJson) else parseMovieDetailsJson(detailJson)
            } else null

            val castMembers = parseCreditsJson(creditsJson)
            val crewSummary = parseCrewCreditsJson(creditsJson)
            val relatedVideos = parseVideosJson(videosJson, limit = 10)

            val resolvedDirectors = crewSummary.directors
                .ifEmpty { detailPayload?.directors.orEmpty() }
                .distinctBy { it.lowercase() }
                .joinToString(", ")
            val resolvedProducers = (crewSummary.producers + detailPayload?.producers.orEmpty())
                .distinctBy { it.lowercase() }
                .take(5)

            TmdbAutoFillResult(
                tmdbId = match.tmdbId,
                matchedTitle = detailPayload?.title?.ifBlank { match.matchedTitle } ?: match.matchedTitle,
                releaseYear = detailPayload?.releaseYear?.ifBlank { match.releaseYear } ?: match.releaseYear,
                posterUrl = detailPayload?.posterUrl?.ifBlank { match.posterUrl } ?: match.posterUrl,
                backdropUrl = detailPayload?.backdropUrl?.ifBlank { match.backdropUrl } ?: match.backdropUrl,
                overview = detailPayload?.overview?.ifBlank { match.overview } ?: match.overview,
                rating = detailPayload?.rating ?: match.rating,
                castMembers = castMembers,
                releaseDate = detailPayload?.releaseDate?.ifBlank { match.releaseDate.ifBlank { match.releaseYear } }
                    ?: match.releaseDate.ifBlank { match.releaseYear },
                duration = detailPayload?.runtimeFormatted.orEmpty(),
                director = resolvedDirectors,
                producers = resolvedProducers,
                language = detailPayload?.language?.ifBlank { formatLanguageName(match.originalLanguage) }
                    ?: if (match.originalLanguage.isNotBlank()) formatLanguageName(match.originalLanguage) else "",
                genres = detailPayload?.genres.orEmpty(),
                mediaKind = kindPath,
                relatedVideos = relatedVideos
            )
        }
    }

    suspend fun fetchCastAndInfoByTitle(
        rawTitle: String,
        mediaType: MediaType
    ): TmdbAutoFillResult? = withContext(Dispatchers.IO) {
        val cleanTitle = rawTitle.trim()
        if (cleanTitle.length < 2) return@withContext null

        testAutoFillOverride?.let { override ->
            return@withContext override(cleanTitle, mediaType)
        }

        val hit = searchMatchesByTitle(cleanTitle, mediaType, limit = 1).firstOrNull()
            ?: return@withContext null
        fetchFullAutoFillByMatch(hit)
    }

    private fun buildAuthorizedUrl(
        path: String,
        extraParams: String,
        apiKey: String
    ): String {
        val base = "$TMDB_BASE_URL$path?$extraParams"
        return if (apiKey.isNotBlank()) "$base&api_key=$apiKey" else base
    }

    private fun executeGet(url: String, accessToken: String): String? {
        return executeGetWithResult(url, accessToken).getOrNull()
    }

    private fun isBearerTokenTimeValid(accessToken: String): Boolean {
        val parts = accessToken.trim().split('.')
        if (parts.size < 2) return true
        return try {
            val payloadBytes = Base64.getUrlDecoder().decode(parts[1])
            val json = JSONObject(String(payloadBytes, Charsets.UTF_8))
            val nowSec = System.currentTimeMillis() / 1000.0
            if (json.has("nbf")) {
                val nbf = json.optDouble("nbf", 0.0)
                if (nbf > nowSec + 60.0) return false
            }
            if (json.has("exp")) {
                val exp = json.optDouble("exp", Double.MAX_VALUE)
                if (exp < nowSec - 60.0) return false
            }
            true
        } catch (_: Throwable) {
            true
        }
    }

    internal fun executeGetWithResult(url: String, accessToken: String): Result<String> {
        val hasApiKeyParam = url.contains("api_key=", ignoreCase = true)
        val cleanToken = accessToken.trim()
        val useBearerFirst = cleanToken.isNotBlank() &&
            (!hasApiKeyParam || isBearerTokenTimeValid(cleanToken))

        fun perform(sendBearer: Boolean): Pair<Int, Result<String>> {
            return try {
                val reqBuilder = Request.Builder()
                    .url(url)
                    .get()
                    .header("Accept", "application/json")
                if (sendBearer && cleanToken.isNotBlank()) {
                    reqBuilder.header("Authorization", "Bearer $cleanToken")
                }
                httpClient.newCall(reqBuilder.build()).execute().use { response ->
                    val code = response.code
                    if (!response.isSuccessful) {
                        return code to Result.failure(
                            IllegalStateException("Catalog request failed (HTTP $code)")
                        )
                    }
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) {
                        code to Result.failure(IllegalStateException("Empty catalog response."))
                    } else {
                        code to Result.success(body)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                -1 to Result.failure(IllegalStateException(t.message ?: "Network error loading catalog.", t))
            }
        }

        val (code, firstResult) = perform(sendBearer = useBearerFirst)
        if (useBearerFirst && (code == 401 || code == 403) && hasApiKeyParam) {
            return perform(sendBearer = false).second
        }
        return firstResult
    }
}
