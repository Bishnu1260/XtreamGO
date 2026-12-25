package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.MediaItem
import com.example.ui.theme.XtreamAmber
import com.example.util.MediaUrlResolver
import java.util.Locale

private val ChannelBadgeBgBrush = Brush.linearGradient(
    colors = listOf(Color(0xFF18181E), Color(0xFF08080A))
)
private val ChannelBadgeShapeCompact = RoundedCornerShape(10.dp)
private val ChannelBadgeShapeRegular = RoundedCornerShape(12.dp)
private val ChannelBorderLoaded = Color(0x52D4AF37)
private val ChannelBorderIdle = Color(0x28D4AF37)
private val ChannelLogoBackdrop = Color.White.copy(alpha = 0.94f)

/**
 * Renders the channel `tvg-logo` / poster image for a Live TV channel, supporting
 * HTTP/HTTPS, TMDB paths, Google Drive, and local device URIs.
 * Notifies [onLogoLoadFailed] only for public IPTV-org (`iptv_`) feeds so admin channels stay intact.
 */
@Composable
fun LiveChannelLogoBadge(
    channel: MediaItem,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onLogoLoadFailed: ((String) -> Unit)? = null
) {
    val context = LocalContext.current

    val cleanLogoUrl = remember(channel.posterUrl) {
        val normalized = MediaUrlResolver.resolveDirectImageUrl(channel.posterUrl).trim()
        val lower = normalized.lowercase(Locale.ROOT)
        val isGenericUnsplashBackdrop = normalized.startsWith("https://images.unsplash.com/", ignoreCase = true)
        val isUnsupportedSvg = lower.endsWith(".svg") || lower.contains(".svg?")
        val isSupportedScheme = normalized.startsWith("http", ignoreCase = true) ||
            normalized.startsWith("file://", ignoreCase = true) ||
            normalized.startsWith("content://", ignoreCase = true)
        if (isSupportedScheme && !isGenericUnsplashBackdrop && !isUnsupportedSvg) {
            normalized
        } else {
            ""
        }
    }

    var remoteLogoLoaded by remember(cleanLogoUrl) { mutableStateOf(false) }
    var remoteLogoFailed by remember(cleanLogoUrl) { mutableStateOf(false) }

    val cardShape = if (compact) ChannelBadgeShapeCompact else ChannelBadgeShapeRegular
    val borderColor = if (remoteLogoLoaded) ChannelBorderLoaded else ChannelBorderIdle

    Box(
        modifier = modifier
            .clip(cardShape)
            .background(ChannelBadgeBgBrush)
            .border(
                width = if (compact) 1.dp else 1.2.dp,
                color = borderColor,
                shape = cardShape
            )
            .testTag("live_channel_logo_${channel.id}"),
        contentAlignment = Alignment.Center
    ) {
        if (cleanLogoUrl.isNotBlank() && !remoteLogoFailed) {
            if (!remoteLogoLoaded) {
                Icon(
                    imageVector = Icons.Default.LiveTv,
                    contentDescription = null,
                    tint = XtreamAmber.copy(alpha = 0.42f),
                    modifier = Modifier.size(if (compact) 16.dp else 20.dp)
                )
            }
            val logoRequest = remember(context, cleanLogoUrl) {
                ImageRequest.Builder(context)
                    .data(cleanLogoUrl)
                    .size(220, 220)
                    .crossfade(false)
                    .listener(
                        onSuccess = { _, _ -> remoteLogoLoaded = true },
                        onError = { _, errorResult ->
                            remoteLogoLoaded = false
                            remoteLogoFailed = true
                            val err = errorResult.throwable
                            val isOfflineNetworkError =
                                err is java.net.UnknownHostException ||
                                    err is java.net.ConnectException ||
                                    err is java.net.SocketTimeoutException ||
                                    err is java.net.NoRouteToHostException ||
                                    err is javax.net.ssl.SSLException ||
                                    (err.cause is java.net.UnknownHostException) ||
                                    (err.cause is java.net.ConnectException)
                            if (!isOfflineNetworkError && channel.id.startsWith("iptv_")) {
                                onLogoLoadFailed?.invoke(channel.id)
                            }
                        }
                    )
                    .build()
            }
            AsyncImage(
                model = logoRequest,
                contentDescription = "${channel.title} Logo",
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (remoteLogoLoaded) {
                            Modifier
                                .background(ChannelLogoBackdrop)
                                .padding(if (compact) 3.dp else 5.dp)
                        } else {
                            Modifier.alpha(0f)
                        }
                    ),
                contentScale = ContentScale.Fit
            )
        } else {
            Icon(
                imageVector = Icons.Default.LiveTv,
                contentDescription = "${channel.title} Live TV",
                tint = XtreamAmber.copy(alpha = 0.78f),
                modifier = Modifier.size(if (compact) 18.dp else 24.dp)
            )
        }
    }
}
