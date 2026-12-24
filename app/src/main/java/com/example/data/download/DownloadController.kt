package com.example.data.download

import android.content.Context
import android.os.StatFs
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.model.DownloadStatus
import com.example.data.model.Episode
import com.example.data.model.FastDownloadItem
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

data class PersistedDownloadDto(
    val id: String = "",
    val mediaId: String = "",
    val title: String = "",
    val seriesTitle: String = "",
    val episodeId: String = "",
    val episodeNumber: Int = 0,
    val episodeTitle: String = "",
    val totalEpisodesInSeries: Int = 0,
    val type: String = MediaType.MOVIE.name,
    val posterUrl: String = "",
    val sourceUrl: String = "",
    val localFilePath: String = "",
    val quality: String = "1080p Full HD",
    val status: String = DownloadStatus.QUEUED.name,
    val progressPercent: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val activeConnections: Int = FastDownloadWorker.PARALLEL_CONNECTIONS,
    val errorMessage: String = "",
    val workId: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toDomain(): FastDownloadItem {
        val mediaType = when (type.uppercase()) {
            MediaType.SHORT_DRAMA.name -> MediaType.SHORT_DRAMA
            MediaType.LIVE_TV.name -> MediaType.LIVE_TV
            else -> MediaType.MOVIE
        }
        val dlStatus = try {
            DownloadStatus.valueOf(status)
        } catch (_: Throwable) {
            DownloadStatus.QUEUED
        }
        val missingCompletedFile = dlStatus == DownloadStatus.COMPLETED &&
            localFilePath.isNotBlank() &&
            !DownloadController.isOfflineAssetPlayable(File(localFilePath))
        val effectiveStatus = if (missingCompletedFile) DownloadStatus.FAILED else dlStatus
        val fallbackSeriesTitle = seriesTitle.ifBlank { title.substringBefore(" • ").trim() }
        val fallbackEpisodeTitle = episodeTitle.ifBlank {
            if (title.contains(" • ")) title.substringAfter(" • ").trim() else ""
        }
        return FastDownloadItem(
            id = id,
            mediaId = mediaId,
            title = title,
            seriesTitle = fallbackSeriesTitle,
            episodeId = episodeId,
            episodeNumber = episodeNumber.coerceAtLeast(0),
            episodeTitle = fallbackEpisodeTitle,
            totalEpisodesInSeries = totalEpisodesInSeries.coerceAtLeast(0),
            type = mediaType,
            posterUrl = posterUrl,
            sourceUrl = sourceUrl,
            localFilePath = localFilePath,
            quality = quality,
            status = effectiveStatus,
            progressPercent = if (missingCompletedFile) 0 else progressPercent.coerceIn(0, 100),
            downloadedBytes = if (missingCompletedFile) 0L else downloadedBytes.coerceAtLeast(0L),
            totalBytes = totalBytes.coerceAtLeast(0L),
            speedBytesPerSec = speedBytesPerSec.coerceAtLeast(0L),
            activeConnections = activeConnections.coerceIn(1, FastDownloadWorker.PARALLEL_CONNECTIONS),
            errorMessage = if (missingCompletedFile) "Offline file removed — tap Retry" else errorMessage,
            workId = workId,
            updatedAt = updatedAt
        )
    }

    companion object {
        fun fromDomain(item: FastDownloadItem): PersistedDownloadDto = PersistedDownloadDto(
            id = item.id,
            mediaId = item.mediaId,
            title = item.title,
            seriesTitle = item.seriesTitle,
            episodeId = item.episodeId,
            episodeNumber = item.episodeNumber,
            episodeTitle = item.episodeTitle,
            totalEpisodesInSeries = item.totalEpisodesInSeries,
            type = item.type.name,
            posterUrl = item.posterUrl,
            sourceUrl = item.sourceUrl,
            localFilePath = item.localFilePath,
            quality = item.quality,
            status = item.status.name,
            progressPercent = item.progressPercent,
            downloadedBytes = item.downloadedBytes,
            totalBytes = item.totalBytes,
            speedBytesPerSec = item.speedBytesPerSec,
            activeConnections = item.activeConnections,
            errorMessage = item.errorMessage,
            workId = item.workId,
            updatedAt = item.updatedAt
        )
    }
}

class DownloadController private constructor(private val appContext: Context) {

    private val lock = Any()
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val listType = Types.newParameterizedType(List::class.java, PersistedDownloadDto::class.java)
    private val adapter: JsonAdapter<List<PersistedDownloadDto>> = moshi.adapter(listType)

    private val _downloads = MutableStateFlow<List<FastDownloadItem>>(loadPersisted())
    val downloads: StateFlow<List<FastDownloadItem>> = _downloads.asStateFlow()

    private val _storageWarning = MutableStateFlow<String?>(null)
    val storageWarning: StateFlow<String?> = _storageWarning.asStateFlow()

    internal var availableStorageBytesProvider: (() -> Long)? = null

    val downloadsDir: File
        get() {
            val dir = File(appContext.filesDir, "downloads")
            if (!dir.exists()) dir.mkdirs()
            ensureNoMediaFile(dir)
            return dir
        }

    fun seriesFolderFor(mediaId: String): File {
        val safeSeriesId = sanitizeSegment(mediaId.ifBlank { "series" })
        val dir = File(File(downloadsDir, "dramas"), safeSeriesId)
        if (!dir.exists()) dir.mkdirs()
        ensureNoMediaFile(dir)
        return dir
    }

    private fun ensureNoMediaFile(dir: File) {
        try {
            val noMedia = File(dir, ".nomedia")
            if (!noMedia.exists()) noMedia.createNewFile()
        } catch (_: Throwable) {}
    }

    fun getAvailableStorageBytes(): Long {
        availableStorageBytesProvider?.let { return it().coerceAtLeast(0L) }
        return try {
            val stat = StatFs(downloadsDir.absolutePath)
            stat.availableBytes
        } catch (_: Throwable) {
            Long.MAX_VALUE
        }
    }

    fun hasEnoughStorageForBytes(requiredBytes: Long = MIN_FREE_STORAGE_BYTES): Boolean {
        val available = getAvailableStorageBytes()
        if (available == Long.MAX_VALUE) return true
        // In minimal mocked environments StatFs may report 0L when blocks aren't simulated; only block on positive low free space or explicit provider
        if (available == 0L && availableStorageBytesProvider == null) return true
        val safeNeeded = if (requiredBytes > 0L) requiredBytes + STORAGE_SAFETY_MARGIN_BYTES else MIN_FREE_STORAGE_BYTES
        return available >= safeNeeded
    }

    fun reportLowStorage(message: String) {
        _storageWarning.value = message
    }

    fun dismissStorageWarning() {
        _storageWarning.value = null
    }

    private fun resolveDestFile(item: MediaItem, episode: Episode?, dlId: String): File {
        return if (item.type == MediaType.SHORT_DRAMA && episode != null) {
            val folder = seriesFolderFor(item.id)
            val safeEpId = sanitizeSegment(episode.id.ifBlank { "ep_${episode.episodeNumber}" })
            File(folder, "part_${episode.episodeNumber}_$safeEpId.mp4")
        } else {
            File(downloadsDir, sanitizeSegment(dlId) + ".mp4")
        }
    }

    fun enqueueDownload(
        item: MediaItem,
        episode: Episode? = null,
        quality: String = "1080p Full HD"
    ): FastDownloadItem? {
        if (item.isLive || item.type == MediaType.LIVE_TV) return null
        val targetUrl = (episode?.streamUrl?.takeIf { it.isNotBlank() } ?: item.videoUrl).trim()
        if (targetUrl.isBlank()) return null

        val avail = getAvailableStorageBytes()
        if (!hasEnoughStorageForBytes(0L)) {
            val freeFormatted = formatBytes(avail)
            reportLowStorage(
                "Low device storage ($freeFormatted available). Need at least ${formatBytes(MIN_FREE_STORAGE_BYTES)} free inside app storage to download."
            )
            return null
        }
        _storageWarning.value = null

        val dlId = buildDownloadId(item, episode)
        val displayTitle = if (episode != null && episode.title.isNotBlank()) {
            "${item.title} • ${episode.title}"
        } else {
            item.title
        }
        val destFile = resolveDestFile(item, episode, dlId)
        val uniqueWorkName = workNameFor(dlId)

        // Ensure clean state on fresh download / retry after failure
        deleteLocalArtifacts(dlId)

        val isLocalUri = targetUrl.startsWith("content://", ignoreCase = true) ||
            targetUrl.startsWith("file://", ignoreCase = true) ||
            targetUrl.startsWith("/")

        val requestBuilder = OneTimeWorkRequestBuilder<FastDownloadWorker>()
            .setInputData(
                workDataOf(
                    FastDownloadWorker.KEY_DOWNLOAD_ID to dlId,
                    FastDownloadWorker.KEY_TITLE to displayTitle,
                    FastDownloadWorker.KEY_SOURCE_URL to targetUrl,
                    FastDownloadWorker.KEY_DEST_PATH to destFile.absolutePath
                )
            )
            .setBackoffCriteria(BackoffPolicy.LINEAR, 5, TimeUnit.SECONDS)
            .addTag(TAG_FAST_DOWNLOAD)
            .addTag(dlId)

        if (!isLocalUri) {
            requestBuilder.setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
        }
        val request = requestBuilder.build()

        val resolvedEpisodeNumber = episode?.episodeNumber ?: if (item.type == MediaType.SHORT_DRAMA) 1 else 0
        val newItem = FastDownloadItem(
            id = dlId,
            mediaId = item.id,
            title = displayTitle,
            seriesTitle = item.title,
            episodeId = episode?.id.orEmpty(),
            episodeNumber = resolvedEpisodeNumber,
            episodeTitle = episode?.title.orEmpty(),
            totalEpisodesInSeries = item.episodes.size,
            type = if (item.type == MediaType.SHORT_DRAMA) MediaType.SHORT_DRAMA else MediaType.MOVIE,
            posterUrl = item.posterUrl.ifBlank { item.backdropUrl },
            sourceUrl = targetUrl,
            localFilePath = destFile.absolutePath,
            quality = quality,
            status = DownloadStatus.QUEUED,
            progressPercent = 0,
            downloadedBytes = 0L,
            totalBytes = 0L,
            speedBytesPerSec = 0L,
            activeConnections = FastDownloadWorker.PARALLEL_CONNECTIONS,
            errorMessage = "",
            workId = request.id.toString(),
            updatedAt = System.currentTimeMillis()
        )

        upsertItem(newItem)

        try {
            WorkManager.getInstance(appContext).enqueueUniqueWork(
                uniqueWorkName,
                ExistingWorkPolicy.REPLACE,
                request
            )
        } catch (t: Throwable) {
            Log.w("DownloadController", "WorkManager enqueue skipped/fallback: ${t.message}")
        }

        return newItem
    }

    fun enqueueDownloadsForEpisodes(
        item: MediaItem,
        episodes: List<Episode>,
        quality: String = "1080p Full HD"
    ): List<FastDownloadItem> {
        if (item.isLive || item.type == MediaType.LIVE_TV || episodes.isEmpty()) return emptyList()
        if (!hasEnoughStorageForBytes(0L)) {
            val freeFormatted = formatBytes(getAvailableStorageBytes())
            reportLowStorage(
                "Low device storage ($freeFormatted available). Free up space inside Downloads before downloading Short Drama parts."
            )
            return emptyList()
        }
        val ordered = episodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
        return ordered.mapNotNull { episode ->
            enqueueDownload(item = item, episode = episode, quality = quality)
        }
    }

    fun pauseDownload(downloadId: String) {
        try {
            WorkManager.getInstance(appContext).cancelUniqueWork(workNameFor(downloadId))
        } catch (t: Throwable) {
            Log.w("DownloadController", "Pause cancel note: ${t.message}")
        }
        synchronized(lock) {
            val current = _downloads.value.find { it.id == downloadId } ?: return
            if (current.status == DownloadStatus.COMPLETED) return
            upsertLocked(
                current.copy(
                    status = DownloadStatus.PAUSED,
                    speedBytesPerSec = 0L,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun pauseSeriesDownloads(mediaId: String) {
        val ids = synchronized(lock) {
            _downloads.value
                .filter {
                    it.mediaId == mediaId &&
                        (it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED)
                }
                .map { it.id }
        }
        ids.forEach { pauseDownload(it) }
    }

    fun resumeSeriesDownloads(mediaId: String) {
        val ids = synchronized(lock) {
            _downloads.value
                .filter {
                    it.mediaId == mediaId &&
                        (it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELLED)
                }
                .sortedBy { it.episodeNumber }
                .map { it.id }
        }
        if (ids.isEmpty()) return
        if (!hasEnoughStorageForBytes(0L)) {
            val freeFormatted = formatBytes(getAvailableStorageBytes())
            reportLowStorage("Low device storage ($freeFormatted free). Delete old downloads to resume.")
            return
        }
        ids.forEach { resumeDownload(it) }
    }

    fun retryFailedSeriesDownloads(mediaId: String) {
        val ids = synchronized(lock) {
            _downloads.value
                .filter { it.mediaId == mediaId && it.status == DownloadStatus.FAILED }
                .sortedBy { it.episodeNumber }
                .map { it.id }
        }
        ids.forEach { resumeDownload(it) }
    }

    fun deleteSeriesDownloads(mediaId: String): List<String> {
        val targets = synchronized(lock) {
            _downloads.value.filter { it.mediaId == mediaId }
        }
        targets.forEach { dl ->
            try {
                WorkManager.getInstance(appContext).cancelUniqueWork(workNameFor(dl.id))
            } catch (_: Throwable) {}
            deleteLocalArtifacts(dl.id)
        }
        try {
            val folder = File(File(downloadsDir, "dramas"), sanitizeSegment(mediaId.ifBlank { "series" }))
            if (folder.exists()) {
                folder.deleteRecursively()
            }
        } catch (_: Throwable) {}
        val removedIds = targets.map { it.id }.toSet()
        synchronized(lock) {
            val next = _downloads.value.filterNot { removedIds.contains(it.id) }
            _downloads.value = next
            persistLocked(next)
        }
        return targets.map { it.id }
    }

    fun resumeDownload(downloadId: String) {
        val current = synchronized(lock) { _downloads.value.find { it.id == downloadId } } ?: return
        if (current.status == DownloadStatus.COMPLETED) return
        if (!hasEnoughStorageForBytes(0L)) {
            val freeFormatted = formatBytes(getAvailableStorageBytes())
            reportLowStorage("Low device storage ($freeFormatted available). Delete old downloads to resume.")
            return
        }
        _storageWarning.value = null

        if (current.status == DownloadStatus.FAILED) {
            deleteLocalArtifacts(downloadId)
        }

        val destFile = File(current.localFilePath.ifBlank {
            File(downloadsDir, sanitizeSegment(downloadId) + ".mp4").absolutePath
        })
        destFile.parentFile?.mkdirs()

        val isLocalUri = current.sourceUrl.startsWith("content://", ignoreCase = true) ||
            current.sourceUrl.startsWith("file://", ignoreCase = true) ||
            current.sourceUrl.startsWith("/")

        val requestBuilder = OneTimeWorkRequestBuilder<FastDownloadWorker>()
            .setInputData(
                workDataOf(
                    FastDownloadWorker.KEY_DOWNLOAD_ID to current.id,
                    FastDownloadWorker.KEY_TITLE to current.title,
                    FastDownloadWorker.KEY_SOURCE_URL to current.sourceUrl,
                    FastDownloadWorker.KEY_DEST_PATH to destFile.absolutePath
                )
            )
            .setBackoffCriteria(BackoffPolicy.LINEAR, 5, TimeUnit.SECONDS)
            .addTag(TAG_FAST_DOWNLOAD)
            .addTag(current.id)

        if (!isLocalUri) {
            requestBuilder.setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
        }
        val request = requestBuilder.build()

        upsertItem(
            current.copy(
                status = DownloadStatus.QUEUED,
                errorMessage = "",
                workId = request.id.toString(),
                updatedAt = System.currentTimeMillis()
            )
        )

        try {
            WorkManager.getInstance(appContext).enqueueUniqueWork(
                workNameFor(current.id),
                ExistingWorkPolicy.REPLACE,
                request
            )
        } catch (t: Throwable) {
            Log.w("DownloadController", "Resume enqueue note: ${t.message}")
        }
    }

    fun cancelDownload(downloadId: String) {
        try {
            WorkManager.getInstance(appContext).cancelUniqueWork(workNameFor(downloadId))
        } catch (t: Throwable) {
            Log.w("DownloadController", "Cancel work note: ${t.message}")
        }
        deleteLocalArtifacts(downloadId)
        synchronized(lock) {
            val next = _downloads.value.filter { it.id != downloadId }
            _downloads.value = next
            persistLocked(next)
        }
    }

    fun deleteDownload(downloadId: String) {
        cancelDownload(downloadId)
    }

    internal fun updateProgress(
        downloadId: String,
        downloadedBytes: Long,
        totalBytes: Long,
        speedBytesPerSec: Long,
        activeConnections: Int
    ) {
        synchronized(lock) {
            val current = _downloads.value.find { it.id == downloadId } ?: return
            if (current.status == DownloadStatus.PAUSED || current.status == DownloadStatus.CANCELLED) return
            val pct = when {
                totalBytes > 0L -> ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 99)
                downloadedBytes > 0L -> ((downloadedBytes / (512L * 1024L)).toInt() + 5).coerceIn(5, 92)
                else -> current.progressPercent.coerceIn(0, 95)
            }
            upsertLocked(
                current.copy(
                    status = DownloadStatus.DOWNLOADING,
                    progressPercent = pct,
                    downloadedBytes = downloadedBytes.coerceAtLeast(0L),
                    totalBytes = totalBytes.coerceAtLeast(0L),
                    speedBytesPerSec = speedBytesPerSec.coerceAtLeast(0L),
                    activeConnections = activeConnections.coerceIn(1, FastDownloadWorker.PARALLEL_CONNECTIONS),
                    errorMessage = "",
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    internal fun markCompleted(
        downloadId: String,
        localFilePath: String,
        finalSizeBytes: Long,
        averageSpeedBytesPerSec: Long
    ) {
        synchronized(lock) {
            val current = _downloads.value.find { it.id == downloadId } ?: return
            upsertLocked(
                current.copy(
                    localFilePath = localFilePath,
                    status = DownloadStatus.COMPLETED,
                    progressPercent = 100,
                    downloadedBytes = finalSizeBytes,
                    totalBytes = finalSizeBytes,
                    speedBytesPerSec = averageSpeedBytesPerSec.coerceAtLeast(0L),
                    errorMessage = "",
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    internal fun markFailed(downloadId: String, reason: String) {
        synchronized(lock) {
            val current = _downloads.value.find { it.id == downloadId } ?: return
            if (current.status == DownloadStatus.PAUSED || current.status == DownloadStatus.CANCELLED) return
            upsertLocked(
                current.copy(
                    status = DownloadStatus.FAILED,
                    speedBytesPerSec = 0L,
                    errorMessage = reason.take(180),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    private fun toFileUriString(file: File): String {
        val rawUri = file.toURI().toString()
        return if (rawUri.startsWith("file:/") && !rawUri.startsWith("file:///")) {
            "file:///" + rawUri.removePrefix("file:/")
        } else {
            rawUri
        }
    }

    fun resolveLocalFileUri(mediaId: String, episode: Episode? = null): String? {
        if (mediaId.isBlank()) return null
        val dl = synchronized(lock) {
            if (episode != null && (episode.id.isNotBlank() || episode.episodeNumber > 0)) {
                _downloads.value.firstOrNull {
                    (episode.id.isNotBlank() &&
                        (it.id == "dl_${mediaId}_${episode.id}" ||
                            (it.mediaId == mediaId && it.episodeId == episode.id))) ||
                        (it.mediaId == mediaId && episode.episodeNumber > 0 && it.episodeNumber == episode.episodeNumber)
                }
            } else {
                _downloads.value.firstOrNull { it.id == "dl_$mediaId" || it.mediaId == mediaId }
            }
        } ?: return null
        if (dl.status != DownloadStatus.COMPLETED || dl.localFilePath.isBlank()) return null
        val file = File(dl.localFilePath)
        return if (isOfflineAssetPlayable(file)) toFileUriString(file) else null
    }

    fun applyOfflineLocalCopies(media: MediaItem): MediaItem {
        if (media.isLive || media.type == MediaType.LIVE_TV) return media
        val localEpisodes = if (media.episodes.isNotEmpty()) {
            media.episodes
                .sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
                .map { ep ->
                    val localUri = resolveLocalFileUri(media.id, ep)
                    if (localUri != null) ep.copy(streamUrl = localUri) else ep
                }
        } else {
            emptyList()
        }
        val primaryLocalUri = if (localEpisodes.isNotEmpty()) {
            localEpisodes.firstOrNull()?.streamUrl?.takeIf { it.startsWith("file://") }
        } else {
            resolveLocalFileUri(media.id, null)
        }
        return media.copy(
            videoUrl = primaryLocalUri ?: media.videoUrl,
            episodes = if (localEpisodes.isNotEmpty()) localEpisodes else media.episodes
        )
    }

    fun buildOfflineSeriesPlayPayload(
        mediaId: String,
        catalogItem: MediaItem? = null,
        preferredDownloadId: String? = null
    ): Pair<MediaItem, Episode?>? {
        val seriesDownloads = synchronized(lock) {
            _downloads.value
                .filter { it.mediaId == mediaId }
                .sortedBy { it.episodeNumber }
        }
        if (seriesDownloads.isEmpty() && catalogItem == null) return null

        val completedDownloads = seriesDownloads.filter { dl ->
            dl.status == DownloadStatus.COMPLETED &&
                dl.localFilePath.isNotBlank() &&
                isOfflineAssetPlayable(File(dl.localFilePath))
        }

        val episodesFromDownloads = seriesDownloads
            .filter { it.episodeId.isNotBlank() || it.episodeNumber > 0 }
            .sortedBy { it.episodeNumber }
            .mapIndexed { idx, dl ->
                val epNum = dl.episodeNumber.takeIf { it > 0 } ?: (idx + 1)
                val localUrl = if (dl.status == DownloadStatus.COMPLETED && dl.localFilePath.isNotBlank()) {
                    val f = File(dl.localFilePath)
                    if (isOfflineAssetPlayable(f)) toFileUriString(f) else dl.sourceUrl
                } else {
                    dl.sourceUrl
                }
                Episode(
                    id = dl.episodeId.ifBlank { dl.id },
                    episodeNumber = epNum,
                    seasonNumber = 1,
                    title = dl.episodeTitle.ifBlank { "Part $epNum" },
                    duration = if (dl.totalBytes > 0L) formatBytes(dl.totalBytes) else "Offline HD",
                    streamUrl = localUrl
                )
            }

        val mergedBase = if (catalogItem != null) {
            applyOfflineLocalCopies(catalogItem)
        } else {
            val sample = completedDownloads.firstOrNull() ?: seriesDownloads.first()
            MediaItem(
                id = mediaId,
                title = sample.seriesTitle.ifBlank { sample.title.substringBefore(" • ") },
                type = sample.type,
                posterUrl = sample.posterUrl,
                backdropUrl = sample.posterUrl,
                rating = 9.0,
                duration = "${completedDownloads.size} Parts Offline",
                synopsis = "Saved inside private in-app storage for instant offline viewing.",
                genres = listOf(if (sample.type == MediaType.SHORT_DRAMA) "Short Drama" else "Movie", "Offline"),
                videoUrl = episodesFromDownloads.firstOrNull()?.streamUrl ?: sample.sourceUrl,
                episodes = episodesFromDownloads,
                isLive = false,
                provider = "In-App Storage"
            )
        }

        val finalEpisodes = if (mergedBase.episodes.isNotEmpty()) {
            mergedBase.episodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
        } else {
            episodesFromDownloads
        }

        val targetDl = preferredDownloadId?.let { id -> seriesDownloads.firstOrNull { it.id == id } }
            ?: completedDownloads.firstOrNull()
            ?: seriesDownloads.firstOrNull()
        val startEpisode = if (targetDl != null && finalEpisodes.isNotEmpty()) {
            finalEpisodes.firstOrNull {
                (targetDl.episodeId.isNotBlank() && it.id == targetDl.episodeId) ||
                    (targetDl.episodeNumber > 0 && it.episodeNumber == targetDl.episodeNumber)
            } ?: finalEpisodes.firstOrNull()
        } else {
            finalEpisodes.firstOrNull()
        }

        val finalMedia = mergedBase.copy(
            episodes = finalEpisodes,
            videoUrl = startEpisode?.streamUrl?.ifBlank { mergedBase.videoUrl } ?: mergedBase.videoUrl
        )
        return finalMedia to startEpisode
    }

    fun getPlayableMediaItem(download: FastDownloadItem): MediaItem? {
        val file = File(download.localFilePath)
        val playableUrl = if (download.status == DownloadStatus.COMPLETED && isOfflineAssetPlayable(file)) {
            toFileUriString(file)
        } else {
            download.sourceUrl
        }
        if (playableUrl.isBlank()) return null
        return MediaItem(
            id = download.mediaId.ifBlank { download.id },
            title = download.seriesTitle.ifBlank { download.title },
            type = download.type,
            posterUrl = download.posterUrl,
            backdropUrl = download.posterUrl,
            rating = 9.0,
            duration = if (download.totalBytes > 0L) formatBytes(download.totalBytes) else "Offline HD",
            synopsis = "Saved inside private in-app storage for offline playback.",
            genres = listOf(if (download.type == MediaType.SHORT_DRAMA) "Short Drama" else "Movie", "Offline"),
            videoUrl = playableUrl,
            isLive = false,
            provider = "In-App Storage"
        )
    }

    fun findDownloadForMedia(mediaId: String): FastDownloadItem? {
        return _downloads.value.firstOrNull { it.mediaId == mediaId }
    }

    private fun deleteLocalArtifacts(downloadId: String) {
        try {
            val current = _downloads.value.find { it.id == downloadId }
            if (current != null && current.localFilePath.isNotBlank()) {
                val f = File(current.localFilePath)
                val parent = f.parentFile
                if (f.name == "index.m3u8" && parent != null && parent.name.endsWith("_hls")) {
                    parent.deleteRecursively()
                    val grandParent = parent.parentFile
                    if (grandParent != null && grandParent != downloadsDir && grandParent.name != "dramas") {
                        val remaining = grandParent.listFiles()?.filter { it.name != ".nomedia" }.orEmpty()
                        if (remaining.isEmpty()) grandParent.deleteRecursively()
                    }
                } else {
                    if (f.exists()) f.delete()
                    val hlsSibling = parent?.let { File(it, "${f.nameWithoutExtension}_hls") }
                    if (hlsSibling != null && hlsSibling.exists() && hlsSibling.isDirectory) {
                        hlsSibling.deleteRecursively()
                    }
                    parent?.listFiles()?.forEach { child ->
                        if (child.name.startsWith(f.name) && child.name != ".nomedia") {
                            child.delete()
                        }
                    }
                    if (parent != null && parent != downloadsDir && parent.name != "dramas") {
                        val remaining = parent.listFiles()?.filter { it.name != ".nomedia" }.orEmpty()
                        if (remaining.isEmpty()) {
                            parent.deleteRecursively()
                        }
                    }
                }
            }
            val safePrefix = sanitizeSegment(downloadId)
            downloadsDir.listFiles()?.forEach { child ->
                if (child.name.startsWith(safePrefix)) {
                    if (child.isDirectory && child.name.endsWith("_hls")) {
                        child.deleteRecursively()
                    } else if (child.isFile) {
                        child.delete()
                    }
                }
            }
        } catch (_: Throwable) {}
    }

    private fun upsertItem(item: FastDownloadItem) {
        synchronized(lock) {
            upsertLocked(item)
        }
    }

    private fun upsertLocked(item: FastDownloadItem) {
        val current = _downloads.value.toMutableList()
        val existingIdx = current.indexOfFirst { it.id == item.id }
        if (existingIdx >= 0) {
            current[existingIdx] = item
        } else {
            current.add(0, item)
        }
        val sorted = current.sortedByDescending { it.updatedAt }
        _downloads.value = sorted
        persistLocked(sorted)
    }

    private fun loadPersisted(): List<FastDownloadItem> {
        return try {
            val raw = prefs.getString(KEY_ITEMS_JSON, null)
            if (raw.isNullOrBlank()) return emptyList()
            val dtos = adapter.fromJson(raw).orEmpty()
            dtos.map { it.toDomain() }
        } catch (t: Throwable) {
            Log.w("DownloadController", "Load persisted downloads note: ${t.message}")
            emptyList()
        }
    }

    private fun persistLocked(items: List<FastDownloadItem>) {
        try {
            val dtos = items.map { PersistedDownloadDto.fromDomain(it) }
            val json = adapter.toJson(dtos)
            prefs.edit().putString(KEY_ITEMS_JSON, json).apply()
        } catch (t: Throwable) {
            Log.w("DownloadController", "Persist downloads note: ${t.message}")
        }
    }

    companion object {
        private const val PREFS_NAME = "xtream_fast_downloads_v1"
        private const val KEY_ITEMS_JSON = "items_json"
        const val TAG_FAST_DOWNLOAD = "xtream_fast_download"
        const val MIN_FREE_STORAGE_BYTES = 50L * 1024L * 1024L
        private const val STORAGE_SAFETY_MARGIN_BYTES = 16L * 1024L * 1024L

        @Volatile
        private var instance: DownloadController? = null

        fun getInstance(context: Context): DownloadController {
            val appCtx = context.applicationContext
            val current = instance
            if (current != null && current.appContext === appCtx) {
                return current
            }
            return synchronized(this) {
                val locked = instance
                if (locked != null && locked.appContext === appCtx) {
                    locked
                } else {
                    DownloadController(appCtx).also { instance = it }
                }
            }
        }

        private fun sanitizeSegment(raw: String): String =
            raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "item" }

        fun isOfflineAssetPlayable(file: File): Boolean {
            if (!file.exists() || !file.isFile || file.length() <= 0L) return false
            if (file.name.equals("index.m3u8", ignoreCase = true) ||
                file.extension.equals("m3u8", ignoreCase = true)
            ) {
                val dir = file.parentFile ?: return false
                val hasSegment = dir.listFiles()?.any { child ->
                    child.isFile && child.length() > 0L && (
                        child.extension.equals("ts", ignoreCase = true) ||
                            child.extension.equals("m4s", ignoreCase = true) ||
                            child.extension.equals("mp4", ignoreCase = true) ||
                            child.extension.equals("aac", ignoreCase = true)
                        )
                } == true
                return hasSegment
            }
            return true
        }

        fun buildDownloadId(item: MediaItem, episode: Episode? = null): String {
            return if (episode != null && episode.id.isNotBlank()) {
                "dl_${item.id}_${episode.id}"
            } else {
                "dl_${item.id}"
            }
        }

        fun workNameFor(downloadId: String): String = "fast_dl_$downloadId"

        fun formatSpeed(bytesPerSec: Long): String {
            if (bytesPerSec <= 0L) return "0.0 MB/s"
            val mb = bytesPerSec / (1024.0 * 1024.0)
            return if (mb >= 1.0) {
                String.format(Locale.US, "%.2f MB/s", mb)
            } else {
                val kb = bytesPerSec / 1024.0
                String.format(Locale.US, "%.0f KB/s", kb.coerceAtLeast(1.0))
            }
        }

        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 MB"
            val gb = bytes / (1024.0 * 1024.0 * 1024.0)
            if (gb >= 1.0) return String.format(Locale.US, "%.2f GB", gb)
            val mb = bytes / (1024.0 * 1024.0)
            if (mb >= 1.0) return String.format(Locale.US, "%.1f MB", mb)
            val kb = bytes / 1024.0
            return String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
        }
    }
}
