package com.example.data.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.R
import com.example.util.LocalMediaStorage
import com.example.util.MediaUrlResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import com.example.util.XtreamNetworkClient
import okhttp3.ConnectionPool
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Dispatcher
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * WorkManager worker supporting:
 * - Parallel HTTP Range chunking with strict 206 verification & automatic single-stream fallback
 * - HLS (.m3u8) VOD master/media playlist segment downloading (MPEG-TS & fMP4 + AES-128)
 * - Vimeo, Google Drive, Dropbox, OneDrive, Archive.org, website extraction, and content:///file:// sources
 * - Smooth throttled progress & live speed reporting
 */
class FastDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val title = inputData.getString(KEY_TITLE).orEmpty().ifBlank { "XtreamGO Download" }
        val channelId = ensureNotificationChannel(applicationContext)
        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(R.drawable.ic_xtreamgo_logo)
            .setContentTitle("Downloading")
            .setContentText(title)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        return ForegroundInfo(NOTIFICATION_ID_BASE + (id.hashCode() and 0x0FFF), notification)
    }

    override suspend fun doWork(): Result {
        val downloadId = inputData.getString(KEY_DOWNLOAD_ID).orEmpty()
        val title = inputData.getString(KEY_TITLE).orEmpty()
        val rawSourceUrl = inputData.getString(KEY_SOURCE_URL).orEmpty().trim()
        val destPath = inputData.getString(KEY_DEST_PATH).orEmpty()
        return FastDownloadExecutor(
            applicationContext = applicationContext,
            isStoppedCheck = { isStopped },
            onWorkProgress = { data -> try { setProgress(data) } catch (_: Throwable) {} }
        ).execute(downloadId, title, rawSourceUrl, destPath)
    }

    companion object {
        const val KEY_DOWNLOAD_ID = "download_id"
        const val KEY_TITLE = "title"
        const val KEY_SOURCE_URL = "source_url"
        const val KEY_DEST_PATH = "dest_path"
        const val KEY_PROGRESS_PERCENT = "progress_percent"
        const val KEY_SPEED_BPS = "speed_bps"
        const val KEY_DOWNLOADED_BYTES = "downloaded_bytes"
        const val KEY_TOTAL_BYTES = "total_bytes"

        internal const val PARALLEL_CONNECTIONS = 8
        internal const val HLS_PARALLEL_CONNECTIONS = 8
        internal const val MIN_MULTI_THREAD_BYTES = 256 * 1024L
        private const val NOTIFICATION_CHANNEL_ID = "xtream_downloads_channel"
        private const val NOTIFICATION_ID_BASE = 4100
        internal const val HTML_LINK_ERROR =
            "Link returned an HTML page instead of video. For Google Drive, set sharing to 'Anyone with the link'."

        private fun ensureNotificationChannel(context: Context): String {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    if (manager != null && manager.getNotificationChannel(NOTIFICATION_CHANNEL_ID) == null) {
                        manager.createNotificationChannel(
                            NotificationChannel(
                                NOTIFICATION_CHANNEL_ID,
                                "Downloads",
                                NotificationManager.IMPORTANCE_LOW
                            )
                        )
                    }
                } catch (_: Throwable) {}
            }
            return NOTIFICATION_CHANNEL_ID
        }

        private val inMemoryCookieJar = object : CookieJar {
            private val cookieStore = ConcurrentHashMap<String, MutableList<Cookie>>()

            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                val hostKey = url.topPrivateDomain() ?: url.host
                val list = cookieStore.getOrPut(hostKey) { mutableListOf() }
                synchronized(list) {
                    cookies.forEach { incoming ->
                        list.removeAll { it.name == incoming.name && it.domain == incoming.domain && it.path == incoming.path }
                        list.add(incoming)
                    }
                }
            }

            override fun loadForRequest(url: HttpUrl): List<Cookie> {
                val hostKey = url.topPrivateDomain() ?: url.host
                val now = System.currentTimeMillis()
                val list = cookieStore[hostKey] ?: return emptyList()
                synchronized(list) {
                    list.removeAll { it.expiresAt < now }
                    return list.filter { it.matches(url) }
                }
            }
        }

        internal val httpClient: OkHttpClient by lazy {
            val dispatcher = Dispatcher().apply {
                maxRequests = 128
                maxRequestsPerHost = 64
            }
            OkHttpClient.Builder()
                .dispatcher(dispatcher)
                .dns(XtreamNetworkClient.resilientDns)
                .connectionPool(ConnectionPool(64, 5, TimeUnit.MINUTES))
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .followRedirects(true)
                .followSslRedirects(true)
                .cookieJar(inMemoryCookieJar)
                .build()
        }
    }
}

internal class FastDownloadExecutor(
    private val applicationContext: Context,
    private val isStoppedCheck: () -> Boolean = { false },
    private val onWorkProgress: suspend (androidx.work.Data) -> Unit = {}
) {
    private val isStopped: Boolean get() = isStoppedCheck()
    private val httpClient: OkHttpClient get() = FastDownloadWorker.httpClient

    suspend fun execute(
        downloadId: String,
        title: String,
        rawSourceUrl: String,
        destPath: String
    ): androidx.work.ListenableWorker.Result = withContext(Dispatchers.IO) {
        if (downloadId.isBlank() || rawSourceUrl.isBlank() || destPath.isBlank()) {
            return@withContext androidx.work.ListenableWorker.Result.failure()
        }

        val controller = DownloadController.getInstance(applicationContext)
        val destFile = File(destPath)
        destFile.parentFile?.mkdirs()

        try {
            val normalizedInput = MediaUrlResolver.normalizeUriOrPath(rawSourceUrl).ifBlank { rawSourceUrl }

            // 1. Handle local device content:// or file:// URIs directly
            if (normalizedInput.startsWith("content://", ignoreCase = true) ||
                normalizedInput.startsWith("file://", ignoreCase = true) ||
                normalizedInput.startsWith("/")
            ) {
                return@withContext copyLocalUriToDestination(
                    downloadId = downloadId,
                    sourceUriStr = normalizedInput,
                    destFile = destFile,
                    controller = controller
                )
            }

            // 2. Resolve all playable stream candidates (Direct, Drive, Vimeo, Archive.org, Website URLs, Dropbox, OneDrive, GitHub)
            val resolvedCandidates = try {
                MediaUrlResolver.resolvePlayableVideoUrlsAsync(normalizedInput)
            } catch (_: Throwable) {
                emptyList()
            }
            val directFallback = MediaUrlResolver.resolveDirectVideoUrl(normalizedInput)
            val allCandidates = (resolvedCandidates + listOf(directFallback, normalizedInput))
                .map { it.trim() }
                .filter { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
                .distinct()

            // Prefer progressive video streams first; keep HLS (.m3u8) as ready fallback (or primary when only HLS exists)
            val nonDashCandidates = allCandidates.filterNot { MediaUrlResolver.isExplicitDashUrl(it) }
            val progressiveCandidates = nonDashCandidates.filterNot { isHlsUrl(it) }
            val hlsCandidates = nonDashCandidates.filter { isHlsUrl(it) }
            val orderedCandidates = progressiveCandidates + hlsCandidates

            if (orderedCandidates.isEmpty()) {
                val reason = if (allCandidates.any { MediaUrlResolver.isExplicitDashUrl(it) }) {
                    "DASH (.mpd) streams are live-only. Choose an MP4 or HLS source for offline download."
                } else {
                    "No downloadable video stream found for this link."
                }
                controller.markFailed(downloadId, reason)
                return@withContext androidx.work.ListenableWorker.Result.failure()
            }

            val referer = extractOriginReferer(normalizedInput)
            var lastError: Throwable? = null

            for (candidateUrl in orderedCandidates) {
                if (isStopped) return@withContext androidx.work.ListenableWorker.Result.failure()
                try {
                    val startNs = System.nanoTime()
                    val outputFile = if (isHlsUrl(candidateUrl)) {
                        downloadHlsVod(
                            downloadId = downloadId,
                            playlistUrl = candidateUrl,
                            referer = referer,
                            baseDestFile = destFile,
                            controller = controller,
                            startNs = startNs
                        )
                    } else {
                        downloadProgressiveCandidate(
                            downloadId = downloadId,
                            url = candidateUrl,
                            referer = referer,
                            destFile = destFile,
                            controller = controller,
                            startNs = startNs
                        )
                    }

                    if (isStopped) return@withContext androidx.work.ListenableWorker.Result.failure()

                    val finalSize = if (outputFile.name.equals("index.m3u8", ignoreCase = true)) {
                        outputFile.parentFile?.listFiles()
                            ?.filter { it.isFile && it.name != ".nomedia" }
                            ?.sumOf { it.length() }
                            ?.coerceAtLeast(1L)
                            ?: outputFile.length().coerceAtLeast(1L)
                    } else {
                        outputFile.length().coerceAtLeast(1L)
                    }
                    val totalElapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.1)
                    val avgSpeed = (finalSize / totalElapsedSec).toLong()
                    controller.markCompleted(downloadId, outputFile.absolutePath, finalSize, avgSpeed)

                    return@withContext androidx.work.ListenableWorker.Result.success(
                        workDataOf(
                            FastDownloadWorker.KEY_DOWNLOAD_ID to downloadId,
                            FastDownloadWorker.KEY_DEST_PATH to outputFile.absolutePath
                        )
                    )
                } catch (candidateErr: Throwable) {
                    if (isStopped) return@withContext androidx.work.ListenableWorker.Result.failure()
                    lastError = candidateErr
                    Log.w("FastDownloadWorker", "Candidate failed ($candidateUrl): ${candidateErr.message}")
                    cleanupWorkTemps(destFile)
                }
            }

            val finalMessage = lastError?.message?.takeIf { it.isNotBlank() }
                ?: "Network interrupted during download"
            if (!isStopped) {
                controller.markFailed(downloadId, finalMessage)
            }
            androidx.work.ListenableWorker.Result.failure()
        } catch (t: Throwable) {
            Log.w("FastDownloadWorker", "Download failed for $title: ${t.message}")
            cleanupWorkTemps(destFile)
            if (!isStopped) {
                controller.markFailed(downloadId, t.message ?: "Network interrupted during download")
            }
            androidx.work.ListenableWorker.Result.failure()
        }
    }

    private suspend fun copyLocalUriToDestination(
        downloadId: String,
        sourceUriStr: String,
        destFile: File,
        controller: DownloadController
    ): androidx.work.ListenableWorker.Result {
        val startNs = System.nanoTime()
        if (sourceUriStr.startsWith("content://", ignoreCase = true)) {
            val uri = Uri.parse(sourceUriStr)
            val total = LocalMediaStorage.resolveFileSizeBytes(applicationContext, uri).coerceAtLeast(0L)
            val input = applicationContext.contentResolver.openInputStream(uri)
            if (input == null) {
                controller.markFailed(downloadId, "Selected local video is no longer readable")
                return androidx.work.ListenableWorker.Result.failure()
            }
            input.use { stream ->
                FileOutputStream(destFile, false).use { output ->
                    val buf = ByteArray(128 * 1024)
                    var copied = 0L
                    while (true) {
                        if (isStopped) return androidx.work.ListenableWorker.Result.failure()
                        val n = stream.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        copied += n
                        val elapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                        controller.updateProgress(
                            downloadId = downloadId,
                            downloadedBytes = copied,
                            totalBytes = total.coerceAtLeast(copied),
                            speedBytesPerSec = (copied / elapsedSec).toLong(),
                            activeConnections = 1
                        )
                    }
                }
            }
        } else {
            val srcFile = if (sourceUriStr.startsWith("file://")) File(URI(sourceUriStr)) else File(sourceUriStr)
            if (!srcFile.exists() || srcFile.length() <= 0L) {
                controller.markFailed(downloadId, "Local source file missing")
                return androidx.work.ListenableWorker.Result.failure()
            }
            val total = srcFile.length().coerceAtLeast(1L)
            srcFile.inputStream().use { input ->
                FileOutputStream(destFile, false).use { output ->
                    val buf = ByteArray(128 * 1024)
                    var copied = 0L
                    while (true) {
                        if (isStopped) return androidx.work.ListenableWorker.Result.failure()
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        copied += n
                        val elapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                        controller.updateProgress(
                            downloadId = downloadId,
                            downloadedBytes = copied,
                            totalBytes = total,
                            speedBytesPerSec = (copied / elapsedSec).toLong(),
                            activeConnections = 1
                        )
                    }
                }
            }
        }
        if (isStopped || !destFile.exists() || destFile.length() <= 0L) {
            if (!isStopped) controller.markFailed(downloadId, "Local copy produced an empty file")
            return androidx.work.ListenableWorker.Result.failure()
        }
        val elapsed = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.1)
        controller.markCompleted(downloadId, destFile.absolutePath, destFile.length(), (destFile.length() / elapsed).toLong())
        return androidx.work.ListenableWorker.Result.success(
            workDataOf(
                FastDownloadWorker.KEY_DOWNLOAD_ID to downloadId,
                FastDownloadWorker.KEY_DEST_PATH to destFile.absolutePath
            )
        )
    }

    private suspend fun downloadProgressiveCandidate(
        downloadId: String,
        url: String,
        referer: String,
        destFile: File,
        controller: DownloadController,
        startNs: Long
    ): File {
        val probe = probeRemoteFile(url, referer)
        // If probe reveals Content-Type is actually HLS playlist, switch cleanly to HLS downloader
        if (probe.isHlsPlaylist || isHlsUrl(probe.finalUrl)) {
            return downloadHlsVod(
                downloadId = downloadId,
                playlistUrl = probe.finalUrl,
                referer = referer,
                baseDestFile = destFile,
                controller = controller,
                startNs = startNs
            )
        }

        val totalBytes = probe.contentLength
        if (totalBytes > 0L && !controller.hasEnoughStorageForBytes(totalBytes)) {
            val availText = DownloadController.formatBytes(controller.getAvailableStorageBytes())
            val neededText = DownloadController.formatBytes(totalBytes)
            val msg = "Not enough in-app storage ($availText free, $neededText needed). Delete old downloads to free space."
            controller.reportLowStorage(msg)
            throw IllegalStateException(msg)
        }
        val canUseMultiThread = probe.supportsRanges && totalBytes >= FastDownloadWorker.MIN_MULTI_THREAD_BYTES

        controller.updateProgress(
            downloadId = downloadId,
            downloadedBytes = 0L,
            totalBytes = totalBytes.coerceAtLeast(0L),
            speedBytesPerSec = 0L,
            activeConnections = if (canUseMultiThread) FastDownloadWorker.PARALLEL_CONNECTIONS else 1
        )

        if (canUseMultiThread) {
            try {
                downloadInParallelChunks(
                    downloadId = downloadId,
                    url = probe.finalUrl,
                    referer = referer,
                    totalBytes = totalBytes,
                    destFile = destFile,
                    controller = controller,
                    startNs = startNs
                )
                if (isStopped) throw InterruptedException("Download stopped")
                if (destFile.exists() && destFile.length() > 0L) {
                    return destFile
                }
            } catch (chunkErr: Throwable) {
                if (isStopped) throw chunkErr
                Log.w("FastDownloadWorker", "Parallel chunking fell back to single stream: ${chunkErr.message}")
                cleanupPartFiles(destFile)
            }
        }

        downloadSingleStream(
            downloadId = downloadId,
            url = probe.finalUrl,
            referer = referer,
            expectedTotal = totalBytes,
            destFile = destFile,
            controller = controller,
            startNs = startNs
        )
        if (!destFile.exists() || destFile.length() <= 0L) {
            throw IllegalStateException("Empty download output")
        }
        return destFile
    }

    private data class RemoteProbe(
        val finalUrl: String,
        val contentLength: Long,
        val supportsRanges: Boolean,
        val isHlsPlaylist: Boolean = false
    )

    private fun probeRemoteFile(url: String, referer: String): RemoteProbe {
        var htmlRejection: IllegalStateException? = null
        try {
            val headBuilder = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", MediaUrlResolver.BROWSER_USER_AGENT)
            if (referer.isNotBlank()) headBuilder.header("Referer", referer)
            httpClient.newCall(headBuilder.build()).execute().use { resp ->
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                if (resp.isSuccessful && contentType.contains("mpegurl")) {
                    return RemoteProbe(resp.request.url.toString(), -1L, false, isHlsPlaylist = true)
                }
                if (resp.isSuccessful && !contentType.contains("text/html")) {
                    val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    val acceptRanges = resp.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                    if (len > 0L) {
                        return RemoteProbe(resp.request.url.toString(), len, acceptRanges)
                    }
                }
            }
        } catch (_: Throwable) {}

        // Fallback Range probe (bytes=0-0) in case server rejects HEAD
        try {
            val rangeBuilder = Request.Builder()
                .url(url)
                .header("Range", "bytes=0-0")
                .header("User-Agent", MediaUrlResolver.BROWSER_USER_AGENT)
            if (referer.isNotBlank()) rangeBuilder.header("Referer", referer)
            httpClient.newCall(rangeBuilder.build()).execute().use { resp ->
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                if ((resp.isSuccessful || resp.code == 206) && contentType.contains("mpegurl")) {
                    return RemoteProbe(resp.request.url.toString(), -1L, false, isHlsPlaylist = true)
                }
                    if ((resp.isSuccessful || resp.code == 206) && contentType.contains("text/html")) {
                        htmlRejection = IllegalStateException(FastDownloadWorker.HTML_LINK_ERROR)
                        return@use
                    }
                    val contentRange = resp.header("Content-Range").orEmpty()
                    val totalFromRange = contentRange.substringAfterLast('/', "").toLongOrNull() ?: -1L
                    if (resp.code == 206 && totalFromRange > 0L) {
                        return RemoteProbe(resp.request.url.toString(), totalFromRange, true)
                    }
                    val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    return RemoteProbe(resp.request.url.toString(), len, false)
                }
            } catch (_: Throwable) {}

            htmlRejection?.let { throw it }
            return RemoteProbe(url, -1L, false)
        }

        private suspend fun downloadInParallelChunks(
            downloadId: String,
            url: String,
            referer: String,
            totalBytes: Long,
            destFile: File,
            controller: DownloadController,
            startNs: Long
        ) = coroutineScope {
            val partCount = FastDownloadWorker.PARALLEL_CONNECTIONS
        val chunkSize = totalBytes / partCount
        val downloadedAtomic = AtomicLong(0L)
        val lastReportMs = AtomicLong(0L)
        val lastSpeedBytes = AtomicLong(0L)
        val lastSpeedMs = AtomicLong(System.currentTimeMillis())

        val partFiles = Array(partCount) { idx ->
            File(destFile.parentFile, "${destFile.name}.part$idx")
        }

        // Pre-seed downloadedAtomic with valid partial chunks for pause/resume support
        partFiles.forEachIndexed { idx, file ->
            val maxPartLen = if (idx == partCount - 1) totalBytes - (chunkSize * idx) else chunkSize
            if (file.exists()) {
                val len = file.length()
                if (len > maxPartLen) {
                    file.delete()
                } else {
                    downloadedAtomic.addAndGet(len)
                }
            }
        }

        val jobs = (0 until partCount).map { idx ->
            async(Dispatchers.IO) {
                val partFile = partFiles[idx]
                val rangeStart = idx * chunkSize
                val rangeEnd = if (idx == partCount - 1) totalBytes - 1 else ((idx + 1) * chunkSize) - 1
                val expectedLen = (rangeEnd - rangeStart) + 1L
                var attempt = 0
                var lastChunkErr: Throwable? = null
                while (attempt < 3) {
                    if (isStopped) return@async
                    val existingBytes = if (partFile.exists()) partFile.length() else 0L
                    if (existingBytes >= expectedLen) return@async
                    val resumeStart = rangeStart + existingBytes

                    try {
                        val reqBuilder = Request.Builder()
                            .url(url)
                            .header("Range", "bytes=$resumeStart-$rangeEnd")
                            .header("User-Agent", MediaUrlResolver.BROWSER_USER_AGENT)
                        if (referer.isNotBlank()) reqBuilder.header("Referer", referer)

                        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                            if (resp.code == 416 && partFile.exists() && partFile.length() >= expectedLen) {
                                return@async
                            }
                            if (resp.code != 206) {
                                val retryable = resp.code == 408 || resp.code == 429 || resp.code in 500..504
                                val msg = "Server returned HTTP ${resp.code} instead of 206 Partial Content on chunk $idx"
                                val err = if (retryable) IllegalStateException(msg) else NonRetryableChunkException(msg)
                                if (!retryable) throw err
                                lastChunkErr = err
                                return@use
                            }
                            val contentType = resp.header("Content-Type").orEmpty().lowercase()
                            if (contentType.contains("text/html")) {
                                throw NonRetryableChunkException(FastDownloadWorker.HTML_LINK_ERROR)
                            }
                            val body = resp.body ?: throw IllegalStateException("Empty body on chunk $idx")
                            val appendMode = existingBytes > 0L

                            body.byteStream().use { input ->
                                FileOutputStream(partFile, appendMode).use { output ->
                                    val buffer = ByteArray(256 * 1024)
                                    while (true) {
                                        if (isStopped) return@async
                                        val read = input.read(buffer)
                                        if (read <= 0) break
                                        output.write(buffer, 0, read)
                                        val nowDownloaded = downloadedAtomic.addAndGet(read.toLong())
                                        reportProgressThrottled(
                                            downloadId = downloadId,
                                            downloaded = nowDownloaded,
                                            total = totalBytes,
                                            connections = partCount,
                                            controller = controller,
                                            startNs = startNs,
                                            lastReportMs = lastReportMs,
                                            lastSpeedBytes = lastSpeedBytes,
                                            lastSpeedMs = lastSpeedMs
                                        )
                                    }
                                }
                            }
                            if (partFile.exists() && partFile.length() >= expectedLen) {
                                return@async
                            }
                            lastChunkErr = IllegalStateException("Short read on chunk $idx")
                        }
                    } catch (err: Throwable) {
                        if (isStopped || err is kotlinx.coroutines.CancellationException || err is NonRetryableChunkException) {
                            throw err
                        }
                        lastChunkErr = err
                    }
                    attempt++
                    if (attempt < 3) {
                        kotlinx.coroutines.delay(450L * attempt)
                    }
                }
                if (partFile.exists() && partFile.length() >= expectedLen) return@async
                throw lastChunkErr ?: IllegalStateException("Failed downloading chunk $idx after retries")
            }
        }

        jobs.awaitAll()
        if (isStopped) return@coroutineScope

        // Verify each chunk matches expected byte length before stitching
        partFiles.forEachIndexed { idx, pf ->
            val expectedLen = if (idx == partCount - 1) totalBytes - (chunkSize * idx) else chunkSize
            if (!pf.exists() || pf.length() != expectedLen) {
                throw IllegalStateException("Incomplete chunk $idx (${if (pf.exists()) pf.length() else -1L} / $expectedLen)")
            }
        }

        val tempMerged = File(destFile.parentFile, "${destFile.name}.merging")
        FileOutputStream(tempMerged, false).use { out ->
            val buf = ByteArray(1024 * 1024)
            partFiles.forEach { pf ->
                FileInputStream(pf).use { ins ->
                    while (true) {
                        val n = ins.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                    }
                }
            }
        }
        if (destFile.exists()) destFile.delete()
        if (!tempMerged.renameTo(destFile)) {
            tempMerged.copyTo(destFile, overwrite = true)
            tempMerged.delete()
        }
        partFiles.forEach { it.delete() }
        if (destFile.length() != totalBytes) {
            destFile.delete()
            throw IllegalStateException("Merged file size mismatch (${destFile.length()} / $totalBytes)")
        }
        validateDownloadedContainer(destFile)
    }

    private suspend fun downloadSingleStream(
        downloadId: String,
        url: String,
        referer: String,
        expectedTotal: Long,
        destFile: File,
        controller: DownloadController,
        startNs: Long
    ) {
        val lastReportMs = AtomicLong(0L)
        val lastSpeedBytes = AtomicLong(0L)
        val lastSpeedMs = AtomicLong(System.currentTimeMillis())

        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", MediaUrlResolver.BROWSER_USER_AGENT)
        if (referer.isNotBlank()) reqBuilder.header("Referer", referer)

        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Download failed (HTTP ${resp.code})")
            }
            val contentType = resp.header("Content-Type").orEmpty().lowercase()
            if (contentType.contains("text/html")) {
                throw IllegalStateException(FastDownloadWorker.HTML_LINK_ERROR)
            }
            val body = resp.body ?: throw IllegalStateException("Empty server response")
            val total = body.contentLength().takeIf { it > 0L } ?: expectedTotal

            val tempFile = File(destFile.parentFile, "${destFile.name}.single")
            var downloaded = 0L
            body.byteStream().use { input ->
                FileOutputStream(tempFile, false).use { output ->
                    val buffer = ByteArray(1024 * 1024)
                    while (true) {
                        if (isStopped) return
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        reportProgressThrottled(
                            downloadId = downloadId,
                            downloaded = downloaded,
                            total = if (total > 0L) total.coerceAtLeast(downloaded) else -1L,
                            connections = 1,
                            controller = controller,
                            startNs = startNs,
                            lastReportMs = lastReportMs,
                            lastSpeedBytes = lastSpeedBytes,
                            lastSpeedMs = lastSpeedMs
                        )
                    }
                }
            }
            if (isStopped) return
            if (downloaded <= 0L) {
                tempFile.delete()
                throw IllegalStateException("Empty download response from server")
            }
            if (total > 0L && downloaded < total) {
                tempFile.delete()
                throw IllegalStateException("Incomplete download ($downloaded / $total bytes)")
            }
            if (destFile.exists()) destFile.delete()
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }
            validateDownloadedContainer(destFile)
        }
    }

    private fun validateDownloadedContainer(file: File) {
        val inspection = Mp4AtomInspector.inspect(file)
        if (!inspection.isMp4Container) return
        if (!inspection.hasMoov) {
            file.delete()
            throw IllegalStateException("Downloaded MP4 is incomplete (missing moov metadata atom)")
        }
        if (!inspection.isFastStart) {
            Log.w(
                "FastDownloadWorker",
                "MP4 ${file.name} has moov atom after mdat (non-faststart); local playback seeks cleanly, " +
                    "but online streams should be remuxed with: ffmpeg -i input.mp4 -c copy -movflags +faststart output.mp4"
            )
        }
    }

    // ==================== HLS (.m3u8) VOD Downloader ====================

    private data class HlsByteRange(val start: Long, val endInclusive: Long)

    private data class HlsKeySpec(
        val method: String,
        val uri: String,
        val ivHex: String?
    )

    private data class HlsSegment(
        val index: Int,
        val sequenceNumber: Long,
        val url: String,
        val durationSec: Double,
        val hasDiscontinuityBefore: Boolean,
        val byteRange: HlsByteRange?,
        val keySpec: HlsKeySpec?
    )

    private data class HlsPlaylistData(
        val initSegmentUrl: String?,
        val initSegmentRange: HlsByteRange?,
        val targetDurationSec: Int,
        val segments: List<HlsSegment>,
        val isFmp4: Boolean
    )

    private suspend fun downloadHlsVod(
        downloadId: String,
        playlistUrl: String,
        referer: String,
        baseDestFile: File,
        controller: DownloadController,
        startNs: Long
    ): File = coroutineScope {
        var currentPlaylistUrl = playlistUrl
        var playlistText = fetchText(currentPlaylistUrl, referer)

        // Resolve Master Playlist -> Media Playlist if #EXT-X-STREAM-INF present
        if (playlistText.contains("#EXT-X-STREAM-INF", ignoreCase = true)) {
            val selectedVariantUrl = selectBestHlsVariant(playlistText, currentPlaylistUrl)
                ?: throw IllegalStateException("No playable stream variant in HLS playlist")
            currentPlaylistUrl = selectedVariantUrl
            playlistText = fetchText(currentPlaylistUrl, referer)
        }

        val parsed = parseHlsMediaPlaylist(playlistText, currentPlaylistUrl)
        if (parsed.segments.isEmpty()) {
            throw IllegalStateException("HLS playlist contains no downloadable video segments")
        }

        val isFmp4 = parsed.isFmp4
        val segExt = if (isFmp4) "m4s" else "ts"
        val hlsDir = File(baseDestFile.parentFile, "${baseDestFile.nameWithoutExtension}_hls")
        if (hlsDir.exists()) hlsDir.deleteRecursively()
        hlsDir.mkdirs()
        try {
            File(hlsDir, ".nomedia").apply { if (!exists()) createNewFile() }
        } catch (_: Throwable) {}

        val totalSegments = parsed.segments.size
        val downloadedBytes = AtomicLong(0L)
        val completedSegments = AtomicLong(0L)
        val estimatedTotalBytes = AtomicLong(0L)
        val lastReportMs = AtomicLong(0L)
        val lastSpeedBytes = AtomicLong(0L)
        val lastSpeedMs = AtomicLong(System.currentTimeMillis())

        controller.updateProgress(
            downloadId = downloadId,
            downloadedBytes = 0L,
            totalBytes = 0L,
            speedBytesPerSec = 0L,
            activeConnections = FastDownloadWorker.HLS_PARALLEL_CONNECTIONS
        )

        val initFileName: String? = if (!parsed.initSegmentUrl.isNullOrBlank()) {
            val initBytes = fetchBytes(parsed.initSegmentUrl, referer, parsed.initSegmentRange)
            if (initBytes.isEmpty()) {
                throw IllegalStateException("Empty HLS init segment")
            }
            val initFile = File(hlsDir, "init.mp4")
            FileOutputStream(initFile, false).use { it.write(initBytes) }
            downloadedBytes.addAndGet(initBytes.size.toLong())
            initFile.name
        } else {
            null
        }

        // Cache fetched AES-128 decryption keys by URI (segments are saved decrypted for zero-network offline playback)
        val keyCache = ConcurrentHashMap<String, ByteArray>()

        val segFileNames = Array(totalSegments) { idx ->
            String.format(java.util.Locale.US, "seg_%05d.%s", idx, segExt)
        }
        val segFiles = Array(totalSegments) { idx ->
            File(hlsDir, segFileNames[idx])
        }

        val semaphore = Semaphore(FastDownloadWorker.HLS_PARALLEL_CONNECTIONS)
        val jobs = parsed.segments.map { seg ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    if (isStopped) return@async
                    val rawData = fetchBytes(seg.url, referer, seg.byteRange)
                    val finalData = decryptHlsSegmentIfNeeded(seg, rawData, referer, keyCache)
                    if (finalData.isEmpty()) {
                        throw IllegalStateException("Empty HLS segment ${seg.index}")
                    }
                    FileOutputStream(segFiles[seg.index], false).use { out ->
                        out.write(finalData)
                    }
                    val totalSoFar = downloadedBytes.addAndGet(finalData.size.toLong())
                    val doneCount = completedSegments.incrementAndGet()
                    val avgPerSeg = (totalSoFar / doneCount.coerceAtLeast(1L)).coerceAtLeast(1L)
                    val estTotal = (avgPerSeg * totalSegments).coerceAtLeast(totalSoFar)
                    estimatedTotalBytes.set(estTotal)

                    reportProgressThrottled(
                        downloadId = downloadId,
                        downloaded = totalSoFar,
                        total = estTotal,
                        connections = FastDownloadWorker.HLS_PARALLEL_CONNECTIONS,
                        controller = controller,
                        startNs = startNs,
                        lastReportMs = lastReportMs,
                        lastSpeedBytes = lastSpeedBytes,
                        lastSpeedMs = lastSpeedMs
                    )
                }
            }
        }

        jobs.awaitAll()
        if (isStopped) {
            hlsDir.deleteRecursively()
            throw InterruptedException("Download stopped")
        }

        // Verify every segment file is present and non-empty before writing atomic local VOD playlist.
        segFiles.forEachIndexed { idx, sf ->
            if (!sf.exists() || sf.length() <= 0L) {
                hlsDir.deleteRecursively()
                throw IllegalStateException("Missing or empty HLS segment $idx")
            }
        }

        val playlistContent = HlsLocalPlaylistBuilder.buildVodPlaylist(
            targetDurationSec = parsed.targetDurationSec,
            initFileName = initFileName,
            segments = parsed.segments.mapIndexed { idx, seg ->
                HlsLocalPlaylistBuilder.LocalSegment(
                    fileName = segFileNames[idx],
                    durationSec = seg.durationSec,
                    discontinuityBefore = seg.hasDiscontinuityBefore
                )
            }
        )

        val tempPlaylist = File(hlsDir, "index.m3u8.tmp")
        val finalPlaylist = File(hlsDir, "index.m3u8")
        tempPlaylist.writeText(playlistContent, Charsets.UTF_8)
        if (finalPlaylist.exists()) finalPlaylist.delete()
        if (!tempPlaylist.renameTo(finalPlaylist)) {
            tempPlaylist.copyTo(finalPlaylist, overwrite = true)
            tempPlaylist.delete()
        }
        if (baseDestFile.exists()) {
            baseDestFile.delete()
        }
        if (!finalPlaylist.exists() || finalPlaylist.length() <= 0L) {
            hlsDir.deleteRecursively()
            throw IllegalStateException("HLS download failed writing local playlist")
        }
        finalPlaylist
    }

    private fun selectBestHlsVariant(masterText: String, baseUrl: String): String? {
        data class Variant(val url: String, val bandwidth: Long, val hasSplitAudio: Boolean)
        val lines = masterText.lines().map { it.trim() }
        val variants = mutableListOf<Variant>()
        var pendingBandwidth = 0L
        var pendingSplitAudio = false
        var expectUri = false

        for (line in lines) {
            if (line.isBlank()) continue
            if (line.startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
                pendingBandwidth = Regex("""BANDWIDTH=(\d+)""", RegexOption.IGNORE_CASE)
                    .find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                pendingSplitAudio = line.contains("AUDIO=", ignoreCase = true)
                expectUri = true
            } else if (!line.startsWith("#") && expectUri) {
                val resolved = resolveUrl(baseUrl, line)
                if (!resolved.isNullOrBlank()) {
                    variants.add(Variant(resolved, pendingBandwidth, pendingSplitAudio))
                }
                expectUri = false
            }
        }
        if (variants.isEmpty()) return null
        // Prefer muxed (audio+video in segment) streams first so offline TS/fMP4 has audio!
        val pool = variants.filter { !it.hasSplitAudio }.ifEmpty { variants }
        // Choose crisp HD variant up to ~4 Mbps to balance download speed & quality, else highest available
        return pool.filter { it.bandwidth in 1L..4_500_000L }
            .maxByOrNull { it.bandwidth }?.url
            ?: pool.maxByOrNull { it.bandwidth }?.url
    }

    private fun parseHlsMediaPlaylist(text: String, baseUrl: String): HlsPlaylistData {
        val lines = text.lines().map { it.trim() }
        var mediaSequence = 0L
        var targetDurationSec = 0
        var initUrl: String? = null
        var initRange: HlsByteRange? = null
        var currentKey: HlsKeySpec? = null
        var nextByteRange: HlsByteRange? = null
        var lastByteEnd = 0L
        val segments = mutableListOf<HlsSegment>()
        var nextIsSegmentUri = false
        var nextDurationSec = 6.0
        var nextDiscontinuity = false

        for (line in lines) {
            if (line.isBlank()) continue
            when {
                line.startsWith("#EXT-X-TARGETDURATION:", ignoreCase = true) -> {
                    targetDurationSec = line.substringAfter(':').trim().toDoubleOrNull()?.let {
                        kotlin.math.ceil(it).toInt().coerceAtLeast(1)
                    } ?: 0
                }
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:", ignoreCase = true) -> {
                    mediaSequence = line.substringAfter(':').trim().toLongOrNull() ?: 0L
                }
                line.startsWith("#EXT-X-DISCONTINUITY", ignoreCase = true) -> {
                    nextDiscontinuity = true
                }
                line.startsWith("#EXT-X-MAP:", ignoreCase = true) -> {
                    val uriAttr = extractQuotedAttr(line, "URI")
                    initUrl = resolveUrl(baseUrl, uriAttr)
                    val rangeAttr = extractQuotedAttr(line, "BYTERANGE")
                    if (!rangeAttr.isNullOrBlank()) {
                        val parsedRange = parseByteRange(rangeAttr, 0L)
                        if (parsedRange != null) {
                            initRange = parsedRange.first
                        }
                    }
                }
                line.startsWith("#EXT-X-KEY:", ignoreCase = true) -> {
                    val method = Regex("""METHOD=([^,\s]+)""", RegexOption.IGNORE_CASE)
                        .find(line)?.groupValues?.getOrNull(1)?.uppercase().orEmpty()
                    if (method == "NONE") {
                        currentKey = null
                    } else if (method == "AES-128") {
                        val keyUri = resolveUrl(baseUrl, extractQuotedAttr(line, "URI"))
                        val iv = Regex("""IV=([^,\s]+)""", RegexOption.IGNORE_CASE)
                            .find(line)?.groupValues?.getOrNull(1)
                        if (!keyUri.isNullOrBlank()) {
                            currentKey = HlsKeySpec(method, keyUri, iv)
                        }
                    }
                }
                line.startsWith("#EXT-X-BYTERANGE:", ignoreCase = true) -> {
                    val rawRange = line.substringAfter(':').trim()
                    val parsedRange = parseByteRange(rawRange, lastByteEnd)
                    if (parsedRange != null) {
                        nextByteRange = parsedRange.first
                        lastByteEnd = parsedRange.second
                    }
                }
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    nextDurationSec = line.substringAfter(':')
                        .substringBefore(',')
                        .trim()
                        .toDoubleOrNull()
                        ?.takeIf { it > 0.0 }
                        ?: 6.0
                    nextIsSegmentUri = true
                }
                !line.startsWith("#") && nextIsSegmentUri -> {
                    val resolvedSeg = resolveUrl(baseUrl, line)
                    if (!resolvedSeg.isNullOrBlank()) {
                        val idx = segments.size
                        segments.add(
                            HlsSegment(
                                index = idx,
                                sequenceNumber = mediaSequence + idx,
                                url = resolvedSeg,
                                durationSec = nextDurationSec,
                                hasDiscontinuityBefore = nextDiscontinuity,
                                byteRange = nextByteRange,
                                keySpec = currentKey
                            )
                        )
                    }
                    nextByteRange = null
                    nextIsSegmentUri = false
                    nextDiscontinuity = false
                }
            }
        }

        val maxSegDur = segments.maxOfOrNull { kotlin.math.ceil(it.durationSec).toInt() } ?: 6
        val finalTargetDur = maxOf(targetDurationSec, maxSegDur).coerceAtLeast(1)
        val firstSegLower = segments.firstOrNull()?.url?.lowercase().orEmpty()
        val isFmp4 = !initUrl.isNullOrBlank() ||
            firstSegLower.contains(".m4s") ||
            firstSegLower.contains(".mp4")
        return HlsPlaylistData(
            initSegmentUrl = initUrl,
            initSegmentRange = initRange,
            targetDurationSec = finalTargetDur,
            segments = segments,
            isFmp4 = isFmp4
        )
    }

    private fun parseByteRange(raw: String, rollingOffset: Long): Pair<HlsByteRange, Long>? {
        val parts = raw.split('@')
        val length = parts.getOrNull(0)?.trim()?.toLongOrNull() ?: return null
        if (length <= 0L) return null
        val offset = parts.getOrNull(1)?.trim()?.toLongOrNull() ?: rollingOffset
        val endInclusive = offset + length - 1L
        return HlsByteRange(offset, endInclusive) to (offset + length)
    }

    private fun decryptHlsSegmentIfNeeded(
        seg: HlsSegment,
        rawData: ByteArray,
        referer: String,
        keyCache: ConcurrentHashMap<String, ByteArray>
    ): ByteArray {
        val keySpec = seg.keySpec ?: return rawData
        if (keySpec.method != "AES-128") return rawData
        val keyBytes = keyCache[keySpec.uri] ?: run {
            val fetched = fetchBytes(keySpec.uri, referer, null)
            if (fetched.size == 16) keyCache[keySpec.uri] = fetched
            fetched
        }
        if (keyBytes.size != 16) return rawData

        val ivBytes = if (!keySpec.ivHex.isNullOrBlank()) {
            parseHexIv16(keySpec.ivHex)
        } else {
            ByteArray(16).also { arr ->
                var seq = seg.sequenceNumber
                for (i in 15 downTo 8) {
                    arr[i] = (seq and 0xFF).toByte()
                    seq = seq ushr 8
                }
            }
        }
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(ivBytes))
        return cipher.doFinal(rawData)
    }

    private fun parseHexIv16(hexRaw: String): ByteArray {
        val clean = hexRaw.removePrefix("0x").removePrefix("0X").padStart(32, '0').takeLast(32)
        val out = ByteArray(16)
        for (i in 0 until 16) {
            out[i] = clean.substring(i * 2, i * 2 + 2).toIntOrNull(16)?.toByte() ?: 0
        }
        return out
    }

    private fun extractQuotedAttr(line: String, attrName: String): String? {
        return Regex("""$attrName="([^"]+)"""", RegexOption.IGNORE_CASE)
            .find(line)?.groupValues?.getOrNull(1)
    }

    private fun resolveUrl(baseUrl: String, candidate: String?): String? {
        val clean = candidate?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return try {
            if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) {
                clean
            } else {
                URI(baseUrl).resolve(clean).toString()
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun fetchText(url: String, referer: String): String {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", MediaUrlResolver.BROWSER_USER_AGENT)
        if (referer.isNotBlank()) reqBuilder.header("Referer", referer)
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Playlist fetch failed (HTTP ${resp.code})")
            }
            return resp.body?.string().orEmpty()
        }
    }

    private class NonRetryableChunkException(message: String) : IllegalStateException(message)

    private fun fetchBytes(url: String, referer: String, range: HlsByteRange?): ByteArray {
        var lastError: Throwable? = null
        repeat(3) { attempt ->
            if (isStopped) throw InterruptedException("Download stopped")
            try {
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("User-Agent", MediaUrlResolver.BROWSER_USER_AGENT)
                if (referer.isNotBlank()) reqBuilder.header("Referer", referer)
                if (range != null) {
                    reqBuilder.header("Range", "bytes=${range.start}-${range.endInclusive}")
                }
                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.isSuccessful || resp.code == 206) {
                        return resp.body?.bytes() ?: throw IllegalStateException("Empty segment body")
                    }
                    val retryable = resp.code == 408 || resp.code == 429 || resp.code in 500..504
                    val msg = "Segment fetch failed (HTTP ${resp.code})"
                    if (!retryable) throw NonRetryableChunkException(msg)
                    val err = IllegalStateException(msg)
                    if (attempt == 2) throw err
                    lastError = err
                }
            } catch (err: Throwable) {
                if (isStopped || err is InterruptedException || err is NonRetryableChunkException) {
                    throw err
                }
                lastError = err
                if (attempt == 2) throw err
            }
            try {
                Thread.sleep(350L * (attempt + 1))
            } catch (_: InterruptedException) {
                throw InterruptedException("Download stopped")
            }
        }
        throw lastError ?: IllegalStateException("Segment fetch failed")
    }

    // ==================== Progress & Cleanup ====================

    private suspend fun reportProgressThrottled(
        downloadId: String,
        downloaded: Long,
        total: Long,
        connections: Int,
        controller: DownloadController,
        startNs: Long,
        lastReportMs: AtomicLong,
        lastSpeedBytes: AtomicLong,
        lastSpeedMs: AtomicLong
    ) {
        val nowMs = System.currentTimeMillis()
        val prevMs = lastReportMs.get()
        if (nowMs - prevMs < 300L) return
        if (!lastReportMs.compareAndSet(prevMs, nowMs)) return

        val prevSampleMs = lastSpeedMs.getAndSet(nowMs)
        val prevSampleBytes = lastSpeedBytes.getAndSet(downloaded)
        val deltaMs = (nowMs - prevSampleMs).coerceAtLeast(1L)
        val deltaBytes = (downloaded - prevSampleBytes).coerceAtLeast(0L)

        val instantSpeed = (deltaBytes * 1000L) / deltaMs
        val totalElapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.1)
        val avgSpeed = (downloaded / totalElapsedSec).toLong()
        val displaySpeed = if (instantSpeed > 0L) ((instantSpeed * 7 + avgSpeed * 3) / 10) else avgSpeed

        controller.updateProgress(
            downloadId = downloadId,
            downloadedBytes = downloaded,
            totalBytes = total,
            speedBytesPerSec = displaySpeed,
            activeConnections = connections
        )
        try {
            onWorkProgress(
                workDataOf(
                    FastDownloadWorker.KEY_PROGRESS_PERCENT to if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 99) else 0,
                    FastDownloadWorker.KEY_SPEED_BPS to displaySpeed,
                    FastDownloadWorker.KEY_DOWNLOADED_BYTES to downloaded,
                    FastDownloadWorker.KEY_TOTAL_BYTES to total
                )
            )
        } catch (_: Throwable) {}
    }

    private fun cleanupPartFiles(destFile: File) {
        try {
            val dir = destFile.parentFile ?: return
            val prefix = "${destFile.name}.part"
            dir.listFiles()?.forEach { f ->
                if (f.name.startsWith(prefix) || f.name == "${destFile.name}.merging") {
                    f.delete()
                }
            }
        } catch (_: Throwable) {}
    }

    private fun cleanupWorkTemps(destFile: File) {
        try {
            val dir = destFile.parentFile ?: return
            val baseName = destFile.nameWithoutExtension
            val hlsDir = File(dir, "${baseName}_hls")
            if (hlsDir.exists() && hlsDir.isDirectory) {
                hlsDir.deleteRecursively()
            }
            dir.listFiles()?.forEach { f ->
                val name = f.name
                if (name.startsWith("${destFile.name}.part") ||
                    name == "${destFile.name}.single" ||
                    name == "${destFile.name}.merging" ||
                    name == "$baseName.ts.merging" ||
                    name.startsWith("$baseName.seg")
                ) {
                    f.delete()
                }
            }
        } catch (_: Throwable) {}
    }

    private fun isHlsUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains(".m3u8") ||
            lower.contains("format=m3u8") ||
            lower.contains("type=hls")
    }

    private fun extractOriginReferer(rawUrl: String): String {
        return try {
            val uri = URI(rawUrl)
            val host = uri.host ?: return ""
            val port = if (uri.port > 0 && uri.port != 80 && uri.port != 443) ":${uri.port}" else ""
            "${uri.scheme ?: "https"}://$host$port/"
        } catch (_: Throwable) {
            ""
        }
    }
}

internal object HlsLocalPlaylistBuilder {
    data class LocalSegment(
        val fileName: String,
        val durationSec: Double,
        val discontinuityBefore: Boolean = false
    )

    /**
     * Generates a self-contained VOD HLS playlist referencing local decrypted segment files.
     * Media3's HlsMediaSource uses exact #EXTINF offsets for instant seeking across TS, fMP4,
     * and discontinuity streams without needing a local HTTP proxy or concatenated TS seek table.
     */
    fun buildVodPlaylist(
        targetDurationSec: Int,
        initFileName: String?,
        segments: List<LocalSegment>
    ): String = buildString {
        val safeTarget = targetDurationSec.coerceAtLeast(
            segments.maxOfOrNull { kotlin.math.ceil(it.durationSec).toInt() } ?: 1
        ).coerceAtLeast(1)
        appendLine("#EXTM3U")
        appendLine("#EXT-X-VERSION:7")
        appendLine("#EXT-X-PLAYLIST-TYPE:VOD")
        appendLine("#EXT-X-TARGETDURATION:$safeTarget")
        appendLine("#EXT-X-MEDIA-SEQUENCE:0")
        if (!initFileName.isNullOrBlank()) {
            appendLine("""#EXT-X-MAP:URI="$initFileName"""")
        }
        segments.forEachIndexed { idx, seg ->
            if (seg.discontinuityBefore && idx > 0) {
                appendLine("#EXT-X-DISCONTINUITY")
            }
            val durStr = String.format(java.util.Locale.US, "%.3f", seg.durationSec.coerceAtLeast(0.001))
            appendLine("#EXTINF:$durStr,")
            appendLine(seg.fileName)
        }
        appendLine("#EXT-X-ENDLIST")
    }
}

internal object Mp4AtomInspector {
    data class Result(
        val isMp4Container: Boolean,
        val hasMoov: Boolean,
        val hasMdat: Boolean,
        val isFastStart: Boolean
    )

    /**
     * Scans top-level ISO BMFF box headers in O(number of boxes) without reading media payload.
     * Detects truncated MP4 files missing `moov` and non-faststart files where `moov` follows `mdat`.
     */
    fun inspect(file: File): Result {
        if (!file.exists() || !file.isFile || file.length() < 8L) {
            return Result(isMp4Container = false, hasMoov = false, hasMdat = false, isFastStart = false)
        }
        return try {
            java.io.RandomAccessFile(file, "r").use { raf ->
                val fileSize = raf.length()
                var offset = 0L
                var isMp4 = false
                var moovOffset = -1L
                var mdatOffset = -1L
                val header = ByteArray(8)
                val extHeader = ByteArray(8)
                var boxCount = 0

                while (offset + 8L <= fileSize && boxCount < 128) {
                    raf.seek(offset)
                    if (raf.read(header) != 8) break
                    val size32 = ((header[0].toLong() and 0xFF) shl 24) or
                        ((header[1].toLong() and 0xFF) shl 16) or
                        ((header[2].toLong() and 0xFF) shl 8) or
                        (header[3].toLong() and 0xFF)
                    val type = String(header, 4, 4, Charsets.US_ASCII)

                    val boxSize: Long
                    when (size32) {
                        1L -> {
                            if (offset + 16L > fileSize) break
                            if (raf.read(extHeader) != 8) break
                            var big = 0L
                            for (i in 0 until 8) {
                                big = (big shl 8) or (extHeader[i].toLong() and 0xFF)
                            }
                            boxSize = big
                        }
                        0L -> boxSize = fileSize - offset
                        else -> boxSize = size32
                    }

                    if (boxCount == 0) {
                        if (type != "ftyp" && type != "moov" && type != "mdat" && type != "free" && type != "wide") {
                            return Result(isMp4Container = false, hasMoov = false, hasMdat = false, isFastStart = false)
                        }
                        if (type == "ftyp") isMp4 = true
                    } else if (type == "ftyp") {
                        isMp4 = true
                    }

                    if (type == "moov" && moovOffset < 0L) moovOffset = offset
                    if (type == "mdat" && mdatOffset < 0L) mdatOffset = offset

                    if (boxSize < 8L) break
                    val nextOffset = offset + boxSize
                    if (nextOffset <= offset || nextOffset > fileSize) break
                    offset = nextOffset
                    boxCount++
                }

                val hasMoov = moovOffset >= 0L
                val hasMdat = mdatOffset >= 0L
                val fastStart = hasMoov && (mdatOffset < 0L || moovOffset < mdatOffset)
                Result(
                    isMp4Container = isMp4,
                    hasMoov = hasMoov,
                    hasMdat = hasMdat,
                    isFastStart = fastStart
                )
            }
        } catch (_: Throwable) {
            Result(isMp4Container = false, hasMoov = false, hasMdat = false, isFastStart = false)
        }
    }
}

