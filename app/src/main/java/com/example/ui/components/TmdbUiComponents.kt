package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.data.remote.TmdbCastRepository
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamBorder
import com.example.ui.theme.XtreamSurfaceCard
import com.example.ui.theme.XtreamTextMuted
import com.example.ui.theme.XtreamTextPrimary
import com.example.ui.theme.XtreamTextSecondary

@Composable
fun rememberDarkShimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "tmdb_shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "tmdb_shimmer_offset"
    )
    return Brush.linearGradient(
        colors = listOf(
            Color(0xFF101014),
            Color(0xFF221E14),
            Color(0xFF101014)
        ),
        start = Offset(translateAnim - 300f, 0f),
        end = Offset(translateAnim, 300f)
    )
}

@Composable
fun TmdbPosterGridCard(
    movie: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, XtreamBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("tmdb_movie_card_${movie.id}"),
        color = XtreamSurfaceCard,
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.68f)
                    .background(Color(0xFF101014))
            ) {
                if (movie.posterUrl.isNotBlank()) {
                    val posterRequest = rememberPosterImageRequest(
                        data = movie.posterUrl,
                        widthPx = 400,
                        heightPx = 600
                    )
                    AsyncImage(
                        model = posterRequest,
                        contentDescription = movie.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Movie,
                            contentDescription = movie.title,
                            tint = XtreamAmber.copy(alpha = 0.65f),
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }

                // Subtle bottom dark scrim for readability
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color(0xCC07080C))
                            )
                        )
                )

                // TMDb Rating pill
                Surface(
                    color = Color(0xD907080C),
                    shape = CircleShape,
                    border = BorderStroke(0.8.dp, XtreamAmber.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = XtreamAmber,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = String.format("%.1f", movie.rating),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = movie.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = XtreamTextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = listOfNotNull(
                        movie.year.takeIf { it.isNotBlank() },
                        movie.genres.firstOrNull()?.takeIf { it.isNotBlank() }
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = XtreamTextMuted,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun TmdbHomeGridSkeleton(
    modifier: Modifier = Modifier
) {
    val shimmer = rememberDarkShimmerBrush()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("home_tmdb_loading_skeleton"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                repeat(2) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp)),
                        color = XtreamSurfaceCard,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, XtreamBorder)
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.68f)
                                    .background(shimmer)
                            )
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.8f)
                                        .height(12.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(shimmer)
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.45f)
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(shimmer)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TmdbDetailLoadingSkeleton(
    modifier: Modifier = Modifier
) {
    val shimmer = rememberDarkShimmerBrush()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("detail_loading_skeleton"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.5f)
                .height(14.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(shimmer)
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(shimmer)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(shimmer)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(shimmer)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            repeat(3) {
                Surface(
                    modifier = Modifier
                        .width(104.dp)
                        .height(122.dp),
                    color = XtreamSurfaceCard,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, XtreamBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(shimmer)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.8f)
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(shimmer)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TmdbErrorBannerCard(
    title: String,
    message: String,
    onRetry: () -> Unit,
    cardTag: String,
    retryTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag(cardTag),
        color = Color(0xFF1B1419),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFF5252).copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudOff,
                        contentDescription = null,
                        tint = Color(0xFFFF8A80),
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = XtreamTextPrimary,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = message,
                        color = XtreamTextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = XtreamAmber,
                    contentColor = Color.Black
                ),
                shape = CircleShape,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(retryTag)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Retry",
                    tint = Color.Black,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Retry",
                    fontWeight = FontWeight.Bold,
                    color = Color.Black,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
fun TmdbMovieDetailBannerCard(
    movie: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Surface(
        modifier = modifier
            .width(326.dp)
            .height(214.dp)
            .clip(RoundedCornerShape(20.dp))
            .border(1.2.dp, XtreamAmber.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("tmdb_detail_banner_${movie.id}"),
        color = XtreamSurfaceCard,
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 10.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Atmospheric Backdrop Layer
            val bannerBackdropReq = rememberPosterImageRequest(
                data = movie.backdropUrl.ifBlank { movie.posterUrl.ifBlank { R.drawable.hero_banner_cinematic } },
                widthPx = 800,
                heightPx = 450
            )
            AsyncImage(
                model = bannerBackdropReq,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to Color(0xD907080C),
                            0.42f to Color(0xE807080C),
                            1.0f to Color(0xF50B0D14)
                        )
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Full-Character Poster Showcase (Fit framing so character faces/bodies are never cropped)
                Surface(
                    modifier = Modifier
                        .width(120.dp)
                        .height(186.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF08080A),
                    border = BorderStroke(1.dp, XtreamAmber.copy(alpha = 0.6f))
                ) {
                    val showcasePoster = movie.posterUrl.ifBlank { movie.backdropUrl }
                    if (showcasePoster.isNotBlank()) {
                        val showcaseReq = rememberPosterImageRequest(
                            data = showcasePoster,
                            widthPx = 400,
                            heightPx = 600
                        )
                        AsyncImage(
                            model = showcaseReq,
                            contentDescription = movie.title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Movie,
                                contentDescription = movie.title,
                                tint = XtreamAmber.copy(alpha = 0.65f),
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = XtreamAmber.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(0.7.dp, XtreamAmber.copy(alpha = 0.65f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = null,
                                        tint = XtreamAmber,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = String.format("%.1f", movie.rating),
                                        color = XtreamAmber,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                            Text(
                                text = movie.releaseDate.ifBlank { movie.year },
                                color = XtreamTextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }

                        Spacer(modifier = Modifier.height(5.dp))

                        Text(
                            text = movie.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = XtreamTextPrimary,
                            fontWeight = FontWeight.Black,
                            fontSize = 15.5.sp,
                            lineHeight = 19.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        val metaLine = listOfNotNull(
                            movie.duration.takeIf { it.isNotBlank() && !it.contains("TMDb", ignoreCase = true) },
                            movie.genres.take(2).joinToString(" • ").takeIf { it.isNotBlank() },
                            movie.language.takeIf { it.isNotBlank() }
                        ).joinToString(" • ")

                        if (metaLine.isNotBlank()) {
                            Text(
                                text = metaLine,
                                color = XtreamAmber,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(5.dp))
                        }

                        Text(
                            text = movie.synopsis.ifBlank { "Tap to explore full cast, overview & trailers." },
                            style = MaterialTheme.typography.bodySmall,
                            color = XtreamTextSecondary,
                            fontSize = 11.5.sp,
                            lineHeight = 15.5.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val castCount = movie.castMembers.size
                        val trailerCount = movie.relatedVideos.size
                        Surface(
                            color = Color(0xFF18181E),
                            shape = CircleShape,
                            border = BorderStroke(0.7.dp, XtreamBorder)
                        ) {
                            Text(
                                text = if (castCount > 0) "$castCount Cast" else "Full Details",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (trailerCount > 0) {
                            Surface(
                                color = XtreamAmber.copy(alpha = 0.16f),
                                shape = CircleShape,
                                border = BorderStroke(0.7.dp, XtreamAmber.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = "$trailerCount ${if (trailerCount == 1) "Trailer" else "Trailers"}",
                                    color = XtreamAmber,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Reusable Horizontal Scrollable Row Component for TMDb & Curated Home Feeds
 * ('Trending Today', 'Popular Movies', 'Top Rated Short Dramas', 'Upcoming Movies')
 * Filters out all anime content and renders top-anchored upper-body poster framing.
 */
@Composable
fun TmdbHorizontalFeedRow(
    title: String,
    items: List<MediaItem>,
    onItemClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    sectionKey: String = title,
    isLoading: Boolean = false,
    showVerifiedVBadge: Boolean = false,
    onSeeAllClick: (() -> Unit)? = null,
    onDownloadClick: ((MediaItem) -> Unit)? = null
) {
    val cleanItems = items
        .filterNot { TmdbCastRepository.isAnimeItem(it) }
        .distinctBy { "${it.mediaKind}_${it.tmdbId ?: it.id.hashCode()}" }

    if (cleanItems.isEmpty() && !isLoading) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 18.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = XtreamTextPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (showVerifiedVBadge) {
                    VerifiedVBadge(
                        size = 18.dp,
                        showLabel = false,
                        modifier = Modifier.testTag("section_v_badge_$sectionKey")
                    )
                }
            }

            if (onSeeAllClick != null) {
                Text(
                    text = "See All",
                    style = MaterialTheme.typography.labelSmall,
                    color = XtreamAmber,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { onSeeAllClick() }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
        }

        if (cleanItems.isEmpty() && isLoading) {
            val shimmer = rememberDarkShimmerBrush()
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(4) {
                    Surface(
                        modifier = Modifier
                            .width(142.dp)
                            .height(236.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = XtreamSurfaceCard,
                        border = BorderStroke(0.8.dp, XtreamBorder)
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                                    .background(shimmer)
                            )
                            Box(
                                modifier = Modifier
                                    .padding(10.dp)
                                    .fillMaxWidth(0.75f)
                                    .height(12.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(shimmer)
                            )
                        }
                    }
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.testTag("tmdb_horizontal_row_$sectionKey")
            ) {
                itemsIndexed(
                    items = cleanItems,
                    key = { idx, item -> "tmdb_hrow_${sectionKey}_${item.id}_$idx" }
                ) { _, item ->
                    MediaCard(
                        item = item,
                        onClick = { onItemClick(item) },
                        cardWidth = 142.dp,
                        onDownloadClick = if (onDownloadClick != null && !item.isLive && item.type != MediaType.LIVE_TV) {
                            { onDownloadClick(item) }
                        } else null
                    )
                }
            }
        }
    }
}
