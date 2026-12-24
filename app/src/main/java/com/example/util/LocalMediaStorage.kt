package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.UploadTask
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

data class UploadOutcome(
    val playbackUrl: String,
    val isCloudHosted: Boolean,
    val note: String
)

sealed class FirebaseCloudUploadResult {
    data class Success(
        val downloadUrl: String,
        val storagePath: String,
        val uploadedBytes: Long,
        val note: String
    ) : FirebaseCloudUploadResult()

    data class Failure(
        val errorMessage: String,
        val requiresStorageSetup: Boolean = false
    ) : FirebaseCloudUploadResult()
}

object LocalMediaStorage {

    private val allowedVideoExtensions = setOf(
        "mp4", "mkv", "webm", "mov", "avi", "m4v", "3gp", "ts", "m3u8", "m3u"
    )
    private val allowedImageExtensions = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "bmp"
    )

    fun sanitizeExtension(rawExt: String?): String? {
        val clean = rawExt
            ?.trim()
            ?.lowercase()
            ?.filter { it in 'a'..'z' || it in '0'..'9' }
            ?.takeIf { it.length in 2..5 }
        return clean
    }

    fun isSupportedVideoUri(context: Context, uri: Uri): Boolean {
        val mime = try {
            context.applicationContext.contentResolver.getType(uri)?.lowercase()
        } catch (_: Throwable) {
            null
        }
        if (mime != null && (
                mime.startsWith("video/") ||
                    mime.contains("mpegurl") ||
                    mime.contains("m3u") ||
                    mime == "application/mp4"
                )
        ) {
            return true
        }
        val name = resolveDisplayName(context, uri)?.lowercase() ?: ""
        val ext = sanitizeExtension(name.substringAfterLast('.', ""))
        if (ext != null && ext in allowedVideoExtensions) {
            return true
        }
        // Allow SAF streams where provider omits both MIME and extension
        return mime == null || mime == "application/octet-stream"
    }

    fun resolveFileSizeBytes(context: Context, uri: Uri): Long {
        val resolver = context.applicationContext.contentResolver
        try {
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) {
                        val size = cursor.getLong(idx)
                        if (size > 0L) return size
                    }
                }
            }
        } catch (_: Throwable) {}

        return try {
            resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                afd.length.takeIf { it > 0L } ?: -1L
            } ?: -1L
        } catch (_: Throwable) {
            -1L
        }
    }

    fun tryTakePersistableReadPermission(context: Context, uri: Uri) {
        try {
            if (uri.scheme.equals("content", ignoreCase = true)) {
                context.applicationContext.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        } catch (_: Throwable) {
            // Providers like PhotoPicker do not support persistable permissions; safe to ignore.
        }
    }

    private fun ensureFirebaseInitialized(context: Context): Boolean {
        return try {
            val appCtx = context.applicationContext
            if (FirebaseApp.getApps(appCtx).isNotEmpty()) {
                return true
            }
            val defaultApp = FirebaseApp.initializeApp(appCtx)
            if (defaultApp != null) return true
            val options = FirebaseOptions.Builder()
                .setApplicationId("1:414243950868:android:fdbe12e0249d5384c83201")
                .setApiKey("AIzaSyAlDfyUdWVvVpgtim6QQ_u7FudKMPieCJg")
                .setProjectId("gen-lang-client-0998109348")
                .setStorageBucket("gen-lang-client-0998109348.firebasestorage.app")
                .setGcmSenderId("414243950868")
                .build()
            FirebaseApp.initializeApp(appCtx, options)
            FirebaseApp.getApps(appCtx).isNotEmpty()
        } catch (_: Throwable) {
            false
        }
    }

    private fun resolveExtensionAndMime(
        context: Context,
        uri: Uri,
        defaultExtension: String,
        defaultMime: String
    ): Pair<String, String> {
        val resolver = context.applicationContext.contentResolver
        val rawMime = try {
            resolver.getType(uri)?.trim()?.lowercase()
        } catch (_: Throwable) {
            null
        }
        val displayName = resolveDisplayName(context, uri)
        val rawExt = displayName?.substringAfterLast('.', "")
        val extFromName = sanitizeExtension(rawExt)?.takeIf {
            it in allowedVideoExtensions || it in allowedImageExtensions
        }
        val extFromMime = when {
            rawMime?.contains("png") == true -> "png"
            rawMime?.contains("webp") == true -> "webp"
            rawMime?.contains("jpeg") == true || rawMime?.contains("jpg") == true -> "jpg"
            rawMime?.contains("mpegurl") == true || rawMime?.contains("m3u") == true -> "m3u8"
            rawMime?.contains("mp4") == true -> "mp4"
            rawMime?.contains("webm") == true -> "webm"
            rawMime?.contains("quicktime") == true -> "mov"
            rawMime?.contains("matroska") == true || rawMime?.contains("mkv") == true -> "mkv"
            rawMime?.contains("mp2t") == true -> "ts"
            else -> null
        }
        val finalExt = extFromName ?: extFromMime ?: defaultExtension
        val finalMime = when {
            !rawMime.isNullOrBlank() && rawMime != "application/octet-stream" -> rawMime
            finalExt == "m3u8" || finalExt == "m3u" -> "application/vnd.apple.mpegurl"
            finalExt == "mp4" || finalExt == "m4v" -> "video/mp4"
            finalExt == "webm" -> "video/webm"
            finalExt == "mov" -> "video/quicktime"
            finalExt == "mkv" -> "video/x-matroska"
            finalExt == "ts" -> "video/mp2t"
            finalExt == "png" -> "image/png"
            finalExt == "webp" -> "image/webp"
            finalExt == "jpg" || finalExt == "jpeg" -> "image/jpeg"
            else -> defaultMime
        }
        return finalExt to finalMime
    }

    private const val GCS_PREFS_NAME = "xtream_gcs_storage_prefs"
    private const val KEY_CUSTOM_GCS_BUCKET = "custom_gcs_bucket"
    private const val FALLBACK_APPSPOT_BUCKET = "gs://gen-lang-client-0998109348.appspot.com"

    fun sanitizeGcsBucketName(raw: String): String {
        return raw.trim()
            .removePrefix("gs://")
            .removePrefix("https://storage.googleapis.com/")
            .removePrefix("https://storage.cloud.google.com/")
            .substringBefore('/')
            .trim()
    }

    fun getConfiguredGcsBucket(context: Context): String {
        return try {
            val prefs = context.applicationContext.getSharedPreferences(GCS_PREFS_NAME, Context.MODE_PRIVATE)
            sanitizeGcsBucketName(prefs.getString(KEY_CUSTOM_GCS_BUCKET, "").orEmpty())
        } catch (_: Throwable) {
            ""
        }
    }

    fun saveConfiguredGcsBucket(context: Context, bucket: String): String {
        val clean = sanitizeGcsBucketName(bucket)
        try {
            val prefs = context.applicationContext.getSharedPreferences(GCS_PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_CUSTOM_GCS_BUCKET, clean).apply()
        } catch (_: Throwable) {}
        return clean
    }

    /**
     * Streams a local content URI directly to a configured Google Cloud Storage bucket via the
     * official GCS JSON Media Upload API with 0 MB written to app filesDir/cacheDir.
     */
    suspend fun uploadToGoogleCloudStorageBucket(
        context: Context,
        sourceUri: Uri,
        bucketName: String,
        objectPath: String,
        mimeType: String,
        knownTotalBytes: Long = 0L,
        onProgress: (fraction: Float, uploadedBytes: Long, totalBytes: Long) -> Unit = { _, _, _ -> }
    ): FirebaseCloudUploadResult = withContext(Dispatchers.IO) {
        val cleanBucket = sanitizeGcsBucketName(bucketName)
        if (cleanBucket.isBlank()) {
            return@withContext FirebaseCloudUploadResult.Failure("Google Cloud Storage bucket name is empty.")
        }
        var connection: java.net.HttpURLConnection? = null
        try {
            val encodedName = java.net.URLEncoder.encode(objectPath, "UTF-8").replace("+", "%20")
            val uploadEndpoint =
                "https://storage.googleapis.com/upload/storage/v1/b/$cleanBucket/o?uploadType=media&name=$encodedName"
            connection = (java.net.URL(uploadEndpoint).openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 20_000
                readTimeout = 120_000
                setRequestProperty("Content-Type", mimeType)
                if (knownTotalBytes > 0L) {
                    setFixedLengthStreamingMode(knownTotalBytes)
                } else {
                    setChunkedStreamingMode(64 * 1024)
                }
            }

            var uploaded = 0L
            var lastPct = -1
            val input = context.applicationContext.contentResolver.openInputStream(sourceUri)
                ?: return@withContext FirebaseCloudUploadResult.Failure("Unable to open selected media stream.")
            input.use { stream ->
                connection.outputStream.use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        uploaded += read
                        val total = maxOf(knownTotalBytes, uploaded)
                        val fraction = if (total > 0L) (uploaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                        val pct = (fraction * 100).toInt()
                        if (pct != lastPct || uploaded == total) {
                            lastPct = pct
                            onProgress(fraction, uploaded, total)
                        }
                    }
                    out.flush()
                }
            }

            val code = connection.responseCode
            if (code in 200..299) {
                val encodedPathForGet = objectPath.split('/').joinToString("/") { seg ->
                    java.net.URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
                }
                val publicStreamUrl = "https://storage.googleapis.com/$cleanBucket/$encodedPathForGet"
                val finalSize = maxOf(uploaded, knownTotalBytes)
                withContext(Dispatchers.Main) {
                    onProgress(1f, finalSize, finalSize)
                }
                FirebaseCloudUploadResult.Success(
                    downloadUrl = publicStreamUrl,
                    storagePath = "gs://$cleanBucket/$objectPath",
                    uploadedBytes = finalSize,
                    note = "Uploaded to Google Cloud Storage ($cleanBucket) • 0 MB app/phone load."
                )
            } else {
                val errBody = try {
                    connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                } catch (_: Throwable) {
                    ""
                }
                FirebaseCloudUploadResult.Failure(
                    errorMessage = "GCS bucket '$cleanBucket' upload returned HTTP $code ${errBody.take(120)}".trim(),
                    requiresStorageSetup = code == 401 || code == 403 || code == 404
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            FirebaseCloudUploadResult.Failure(
                t.localizedMessage ?: "Direct GCS bucket upload failed."
            )
        } finally {
            try {
                connection?.disconnect()
            } catch (_: Throwable) {}
        }
    }

    /**
     * Streams a gallery video `content://` URI directly to Google Cloud Storage / Firebase Storage
     * so it is hosted permanently in the cloud with 0 MB written to app internal filesDir, allowing
     * the admin to delete the original file from mobile without breaking playback.
     */
    suspend fun uploadVideoContentUriToFirebaseStorage(
        context: Context,
        sourceUri: Uri,
        subfolder: String = "videos",
        prefix: String = "video",
        ensureAuth: suspend () -> Boolean = { true },
        onTaskCreated: (UploadTask) -> Unit = {},
        onProgress: (fraction: Float, uploadedBytes: Long, totalBytes: Long) -> Unit = { _, _, _ -> }
    ): FirebaseCloudUploadResult = withContext(Dispatchers.IO) {
        var activeTask: UploadTask? = null
        try {
            tryTakePersistableReadPermission(context, sourceUri)
            val (ext, mimeType) = resolveExtensionAndMime(
                context = context,
                uri = sourceUri,
                defaultExtension = "mp4",
                defaultMime = "video/mp4"
            )
            val knownTotalBytes = resolveFileSizeBytes(context, sourceUri).coerceAtLeast(0L)

            // 1. If Admin configured a dedicated Google Cloud Storage bucket, upload directly there (0 MB mobile cache)
            val customBucket = getConfiguredGcsBucket(context)
            if (customBucket.isNotBlank()) {
                val gcsObjectPath = "xtream_media/$subfolder/${prefix}_${System.currentTimeMillis()}.$ext"
                val gcsResult = uploadToGoogleCloudStorageBucket(
                    context = context,
                    sourceUri = sourceUri,
                    bucketName = customBucket,
                    objectPath = gcsObjectPath,
                    mimeType = mimeType,
                    knownTotalBytes = knownTotalBytes,
                    onProgress = onProgress
                )
                if (gcsResult is FirebaseCloudUploadResult.Success) {
                    return@withContext gcsResult
                }
            }

            // 2. Firebase Cloud Storage (backed by Google Cloud Storage)
            if (!ensureFirebaseInitialized(context)) {
                return@withContext FirebaseCloudUploadResult.Failure(
                    "Cloud storage is initializing. Please check your internet connection."
                )
            }
            val signedIn = ensureAuth()
            val currentUser = try {
                FirebaseAuth.getInstance().currentUser
            } catch (_: Throwable) {
                null
            }
            if (!signedIn || currentUser == null) {
                return@withContext FirebaseCloudUploadResult.Failure(
                    "Connect Admin cloud session or set a Google Cloud Storage bucket to upload directly."
                )
            }

            val objectPath = "xtream_media/$subfolder/${currentUser.uid}/${prefix}_${System.currentTimeMillis()}.$ext"
            val metadata = StorageMetadata.Builder()
                .setContentType(mimeType)
                .build()

            var lastPctReported = -1
            var lastBytesUploaded = 0L

            suspend fun runUploadTask(task: UploadTask) {
                activeTask = task
                withContext(Dispatchers.Main) { onTaskCreated(task) }
                task.addOnProgressListener { snap ->
                    val transferred = snap.bytesTransferred.coerceAtLeast(0L)
                    lastBytesUploaded = maxOf(lastBytesUploaded, transferred)
                    val total = if (snap.totalByteCount > 0L) snap.totalByteCount else knownTotalBytes
                    val fraction = if (total > 0L) {
                        (transferred.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val pct = (fraction * 100).toInt()
                    if (pct != lastPctReported || transferred == total) {
                        lastPctReported = pct
                        task.snapshot // keep snapshot referenced
                        onProgress(fraction, transferred, total)
                    }
                }
                task.await()
            }

            suspend fun uploadToBucketInstance(storage: FirebaseStorage): String {
                val storageRef = storage.reference.child(objectPath)
                try {
                    runUploadTask(storageRef.putFile(sourceUri, metadata))
                } catch (ce: CancellationException) {
                    try { activeTask?.cancel() } catch (_: Throwable) {}
                    throw ce
                } catch (primaryError: Throwable) {
                    if (primaryError is StorageException) {
                        when (primaryError.errorCode) {
                            StorageException.ERROR_CANCELED,
                            StorageException.ERROR_NOT_AUTHORIZED,
                            StorageException.ERROR_NOT_AUTHENTICATED,
                            StorageException.ERROR_BUCKET_NOT_FOUND,
                            StorageException.ERROR_PROJECT_NOT_FOUND -> throw primaryError
                        }
                    }
                    val stream = context.applicationContext.contentResolver.openInputStream(sourceUri)
                        ?: throw primaryError
                    stream.use { input ->
                        runUploadTask(storageRef.putStream(input, metadata))
                    }
                }
                return storageRef.downloadUrl.await().toString()
            }

            val downloadUrl = try {
                uploadToBucketInstance(FirebaseStorage.getInstance())
            } catch (se: StorageException) {
                if (se.errorCode == StorageException.ERROR_BUCKET_NOT_FOUND ||
                    se.errorCode == StorageException.ERROR_PROJECT_NOT_FOUND
                ) {
                    uploadToBucketInstance(FirebaseStorage.getInstance(FALLBACK_APPSPOT_BUCKET))
                } else {
                    throw se
                }
            }

            val finalSize = maxOf(lastBytesUploaded, knownTotalBytes)
            withContext(Dispatchers.Main) {
                onProgress(1f, finalSize, finalSize)
            }
            FirebaseCloudUploadResult.Success(
                downloadUrl = downloadUrl,
                storagePath = objectPath,
                uploadedBytes = finalSize,
                note = "Uploaded to Google Cloud Storage (0 MB mobile/app storage used — safe to delete original video)."
            )
        } catch (ce: CancellationException) {
            try { activeTask?.cancel() } catch (_: Throwable) {}
            throw ce
        } catch (se: StorageException) {
            val (msg, setupRequired) = when (se.errorCode) {
                StorageException.ERROR_CANCELED ->
                    "Video upload was cancelled." to false
                StorageException.ERROR_BUCKET_NOT_FOUND,
                StorageException.ERROR_PROJECT_NOT_FOUND ->
                    "Cloud Storage bucket not activated yet. Paste a Google Cloud Storage link or configure a GCS bucket." to true
                StorageException.ERROR_NOT_AUTHORIZED,
                StorageException.ERROR_NOT_AUTHENTICATED ->
                    "Cloud Storage permission requires Admin sign-in or a public GCS bucket." to true
                StorageException.ERROR_RETRY_LIMIT_EXCEEDED ->
                    "Upload timed out due to unstable internet. Please retry on Wi-Fi or stable mobile data." to false
                else ->
                    (se.localizedMessage ?: "Cloud Storage upload failed (code ${se.errorCode}).") to false
            }
            FirebaseCloudUploadResult.Failure(msg, setupRequired)
        } catch (t: Throwable) {
            FirebaseCloudUploadResult.Failure(
                t.localizedMessage ?: "Failed to upload video to Cloud Storage."
            )
        }
    }

    /**
     * Compresses a gallery poster into a temporary cache file (cleaned up in finally), uploads it
     * directly to Google Cloud Storage / Firebase Storage, and returns its permanent cloud URL with 0 MB persistent local storage.
     */
    suspend fun uploadPosterContentUriToFirebaseStorage(
        context: Context,
        sourceUri: Uri,
        subfolder: String = "posters",
        prefix: String = "poster",
        ensureAuth: suspend () -> Boolean = { true },
        onProgress: (Float) -> Unit = {}
    ): FirebaseCloudUploadResult = withContext(Dispatchers.IO) {
        var tempFile: File? = null
        try {
            tryTakePersistableReadPermission(context, sourceUri)
            val resolver = context.applicationContext.contentResolver
            val (ext, mimeType) = resolveExtensionAndMime(
                context = context,
                uri = sourceUri,
                defaultExtension = "jpg",
                defaultMime = "image/jpeg"
            )

            val temp = File(context.applicationContext.cacheDir, "${prefix}_${System.currentTimeMillis()}.$ext")
            tempFile = temp
            resolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(temp).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            } ?: return@withContext FirebaseCloudUploadResult.Failure("Unable to read selected poster image.")

            if (!temp.exists() || temp.length() == 0L) {
                return@withContext FirebaseCloudUploadResult.Failure("Selected poster image is empty.")
            }
            compressPosterFileInPlace(temp)

            val customBucket = getConfiguredGcsBucket(context)
            if (customBucket.isNotBlank()) {
                val gcsObjectPath = "xtream_media/$subfolder/${temp.name}"
                val gcsRes = uploadToGoogleCloudStorageBucket(
                    context = context,
                    sourceUri = Uri.fromFile(temp),
                    bucketName = customBucket,
                    objectPath = gcsObjectPath,
                    mimeType = mimeType,
                    knownTotalBytes = temp.length(),
                    onProgress = { f, _, _ -> onProgress(f) }
                )
                if (gcsRes is FirebaseCloudUploadResult.Success) {
                    return@withContext gcsRes
                }
            }

            if (!ensureFirebaseInitialized(context)) {
                return@withContext FirebaseCloudUploadResult.Failure(
                    "Cloud storage is initializing. Please connect to internet."
                )
            }
            val signedIn = ensureAuth()
            val currentUser = try {
                FirebaseAuth.getInstance().currentUser
            } catch (_: Throwable) {
                null
            }
            if (!signedIn || currentUser == null) {
                return@withContext FirebaseCloudUploadResult.Failure(
                    "Sign in with Admin cloud account to upload poster to Cloud Storage."
                )
            }

            val objectPath = "xtream_media/$subfolder/${currentUser.uid}/${temp.name}"
            val metadata = StorageMetadata.Builder()
                .setContentType(mimeType)
                .build()

            suspend fun uploadPosterToBucket(storage: FirebaseStorage): String {
                val storageRef = storage.reference.child(objectPath)
                val task = storageRef.putFile(Uri.fromFile(temp), metadata)
                task.addOnProgressListener { snap ->
                    val total = snap.totalByteCount
                    if (total > 0L) {
                        onProgress((snap.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    }
                }
                task.await()
                return storageRef.downloadUrl.await().toString()
            }

            val downloadUrl = try {
                uploadPosterToBucket(FirebaseStorage.getInstance())
            } catch (se: StorageException) {
                if (se.errorCode == StorageException.ERROR_BUCKET_NOT_FOUND ||
                    se.errorCode == StorageException.ERROR_PROJECT_NOT_FOUND
                ) {
                    uploadPosterToBucket(FirebaseStorage.getInstance(FALLBACK_APPSPOT_BUCKET))
                } else {
                    throw se
                }
            }
            withContext(Dispatchers.Main) { onProgress(1f) }
            FirebaseCloudUploadResult.Success(
                downloadUrl = downloadUrl,
                storagePath = objectPath,
                uploadedBytes = temp.length(),
                note = "Poster saved to Google Cloud Storage (0 MB phone storage)."
            )
        } catch (se: StorageException) {
            val (msg, setupRequired) = when (se.errorCode) {
                StorageException.ERROR_BUCKET_NOT_FOUND,
                StorageException.ERROR_PROJECT_NOT_FOUND ->
                    "Cloud Storage bucket not activated yet." to true
                StorageException.ERROR_NOT_AUTHORIZED,
                StorageException.ERROR_NOT_AUTHENTICATED ->
                    "Cloud Storage rules permission needed for poster upload." to true
                else ->
                    (se.localizedMessage ?: "Poster upload failed.") to false
            }
            FirebaseCloudUploadResult.Failure(msg, setupRequired)
        } catch (t: Throwable) {
            FirebaseCloudUploadResult.Failure(t.localizedMessage ?: "Could not upload poster image.")
        } finally {
            try {
                tempFile?.delete()
            } catch (_: Throwable) {}
        }
    }

    /**
     * Copies a gallery image or device URI into persistent app-private filesDir when local storage is requested.
     */
    suspend fun copyUriToPersistentStorage(
        context: Context,
        sourceUri: Uri,
        subfolder: String,
        prefix: String,
        defaultExtension: String,
        onProgress: (Float) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        var safeFile: File? = null
        try {
            tryTakePersistableReadPermission(context, sourceUri)
            val resolver = context.applicationContext.contentResolver
            val (finalExt, _) = resolveExtensionAndMime(
                context = context,
                uri = sourceUri,
                defaultExtension = defaultExtension,
                defaultMime = "application/octet-stream"
            )

            val dir = File(context.applicationContext.filesDir, "xtream_media/$subfolder")
            if (!dir.exists()) {
                dir.mkdirs()
            }

            val totalBytes = resolveFileSizeBytes(context, sourceUri)
            val targetFile = File(dir, "${prefix}_${System.currentTimeMillis()}.$finalExt")
            safeFile = targetFile

            resolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var copiedBytes = 0L
                    var lastReportedPct = -1
                    while (true) {
                        coroutineContext.ensureActive()
                        val bytesRead = input.read(buffer)
                        if (bytesRead <= 0) break
                        output.write(buffer, 0, bytesRead)
                        copiedBytes += bytesRead
                        if (totalBytes > 0L) {
                            val progress = (copiedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            val pct = (progress * 100).toInt()
                            if (pct != lastReportedPct) {
                                lastReportedPct = pct
                                withContext(Dispatchers.Main) {
                                    onProgress(progress)
                                }
                            }
                        }
                    }
                    output.flush()
                }
            } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected file"))

            if (!targetFile.exists() || targetFile.length() == 0L) {
                return@withContext Result.failure(IllegalStateException("Copied file is empty"))
            }

            if (subfolder == "posters") {
                compressPosterFileInPlace(targetFile)
            }

            withContext(Dispatchers.Main) { onProgress(1f) }
            Result.success(Uri.fromFile(targetFile).toString())
        } catch (t: Throwable) {
            try {
                safeFile?.delete()
            } catch (_: Throwable) {}
            Result.failure(t)
        }
    }

    fun resolveDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.applicationContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                } ?: uri.lastPathSegment?.substringAfterLast('/')
        } catch (_: Throwable) {
            uri.lastPathSegment?.substringAfterLast('/')
        }
    }

    fun isFirebaseStorageUrl(url: String): Boolean {
        val lower = url.trim().lowercase()
        return lower.contains("firebasestorage.googleapis.com") ||
            lower.contains(".firebasestorage.app/")
    }

    fun isGoogleCloudStorageUrl(url: String): Boolean {
        return MediaUrlResolver.isGoogleCloudStorageUrl(url) || isFirebaseStorageUrl(url)
    }

    fun isLocalFileMissing(uriString: String): Boolean {
        val trimmed = uriString.trim()
        if (!trimmed.startsWith("file://")) return false
        return try {
            val path = Uri.parse(trimmed).path ?: return true
            val file = File(path)
            !file.exists() || !file.isFile || file.length() == 0L
        } catch (_: Throwable) {
            true
        }
    }

    fun formatLocalFileInfo(uriString: String): String {
        return try {
            when {
                isFirebaseStorageUrl(uriString) -> "Firebase Cloud Permanent • 0 MB App Storage"
                isGoogleCloudStorageUrl(uriString) -> "Google Cloud Storage • 0 MB App Storage"
                uriString.startsWith("file://") -> {
                    val path = Uri.parse(uriString).path ?: return "Stored locally"
                    val file = File(path)
                    if (!file.exists()) return "Missing local file"
                    "Local file (${formatBytes(file.length())})"
                }
                uriString.startsWith("content://") -> "Temporary local gallery URI"
                else -> uriString
            }
        } catch (_: Throwable) {
            "Stored locally"
        }
    }

    /**
     * Reclaims multi-GB internal storage previously consumed by copied admin video files.
     * Google Cloud Storage, Firebase Cloud, Drive, MP4, and M3U8 URLs stream directly without storing gigabytes on device.
     */
    fun cleanupLocalMediaBloat(context: Context): Long {
        return try {
            val videosDir = File(context.applicationContext.filesDir, "xtream_media/videos")
            var freedBytes = 0L
            if (videosDir.exists() && videosDir.isDirectory) {
                videosDir.listFiles()?.forEach { f ->
                    freedBytes += f.length()
                    f.delete()
                }
                videosDir.delete()
            }
            freedBytes
        } catch (_: Throwable) {
            0L
        }
    }

    private fun compressPosterFileInPlace(file: File) {
        try {
            if (file.length() <= 180L * 1024L) return
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            if (maxDim <= 0) return

            var sampleSize = 1
            while (maxDim / sampleSize > 960) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return
            try {
                val out = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
                val compressed = out.toByteArray()
                if (compressed.isNotEmpty() && compressed.size < file.length()) {
                    FileOutputStream(file).use { it.write(compressed) }
                }
            } finally {
                bitmap.recycle()
            }
        } catch (_: Throwable) {}
    }

    fun formatBytes(bytes: Long): String {
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format("%.2f GB", gb)
            mb >= 1.0 -> String.format("%.1f MB", mb)
            else -> String.format("%.0f KB", kb.coerceAtLeast(1.0))
        }
    }
}
