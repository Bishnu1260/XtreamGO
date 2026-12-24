package com.example.util

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/**
 * Internal storage helper for user-selected Profile Avatar images chosen via Android Photo Picker.
 */
object AppBrandingStorage {

    private const val BRANDING_DIR = "branding"
    private const val MAX_IMAGE_BYTES = 15L * 1024L * 1024L

    private fun brandingDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, BRANDING_DIR)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun saveCustomAvatarFromUri(context: Context, sourceUri: Uri): Result<String> {
        return copyPickerImageToInternal(
            context = context,
            sourceUri = sourceUri,
            prefix = "user_avatar_"
        )
    }

    private fun copyPickerImageToInternal(
        context: Context,
        sourceUri: Uri,
        prefix: String
    ): Result<String> {
        return try {
            val resolver = context.applicationContext.contentResolver
            val dir = brandingDir(context)
            val targetFile = File(dir, "${prefix}${System.currentTimeMillis()}.img")

            val inputStream = if (sourceUri.scheme.equals("file", ignoreCase = true)) {
                sourceUri.path?.let { path -> File(path).takeIf { it.exists() }?.inputStream() }
            } else {
                try {
                    resolver.openInputStream(sourceUri)
                } catch (_: Throwable) {
                    null
                }
            }

            inputStream?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_IMAGE_BYTES) {
                            output.flush()
                            targetFile.delete()
                            return Result.failure(IllegalArgumentException("Image is too large (max 15 MB)."))
                        }
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            } ?: return Result.failure(IllegalStateException("Unable to read selected image from gallery."))

            if (!targetFile.exists() || targetFile.length() <= 0L) {
                targetFile.delete()
                return Result.failure(IllegalStateException("Selected image file was empty."))
            }

            dir.listFiles()?.forEach { existing ->
                if (existing.name.startsWith(prefix) && existing.name != targetFile.name) {
                    existing.delete()
                }
            }

            Result.success(Uri.fromFile(targetFile).toString())
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
