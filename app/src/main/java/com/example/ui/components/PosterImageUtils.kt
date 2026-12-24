package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.example.util.MediaUrlResolver

/**
 * Builds a remembered, aspect-matched Coil [ImageRequest] with crossfade disabled so
 * poster bitmaps always render at their full target dimensions immediately on app launch/reopen
 * without placeholder-aspect clipping or flicker across recompositions.
 */
@Composable
fun rememberPosterImageRequest(
    data: Any?,
    widthPx: Int = 400,
    heightPx: Int = 600,
    allowHardware: Boolean = true
): ImageRequest {
    val context = LocalContext.current
    val resolvedData = remember(data) {
        when (data) {
            is String -> MediaUrlResolver.resolveDirectImageUrl(data).ifBlank { data }
            else -> data
        }
    }
    return remember(context, resolvedData, widthPx, heightPx, allowHardware) {
        ImageRequest.Builder(context)
            .data(resolvedData)
            .size(widthPx, heightPx)
            .scale(Scale.FILL)
            .precision(Precision.INEXACT)
            .allowHardware(allowHardware)
            .crossfade(false)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
    }
}
