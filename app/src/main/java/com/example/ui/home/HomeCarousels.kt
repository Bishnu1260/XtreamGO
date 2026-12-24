package com.example.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.DownloadStatus
import com.example.data.model.FastDownloadItem
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.data.remote.TmdbCastRepository
import com.example.ui.components.VerifiedVBadge
import com.example.ui.components.rememberPosterImageRequest
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamBlack
import com.example.ui.theme.XtreamBorder
import com.example.ui.theme.XtreamGoldLight
import com.example.ui.theme.XtreamSurfaceCard
import com.example.ui.theme.XtreamSurfaceElevated
import com.example.ui.theme.XtreamTextMuted
import com.example.ui.theme.XtreamTextPrimary
import com.example.ui.theme.XtreamTextSecondary

data class HomeViewAllPayload(
    val title: String,
    val items: List<MediaItem>,
    val isLandscape: Boolean = false
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomePosterCarouselSection(
    title: String,
    sectionKey: String,
    items: List<MediaItem>,
    onItemClick: (MediaItem) -> Unit,
    onViewAllClick: () -> Unit,
    viewAllTag: String,
    modifier: Modifier = Modifier,
    cardWidth: Dp = 136.dp,
    downloadsByMediaId: Map<String, List<FastDownloadItem>> = emptyMap()
) {
    val cleanItems = remember(items) {
        items
            .filterNot { TmdbCastRepository.isAnimeItem(it) }
            .distinctBy { "${it.mediaKind}_${it.tmdbId ?: it.id.hashCode()}" }
    }
    if (cleanItems.isEmpty()) return

    val listState = rememberLazyListState()
    val snapFling = rememberSnapFlingBehavior(lazyListState = listState)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 18.dp)
    ) {
        HomeSectionHeaderRow(
            title = title,
            onViewAllClick = onViewAllClick,
            viewAllTag = viewAllTag
        )

        LazyRow(
            state = listState,
            flingBehavior = snapFling,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("horizontal_row_$sectionKey")
        ) {
            itemsIndexed(
                items = cleanItems,
                key = { idx, item -> "poster_${sectionKey}_${item.id}_$idx" }
            ) { _, item ->
                HomeVerticalPosterCard(
                    item = item,
                    sectionKey = sectionKey,
                    cardWidth = cardWidth,
                    itemDownloads = downloadsByMediaId[item.id].orEmpty(),
                    onClick = { onItemClick(item) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeUpcomingLandscapeCarouselSection(
    title: String,
    sectionKey: String,
    items: List<MediaItem>,
    onItemClick: (MediaItem) -> Unit,
    onViewAllClick: () -> Unit,
    viewAllTag: String,
    modifier: Modifier = Modifier,
    cardWidth: Dp = 256.dp
) {
    val cleanItems = remember(items) {
        items
            .filterNot { TmdbCastRepository.isAnimeItem(it) }
            .distinctBy { "${it.mediaKind}_${it.tmdbId ?: it.id.hashCode()}" }
    }
    if (cleanItems.isEmpty()) return

    val listState = rememberLazyListState()
    val snapFling = rememberSnapFlingBehavior(lazyListState = listState)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 18.dp)
    ) {
        HomeSectionHeaderRow(
            title = title,
            onViewAllClick = onViewAllClick,
            viewAllTag = viewAllTag
        )

        LazyRow(
            state = listState,
            flingBehavior = snapFling,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("horizontal_row_$sectionKey")
        ) {
            itemsIndexed(
                items = cleanItems,
                key = { idx, item -> "upcoming_${sectionKey}_${item.id}_$idx" }
            ) { _, item ->
                HomeUpcomingLandscapeCard(
                    item = item,
                    cardWidth = cardWidth,
                    onClick = { onItemClick(item) }
                )
            }
        }
    }
}

@Composable
private fun HomeSectionHeaderRow(
    title: String,
    onViewAllClick: () -> Unit,
    viewAllTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(18.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(XtreamGoldLight, XtreamAmber)
                        )
                    )
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = XtreamTextPrimary,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { onViewAllClick() }
                .padding(horizontal = 8.dp)
                .testTag(viewAllTag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = "View All",
                style = MaterialTheme.typography.labelMedium,
                color = XtreamAmber,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "View All $title",
                tint = XtreamAmber,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun HomeVerticalPosterCard(
    item: MediaItem,
    sectionKey: String,
    cardWidth: Dp,
    itemDownloads: List<FastDownloadItem> = emptyList(),
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()

    val cardScale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.96f
            isHovered -> 1.03f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 140),
        label = "poster_card_scale"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isPressed || isHovered -> XtreamAmber.copy(alpha = 0.85f)
            else -> XtreamBorder
        },
        animationSpec = tween(durationMillis = 140),
        label = "poster_card_border"
    )

    Column(
        modifier = Modifier
            .width(cardWidth)
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick
            )
            .testTag("home_poster_card_${sectionKey}_${item.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(XtreamSurfaceElevated, XtreamSurfaceCard)
                    )
                )
                .border(0.9.dp, borderColor, RoundedCornerShape(14.dp))
        ) {
            val posterData = item.posterUrl.ifBlank { item.backdropUrl }
            if (posterData.isNotBlank()) {
                val posterRequest = rememberPosterImageRequest(
                    data = posterData,
                    widthPx = 400,
                    heightPx = 600
                )
                AsyncImage(
                    model = posterRequest,
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    error = painterResource(R.drawable.hero_banner_cinematic),
                    fallback = painterResource(R.drawable.hero_banner_cinematic)
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Movie,
                        contentDescription = item.title,
                        tint = XtreamAmber.copy(alpha = 0.7f),
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            // Subtle bottom gradient scrim for badge readability
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xCC07080C))
                        )
                    )
            )

            // Top-Start Verified V Badge
            VerifiedVBadge(
                size = 15.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
            )

            // Top-End Rating Pill
            Surface(
                color = Color(0xD407080C),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = XtreamAmber,
                        modifier = Modifier.size(10.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = String.format("%.1f", item.rating),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            // Bottom-Start Quality or Parts Tag
            val badgeText = when {
                item.type == MediaType.SHORT_DRAMA && item.episodes.size > 1 -> "${item.episodes.size} Parts"
                item.type == MediaType.SHORT_DRAMA -> "Short Drama"
                else -> "HD"
            }
            Surface(
                color = Color(0xCC0A0A0E),
                shape = RoundedCornerShape(5.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
            ) {
                Text(
                    text = badgeText,
                    color = if (item.type == MediaType.SHORT_DRAMA) XtreamAmber else XtreamTextPrimary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }

            // Bottom-End In-App Offline / Download Progress Badge
            val completedPartsCount = itemDownloads.count { it.status == DownloadStatus.COMPLETED }
            val activePartsCount = itemDownloads.count {
                it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
            }
            if (completedPartsCount > 0 || activePartsCount > 0) {
                val isCompleted = completedPartsCount > 0 && activePartsCount == 0
                val offlineLabel = when {
                    activePartsCount > 0 -> "Saving"
                    item.type == MediaType.SHORT_DRAMA && item.episodes.size > 1 ->
                        "$completedPartsCount/${item.episodes.size} Offline"
                    else -> "Offline"
                }
                Surface(
                    color = if (isCompleted) LiveGreen else XtreamAmber,
                    shape = RoundedCornerShape(5.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .testTag("home_offline_badge_${item.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isCompleted) Icons.Default.CheckCircle else Icons.Default.Download,
                            contentDescription = offlineLabel,
                            tint = Color.Black,
                            modifier = Modifier.size(10.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = offlineLabel,
                            color = Color.Black,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = item.title,
            style = MaterialTheme.typography.labelLarge,
            color = XtreamTextPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        val subtitle = listOfNotNull(
            item.year.takeIf { it.isNotBlank() },
            item.genres.firstOrNull()?.takeIf { it.isNotBlank() }
        ).joinToString(" • ")

        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = XtreamTextMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HomeUpcomingLandscapeCard(
    item: MediaItem,
    cardWidth: Dp,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()

    val cardScale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.97f
            isHovered -> 1.025f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 140),
        label = "upcoming_card_scale"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isPressed || isHovered -> XtreamAmber.copy(alpha = 0.85f)
            else -> XtreamBorder
        },
        animationSpec = tween(durationMillis = 140),
        label = "upcoming_card_border"
    )

    val releaseLabel = item.releaseDate.ifBlank { item.year.ifBlank { "Coming Soon" } }

    Column(
        modifier = Modifier
            .width(cardWidth)
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick
            )
            .testTag("upcoming_card_${item.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(XtreamSurfaceElevated, XtreamSurfaceCard)
                    )
                )
                .border(0.9.dp, borderColor, RoundedCornerShape(16.dp))
        ) {
            val landscapeUrl = item.backdropUrl.ifBlank { item.posterUrl }
            if (landscapeUrl.isNotBlank()) {
                val landscapeRequest = rememberPosterImageRequest(
                    data = landscapeUrl,
                    widthPx = 720,
                    heightPx = 405
                )
                AsyncImage(
                    model = landscapeRequest,
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    error = painterResource(R.drawable.hero_banner_cinematic),
                    fallback = painterResource(R.drawable.hero_banner_cinematic)
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Movie,
                        contentDescription = item.title,
                        tint = XtreamAmber.copy(alpha = 0.7f),
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            // Bottom dark gradient scrim
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.14f),
                            0.55f to Color.Transparent,
                            1.0f to Color(0xE007080C)
                        )
                    )
            )

            // Top-Start PREVIEW badge
            Surface(
                color = XtreamAmber,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color(0xFF0A0A0E),
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = "PREVIEW",
                        color = Color(0xFF0A0A0E),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.5.sp
                    )
                }
            }

            // Bottom-Start Release Date pill
            Surface(
                color = Color(0xD90A0A0E),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(0.7.dp, XtreamAmber.copy(alpha = 0.55f)),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = XtreamGoldLight,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = releaseLabel,
                        color = XtreamGoldLight,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(7.dp))

        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall,
            color = XtreamTextPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        val genreMeta = item.genres.take(2).joinToString(" • ").ifBlank { "Upcoming Release" }
        Text(
            text = "$releaseLabel • $genreMeta",
            style = MaterialTheme.typography.labelSmall,
            color = XtreamTextSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun HomeViewAllModal(
    payload: HomeViewAllPayload,
    onDismiss: () -> Unit,
    onItemClick: (MediaItem) -> Unit,
    downloadsByMediaId: Map<String, List<FastDownloadItem>> = emptyMap()
) {
    BackHandler { onDismiss() }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .background(XtreamBlack)
            .statusBarsPadding()
            .testTag("home_view_all_sheet"),
        color = XtreamBlack
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = payload.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = XtreamTextPrimary,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${payload.items.size} Titles",
                        style = MaterialTheme.typography.labelSmall,
                        color = XtreamAmber,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(XtreamSurfaceCard)
                        .border(0.8.dp, XtreamBorder, CircleShape)
                        .testTag("home_view_all_close")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close View All",
                        tint = Color.White
                    )
                }
            }

            LazyVerticalGrid(
                columns = if (payload.isLandscape) GridCells.Fixed(1) else GridCells.Adaptive(minSize = 148.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(
                    items = payload.items,
                    key = { idx, item -> "viewall_${item.id}_$idx" }
                ) { _, item ->
                    if (payload.isLandscape) {
                        HomeUpcomingLandscapeCard(
                            item = item,
                            cardWidth = 360.dp,
                            onClick = { onItemClick(item) }
                        )
                    } else {
                        HomeVerticalPosterCard(
                            item = item,
                            sectionKey = "view_all",
                            cardWidth = 170.dp,
                            itemDownloads = downloadsByMediaId[item.id].orEmpty(),
                            onClick = { onItemClick(item) }
                        )
                    }
                }
            }
        }
    }
}
