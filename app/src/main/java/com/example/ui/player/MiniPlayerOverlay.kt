package com.example.ui.player

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.model.Episode
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamBlack
import com.example.ui.theme.XtreamGoldLight
import com.example.ui.theme.XtreamLiveGold
import com.example.ui.theme.XtreamTextPrimary
import com.example.ui.theme.XtreamTextSecondary
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@Composable
fun MiniPlayerOverlay(
    media: MediaItem,
    episode: Episode?,
    playbackManager: XtreamPlaybackManager,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPlaying by playbackManager.isPlaying.collectAsState()
    val currentPos by playbackManager.currentPositionMs.collectAsState()
    val duration by playbackManager.durationMs.collectAsState()
    val isCasting by playbackManager.castBridge.isCasting.collectAsState()
    val castDeviceName by playbackManager.castBridge.castDeviceName.collectAsState()
    val isWebEmbed by playbackManager.forceWebEmbedFallback.collectAsState()
    val isLiveChannel = media.isLive || media.type == MediaType.LIVE_TV

    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    val cardWidth = 248.dp
    val videoHeight = if (!isLiveChannel && media.type == MediaType.SHORT_DRAMA) 148.dp else 128.dp

    Surface(
        modifier = modifier
            .offset { IntOffset(dragOffsetX.roundToInt(), dragOffsetY.roundToInt()) }
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    dragOffsetX = (dragOffsetX + dragAmount.x).coerceIn(-450f, 120f)
                    dragOffsetY = (dragOffsetY + dragAmount.y).coerceIn(-900f, 120f)
                }
            }
            .width(cardWidth)
            .testTag("mini_player_overlay"),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xF5101014),
        border = BorderStroke(1.2.dp, XtreamAmber.copy(alpha = 0.82f)),
        shadowElevation = 14.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Video Surface / Cast Status Preview (tapping expands back to fullscreen player)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(videoHeight)
                    .background(Color.Black)
                    .clickable(onClick = onExpand)
                    .testTag("mini_player_surface")
            ) {
                if (isCasting) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0xFF18181E), Color(0xFF08080A))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CastConnected,
                                contentDescription = "Casting to TV",
                                tint = XtreamAmber,
                                modifier = Modifier.size(30.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Casting to ${castDeviceName ?: "Smart TV"}",
                                color = XtreamGoldLight,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else if (isWebEmbed) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF101014)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.OpenInFull,
                                contentDescription = "Expand Web Player",
                                tint = XtreamAmber,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Tap to Resume Fullscreen",
                                color = XtreamTextSecondary,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                } else {
                    AndroidView(
                        factory = { ctx ->
                            val inflated = try {
                                LayoutInflater.from(ctx).inflate(R.layout.xtream_texture_player_view, null) as? PlayerView
                            } catch (_: Throwable) {
                                null
                            }
                            (inflated ?: PlayerView(ctx)).apply {
                                player = playbackManager.exoPlayer
                                useController = false
                                scaleX = 1f
                                scaleY = 1f
                                isClickable = false
                                isFocusable = false
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        update = { pv ->
                            if (pv.player !== playbackManager.exoPlayer) {
                                pv.player = playbackManager.exoPlayer
                            }
                            if (pv.scaleX != 1f || pv.scaleY != 1f) {
                                pv.scaleX = 1f
                                pv.scaleY = 1f
                            }
                        },
                        onRelease = { pv ->
                            try {
                                pv.player = null
                            } catch (_: Throwable) {}
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Subtle bottom gradient inside preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color(0xCC0A0A0E))
                            )
                        )
                )

                if (isLiveChannel) {
                    Surface(
                        color = XtreamLiveGold,
                        shape = RoundedCornerShape(5.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(XtreamBlack)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "LIVE",
                                color = XtreamBlack,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }

            // VOD progress bar
            if (!isLiveChannel && duration > 0L) {
                val fraction = (currentPos.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .background(Color(0xFF282319))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(2.5.dp)
                            .background(XtreamAmber)
                    )
                }
            }

            // Control Strip (each icon button has 48.dp minimum touch target)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(Color(0xFF101014))
                    .padding(start = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onExpand)
                ) {
                    Text(
                        text = media.title,
                        color = XtreamTextPrimary,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (episode != null && !isLiveChannel) {
                        Text(
                            text = episode.title,
                            color = XtreamTextSecondary,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (isCasting) {
                        Text(
                            text = castDeviceName ?: "TV Cast",
                            color = XtreamAmber,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { playbackManager.togglePlayPause() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mini_player_play_pause_btn")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause Mini Player" else "Play Mini Player",
                            tint = XtreamAmber,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onExpand,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mini_player_expand_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.OpenInFull,
                            contentDescription = "Expand Player",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mini_player_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Mini Player",
                            tint = XtreamTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
