package com.example.ui.detail

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.R
import com.example.util.MediaUrlResolver
import com.example.data.download.DownloadController
import com.example.data.model.CastMember
import com.example.data.model.DownloadStatus
import com.example.data.model.Episode
import com.example.data.model.FastDownloadItem
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.data.model.RelatedVideo
import com.example.ui.MainViewModel
import com.example.ui.Screen
import com.example.ui.TmdbDetailUiState
import com.example.ui.components.ShortDramaDownloadPartsDialog
import com.example.ui.components.TmdbDetailLoadingSkeleton
import com.example.ui.components.TmdbErrorBannerCard
import com.example.ui.components.VerifiedVBadge
import com.example.ui.components.rememberPosterImageRequest
import com.example.ui.theme.DgoDeepBlueGlow
import com.example.ui.theme.DgoElectricBlue
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveRed
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamBlack
import com.example.ui.theme.XtreamBorder
import com.example.ui.theme.XtreamBorderGlass
import com.example.ui.theme.XtreamGoldLight
import com.example.ui.theme.XtreamSurfaceCard
import com.example.ui.theme.XtreamSurfaceVariant
import com.example.ui.theme.XtreamTextMuted
import com.example.ui.theme.XtreamTextPrimary
import com.example.ui.theme.XtreamTextSecondary
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContentDetailScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val item by viewModel.selectedItem.collectAsState()
    val allCatalog by viewModel.mediaRepository.allCatalogFlow.collectAsState()
    val adminAddedIds by viewModel.mediaRepository.adminAddedIdsFlow.collectAsState()
    val isOnline by viewModel.isDeviceOnline.collectAsState()
    val detailTmdbState by viewModel.detailTmdbUiState.collectAsState()
    val relatedContent by viewModel.detailRelatedContent.collectAsState()
    val isRelatedLoading by viewModel.isDetailRelatedLoading.collectAsState()
    val baseItem = item ?: return
    val media = allCatalog.find { it.id == baseItem.id } ?: baseItem
    val isAdminManaged = adminAddedIds.contains(media.id) || media.id.startsWith("admin_")
    val isTmdbHiddenOffline = !isOnline && !media.isLive && !isAdminManaged &&
        (media.id.startsWith("tmdb_") || media.tmdbId != null)
    val visibleRelatedContent = remember(relatedContent, adminAddedIds) {
        relatedContent.filter { item ->
            !item.isLive &&
                item.type != MediaType.LIVE_TV &&
                (adminAddedIds.contains(item.id) || item.id.startsWith("admin_"))
        }
    }

    val roomWatchlist by viewModel.watchlist.collectAsState()
    val fastDownloads by viewModel.fastDownloads.collectAsState()
    val storageWarning by viewModel.downloadStorageWarning.collectAsState()
    val sortedEpisodes = remember(media.episodes) {
        media.episodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
    }
    val isMultiPartShortDrama = media.type == MediaType.SHORT_DRAMA && sortedEpisodes.isNotEmpty()
    val seriesDownloads = remember(fastDownloads, media.id) {
        fastDownloads.filter { it.mediaId == media.id }
    }
    val activeDownload = if (isMultiPartShortDrama) {
        seriesDownloads.firstOrNull {
            it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
        } ?: seriesDownloads.firstOrNull { it.status == DownloadStatus.PAUSED }
            ?: seriesDownloads.firstOrNull { it.status == DownloadStatus.FAILED }
            ?: seriesDownloads.firstOrNull { it.status == DownloadStatus.COMPLETED }
            ?: seriesDownloads.firstOrNull()
    } else {
        seriesDownloads.firstOrNull()
    }
    val isFav = roomWatchlist.any { it.id == media.id } || viewModel.isFavorite(media.id)
    var activeTrailer by remember(media.id) { mutableStateOf<RelatedVideo?>(null) }
    var showDownloadPartsDialog by remember(media.id) { mutableStateOf(false) }

    BackHandler(enabled = activeTrailer != null) {
        activeTrailer = null
    }

    fun playTrailerInApp(video: RelatedVideo) {
        val watchUrl = video.watchUrl.trim()
        val lower = watchUrl.lowercase()
        val isDirectStream = lower.endsWith(".mp4") ||
            lower.endsWith(".m3u8") ||
            lower.endsWith(".mpd") ||
            lower.startsWith("content://") ||
            lower.startsWith("file://")
        if (isDirectStream && watchUrl.isNotBlank()) {
            activeTrailer = null
            viewModel.openPlayer(
                media.copy(
                    title = "${media.title} • ${video.name}",
                    videoUrl = watchUrl,
                    episodes = emptyList()
                )
            )
        } else {
            activeTrailer = video
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF18181E), XtreamBlack, XtreamBlack)
                )
            )
            .statusBarsPadding()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("detail_lazy_column"),
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
            // Black & Golden Detail Header Card with Movie / Short Drama Poster
            item(key = "detail_hero_banner_item") {
                val displayReleaseDate = media.releaseDate.ifBlank { media.year }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("detail_header_card"),
                    color = Color(0xFF0E0E13),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.2.dp, XtreamAmber.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0xFF1A1710), Color(0xFF0B0B0E))
                                )
                            )
                            .padding(14.dp)
                    ) {
                        // Top Bar Back & Share Actions
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { viewModel.navigateBack() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(Color.Black.copy(alpha = 0.62f), CircleShape)
                                    .border(0.8.dp, XtreamBorder, CircleShape)
                                    .testTag("detail_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color.White
                                )
                            }

                            IconButton(
                                onClick = {
                                    val shareUrl = media.videoUrl.takeIf { it.startsWith("http") }
                                    val shareText = buildString {
                                        append("Watch ${media.title} on XtreamGO")
                                        if (!shareUrl.isNullOrBlank()) {
                                            append("\n")
                                            append(shareUrl)
                                        }
                                    }
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, media.title)
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                    }
                                    try {
                                        viewModel.suppressNextBackgroundLockOnce()
                                        context.startActivity(Intent.createChooser(sendIntent, "Share ${media.title}"))
                                    } catch (_: Throwable) {}
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(Color.Black.copy(alpha = 0.62f), CircleShape)
                                    .border(0.8.dp, XtreamBorder, CircleShape)
                                    .testTag("detail_share_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "Share",
                                    tint = Color.White
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        if (media.isLive) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                com.example.ui.components.LiveChannelLogoBadge(
                                    channel = media,
                                    modifier = Modifier.size(64.dp),
                                    onLogoLoadFailed = { failedId ->
                                        viewModel.mediaRepository.markChannelLogoFailed(failedId)
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Surface(
                                        color = XtreamAmber,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(XtreamBlack)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (media.channelNumber.isNotBlank()) "LIVE • CH ${media.channelNumber}" else "LIVE BROADCAST",
                                                color = XtreamBlack,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Black,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = media.title,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = XtreamTextPrimary,
                                        fontWeight = FontWeight.Black,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else {
                            val posterCandidate = media.cleanPosterUrl.ifBlank {
                                media.posterUrl.ifBlank { media.backdropUrl }
                            }
                            val resolvedPoster = remember(posterCandidate) {
                                MediaUrlResolver.resolveDirectImageUrl(posterCandidate)
                            }
                            val posterReq = rememberPosterImageRequest(
                                data = resolvedPoster.ifBlank { R.drawable.hero_banner_cinematic },
                                widthPx = 900,
                                heightPx = 1260
                            )

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                // Full-size Hero Banner Poster (1:1.4 aspect ratio)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f / 1.4f)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(XtreamSurfaceCard)
                                        .border(1.2.dp, XtreamAmber.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                                ) {
                                    AsyncImage(
                                        model = posterReq,
                                        contentDescription = "${media.title} Poster",
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .testTag("detail_poster_image"),
                                        contentScale = ContentScale.Crop,
                                        alignment = Alignment.TopCenter,
                                        placeholder = painterResource(R.drawable.hero_banner_cinematic),
                                        error = painterResource(R.drawable.hero_banner_cinematic),
                                        fallback = painterResource(R.drawable.hero_banner_cinematic)
                                    )

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(100.dp)
                                            .align(Alignment.BottomCenter)
                                            .background(
                                                Brush.verticalGradient(
                                                    0.0f to Color.Transparent,
                                                    1.0f to Color(0xFF0E0E13).copy(alpha = 0.65f)
                                                )
                                            )
                                    )

                                    VerifiedVBadge(
                                        size = 20.dp,
                                        showLabel = true,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(12.dp)
                                            .testTag("detail_v_badge")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Movie / Short Drama Details below the full-size poster
            if (!media.isLive) {
                item(key = "detail_vod_meta_below_poster") {
                    val displayReleaseDate = media.releaseDate.ifBlank { media.year }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .testTag("detail_vod_meta_section")
                    ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(bottom = 6.dp)
                                    ) {
                                        if (media.provider.isNotBlank()) {
                                            com.example.ui.components.OttBrandMicroBadge(provider = media.provider)
                                        }
                                        Text(
                                            text = when {
                                                media.type == MediaType.SHORT_DRAMA -> "SHORT DRAMA"
                                                media.mediaKind.equals("tv", ignoreCase = true) -> "WEB SERIES"
                                                else -> "MOVIE"
                                            },
                                            color = XtreamGoldLight,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.9.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Text(
                                        text = media.title,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 24.sp,
                                        lineHeight = 29.sp,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.horizontalScroll(rememberScrollState())
                                    ) {
                                        Surface(
                                            color = XtreamAmber.copy(alpha = 0.22f),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(0.8.dp, XtreamAmber.copy(alpha = 0.7f))
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Star,
                                                    contentDescription = "Rating",
                                                    tint = XtreamAmber,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text(
                                                    text = String.format("%.1f", media.rating),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = XtreamAmber,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                            }
                                        }

                                        if (displayReleaseDate.isNotBlank()) {
                                            Text(
                                                text = displayReleaseDate,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.White,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.testTag("detail_release_date")
                                            )
                                        }

                                        if (media.duration.isNotBlank()) {
                                            Text(text = "•", color = XtreamTextMuted)
                                            Text(
                                                text = media.duration,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.White,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.testTag("detail_runtime")
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (media.type == MediaType.SHORT_DRAMA && media.episodes.isNotEmpty()) {
                                            Surface(
                                                color = XtreamAmber.copy(alpha = 0.18f),
                                                shape = RoundedCornerShape(4.dp),
                                                border = BorderStroke(0.7.dp, XtreamAmber.copy(alpha = 0.65f))
                                            ) {
                                                Text(
                                                    text = "${media.episodes.size} ${if (media.episodes.size == 1) "Part" else "Parts"}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = XtreamAmber,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    fontSize = 10.sp
                                                )
                                            }
                                        }

                                        Surface(
                                            color = Color(0xCC161822),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = "4K UHD",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = XtreamGoldLight,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                fontSize = 10.sp
                                            )
                                        }

                                        Surface(
                                            color = Color(0xCC161822),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = media.language.ifBlank { "English" },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = XtreamTextSecondary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                }
                    }
                }
            }

            // Genres, Overview, Primary Watch CTA & Actions
            item(key = "detail_header_actions") {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Spacer(modifier = Modifier.height(10.dp))

                    // Genres row
                    if (media.genres.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .testTag("detail_genres_row"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            media.genres.forEach { genre ->
                                Surface(
                                    color = XtreamSurfaceCard,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, XtreamBorder)
                                ) {
                                    Text(
                                        text = genre,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = XtreamTextSecondary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    // Dynamic TMDb Error State (with Retry) — hidden when offline
                    if (isOnline && detailTmdbState is TmdbDetailUiState.Error) {
                        val err = detailTmdbState as TmdbDetailUiState.Error
                        TmdbErrorBannerCard(
                            title = "Could Not Refresh Movie Details",
                            message = err.message,
                            onRetry = { viewModel.retryDetailTmdbFetch() },
                            cardTag = "detail_error_card",
                            retryTag = "detail_retry_button"
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    // Movie Description / Overview + Complete Metadata
                    val detailReleaseLabel = media.releaseDate.ifBlank { media.year }.ifBlank { "TBA" }
                    val detailDurationLabel = media.duration.ifBlank { "Feature Film" }
                    val detailDirectorLabel = media.director.ifBlank { "Not Listed" }
                    val detailProducersLabel = media.producers
                        .filter { it.isNotBlank() }
                        .joinToString(", ")
                        .ifBlank { "Not Listed" }
                    val detailLanguageLabel = media.language.ifBlank { "English" }

                    if (isOnline && detailTmdbState is TmdbDetailUiState.Loading) {
                        TmdbDetailLoadingSkeleton()
                    } else if (isTmdbHiddenOffline) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_offline_tmdb_removed"),
                            color = XtreamSurfaceCard,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, XtreamBorder)
                        ) {
                            Text(
                                text = "You are offline. Online TMDb movie details are hidden until you reconnect.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = XtreamTextSecondary,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        if (!media.isLive) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("detail_metadata_card"),
                                color = XtreamSurfaceCard,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, XtreamBorder)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Content Details",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = XtreamAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                    DetailMetadataRow("Title", media.title, valueTag = "detail_meta_title")
                                    DetailMetadataRow("Release Date", detailReleaseLabel, valueTag = "detail_meta_release_date")
                                    DetailMetadataRow("Duration", detailDurationLabel, valueTag = "detail_meta_duration")
                                    DetailMetadataRow("Director", detailDirectorLabel, valueTag = "detail_director")
                                    DetailMetadataRow("Producers", detailProducersLabel, valueTag = "detail_producers")
                                    DetailMetadataRow("Language", detailLanguageLabel, valueTag = "detail_language")
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }

                        Text(
                            text = if (media.isLive) "Channel Description & Broadcast Overview" else "Description",
                            style = MaterialTheme.typography.titleMedium,
                            color = XtreamTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        if (media.synopsis.isNotBlank()) {
                            Text(
                                text = media.synopsis,
                                style = MaterialTheme.typography.bodyMedium,
                                color = XtreamTextSecondary,
                                lineHeight = 22.sp,
                                modifier = Modifier.testTag("detail_overview_text")
                            )
                        } else {
                            Text(
                                text = if (media.isLive) {
                                    "24/7 Live Television Broadcast on XtreamGO."
                                } else {
                                    "Overview is unavailable for this title."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = XtreamTextMuted,
                                lineHeight = 22.sp,
                                modifier = Modifier.testTag("detail_overview_fallback")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Crisp high-contrast Watch Now CTA — always plays inside XtreamGO's built-in player
                    Button(
                        onClick = { viewModel.openPlayer(media) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("detail_watch_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF07080C)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color(0xFF07080C),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (media.isLive) "Watch Live Broadcast" else "Watch Now",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF07080C)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Secondary Action Buttons: Watchlist & Download
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.toggleFavorite(media) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("detail_watchlist_button"),
                            shape = RoundedCornerShape(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (isFav) XtreamAmber else XtreamBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isFav) XtreamAmber.copy(alpha = 0.15f) else Color.Transparent,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(
                                imageVector = if (isFav) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = null,
                                tint = if (isFav) XtreamAmber else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isFav) "In Watchlist" else "+ Watchlist",
                                fontWeight = FontWeight.SemiBold,
                                color = if (isFav) XtreamAmber else Color.White
                            )
                        }

                        if (!media.isLive && !media.supportsOfflineDownload) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF1F1F26),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF3F3F46)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("detail_streaming_only_badge")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "Streaming only",
                                        color = Color(0xFFE4E4E7),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else if (!media.isLive && media.supportsOfflineDownload) {
                            val completedPartsCount = seriesDownloads.count { it.status == DownloadStatus.COMPLETED }
                            val totalPartsCount = sortedEpisodes.size
                            val isSeriesAllCompleted = isMultiPartShortDrama &&
                                totalPartsCount > 0 &&
                                completedPartsCount >= totalPartsCount
                            val isDownloaded = if (isMultiPartShortDrama) {
                                isSeriesAllCompleted
                            } else {
                                activeDownload?.status == DownloadStatus.COMPLETED
                            }
                            val isDownloading = if (isMultiPartShortDrama) {
                                seriesDownloads.any {
                                    it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
                                }
                            } else {
                                activeDownload?.status == DownloadStatus.DOWNLOADING ||
                                    activeDownload?.status == DownloadStatus.QUEUED
                            }
                            val isPaused = if (isMultiPartShortDrama) {
                                !isDownloading && seriesDownloads.any { it.status == DownloadStatus.PAUSED }
                            } else {
                                activeDownload?.status == DownloadStatus.PAUSED
                            }
                            val isFailed = if (isMultiPartShortDrama) {
                                !isDownloading && !isPaused && seriesDownloads.any { it.status == DownloadStatus.FAILED }
                            } else {
                                activeDownload?.status == DownloadStatus.FAILED
                            }

                            var tapPulse by remember { mutableStateOf(false) }
                            LaunchedEffect(tapPulse) {
                                if (tapPulse) {
                                    delay(160)
                                    tapPulse = false
                                }
                            }
                            val buttonScale by animateFloatAsState(
                                targetValue = if (tapPulse) 0.93f else 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "download_button_scale"
                            )
                            val targetProgress = ((activeDownload?.progressPercent ?: 0).coerceIn(0, 100)) / 100f
                            val animatedProgress by animateFloatAsState(
                                targetValue = when {
                                    isDownloaded -> 1f
                                    isDownloading -> targetProgress.coerceAtLeast(0.08f)
                                    isPaused -> targetProgress
                                    else -> 0f
                                },
                                animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing),
                                label = "detail_download_progress"
                            )
                            val borderColor by animateColorAsState(
                                targetValue = when {
                                    isDownloaded || (isMultiPartShortDrama && completedPartsCount > 0 && !isDownloading) -> LiveGreen
                                    isDownloading || isPaused -> XtreamAmber
                                    else -> XtreamBorder
                                },
                                animationSpec = tween(250),
                                label = "detail_download_border"
                            )

                            val infiniteTransition = rememberInfiniteTransition(label = "detail_download_loop")
                            val arrowDropOffset by infiniteTransition.animateFloat(
                                initialValue = -5f,
                                targetValue = 5f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(durationMillis = 680, easing = FastOutSlowInEasing),
                                    repeatMode = RepeatMode.Restart
                                ),
                                label = "download_arrow_drop"
                            )
                            val sweepRotation by infiniteTransition.animateFloat(
                                initialValue = 0f,
                                targetValue = 360f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(durationMillis = 1050, easing = LinearEasing),
                                    repeatMode = RepeatMode.Restart
                                ),
                                label = "download_ring_spin"
                            )
                            val shimmerFraction by infiniteTransition.animateFloat(
                                initialValue = -0.35f,
                                targetValue = 1.35f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(durationMillis = 1250, easing = LinearEasing),
                                    repeatMode = RepeatMode.Restart
                                ),
                                label = "download_shimmer"
                            )

                            Surface(
                                onClick = {
                                    tapPulse = true
                                    val existing = activeDownload
                                    when {
                                        isMultiPartShortDrama -> showDownloadPartsDialog = true
                                        existing != null && isDownloaded -> viewModel.playDownloadedItem(existing)
                                        existing != null && isPaused -> viewModel.resumeDownload(existing.id)
                                        isDownloading -> viewModel.navigateTo(Screen.DOWNLOADS)
                                        else -> viewModel.startDownload(media)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .graphicsLayer {
                                        scaleX = buttonScale
                                        scaleY = buttonScale
                                    }
                                    .testTag("detail_download_button"),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, borderColor),
                                color = if (isDownloaded || (isMultiPartShortDrama && completedPartsCount > 0 && !isDownloading)) {
                                    LiveGreen.copy(alpha = 0.14f)
                                } else {
                                    Color.Transparent
                                }
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    // Live animated fill bar inside button during download
                                    if (isDownloading || isPaused) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth(animatedProgress)
                                                .background(
                                                    Brush.horizontalGradient(
                                                        colors = listOf(
                                                            XtreamAmber.copy(alpha = 0.18f),
                                                            XtreamAmber.copy(alpha = 0.32f)
                                                        )
                                                    )
                                                )
                                        )
                                        if (isDownloading) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Brush.horizontalGradient(
                                                            0.0f to Color.Transparent,
                                                            (shimmerFraction - 0.18f).coerceIn(0f, 1f) to Color.Transparent,
                                                            shimmerFraction.coerceIn(0f, 1f) to XtreamAmber.copy(alpha = 0.18f),
                                                            (shimmerFraction + 0.18f).coerceIn(0f, 1f) to Color.Transparent,
                                                            1.0f to Color.Transparent
                                                        )
                                                    )
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 10.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        when {
                                            isDownloading -> {
                                                Box(
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clip(CircleShape)
                                                        .testTag("detail_download_animation"),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    val ringProgress = ((activeDownload?.progressPercent ?: 0) / 100f)
                                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                                        val stroke = 2.dp.toPx()
                                                        drawCircle(
                                                            color = XtreamAmber.copy(alpha = 0.25f),
                                                            style = Stroke(width = stroke)
                                                        )
                                                        if (ringProgress > 0f) {
                                                            drawArc(
                                                                color = XtreamAmber,
                                                                startAngle = -90f,
                                                                sweepAngle = 360f * ringProgress,
                                                                useCenter = false,
                                                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                                                            )
                                                        } else {
                                                            drawArc(
                                                                color = XtreamAmber,
                                                                startAngle = sweepRotation,
                                                                sweepAngle = 110f,
                                                                useCenter = false,
                                                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                                                            )
                                                        }
                                                    }
                                                    Icon(
                                                        imageVector = Icons.Default.ArrowDownward,
                                                        contentDescription = "Downloading",
                                                        tint = XtreamAmber,
                                                        modifier = Modifier
                                                            .size(12.dp)
                                                            .offset { IntOffset(0, arrowDropOffset.roundToInt()) }
                                                    )
                                                }
                                            }
                                            isDownloaded || (isMultiPartShortDrama && completedPartsCount > 0) -> {
                                                Icon(
                                                    imageVector = Icons.Default.CheckCircle,
                                                    contentDescription = null,
                                                    tint = LiveGreen,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            isFailed -> {
                                                Icon(
                                                    imageVector = Icons.Default.Refresh,
                                                    contentDescription = null,
                                                    tint = XtreamAmber,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            else -> {
                                                Icon(
                                                    imageVector = Icons.Default.Download,
                                                    contentDescription = null,
                                                    tint = if (isPaused) XtreamAmber else Color.White,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.width(6.dp))

                                        AnimatedContent(
                                            targetState = when {
                                                isDownloaded -> "Play Offline"
                                                isMultiPartShortDrama && isDownloading -> {
                                                    val pct = activeDownload?.progressPercent ?: 0
                                                    if (pct > 0) "Saving $completedPartsCount/$totalPartsCount ($pct%)" else "Saving $completedPartsCount/$totalPartsCount"
                                                }
                                                isMultiPartShortDrama && completedPartsCount > 0 -> "$completedPartsCount/$totalPartsCount Saved"
                                                isMultiPartShortDrama && isPaused -> "Resume Parts"
                                                isMultiPartShortDrama && isFailed -> "Retry Parts"
                                                isDownloading -> {
                                                    val pct = activeDownload?.progressPercent ?: 0
                                                    if (pct > 0) "Downloading $pct%" else "Downloading"
                                                }
                                                isPaused -> "Resume ${activeDownload?.progressPercent ?: 0}%"
                                                isFailed -> "Retry"
                                                else -> "Download"
                                            },
                                            modifier = Modifier.weight(1f, fill = false),
                                            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
                                            label = "download_label_transition"
                                        ) { labelText ->
                                            Text(
                                                text = labelText,
                                                fontWeight = FontWeight.Bold,
                                                color = when {
                                                    isDownloaded || (isMultiPartShortDrama && completedPartsCount > 0 && !isDownloading) -> LiveGreen
                                                    isDownloading || isPaused || isFailed -> XtreamAmber
                                                    else -> Color.White
                                                },
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!storageWarning.isNullOrBlank()) {
                item(key = "detail_storage_warning_item") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("detail_storage_warning"),
                        color = Color(0xFF2B1B0D),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, XtreamAmber.copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = "Low device storage",
                                tint = XtreamAmber,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = storageWarning.orEmpty(),
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { viewModel.dismissDownloadStorageWarning() },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Dismiss storage warning",
                                    tint = XtreamTextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Animated live download status banner shown while downloading or paused
            item(key = "detail_download_progress_item") {
                val showProgressCard = !media.isLive && (
                    activeDownload?.status == DownloadStatus.DOWNLOADING ||
                        activeDownload?.status == DownloadStatus.QUEUED ||
                        activeDownload?.status == DownloadStatus.PAUSED
                    )
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    AnimatedVisibility(
                        visible = showProgressCard,
                        enter = expandVertically(tween(durationMillis = 200)) + fadeIn(tween(durationMillis = 200)),
                        exit = shrinkVertically(tween(durationMillis = 180)) + fadeOut(tween(durationMillis = 180))
                    ) {
                        val dlItem = activeDownload
                        if (dlItem != null) {
                            val progressFloat by animateFloatAsState(
                                targetValue = (dlItem.progressPercent.coerceIn(0, 100)) / 100f,
                                animationSpec = tween(durationMillis = 320),
                                label = "detail_card_progress"
                            )
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp)
                                    .clickable { viewModel.navigateTo(Screen.DOWNLOADS) }
                                    .testTag("detail_download_progress_card"),
                                color = XtreamSurfaceCard,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, XtreamAmber.copy(alpha = 0.45f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = when (dlItem.status) {
                                                DownloadStatus.PAUSED -> "Download Paused • ${dlItem.progressPercent}%"
                                                DownloadStatus.QUEUED -> "Preparing Download..."
                                                else -> {
                                                    val speedText = if (dlItem.speedBytesPerSec > 0L) {
                                                        " • ${DownloadController.formatSpeed(dlItem.speedBytesPerSec)}"
                                                    } else {
                                                        ""
                                                    }
                                                    "Downloading ${dlItem.progressPercent}%$speedText"
                                                }
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = XtreamAmber,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "View Downloads",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = XtreamGoldLight,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    if (dlItem.status == DownloadStatus.QUEUED || dlItem.progressPercent <= 0) {
                                        LinearProgressIndicator(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(CircleShape),
                                            color = XtreamAmber,
                                            trackColor = Color(0xFF282838)
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            progress = { progressFloat },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(CircleShape),
                                            color = XtreamAmber,
                                            trackColor = Color(0xFF282838),
                                            strokeCap = StrokeCap.Round
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Live Broadcast Details Card
            if (media.isLive) {
                item(key = "detail_live_info") {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        val resolvedCountry = when (media.country.uppercase()) {
                            "IN" -> "India (IN)"
                            "NP" -> "Nepal (NP)"
                            "INTL", "GLOBAL" -> "Worldwide / International"
                            else -> media.country.ifBlank { "International" }
                        }
                        val resolvedOwner = media.networkOwner.ifBlank {
                            media.provider.ifBlank { "XtreamGO Broadcast Network" }
                        }
                        val filledStars = (media.rating / 2.0).toInt().coerceIn(1, 5)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("live_broadcast_details_card"),
                            color = XtreamSurfaceCard,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, XtreamBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Live Broadcast Details & Channel Info",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = XtreamAmber,
                                    fontWeight = FontWeight.Bold
                                )
                                DetailMetadataRow("TV Network Owner", resolvedOwner)
                                DetailMetadataRow("Showing Content", media.currentShow.ifBlank { "24/7 Live Broadcast" })
                                DetailMetadataRow("Channel Rating", "★ ${media.rating} / 10")
                                DetailMetadataRow("Schedule / Up Next", media.nextShow.ifBlank { "Continuous Free-to-Air Stream" })
                                DetailMetadataRow("Country", resolvedCountry)
                                DetailMetadataRow("Language", media.language.ifBlank { "Multi-Language" })
                                DetailMetadataRow("Channel No.", media.channelNumber.ifBlank { "IPTV-Org Live" })
                                DetailMetadataRow("Feed Source", media.streamSource.ifBlank { resolvedOwner })
                                DetailMetadataRow("Stream Quality", media.duration.ifBlank { "24/7 Live HD" })

                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Rate This Channel",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = XtreamGoldLight,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    (1..5).forEach { star ->
                                        IconButton(
                                            onClick = { viewModel.rateLiveChannel(media.id, star) },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("detail_rate_star_$star")
                                        ) {
                                            Icon(
                                                imageVector = if (star <= filledStars) Icons.Default.Star else Icons.Default.StarBorder,
                                                contentDescription = "Rate $star stars",
                                                tint = if (star <= filledStars) XtreamAmber else XtreamTextMuted,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (media.cast.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Network, Tags & Feed Info",
                                style = MaterialTheme.typography.titleMedium,
                                color = XtreamTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = media.cast.joinToString(", "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = XtreamTextMuted
                            )
                        }
                    }
                }
            }

            // Starring Cast & Roles Horizontal List (hidden for TMDb titles offline)
            val displayCastMembers = if (media.isLive || isTmdbHiddenOffline) {
                emptyList()
            } else if (media.castMembers.isNotEmpty()) {
                media.castMembers
            } else {
                media.cast.map { actorName ->
                    CastMember(name = actorName, role = "Starring", imageUrl = "")
                }
            }
            if (!media.isLive && !isTmdbHiddenOffline && displayCastMembers.isNotEmpty()) {
                item(key = "detail_cast_section_item") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("detail_cast_section")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Starring Cast & Roles",
                                style = MaterialTheme.typography.titleMedium,
                                color = XtreamTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${displayCastMembers.size} Stars",
                                style = MaterialTheme.typography.labelSmall,
                                color = XtreamAmber,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        val castListState = rememberLazyListState()
                        val castSnap = rememberSnapFlingBehavior(lazyListState = castListState)
                        LazyRow(
                            state = castListState,
                            flingBehavior = castSnap,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_cast_row"),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(
                                items = displayCastMembers,
                                key = { idx, actor -> "cast_${actor.name}_$idx" }
                            ) { idx, actor ->
                                Surface(
                                    modifier = Modifier
                                        .width(116.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            viewModel.setSearchQuery(actor.name)
                                            viewModel.navigateTo(Screen.SEARCH)
                                        }
                                        .testTag("detail_cast_card_$idx"),
                                    color = XtreamSurfaceCard,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, XtreamBorder)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(64.dp)
                                                .clip(CircleShape)
                                                .background(XtreamAmber.copy(alpha = 0.16f))
                                                .border(1.5.dp, XtreamAmber.copy(alpha = 0.7f), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = actor.name.take(1).uppercase(),
                                                color = XtreamAmber,
                                                fontWeight = FontWeight.Black,
                                                fontSize = 22.sp
                                            )
                                            if (actor.imageUrl.isNotBlank()) {
                                                val actorReq = rememberPosterImageRequest(
                                                    data = actor.imageUrl,
                                                    widthPx = 220,
                                                    heightPx = 220
                                                )
                                                AsyncImage(
                                                    model = actorReq,
                                                    contentDescription = actor.name,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(CircleShape),
                                                    contentScale = ContentScale.Crop,
                                                    alignment = Alignment.TopCenter
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = actor.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = XtreamTextPrimary,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = actor.role.ifBlank { "Starring" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = XtreamAmber,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Related Videos (Trailers & Clips) — requires online connectivity
            if (isOnline && !media.isLive && media.relatedVideos.isNotEmpty()) {
                item(key = "detail_videos_section_item") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .testTag("detail_videos_section")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Related Videos & Trailers",
                                style = MaterialTheme.typography.titleMedium,
                                color = XtreamTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${media.relatedVideos.size} Clips",
                                style = MaterialTheme.typography.labelSmall,
                                color = XtreamAmber,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        val playingTrailer = activeTrailer
                        if (playingTrailer != null) {
                            InAppTrailerPlayerCard(
                                trailer = playingTrailer,
                                fallbackBackdropUrl = media.backdropUrl.ifBlank { media.posterUrl },
                                onClose = { activeTrailer = null }
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        val videosListState = rememberLazyListState()
                        val videosSnap = rememberSnapFlingBehavior(lazyListState = videosListState)
                        LazyRow(
                            state = videosListState,
                            flingBehavior = videosSnap,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_videos_row"),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(
                                items = media.relatedVideos,
                                key = { idx, video -> "relvid_${video.id}_$idx" }
                            ) { idx, video ->
                                val isCurrentlyPlaying = activeTrailer?.id == video.id
                                Surface(
                                    modifier = Modifier
                                        .width(216.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { playTrailerInApp(video) }
                                        .testTag("detail_video_card_$idx"),
                                    color = XtreamSurfaceCard,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        width = if (isCurrentlyPlaying) 1.4.dp else 1.dp,
                                        color = if (isCurrentlyPlaying) XtreamAmber else XtreamBorder
                                    )
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(82.dp)
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(Color(0xFF1A1710), Color(0xFF101014))
                                                    )
                                                )
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(42.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(0xCC07080C))
                                                        .border(1.2.dp, XtreamAmber, CircleShape),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.PlayArrow,
                                                        contentDescription = "Play ${video.name}",
                                                        tint = XtreamAmber,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                            }
                                            Surface(
                                                color = Color(0xD907080C),
                                                shape = RoundedCornerShape(6.dp),
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(8.dp)
                                            ) {
                                                Text(
                                                    text = video.type.ifBlank { "Clip" },
                                                    color = XtreamGoldLight,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = video.name,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = XtreamTextPrimary,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = video.site.ifBlank { "YouTube" },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = XtreamTextMuted,
                                                fontSize = 10.sp,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Chapters / Episodes Section (for Short Dramas)
            if (sortedEpisodes.isNotEmpty()) {
                item {
                    val completedPartsCount = seriesDownloads.count { it.status == DownloadStatus.COMPLETED }
                    val hasActiveParts = seriesDownloads.any {
                        it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
                    }
                    val hasPausedParts = seriesDownloads.any { it.status == DownloadStatus.PAUSED }
                    val hasFailedParts = seriesDownloads.any { it.status == DownloadStatus.FAILED }
                    val allPartsSaved = completedPartsCount >= sortedEpisodes.size && sortedEpisodes.isNotEmpty()

                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Parts & Episodes (${sortedEpisodes.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = XtreamTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (media.mediaKind.equals("tv", ignoreCase = true) && media.type != MediaType.SHORT_DRAMA) {
                                    "Season 1"
                                } else if (completedPartsCount > 0) {
                                    "$completedPartsCount / ${sortedEpisodes.size} In-App"
                                } else {
                                    "Short Drama"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (completedPartsCount > 0) LiveGreen else XtreamAmber,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (isMultiPartShortDrama && !media.isLive) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!allPartsSaved && !hasActiveParts) {
                                    Button(
                                        onClick = { viewModel.startDownloadAllParts(media) },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("detail_download_all_parts_button"),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = XtreamAmber,
                                            contentColor = Color.Black
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Download,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (completedPartsCount > 0) {
                                                "Download Remaining (${sortedEpisodes.size - completedPartsCount})"
                                            } else {
                                                "Download All Parts"
                                            },
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                                if (completedPartsCount > 0) {
                                    OutlinedButton(
                                        onClick = { viewModel.playSeriesFromOffline(media.id) },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("detail_play_offline_all_button"),
                                        border = BorderStroke(1.dp, LiveGreen),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = LiveGreen.copy(alpha = 0.14f),
                                            contentColor = LiveGreen
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Play Offline ($completedPartsCount)",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                                if (hasActiveParts) {
                                    OutlinedButton(
                                        onClick = { viewModel.pauseSeriesDownloads(media.id) },
                                        modifier = Modifier.height(48.dp),
                                        border = BorderStroke(1.dp, XtreamAmber),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = XtreamAmber),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Pause All", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                } else if (hasPausedParts) {
                                    OutlinedButton(
                                        onClick = { viewModel.resumeSeriesDownloads(media.id) },
                                        modifier = Modifier.height(48.dp),
                                        border = BorderStroke(1.dp, XtreamAmber),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = XtreamAmber),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Resume All", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                if (hasFailedParts) {
                                    OutlinedButton(
                                        onClick = { viewModel.retrySeriesDownloads(media.id) },
                                        modifier = Modifier.height(48.dp),
                                        border = BorderStroke(1.dp, XtreamAmber),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = XtreamAmber),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Retry Failed", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            sortedEpisodes.forEach { episode ->
                                val epDownload = seriesDownloads.firstOrNull {
                                    it.episodeId == episode.id ||
                                        (episode.episodeNumber > 0 && it.episodeNumber == episode.episodeNumber) ||
                                        it.id == DownloadController.buildDownloadId(media, episode)
                                }
                                EpisodeRowItem(
                                    episode = episode,
                                    downloadItem = epDownload,
                                    onEpisodeClick = { viewModel.openPlayer(media, episode) },
                                    onDownloadClick = { viewModel.startDownloadsForEpisodes(media, listOf(episode)) },
                                    onPauseClick = epDownload?.let { dl -> { viewModel.pauseDownload(dl.id) } },
                                    onResumeClick = epDownload?.let { dl -> { viewModel.resumeDownload(dl.id) } },
                                    onRetryClick = epDownload?.let { dl -> { viewModel.resumeDownload(dl.id) } },
                                    onDeleteClick = epDownload?.let { dl -> { viewModel.deleteDownload(dl.id) } }
                                )
                            }
                        }
                    }
                }
            }

            // Related Content Section (when scrolling down on ContentDetailScreen)
            if (!media.isLive && (visibleRelatedContent.isNotEmpty() || (isOnline && isRelatedLoading))) {
                item(key = "detail_related_section_item") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("detail_related_section")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Related Content",
                                style = MaterialTheme.typography.titleMedium,
                                color = XtreamTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            if (visibleRelatedContent.isNotEmpty()) {
                                Text(
                                    text = "${visibleRelatedContent.size} Picks",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = XtreamAmber,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        if (isOnline && isRelatedLoading && visibleRelatedContent.isEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                repeat(3) {
                                    Box(
                                        modifier = Modifier
                                            .width(156.dp)
                                            .height(92.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(XtreamSurfaceCard)
                                    )
                                }
                            }
                        } else {
                            val relatedListState = rememberLazyListState()
                            val relatedSnap = rememberSnapFlingBehavior(lazyListState = relatedListState)
                            LazyRow(
                                state = relatedListState,
                                flingBehavior = relatedSnap,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("detail_related_row"),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(
                                    items = visibleRelatedContent,
                                    key = { idx, rel -> "rel_${rel.id}_$idx" }
                                ) { idx, rel ->
                                    val relPosterCandidate = rel.posterUrl.ifBlank { rel.backdropUrl }
                                    val relPosterResolved = remember(relPosterCandidate) {
                                        MediaUrlResolver.resolveDirectImageUrl(relPosterCandidate)
                                    }
                                    val relPosterReq = rememberPosterImageRequest(
                                        data = relPosterResolved.ifBlank { R.drawable.hero_banner_cinematic },
                                        widthPx = 320,
                                        heightPx = 460
                                    )
                                    Surface(
                                        modifier = Modifier
                                            .width(138.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { viewModel.openDetail(rel) }
                                            .testTag("detail_related_card_$idx"),
                                        color = XtreamSurfaceCard,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, XtreamAmber.copy(alpha = 0.35f))
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(2f / 3f)
                                                    .background(XtreamSurfaceVariant)
                                            ) {
                                                AsyncImage(
                                                    model = relPosterReq,
                                                    contentDescription = "${rel.title} Poster",
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop,
                                                    alignment = Alignment.TopCenter,
                                                    placeholder = painterResource(R.drawable.hero_banner_cinematic),
                                                    error = painterResource(R.drawable.hero_banner_cinematic),
                                                    fallback = painterResource(R.drawable.hero_banner_cinematic)
                                                )
                                                Surface(
                                                    color = Color(0xD907080C),
                                                    shape = RoundedCornerShape(8.dp),
                                                    border = BorderStroke(0.7.dp, XtreamAmber.copy(alpha = 0.65f)),
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(6.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Star,
                                                            contentDescription = null,
                                                            tint = XtreamAmber,
                                                            modifier = Modifier.size(10.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(3.dp))
                                                        Text(
                                                            text = String.format("%.1f", rel.rating),
                                                            color = XtreamAmber,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = rel.title,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = XtreamTextPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = listOfNotNull(
                                                        rel.releaseDate.ifBlank { rel.year }.takeIf { it.isNotBlank() },
                                                        if (rel.type == MediaType.SHORT_DRAMA) "Short Drama" else if (rel.mediaKind.equals("tv", ignoreCase = true)) "Series" else "Movie"
                                                    ).joinToString(" • "),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = XtreamTextMuted,
                                                    fontSize = 10.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDownloadPartsDialog && media.episodes.isNotEmpty()) {
        ShortDramaDownloadPartsDialog(
            media = media,
            existingDownloads = fastDownloads,
            onDismiss = { showDownloadPartsDialog = false },
            onConfirmDownload = { selectedEpisodes ->
                showDownloadPartsDialog = false
                viewModel.startDownloadsForEpisodes(media, selectedEpisodes)
                viewModel.navigateTo(Screen.DOWNLOADS)
            }
        )
    }
}

@Composable
fun EpisodeRowItem(
    episode: Episode,
    onEpisodeClick: () -> Unit,
    modifier: Modifier = Modifier,
    downloadItem: FastDownloadItem? = null,
    onDownloadClick: (() -> Unit)? = null,
    onPauseClick: (() -> Unit)? = null,
    onResumeClick: (() -> Unit)? = null,
    onRetryClick: (() -> Unit)? = null,
    onDeleteClick: (() -> Unit)? = null
) {
    val dlStatus = downloadItem?.status
    val isCompleted = dlStatus == DownloadStatus.COMPLETED
    val isActive = dlStatus == DownloadStatus.DOWNLOADING || dlStatus == DownloadStatus.QUEUED
    val isPaused = dlStatus == DownloadStatus.PAUSED
    val isFailed = dlStatus == DownloadStatus.FAILED

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(
                1.dp,
                when {
                    isCompleted -> LiveGreen.copy(alpha = 0.6f)
                    isActive || isPaused -> XtreamAmber.copy(alpha = 0.65f)
                    else -> XtreamBorder
                },
                RoundedCornerShape(12.dp)
            )
            .clickable { onEpisodeClick() }
            .testTag("episode_${episode.episodeNumber}"),
        color = XtreamSurfaceCard
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (isCompleted) LiveGreen.copy(alpha = 0.18f) else XtreamAmber.copy(alpha = 0.16f)
                        )
                        .border(
                            1.dp,
                            if (isCompleted) LiveGreen.copy(alpha = 0.7f) else XtreamAmber.copy(alpha = 0.55f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = if (isCompleted) {
                            "Play Part ${episode.episodeNumber} Offline"
                        } else {
                            "Play Part ${episode.episodeNumber}"
                        },
                        tint = if (isCompleted) LiveGreen else Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    val cleanTitle = episode.title.trim()
                    val formattedPartTitle = if (
                        cleanTitle.contains("Part ${episode.episodeNumber}", ignoreCase = true) ||
                        cleanTitle.contains("Episode ${episode.episodeNumber}", ignoreCase = true)
                    ) {
                        cleanTitle
                    } else {
                        "Part ${episode.episodeNumber}: $cleanTitle"
                    }
                    Text(
                        text = formattedPartTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = XtreamTextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            isCompleted -> "${episode.duration} • Play Offline (In-App)"
                            isActive -> "Downloading ${downloadItem?.progressPercent ?: 0}%"
                            isPaused -> "Paused at ${downloadItem?.progressPercent ?: 0}%"
                            isFailed -> "Download failed • Tap retry"
                            else -> "${episode.duration} • 1080p Full HD • Portrait Mode"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            isCompleted -> LiveGreen
                            isActive || isPaused -> XtreamAmber
                            else -> XtreamTextMuted
                        },
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isCompleted) {
                    Surface(
                        color = LiveGreen.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(0.8.dp, LiveGreen.copy(alpha = 0.65f)),
                        modifier = Modifier.testTag("episode_downloaded_badge_${episode.episodeNumber}")
                    ) {
                        Text(
                            text = "Downloaded",
                            color = LiveGreen,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                    if (onDeleteClick != null) {
                        IconButton(
                            onClick = onDeleteClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("episode_delete_btn_${episode.episodeNumber}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete Part ${episode.episodeNumber}",
                                tint = XtreamTextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else if (isActive && onPauseClick != null) {
                    IconButton(
                        onClick = onPauseClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("episode_pause_btn_${episode.episodeNumber}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Pause,
                            contentDescription = "Pause Part ${episode.episodeNumber}",
                            tint = XtreamAmber,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else if (isPaused) {
                    if (onResumeClick != null) {
                        IconButton(
                            onClick = onResumeClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("episode_resume_btn_${episode.episodeNumber}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Resume Part ${episode.episodeNumber}",
                                tint = XtreamAmber,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    if (onDeleteClick != null) {
                        IconButton(
                            onClick = onDeleteClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("episode_delete_btn_${episode.episodeNumber}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cancel Part ${episode.episodeNumber}",
                                tint = XtreamTextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else if (isFailed && onRetryClick != null) {
                    IconButton(
                        onClick = onRetryClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("episode_retry_btn_${episode.episodeNumber}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Retry Part ${episode.episodeNumber}",
                            tint = XtreamAmber,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else if (onDownloadClick != null) {
                    IconButton(
                        onClick = onDownloadClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("episode_download_btn_${episode.episodeNumber}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Download Part ${episode.episodeNumber}",
                            tint = XtreamAmber,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (isActive || isPaused) {
                LinearProgressIndicator(
                    progress = { ((downloadItem?.progressPercent ?: 0).coerceIn(0, 100)) / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                    color = XtreamAmber,
                    trackColor = Color(0xFF282838)
                )
            }
        }
    }
}

@Composable
private fun InAppTrailerPlayerCard(
    trailer: RelatedVideo,
    fallbackBackdropUrl: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isVimeo = trailer.site.equals("Vimeo", ignoreCase = true)
    val cleanKey = trailer.key.trim()
    val embedBaseUrl = if (isVimeo) "https://vimeo.com" else "https://www.youtube.com"
    val embedSrc = remember(cleanKey, isVimeo) {
        if (isVimeo) {
            "https://player.vimeo.com/video/$cleanKey?autoplay=1"
        } else {
            "https://www.youtube.com/embed/$cleanKey?autoplay=1&playsinline=1&rel=0&modestbranding=1"
        }
    }
    val embedHtml = remember(embedSrc) {
        """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
          <style>
            html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #000000; overflow: hidden; }
            iframe { width: 100%; height: 100%; border: 0; }
          </style>
        </head>
        <body>
          <iframe src="$embedSrc" allow="autoplay; encrypted-media; picture-in-picture; fullscreen" allowfullscreen></iframe>
        </body>
        </html>
        """.trimIndent()
    }

    var webViewFailed by remember(trailer.id) { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("detail_inline_trailer_player"),
        color = XtreamSurfaceCard,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.2.dp, XtreamAmber.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF101014))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = trailer.name.ifBlank { "Official Trailer" },
                        style = MaterialTheme.typography.labelLarge,
                        color = XtreamTextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Playing In-App • ${trailer.type.ifBlank { "Trailer" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = XtreamAmber,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("detail_trailer_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Trailer Player",
                        tint = Color.White
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (!webViewFailed && cleanKey.isNotBlank()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            try {
                                android.webkit.WebView(ctx).apply {
                                    setBackgroundColor(android.graphics.Color.BLACK)
                                    settings.apply {
                                        javaScriptEnabled = true
                                        domStorageEnabled = true
                                        mediaPlaybackRequiresUserGesture = false
                                        loadWithOverviewMode = true
                                        useWideViewPort = true
                                        setSupportZoom(false)
                                        builtInZoomControls = false
                                        displayZoomControls = false
                                        textZoom = 100
                                        allowFileAccess = false
                                        mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                    }
                                    webChromeClient = android.webkit.WebChromeClient()
                                    webViewClient = object : android.webkit.WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: android.webkit.WebView?,
                                            request: android.webkit.WebResourceRequest?
                                        ): Boolean {
                                            val target = request?.url?.toString().orEmpty()
                                            val stayInPlayer = target.contains("youtube.com") ||
                                                target.contains("youtube-nocookie.com") ||
                                                target.contains("vimeo.com") ||
                                                target.contains("googlevideo.com")
                                            return !stayInPlayer
                                        }
                                    }
                                    loadDataWithBaseURL(embedBaseUrl, embedHtml, "text/html", "utf-8", null)
                                }
                            } catch (_: Throwable) {
                                webViewFailed = true
                                android.view.View(ctx)
                            }
                        },
                        update = { view ->
                            val wv = view as? android.webkit.WebView ?: return@AndroidView
                            if (wv.tag != trailer.id) {
                                wv.tag = trailer.id
                                wv.loadDataWithBaseURL(embedBaseUrl, embedHtml, "text/html", "utf-8", null)
                            }
                        },
                        onRelease = { view ->
                            (view as? android.webkit.WebView)?.apply {
                                onPause()
                                stopLoading()
                                destroy()
                            }
                        }
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = trailer.name,
                            tint = XtreamAmber,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = trailer.name.ifBlank { "Trailer Preview Unavailable" },
                            color = XtreamTextSecondary,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailMetadataRow(
    label: String,
    value: String,
    valueTag: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = XtreamTextMuted,
            modifier = Modifier.width(120.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = XtreamTextPrimary,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .weight(1f)
                .then(if (valueTag != null) Modifier.testTag(valueTag) else Modifier)
        )
    }
}
