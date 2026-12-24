package com.example.util

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import java.io.File
import java.io.InputStream
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class VimeoVideoInfo(
    val videoId: String,
    val unlistedHash: String? = null
)

/**
 * Normalizes local paths, device URIs, Google Drive/Dropbox links, and Vimeo URLs
 * into direct streamable endpoints for Media3 ExoPlayer and Coil.
 *
 * Pure JVM implementation (free of android.net.Uri runtime stubs) so unit tests
 * and Android runtime share identical behavior.
 */
object MediaUrlResolver {

    const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    private val drivePathRegex = Regex("""/file/d/([a-zA-Z0-9_-]+)""")
    private val vimeoPlayerRegex = Regex(
        """player\.vimeo\.com/video/(\d{4,15})""",
        RegexOption.IGNORE_CASE
    )
    private val vimeoWebRegex = Regex(
        """(?:^|://|[.\w])vimeo\.com/(?:channels/[^/]+/|groups/[^/]+/videos/|album/\d+/video/|showcase/\d+/video/|manage/videos/|event/|video/)?(\d{4,15})(?:/([a-zA-Z0-9]+))?""",
        RegexOption.IGNORE_CASE
    )
    private val queryHashRegex = Regex("""[?&]h=([a-zA-Z0-9]+)""")
    private val queryIdRegex = Regex("""[?&]id=([a-zA-Z0-9_-]+)""")
    private val directStreamRegex = Regex("""https?://[^"'\s\\<>]+?\.(?:m3u8|mpd|mp4|webm|mkv|mov)(?:\?[^"'\s\\<>]*)?""", RegexOption.IGNORE_CASE)
    private val archiveOrgDetailsRegex = Regex("""archive\.org/(?:details|embed|download)/([^/?#]+)""", RegexOption.IGNORE_CASE)
    private val githubBlobRegex = Regex("""^https?://github\.com/([^/]+)/([^/]+)/blob/(.+)$""", RegexOption.IGNORE_CASE)

    private val explicitMediaExtRegex = Regex(
        """\.(?:mp4|m3u8|m3u|mpd|mkv|webm|mov|ts|flv|avi|m4v|3gp|ogv)(?:$|[?#&])""",
        RegexOption.IGNORE_CASE
    )
    private val explicitDashRegex = Regex(
        """\.(?:mpd)(?:$|[?#&])|[?&](?:format=mpd|type=dash)""",
        RegexOption.IGNORE_CASE
    )

    private val moshi: Moshi by lazy { Moshi.Builder().build() }
    private const val STREAM_CACHE_TTL_MS = 10 * 60 * 1000L
    private const val MAX_ASYNC_RESOLVE_TIMEOUT_MS = 8_500L
    private val resolvedStreamCache = ConcurrentHashMap<String, Pair<Long, List<String>>>()

    private fun getCachedStreams(key: String): List<String>? {
        val entry = resolvedStreamCache[key] ?: return null
        if (System.currentTimeMillis() - entry.first > STREAM_CACHE_TTL_MS || entry.second.isEmpty()) {
            resolvedStreamCache.remove(key)
            return null
        }
        return entry.second
    }

    private fun cacheStreams(key: String, streams: List<String>) {
        if (key.isNotBlank() && streams.isNotEmpty()) {
            resolvedStreamCache[key] = System.currentTimeMillis() to streams
        }
    }

    private fun buildTimedClient(connectTimeoutMs: Int, readTimeoutMs: Int): okhttp3.OkHttpClient {
        return XtreamNetworkClient.sharedHttpClient.newBuilder()
            .connectTimeout(connectTimeoutMs.toLong().coerceAtLeast(1500L), TimeUnit.MILLISECONDS)
            .readTimeout(readTimeoutMs.toLong().coerceAtLeast(1500L), TimeUnit.MILLISECONDS)
            .callTimeout((connectTimeoutMs + readTimeoutMs + 1000).toLong(), TimeUnit.MILLISECONDS)
            .build()
    }

    fun extractGoogleDriveFileId(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        val isDriveHost = trimmed.contains("drive.google.com", ignoreCase = true) ||
            trimmed.contains("drive.usercontent.google.com", ignoreCase = true) ||
            trimmed.contains("docs.google.com/file/", ignoreCase = true)
        if (!isDriveHost) {
            return null
        }
        if (isGoogleDriveFolderUrl(trimmed)) {
            return null
        }

        val pathMatch = drivePathRegex.find(trimmed)
        if (pathMatch != null) {
            return pathMatch.groupValues[1]
        }

        return try {
            val uri = URI(trimmed)
            val query = uri.rawQuery.orEmpty()
            queryIdRegex.find("?$query")?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
        } catch (_: Throwable) {
            queryIdRegex.find(trimmed)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
        }
    }

    fun isGoogleDriveUrl(rawUrl: String): Boolean {
        return extractGoogleDriveFileId(rawUrl) != null
    }

    fun isGoogleDriveFolderUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim().lowercase()
        return trimmed.contains("drive.google.com/drive/folders/") ||
            trimmed.contains("drive.google.com/folderview")
    }

    fun extractVimeoVideoInfo(rawUrl: String): VimeoVideoInfo? {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank() || !trimmed.contains("vimeo.com", ignoreCase = true)) {
            return null
        }

        val queryHash = queryHashRegex.find(trimmed)?.groupValues?.getOrNull(1)

        val playerMatch = vimeoPlayerRegex.find(trimmed)
        if (playerMatch != null) {
            val id = playerMatch.groupValues[1]
            return VimeoVideoInfo(videoId = id, unlistedHash = queryHash)
        }

        val webMatch = vimeoWebRegex.find(trimmed)
        if (webMatch != null) {
            val id = webMatch.groupValues[1]
            val pathHash = webMatch.groupValues.getOrNull(2)?.takeIf {
                it.isNotBlank() && !it.equals("embed", ignoreCase = true) && !it.equals("review", ignoreCase = true)
            }
            return VimeoVideoInfo(videoId = id, unlistedHash = queryHash ?: pathHash)
        }

        return null
    }

    fun isVimeoUrl(rawUrl: String): Boolean {
        return extractVimeoVideoInfo(rawUrl) != null
    }

    fun buildVimeoConfigUrl(info: VimeoVideoInfo): String {
        val hashSuffix = if (!info.unlistedHash.isNullOrBlank()) "?h=${info.unlistedHash}" else ""
        return "https://player.vimeo.com/video/${info.videoId}/config$hashSuffix"
    }

    fun buildVimeoCanonicalUrl(info: VimeoVideoInfo): String {
        val hashSuffix = if (!info.unlistedHash.isNullOrBlank()) "/${info.unlistedHash}" else ""
        return "https://vimeo.com/${info.videoId}$hashSuffix"
    }

    private val bareDomainRegex = Regex("""^[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}(?::\d+)?(?:/.*)?$""")
    private val localFilePrefixRegex = Regex(
        """^/(?:data|storage|sdcard|mnt|cache|tmp|var|users|app|system|oem|vendor|product)/.*""",
        RegexOption.IGNORE_CASE
    )
    private val tmdbImagePathRegex = Regex(
        """^/[A-Za-z0-9_.\-]+\.(?:jpg|jpeg|png|webp)(?:\?.*)?$""",
        RegexOption.IGNORE_CASE
    )

    fun isGoogleCloudStorageUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim().lowercase()
        if (trimmed.isBlank()) return false
        return trimmed.startsWith("gs://") ||
            trimmed.contains("storage.googleapis.com") ||
            trimmed.contains("storage.cloud.google.com") ||
            trimmed.contains("firebasestorage.googleapis.com") ||
            trimmed.contains(".firebasestorage.app/")
    }

    fun convertGcsUriToHttps(rawUrl: String): String {
        val trimmed = rawUrl.replace("\r", "").replace("\n", "").trim()
        if (trimmed.startsWith("gs://", ignoreCase = true)) {
            val withoutScheme = trimmed.substring(5).trimStart('/')
            val slashIdx = withoutScheme.indexOf('/')
            if (slashIdx <= 0) return trimmed
            val bucket = withoutScheme.substring(0, slashIdx)
            val objectPath = withoutScheme.substring(slashIdx + 1)
                .split('/')
                .joinToString("/") { segment ->
                    URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
                }
            return "https://storage.googleapis.com/$bucket/$objectPath"
        }
        if (trimmed.contains("storage.cloud.google.com/", ignoreCase = true)) {
            val afterHost = trimmed.substringAfter("storage.cloud.google.com/", "")
                .trimStart('/')
            if (afterHost.isNotBlank()) {
                val cleanPath = afterHost.substringBefore("?authuser=").substringBefore("&authuser=")
                return "https://storage.googleapis.com/$cleanPath"
            }
        }
        return trimmed
    }

    fun normalizeUriOrPath(rawUrl: String): String {
        val trimmed = rawUrl.replace("\r", "").replace("\n", "").trim()
        if (trimmed.isBlank()) return ""
        if (trimmed.startsWith("gs://", ignoreCase = true) ||
            trimmed.contains("storage.cloud.google.com/", ignoreCase = true)
        ) {
            return convertGcsUriToHttps(trimmed)
        }
        if (trimmed.startsWith("/")) {
            val isRealLocalFile = localFilePrefixRegex.matches(trimmed) || try {
                File(trimmed).exists()
            } catch (_: Throwable) {
                false
            }
            if (!isRealLocalFile && tmdbImagePathRegex.matches(trimmed)) {
                return "https://image.tmdb.org/t/p/w780$trimmed"
            }
            val uriStr = File(trimmed).toURI().toString()
            return if (uriStr.startsWith("file:/") && !uriStr.startsWith("file:///")) {
                "file:///" + uriStr.removePrefix("file:/")
            } else {
                uriStr
            }
        }
        if (!trimmed.contains("://") &&
            (trimmed.contains("vimeo.com/", ignoreCase = true) ||
                trimmed.contains("drive.google.com/", ignoreCase = true) ||
                trimmed.contains("dropbox.com/", ignoreCase = true) ||
                trimmed.contains("storage.googleapis.com/", ignoreCase = true) ||
                bareDomainRegex.matches(trimmed))
        ) {
            return "https://$trimmed"
        }
        return trimmed
    }

    fun resolveDirectImageUrl(rawUrl: String): String {
        val normalized = normalizeUriOrPath(rawUrl)
        if (normalized.isBlank()) return ""
        if (normalized.startsWith("file://") || normalized.startsWith("content://")) {
            return normalized
        }
        val driveId = extractGoogleDriveFileId(normalized)
        if (driveId != null) {
            return "https://lh3.googleusercontent.com/d/$driveId"
        }
        if (normalized.contains("dropbox.com", ignoreCase = true)) {
            return convertDropboxToDirect(normalized)
        }
        return normalized
    }

    fun resolveDirectVideoUrl(rawUrl: String): String {
        val normalized = normalizeUriOrPath(rawUrl)
        // Canonical Vimeo URLs are kept intact in storage so fresh temporary CDN tokens can be
        // extracted dynamically at playback time without expiring.
        if (isVimeoUrl(normalized)) {
            return normalized
        }
        return resolveVideoStreamCandidates(normalized).firstOrNull() ?: normalized
    }

    fun resolveVideoStreamCandidates(rawUrl: String): List<String> {
        val normalized = normalizeUriOrPath(rawUrl)
        if (normalized.isBlank()) return emptyList()

        if (normalized.startsWith("file://") || normalized.startsWith("content://")) {
            return listOf(normalized)
        }

        if (isGoogleCloudStorageUrl(normalized)) {
            return listOf(convertGcsUriToHttps(normalized)).distinct()
        }

        val driveId = extractGoogleDriveFileId(normalized)
        if (driveId != null) {
            return listOf(
                "https://drive.usercontent.google.com/download?id=$driveId&export=download&confirm=t",
                "https://drive.google.com/uc?export=download&id=$driveId&confirm=t"
            )
        }

        if (normalized.contains("dropbox.com", ignoreCase = true)) {
            return listOf(convertDropboxToDirect(normalized)).distinct()
        }

        if (normalized.contains("onedrive.live.com", ignoreCase = true)) {
            return listOf(convertOneDriveToDirect(normalized)).distinct()
        }

        val githubRaw = convertGithubBlobToRaw(normalized)
        if (githubRaw != null) {
            return listOf(githubRaw, normalized).distinct()
        }

        return listOf(normalized)
    }

    fun isExplicitMediaFileUrl(rawUrl: String): Boolean {
        val normalized = normalizeUriOrPath(rawUrl)
        if (normalized.isBlank()) return false
        if (normalized.startsWith("file://") || normalized.startsWith("content://")) return true
        val lower = normalized.lowercase()
        return explicitMediaExtRegex.containsMatchIn(lower) ||
            lower.contains("format=m3u8") ||
            lower.contains("type=hls") ||
            lower.contains("format=mpd") ||
            lower.contains("type=dash")
    }

    fun isExplicitDashUrl(rawUrl: String): Boolean {
        return explicitDashRegex.containsMatchIn(normalizeUriOrPath(rawUrl).lowercase())
    }

    fun isExplicitHlsUrl(rawUrl: String, displayNameLower: String = ""): Boolean {
        val lower = normalizeUriOrPath(rawUrl).lowercase()
        val pathOnly = lower.substringBefore('?').substringBefore('#')
        if (pathOnly.endsWith(".mp4") || pathOnly.endsWith(".mkv") || pathOnly.endsWith(".webm") || pathOnly.endsWith(".mov")) {
            return false
        }
        return pathOnly.endsWith(".m3u8") ||
            pathOnly.endsWith(".m3u") ||
            lower.contains(".m3u8") ||
            lower.contains("format=m3u8") ||
            lower.contains("type=hls") ||
            displayNameLower.endsWith(".m3u8") ||
            displayNameLower.endsWith(".m3u") ||
            Regex("""\.m3u(?:$|[?#&])""").containsMatchIn(lower)
    }

    fun isLikelyWebPageUrl(rawUrl: String): Boolean {
        val normalized = normalizeUriOrPath(rawUrl)
        if (!normalized.startsWith("http://", ignoreCase = true) &&
            !normalized.startsWith("https://", ignoreCase = true)
        ) {
            return false
        }
        if (isGoogleDriveUrl(normalized) || isVimeoUrl(normalized)) return false
        if (normalized.contains("dropbox.com", ignoreCase = true)) return false
        if (isGoogleCloudStorageUrl(normalized)) {
            return false
        }
        return !isExplicitMediaFileUrl(normalized)
    }

    fun extractArchiveOrgIdentifier(rawUrl: String): String? {
        val normalized = normalizeUriOrPath(rawUrl)
        return archiveOrgDetailsRegex.find(normalized)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    @Suppress("UNCHECKED_CAST")
    fun parseArchiveOrgMetadataJson(jsonText: String, identifier: String): Pair<List<String>, String?> {
        if (jsonText.isBlank() || identifier.isBlank()) return emptyList<String>() to null
        return try {
            val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
            val adapter = moshi.adapter<Map<String, Any>>(mapType)
            val root = adapter.fromJson(jsonText) ?: return emptyList<String>() to null
            val files = root["files"] as? List<*> ?: return emptyList<String>() to null

            val videos = mutableListOf<Triple<Int, Long, String>>()
            var thumbUrl: String? = null
            for (entry in files) {
                val map = entry as? Map<String, Any> ?: continue
                val name = (map["name"] as? String)?.trim() ?: continue
                val lowerName = name.lowercase()
                val source = (map["source"] as? String)?.trim()?.lowercase().orEmpty()
                val format = (map["format"] as? String)?.trim()?.lowercase().orEmpty()
                val sizeBytes = when (val rawSize = map["size"]) {
                    is Number -> rawSize.toLong()
                    is String -> rawSize.trim().toLongOrNull() ?: 0L
                    else -> 0L
                }
                val encodedPath = name.split('/').joinToString("/") { part ->
                    URLEncoder.encode(part, "UTF-8").replace("+", "%20")
                }
                val fullUrl = "https://archive.org/download/$identifier/$encodedPath"
                when {
                    lowerName.endsWith(".mp4") -> {
                        val isIaStreamingDerivative = lowerName.endsWith(".ia.mp4") ||
                            (source == "derivative" && (format.contains("h.264") || format.contains("mpeg4")))
                        val isCompact512 = lowerName.endsWith("_512kb.mp4")
                        val isHugeOriginal = sizeBytes > 2_200_000_000L
                        val score = when {
                            isIaStreamingDerivative && !isCompact512 && !isHugeOriginal -> 125
                            isIaStreamingDerivative && !isCompact512 -> 115
                            !isCompact512 && !isHugeOriginal -> 100
                            isCompact512 -> 92
                            else -> 88
                        }
                        videos.add(Triple(score, sizeBytes, fullUrl))
                    }
                    lowerName.endsWith(".mkv") -> videos.add(Triple(80, sizeBytes, fullUrl))
                    lowerName.endsWith(".webm") -> videos.add(Triple(70, sizeBytes, fullUrl))
                    lowerName.endsWith(".mov") -> videos.add(Triple(60, sizeBytes, fullUrl))
                    lowerName.endsWith(".ogv") -> videos.add(Triple(50, sizeBytes, fullUrl))
                    thumbUrl == null && (lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") || lowerName.endsWith(".png")) && !lowerName.contains("__ia_thumb") ->
                        thumbUrl = fullUrl
                }
            }
            if (thumbUrl == null) {
                thumbUrl = "https://archive.org/services/img/$identifier"
            }
            val orderedStreams = videos
                .sortedWith(
                    compareByDescending<Triple<Int, Long, String>> { it.first }
                        .thenBy { if (it.second in 1L..2_200_000_000L) it.second else Long.MAX_VALUE }
                )
                .map { it.third }
                .distinct()
            orderedStreams to thumbUrl
        } catch (_: Throwable) {
            emptyList<String>() to null
        }
    }

    fun extractVideoUrlsFromHtml(html: String, baseUrl: String): List<String> {
        if (html.isBlank()) return emptyList()
        val unescaped = html
            .replace("\\u002F", "/")
            .replace("\\u002f", "/")
            .replace("\\/", "/")
            .replace("\\u0026", "&")
            .replace("\\u003D", "=")
            .replace("\\u003d", "=")
            .replace("&amp;", "&")

        val results = LinkedHashSet<String>()

        fun addCandidate(raw: String?) {
            val trimmed = raw?.trim()?.trim('"', '\'', '\\', ',', ';') ?: return
            if (trimmed.isBlank() || trimmed.startsWith("blob:", ignoreCase = true) || trimmed.startsWith("data:", ignoreCase = true)) return
            val resolved = resolveRelativeUrl(baseUrl, trimmed) ?: return
            if (resolved.startsWith("http://", ignoreCase = true) || resolved.startsWith("https://", ignoreCase = true)) {
                results.add(resolved)
            }
        }

        // 1. OpenGraph & Twitter Card video meta tags
        val metaRegex = Regex(
            """<meta[^>]+(?:property|name)=["'](?:og:video(?::url|:secure_url)?|twitter:player:stream)["'][^>]+content=["']([^"']+)["']|<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name)=["'](?:og:video(?::url|:secure_url)?|twitter:player:stream)["']""",
            RegexOption.IGNORE_CASE
        )
        metaRegex.findAll(unescaped).forEach { m ->
            val candidate = m.groupValues[1].ifBlank { m.groupValues[2] }
            if (isExplicitMediaFileUrl(candidate)) addCandidate(candidate)
        }

        // 2. HTML5 <source src="..."> and <video src="..."> tags
        val tagSrcRegex = Regex(
            """<(?:source|video)\b[^>]*\bsrc=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        tagSrcRegex.findAll(unescaped).forEach { m ->
            addCandidate(m.groupValues[1])
        }

        // 3. JSON-LD contentUrl and JS player configs (hlsUrl, videoUrl, file, src, url)
        val jsKeyRegex = Regex(
            """["']?(?:contentUrl|hlsUrl|dashUrl|streamUrl|videoUrl|playbackUrl|mp4Url|file|src)["']?\s*[:=]\s*["']([^"'\s]+\.(?:m3u8|mpd|mp4|webm|mkv|mov|ts)(?:\?[^"'\s]*)?)["']""",
            RegexOption.IGNORE_CASE
        )
        jsKeyRegex.findAll(unescaped).forEach { m ->
            addCandidate(m.groupValues[1])
        }

        // 4. Direct stream URLs anywhere in page text/scripts (prioritizing adaptive HLS/DASH then MP4)
        val allMatches = directStreamRegex.findAll(unescaped).map { it.value }.toList()
        allMatches.filter { it.contains(".m3u8", ignoreCase = true) }.forEach { addCandidate(it) }
        allMatches.filter { it.contains(".mpd", ignoreCase = true) }.forEach { addCandidate(it) }
        allMatches.forEach { addCandidate(it) }

        return results.toList()
    }

    fun extractIframeUrlsFromHtml(html: String, baseUrl: String): List<String> {
        if (html.isBlank()) return emptyList()
        val unescaped = html.replace("\\/", "/").replace("&amp;", "&")
        val iframeRegex = Regex("""<iframe\b[^>]*\bsrc=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        val blockedHosts = listOf("doubleclick", "googlesyndication", "googletagmanager", "facebook.com/plugins", "adservice")
        return iframeRegex.findAll(unescaped)
            .mapNotNull { resolveRelativeUrl(baseUrl, it.groupValues[1]) }
            .filter { url ->
                val lower = url.lowercase()
                (lower.startsWith("http://") || lower.startsWith("https://")) &&
                    blockedHosts.none { lower.contains(it) }
            }
            .distinct()
            .toList()
    }

    fun extractPosterUrlFromHtml(html: String, baseUrl: String): String? {
        if (html.isBlank()) return null
        val unescaped = html.replace("\\/", "/").replace("&amp;", "&")
        val metaImageRegex = Regex(
            """<meta[^>]+(?:property|name)=["'](?:og:image(?::secure_url|:url)?|twitter:image(?::src)?)["'][^>]+content=["']([^"']+)["']|<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name)=["'](?:og:image(?::secure_url|:url)?|twitter:image(?::src)?)["']""",
            RegexOption.IGNORE_CASE
        )
        metaImageRegex.findAll(unescaped).forEach { m ->
            val raw = m.groupValues[1].ifBlank { m.groupValues[2] }
            val resolved = resolveRelativeUrl(baseUrl, raw)
            if (!resolved.isNullOrBlank() && resolved.startsWith("http")) return resolved
        }
        val videoPoster = Regex("""<video\b[^>]*\bposter=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .find(unescaped)?.groupValues?.getOrNull(1)
        return resolveRelativeUrl(baseUrl, videoPoster)
    }

    private fun resolveRelativeUrl(baseUrl: String, candidate: String?): String? {
        val clean = candidate?.trim() ?: return null
        if (clean.isBlank() || clean.startsWith("javascript:", ignoreCase = true) || clean.startsWith("#")) return null
        return try {
            if (clean.startsWith("//")) {
                val baseScheme = try { URI(baseUrl).scheme ?: "https" } catch (_: Throwable) { "https" }
                "$baseScheme:$clean"
            } else if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) {
                clean
            } else {
                URI(baseUrl).resolve(clean).toString()
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun originReferer(rawUrl: String): String {
        return try {
            val uri = URI(rawUrl)
            val portSuffix = if (uri.port > 0 && uri.port != 80 && uri.port != 443) ":${uri.port}" else ""
            "${uri.scheme ?: "https"}://${uri.host}$portSuffix/"
        } catch (_: Throwable) {
            rawUrl
        }
    }

    /**
     * Parses Vimeo `/config` JSON payload into ordered playable stream URLs:
     * 1. Adaptive HLS (`.m3u8`) URLs prioritizing `default_cdn`
     * 2. Progressive `.mp4` URLs sorted highest resolution first
     */
    @Suppress("UNCHECKED_CAST")
    fun parseVimeoConfigJson(jsonText: String): List<String> {
        if (jsonText.isBlank()) return emptyList()
        return try {
            val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
            val adapter = moshi.adapter<Map<String, Any>>(mapType)
            val root = adapter.fromJson(jsonText) ?: return emptyList()
            val request = root["request"] as? Map<String, Any> ?: return emptyList()
            val files = request["files"] as? Map<String, Any> ?: return emptyList()

            val results = mutableListOf<String>()

            // 1. HLS streams (adaptive bitrate + compatible with ExoPlayer Quality selector)
            val hls = files["hls"] as? Map<String, Any>
            if (hls != null) {
                val defaultCdn = hls["default_cdn"] as? String
                val cdns = hls["cdns"] as? Map<String, Any>
                if (cdns != null) {
                    if (!defaultCdn.isNullOrBlank()) {
                        val defaultEntry = cdns[defaultCdn] as? Map<String, Any>
                        val defaultUrl = defaultEntry?.get("url") as? String
                        if (!defaultUrl.isNullOrBlank() && defaultUrl.startsWith("http")) {
                            results.add(defaultUrl)
                        }
                    }
                    cdns.values.forEach { entry ->
                        val cdnMap = entry as? Map<String, Any>
                        val url = cdnMap?.get("url") as? String
                        if (!url.isNullOrBlank() && url.startsWith("http")) {
                            results.add(url)
                        }
                    }
                }
            }

            // 2. Progressive MP4 streams sorted descending by video height (1080p -> 720p -> 540p -> 360p)
            val progressive = files["progressive"] as? List<*>
            if (progressive != null) {
                val sortedMp4 = progressive
                    .mapNotNull { it as? Map<String, Any> }
                    .mapNotNull { item ->
                        val url = (item["url"] as? String)?.trim()
                        if (url.isNullOrBlank() || !url.startsWith("http")) return@mapNotNull null
                        val height = (item["height"] as? Number)?.toInt() ?: 0
                        val width = (item["width"] as? Number)?.toInt() ?: 0
                        Triple(height, width, url)
                    }
                    .sortedWith(compareByDescending<Triple<Int, Int, String>> { it.first }.thenByDescending { it.second })
                sortedMp4.forEach { results.add(it.third) }
            }

            results.distinct()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /**
     * Asynchronously resolves streamable URLs for ExoPlayer, performing remote config extraction
     * for Vimeo links, HTML virus-scan confirmation extraction for large Google Drive files,
     * and instant resolution for all other sources.
     */
    @Suppress("UNCHECKED_CAST")
    suspend fun resolvePlayableVideoUrlsAsync(rawUrl: String): List<String> {
        val normalized = normalizeUriOrPath(rawUrl)
        if (normalized.isBlank()) return emptyList()
        getCachedStreams(normalized)?.let { return it }

        val resolved = withTimeoutOrNull(MAX_ASYNC_RESOLVE_TIMEOUT_MS) {
            resolvePlayableVideoUrlsUncached(normalized)
        }
        val finalList = if (!resolved.isNullOrEmpty()) {
            resolved.distinct()
        } else {
            resolveVideoStreamCandidates(normalized)
        }
        if (finalList.isNotEmpty() && finalList != listOf(normalized)) {
            cacheStreams(normalized, finalList)
        }
        return finalList
    }

    private suspend fun resolvePlayableVideoUrlsUncached(normalized: String): List<String> {
        val driveId = extractGoogleDriveFileId(normalized)
        if (driveId != null) {
            val resolvedDrive = withContext(Dispatchers.IO) {
                resolveGoogleDriveConfirmedUrl(driveId)
            }
            val defaults = resolveVideoStreamCandidates(normalized)
            return (listOfNotNull(resolvedDrive) + defaults).distinct()
        }

        val vimeoInfo = extractVimeoVideoInfo(normalized)
        if (vimeoInfo == null) {
            val archiveId = extractArchiveOrgIdentifier(normalized)
            if (archiveId != null) {
                val archiveStreams = withContext(Dispatchers.IO) {
                    val metaJson = fetchTextWithHeaders(
                        urlString = "https://archive.org/metadata/$archiveId",
                        referer = "https://archive.org/",
                        accept = "application/json",
                        connectTimeoutMs = 3500,
                        readTimeoutMs = 4500
                    )
                    if (!metaJson.isNullOrBlank()) {
                        parseArchiveOrgMetadataJson(metaJson, archiveId).first
                    } else {
                        emptyList()
                    }
                }
                if (archiveStreams.isNotEmpty()) {
                    return archiveStreams
                }
            }

            if (isLikelyWebPageUrl(normalized)) {
                val webStreams = withContext(Dispatchers.IO) {
                    resolveGeneralWebsiteStreams(normalized)
                }
                if (webStreams.isNotEmpty()) {
                    return webStreams
                }
            }

            return resolveVideoStreamCandidates(normalized)
        }

        return withContext(Dispatchers.IO) {
            // Strategy 1: Direct Vimeo player config endpoint
            val configUrl = buildVimeoConfigUrl(vimeoInfo)
            val configBody = fetchTextWithHeaders(
                urlString = configUrl,
                referer = "https://vimeo.com/",
                accept = "application/json"
            )
            if (!configBody.isNullOrBlank()) {
                val parsed = parseVimeoConfigJson(configBody)
                if (parsed.isNotEmpty()) {
                    return@withContext parsed
                }
            }

            // Strategy 2: Embedded player HTML inspection for locked/alternative embeds
            val embedHashQuery = if (!vimeoInfo.unlistedHash.isNullOrBlank()) "?h=${vimeoInfo.unlistedHash}" else ""
            val embedUrl = "https://player.vimeo.com/video/${vimeoInfo.videoId}$embedHashQuery"
            val htmlBody = fetchTextWithHeaders(
                urlString = embedUrl,
                referer = "https://vimeo.com/",
                accept = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
            )
            if (!htmlBody.isNullOrBlank()) {
                val parsed = parseStreamsFromVimeoHtml(htmlBody)
                if (parsed.isNotEmpty()) {
                    return@withContext parsed
                }
            }

            // Strategy 3: Vimeo oEmbed API iframe src discovery (captures unlisted hash or tokenized player src)
            try {
                val encoded = URLEncoder.encode(buildVimeoCanonicalUrl(vimeoInfo), "UTF-8")
                val oembedJson = fetchTextWithHeaders(
                    urlString = "https://vimeo.com/api/oembed.json?url=$encoded",
                    referer = "https://vimeo.com/",
                    accept = "application/json",
                    connectTimeoutMs = 4000,
                    readTimeoutMs = 4000
                )
                if (!oembedJson.isNullOrBlank()) {
                    val iframeSrc = Regex("""src=["'](https://player\.vimeo\.com/video/[^"']+)["']""")
                        .find(oembedJson.replace("\\/", "/").replace("\\\"", "\""))
                        ?.groupValues?.getOrNull(1)
                    if (!iframeSrc.isNullOrBlank()) {
                        val iframeInfo = extractVimeoVideoInfo(iframeSrc)
                        if (iframeInfo != null && iframeInfo.unlistedHash != vimeoInfo.unlistedHash) {
                            val hashConfigBody = fetchTextWithHeaders(
                                urlString = buildVimeoConfigUrl(iframeInfo),
                                referer = "https://vimeo.com/",
                                accept = "application/json"
                            )
                            if (!hashConfigBody.isNullOrBlank()) {
                                val parsed = parseVimeoConfigJson(hashConfigBody)
                                if (parsed.isNotEmpty()) return@withContext parsed
                            }
                        }
                        val iframeHtml = fetchTextWithHeaders(
                            urlString = iframeSrc,
                            referer = "https://vimeo.com/",
                            accept = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
                        )
                        if (!iframeHtml.isNullOrBlank()) {
                            val parsed = parseStreamsFromVimeoHtml(iframeHtml)
                            if (parsed.isNotEmpty()) return@withContext parsed
                        }
                    }
                }
            } catch (_: Throwable) {}

            // Strategy 4: Canonical vimeo.com page inspection for tokenized config_url
            val pageHtml = fetchTextWithHeaders(
                urlString = buildVimeoCanonicalUrl(vimeoInfo),
                referer = "https://vimeo.com/",
                accept = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
            )
            if (!pageHtml.isNullOrBlank()) {
                val unescaped = pageHtml.replace("\\u0026", "&").replace("\\/", "/")
                val configUrlMatch = Regex("""["']config_url["']\s*:\s*["'](https://player\.vimeo\.com/video/[^"']+)["']""")
                    .find(unescaped)
                    ?.groupValues?.getOrNull(1)
                if (!configUrlMatch.isNullOrBlank()) {
                    val discoveredConfig = fetchTextWithHeaders(
                        urlString = configUrlMatch,
                        referer = "https://vimeo.com/",
                        accept = "application/json"
                    )
                    if (!discoveredConfig.isNullOrBlank()) {
                        val parsed = parseVimeoConfigJson(discoveredConfig)
                        if (parsed.isNotEmpty()) return@withContext parsed
                    }
                }
                val parsed = parseStreamsFromVimeoHtml(unescaped)
                if (parsed.isNotEmpty()) return@withContext parsed
            }

            emptyList()
        }
    }

    private fun parseStreamsFromVimeoHtml(htmlBody: String): List<String> {
        val jsonSlices = extractJsonObjectsContainingFiles(htmlBody)
        for (slice in jsonSlices) {
            val parsed = parseVimeoConfigJson(slice)
            if (parsed.isNotEmpty()) {
                return parsed
            }
        }
        return directStreamRegex.findAll(htmlBody.replace("\\/", "/"))
            .map { it.value.trimEnd('\\', '"', '\'', ',') }
            .filter { it.startsWith("https://") }
            .toList()
            .distinct()
    }

    private fun extractHiddenInputValue(html: String, fieldName: String): String? {
        val nameFirst = Regex(
            """<input[^>]*name=["']$fieldName["'][^>]*value=["']([^"']*)["']""",
            RegexOption.IGNORE_CASE
        ).find(html)?.groupValues?.getOrNull(1)
        if (!nameFirst.isNullOrBlank()) return nameFirst

        val valueFirst = Regex(
            """<input[^>]*value=["']([^"']*)["'][^>]*name=["']$fieldName["']""",
            RegexOption.IGNORE_CASE
        ).find(html)?.groupValues?.getOrNull(1)
        return valueFirst?.takeIf { it.isNotBlank() }
    }

    private fun resolveGoogleDriveConfirmedUrl(fileId: String): String? {
        val probeCandidates = listOf(
            "https://drive.usercontent.google.com/download?id=$fileId&export=download&confirm=t",
            "https://drive.google.com/uc?export=download&id=$fileId"
        )
        val client = buildTimedClient(connectTimeoutMs = 4000, readTimeoutMs = 4500)
        for (candidateUrl in probeCandidates) {
            try {
                val req = Request.Builder()
                    .url(candidateUrl)
                    .header("User-Agent", BROWSER_USER_AGENT)
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val code = resp.code
                    val contentType = resp.header("Content-Type").orEmpty().lowercase()
                    if (code in 200..299 && contentType.contains("text/html")) {
                        val stream = resp.body?.byteStream() ?: return@use
                        val html = readBoundedText(stream, 128 * 1024)
                        val formAction = Regex("""<form[^>]*action=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                            .find(html)?.groupValues?.getOrNull(1)
                            ?.takeIf { it.startsWith("http") }
                            ?: "https://drive.usercontent.google.com/download"
                        val uuid = extractHiddenInputValue(html, "uuid")
                        val confirm = extractHiddenInputValue(html, "confirm") ?: "t"
                        val atToken = extractHiddenInputValue(html, "at")
                        val authUser = extractHiddenInputValue(html, "authuser")
                        if (!uuid.isNullOrBlank() || !atToken.isNullOrBlank() || html.contains("download-form", ignoreCase = true)) {
                            return buildString {
                                append(formAction)
                                append(if (formAction.contains("?")) "&" else "?")
                                append("id=")
                                append(URLEncoder.encode(fileId, "UTF-8"))
                                append("&export=download&confirm=")
                                append(URLEncoder.encode(confirm, "UTF-8"))
                                if (!uuid.isNullOrBlank()) {
                                    append("&uuid=")
                                    append(URLEncoder.encode(uuid, "UTF-8"))
                                }
                                if (!atToken.isNullOrBlank()) {
                                    append("&at=")
                                    append(URLEncoder.encode(atToken, "UTF-8"))
                                }
                                if (!authUser.isNullOrBlank()) {
                                    append("&authuser=")
                                    append(URLEncoder.encode(authUser, "UTF-8"))
                                }
                            }
                        }
                    } else if (code in 200..299) {
                        return resp.request.url.toString().takeIf { it.startsWith("http") } ?: candidateUrl
                    }
                }
            } catch (_: Throwable) {
                // Try next probe candidate
            }
        }
        return null
    }

    /**
     * Fetches the public Vimeo oEmbed thumbnail URL so Admin uploads with a Vimeo link
     * automatically get real poster artwork when Poster URL is left blank.
     */
    @Suppress("UNCHECKED_CAST")
    suspend fun resolveVimeoThumbnailAsync(rawUrl: String): String? {
        val info = extractVimeoVideoInfo(rawUrl) ?: return null
        return withContext(Dispatchers.IO) {
            try {
                val encoded = URLEncoder.encode(buildVimeoCanonicalUrl(info), "UTF-8")
                val oembedUrl = "https://vimeo.com/api/oembed.json?url=$encoded"
                val jsonText = fetchTextWithHeaders(
                    urlString = oembedUrl,
                    referer = "https://vimeo.com/",
                    accept = "application/json",
                    connectTimeoutMs = 2500,
                    readTimeoutMs = 2500
                ) ?: return@withContext null

                val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
                val adapter = moshi.adapter<Map<String, Any>>(mapType)
                val root = adapter.fromJson(jsonText) ?: return@withContext null
                val thumb = (root["thumbnail_url"] as? String)?.trim()
                thumb?.takeIf { it.startsWith("http") }
            } catch (_: Throwable) {
                null
            }
        }
    }

    /**
     * Resolves a poster thumbnail automatically for Vimeo, Google Drive, Archive.org, or any
     * worldwide website URL using OpenGraph/Twitter/video poster tags.
     */
    suspend fun resolveWebsiteThumbnailAsync(rawUrl: String): String? {
        val normalized = normalizeUriOrPath(rawUrl)
        if (normalized.isBlank()) return null
        if (isVimeoUrl(normalized)) return resolveVimeoThumbnailAsync(normalized)
        if (isGoogleDriveUrl(normalized)) return resolveDirectImageUrl(normalized)
        val archiveId = extractArchiveOrgIdentifier(normalized)
        if (archiveId != null) {
            return "https://archive.org/services/img/$archiveId"
        }
        if (!normalized.startsWith("http://", true) && !normalized.startsWith("https://", true)) {
            return null
        }
        return withContext(Dispatchers.IO) {
            val probe = fetchWebPageBody(normalized, maxBytes = 128 * 1024) ?: return@withContext null
            extractPosterUrlFromHtml(probe.second, probe.first)
        }
    }

    private fun resolveGeneralWebsiteStreams(pageUrl: String): List<String> {
        val probe = probeHttpTarget(pageUrl, referer = originReferer(pageUrl)) ?: return listOf(pageUrl)
        val (finalUrl, isDirectStream, bodyText) = probe
        if (isDirectStream) {
            return listOf(finalUrl, pageUrl).distinct()
        }
        val html = bodyText.orEmpty()
        if (html.isNotBlank()) {
            val extracted = extractVideoUrlsFromHtml(html, finalUrl)
            if (extracted.isNotEmpty()) {
                return (extracted + listOf(finalUrl, pageUrl)).distinct()
            }

            // 1-hop embedded iframe inspection (supports Vimeo, Drive, or HTML5 iframe players worldwide)
            val iframes = extractIframeUrlsFromHtml(html, finalUrl).take(1)
            for (iframeUrl in iframes) {
                val iframeVimeo = extractVimeoVideoInfo(iframeUrl)
                if (iframeVimeo != null) {
                    val vimeoBody = fetchTextWithHeaders(
                        urlString = buildVimeoConfigUrl(iframeVimeo),
                        referer = finalUrl,
                        accept = "application/json",
                        connectTimeoutMs = 4500,
                        readTimeoutMs = 5000
                    )
                    if (!vimeoBody.isNullOrBlank()) {
                        val parsed = parseVimeoConfigJson(vimeoBody)
                        if (parsed.isNotEmpty()) return parsed
                    }
                }
                val iframeDriveId = extractGoogleDriveFileId(iframeUrl)
                if (iframeDriveId != null) {
                    resolveGoogleDriveConfirmedUrl(iframeDriveId)?.let { return listOf(it) }
                }
                val iframeProbe = probeHttpTarget(iframeUrl, referer = finalUrl)
                if (iframeProbe != null) {
                    if (iframeProbe.second) {
                        return listOf(iframeProbe.first, pageUrl).distinct()
                    }
                    val iframeStreams = extractVideoUrlsFromHtml(iframeProbe.third.orEmpty(), iframeProbe.first)
                    if (iframeStreams.isNotEmpty()) {
                        return (iframeStreams + listOf(finalUrl, pageUrl)).distinct()
                    }
                }
            }
        }
        return listOf(finalUrl, pageUrl).distinct()
    }

    private fun probeHttpTarget(
        urlString: String,
        referer: String
    ): Triple<String, Boolean, String?>? {
        return try {
            val client = buildTimedClient(connectTimeoutMs = 3500, readTimeoutMs = 4500)
            val req = Request.Builder()
                .url(urlString)
                .header("User-Agent", BROWSER_USER_AGENT)
                .header("Referer", referer)
                .header("Accept", "text/html,application/xhtml+xml,video/*,application/vnd.apple.mpegurl,application/dash+xml,*/*;q=0.8")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code !in 200..399) return null
                val finalUrl = resp.request.url.toString().takeIf { it.startsWith("http") } ?: urlString
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                val isDirect = contentType.startsWith("video/") ||
                    contentType.startsWith("audio/") ||
                    contentType.contains("mpegurl") ||
                    contentType.contains("dash+xml") ||
                    contentType.contains("octet-stream") ||
                    contentType.contains("mp4") ||
                    isExplicitMediaFileUrl(finalUrl)
                if (isDirect) {
                    return Triple(finalUrl, true, null)
                }
                val stream = resp.body?.byteStream() ?: return Triple(finalUrl, false, "")
                val body = readBoundedText(stream, 256 * 1024)
                if (body.trimStart().startsWith("#EXTM3U", ignoreCase = true)) {
                    return Triple(finalUrl, true, null)
                }
                Triple(finalUrl, false, body)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun fetchWebPageBody(urlString: String, maxBytes: Int): Pair<String, String>? {
        return try {
            val client = buildTimedClient(connectTimeoutMs = 2500, readTimeoutMs = 2500)
            val req = Request.Builder()
                .url(urlString)
                .header("User-Agent", BROWSER_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code !in 200..299) return null
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                if (!contentType.contains("html") && !contentType.contains("text/")) return null
                val finalUrl = resp.request.url.toString()
                val stream = resp.body?.byteStream() ?: return null
                finalUrl to readBoundedText(stream, maxBytes)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun readBoundedText(stream: InputStream, maxBytes: Int): String {
        val buf = ByteArray(8192)
        val sb = StringBuilder()
        var total = 0
        while (total < maxBytes) {
            val read = stream.read(buf)
            if (read <= 0) break
            sb.append(String(buf, 0, read, Charsets.UTF_8))
            total += read
        }
        return sb.toString()
    }

    private fun extractJsonObjectsContainingFiles(html: String): List<String> {
        val markers = listOf("window.playerConfig", "var config =", "\"request\":")
        val slices = mutableListOf<String>()
        for (marker in markers) {
            val idx = html.indexOf(marker)
            if (idx < 0) continue
            val braceStart = if (marker == "\"request\":") {
                html.lastIndexOf('{', idx)
            } else {
                html.indexOf('{', idx)
            }
            if (braceStart < 0) continue
            var depth = 0
            var inString = false
            var escaped = false
            for (i in braceStart until html.length) {
                val ch = html[i]
                if (escaped) {
                    escaped = false
                    continue
                }
                if (ch == '\\') {
                    escaped = true
                    continue
                }
                if (ch == '"') {
                    inString = !inString
                    continue
                }
                if (!inString) {
                    if (ch == '{') depth++
                    else if (ch == '}') {
                        depth--
                        if (depth == 0) {
                            slices.add(html.substring(braceStart, i + 1))
                            break
                        }
                    }
                }
            }
        }
        return slices
    }

    private fun fetchTextWithHeaders(
        urlString: String,
        referer: String,
        accept: String,
        connectTimeoutMs: Int = 3500,
        readTimeoutMs: Int = 4500
    ): String? {
        return try {
            val client = buildTimedClient(connectTimeoutMs = connectTimeoutMs, readTimeoutMs = readTimeoutMs)
            val req = Request.Builder()
                .url(urlString)
                .header("User-Agent", BROWSER_USER_AGENT)
                .header("Referer", referer)
                .header("Accept", accept)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code in 200..299) {
                    val stream = resp.body?.byteStream() ?: return@use null
                    readBoundedText(stream, 512 * 1024)
                } else {
                    null
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun convertDropboxToDirect(url: String): String {
        return url
            .replace("www.dropbox.com", "dl.dropboxusercontent.com", ignoreCase = true)
            .replace("?dl=0", "?raw=1", ignoreCase = true)
            .replace("&dl=0", "&raw=1", ignoreCase = true)
    }

    private fun convertOneDriveToDirect(url: String): String {
        return when {
            url.contains("download=1", ignoreCase = true) -> url
            url.contains("?") -> "$url&download=1"
            else -> "$url?download=1"
        }
    }

    private fun convertGithubBlobToRaw(url: String): String? {
        val m = githubBlobRegex.find(url) ?: return null
        val owner = m.groupValues[1]
        val repo = m.groupValues[2]
        val path = m.groupValues[3]
        return "https://raw.githubusercontent.com/$owner/$repo/$path"
    }

    private val imdbIdRegex = Regex("""^tt\d{6,10}$""", RegexOption.IGNORE_CASE)
    private val numericTmdbIdRegex = Regex("""^\d{1,9}$""")
    private val vidsrcHostRegex = Regex("""^https?://(?:[\w-]+\.)?vidsrc\.(?:sh|to|me|cc|xyz)/embed/""", RegexOption.IGNORE_CASE)

    fun isVidsrcEmbedUrl(rawUrl: String): Boolean {
        return vidsrcHostRegex.containsMatchIn(rawUrl.trim())
    }

    fun isBareImdbId(rawInput: String): Boolean {
        return imdbIdRegex.matches(rawInput.trim())
    }

    /**
     * Resolves an IMDb ID (tt...), numeric TMDB ID, or existing vidsrc URL into a direct
     * vidsrc.sh embed URL. No API key required.
     */
    fun buildVidsrcEmbedUrl(
        idOrUrl: String,
        isTv: Boolean = false,
        season: Int? = null,
        episode: Int? = null
    ): String? {
        val clean = idOrUrl.trim()
        if (clean.isBlank()) return null
        if (isVidsrcEmbedUrl(clean)) return normalizeUriOrPath(clean)
        val validId = when {
            imdbIdRegex.matches(clean) -> clean.lowercase()
            numericTmdbIdRegex.matches(clean) && clean.toLongOrNull()?.let { it > 0L } == true -> clean
            else -> return null
        }
        return if (isTv) {
            if (season != null && season > 0 && episode != null && episode > 0) {
                "https://vidsrc.sh/embed/tv/$validId/$season/$episode"
            } else {
                "https://vidsrc.sh/embed/tv/$validId"
            }
        } else {
            "https://vidsrc.sh/embed/movie/$validId"
        }
    }

    /**
     * Returns clean, full-bleed HTML wrapping the canonical vidsrc.sh iframe embed:
     * <iframe src="https://vidsrc.sh/embed/movie/{id}" width="100%" height="560" frameborder="0" allowfullscreen></iframe>
     */
    fun buildVidsrcIframeHtml(embedUrl: String): String {
        val safeSrc = embedUrl.trim()
            .replace("&", "&amp;")
            .replace("\"", "&quot;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
              <style>
                html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #000; overflow: hidden; }
                iframe { border: 0; width: 100%; height: 100%; min-height: 560px; display: block; background: #000; }
              </style>
            </head>
            <body>
              <iframe src="$safeSrc" width="100%" height="560" frameborder="0" allowfullscreen allow="autoplay; fullscreen; encrypted-media; picture-in-picture"></iframe>
            </body>
            </html>
        """.trimIndent()
    }
}

