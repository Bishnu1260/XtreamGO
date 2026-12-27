package com.example.ui.downloads

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.download.DownloadController
import com.example.data.model.DownloadStatus
import com.example.data.model.FastDownloadItem
import com.example.data.model.MediaType
import com.example.ui.MainViewModel
import com.example.ui.components.rememberPosterImageRequest
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamBlack
import com.example.ui.theme.XtreamBorder
import com.example.ui.theme.XtreamGoldLight
import com.example.ui.theme.XtreamSurfaceCard
import com.example.ui.theme.XtreamSurfaceVariant
import com.example.ui.theme.XtreamTextMuted
import com.example.ui.theme.XtreamTextSecondary

private data class ShortDramaSeriesGroup(
    val mediaId: String,
    val seriesTitle: String,
    val posterUrl: String,
    val totalPartsCount: Int,
    val parts: List<FastDownloadItem>
) {
    val completedCount: Int get() = parts.count { it.status == DownloadStatus.COMPLETED }
    val activeCount: Int
        get() = parts.count {
            it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
        }
    val pausedCount: Int get() = parts.count { it.status == DownloadStatus.PAUSED }
    val failedCount: Int get() = parts.count { it.status == DownloadStatus.FAILED }
    val totalSizeBytes: Long get() = parts.filter { it.status == DownloadStatus.COMPLETED }.sumOf { it.totalBytes }
    val activeSpeedBps: Long get() = parts.filter { it.status == DownloadStatus.DOWNLOADING }.sumOf { it.speedBytesPerSec }
    val latestUpdatedAt: Long get() = parts.maxOfOrNull { it.updatedAt } ?: 0L
}

@Composable
fun DownloadsScreen(
    viewModel: MainViewModel
) {
    val fastDownloads by viewModel.fastDownloads.collectAsState()
    val allCatalog by viewModel.mediaRepository.allCatalogFlow.collectAsState()
    val storageWarning by viewModel.downloadStorageWarning.collectAsState()

    val shortDramaGroups = remember(fastDownloads, allCatalog) {
        val catalogById = allCatalog.associateBy { it.id }
        fastDownloads
            .filter { it.type == MediaType.SHORT_DRAMA }
            .groupBy { it.mediaId.ifBlank { it.id } }
            .map { (mediaId, rawParts) ->
                val sortedParts = rawParts.sortedWith(
                    compareBy<FastDownloadItem>(
                        { if (it.episodeNumber > 0) it.episodeNumber else Int.MAX_VALUE },
                        { it.title }
                    )
                )
                val catalogMatch = catalogById[mediaId]
                val first = sortedParts.first()
                val resolvedTitle = catalogMatch?.title?.takeIf { it.isNotBlank() }
                    ?: first.seriesTitle.takeIf { it.isNotBlank() }
                    ?: first.title.substringBefore(" • ").ifBlank { "Short Drama" }
                val resolvedTotalParts = maxOf(
                    catalogMatch?.episodes?.size ?: 0,
                    sortedParts.maxOfOrNull { it.totalEpisodesInSeries } ?: 0,
                    sortedParts.size
                )
                ShortDramaSeriesGroup(
                    mediaId = mediaId,
                    seriesTitle = resolvedTitle,
                    posterUrl = (catalogMatch?.posterUrl?.ifBlank { catalogMatch.backdropUrl } ?: first.posterUrl),
                    totalPartsCount = resolvedTotalParts,
                    parts = sortedParts
                )
            }
            .sortedByDescending { it.latestUpdatedAt }
    }

    val standaloneDownloads = remember(fastDownloads) {
        fastDownloads.filter { it.type != MediaType.SHORT_DRAMA }
    }
    val activeMovies = standaloneDownloads.filter {
        it.status == DownloadStatus.DOWNLOADING ||
            it.status == DownloadStatus.QUEUED ||
            it.status == DownloadStatus.PAUSED ||
            it.status == DownloadStatus.FAILED
    }
    val completedMovies = standaloneDownloads.filter { it.status == DownloadStatus.COMPLETED }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF18181E), XtreamBlack, XtreamBlack)
                )
            )
            .statusBarsPadding()
            .testTag("downloads_screen"),
        contentPadding = PaddingValues(bottom = 110.dp)
    ) {
        // Minimal Header (no top-right status pill)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = null,
                    tint = XtreamAmber,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Downloads",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.testTag("downloads_header_title")
                    )
                    Text(
                        text = "Private In-App Storage • Instant Offline Playback",
                        color = XtreamTextMuted,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Low Device Storage Alert Banner
        if (!storageWarning.isNullOrBlank()) {
            item(key = "downloads_storage_warning_item") {
                Surface(
                    color = Color(0xFF2B1C12),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, XtreamAmber),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("downloads_storage_warning")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = "Low storage warning",
                            tint = XtreamAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = storageWarning.orEmpty(),
                            color = XtreamGoldLight,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { viewModel.dismissDownloadStorageWarning() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss Storage Warning",
                                tint = XtreamTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Grouped Short Drama Folders (One Single Series Card per Short Drama, parts sorted by episodeNumber)
        if (shortDramaGroups.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderSpecial,
                        contentDescription = null,
                        tint = XtreamGoldLight,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Short Dramas (${shortDramaGroups.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            itemsIndexed(shortDramaGroups, key = { idx, g -> "series_folder_${g.mediaId}_$idx" }) { _, group ->
                ShortDramaSeriesFolderCard(
                    group = group,
                    onPlaySeries = { viewModel.playSeriesFromOffline(group.mediaId) },
                    onPauseSeries = { viewModel.pauseSeriesDownloads(group.mediaId) },
                    onResumeSeries = { viewModel.resumeSeriesDownloads(group.mediaId) },
                    onRetrySeries = { viewModel.retrySeriesDownloads(group.mediaId) },
                    onDeleteSeries = { viewModel.deleteSeriesDownloads(group.mediaId) },
                    onPlayPart = { dl -> viewModel.playDownloadedItem(dl) },
                    onPausePart = { dl -> viewModel.pauseDownload(dl.id) },
                    onResumePart = { dl -> viewModel.resumeDownload(dl.id) },
                    onCancelPart = { dl -> viewModel.cancelDownload(dl.id) },
                    onDeletePart = { dl -> viewModel.deleteDownload(dl.id) }
                )
            }
        }

        // Active Standalone Movie Downloads
        if (activeMovies.isNotEmpty()) {
            item {
                Text(
                    text = "Active",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
            itemsIndexed(activeMovies, key = { idx, dl -> "active_dl_${dl.id}_$idx" }) { _, dl ->
                DownloadTaskCard(
                    item = dl,
                    onPause = { viewModel.pauseDownload(dl.id) },
                    onResume = { viewModel.resumeDownload(dl.id) },
                    onCancel = { viewModel.cancelDownload(dl.id) },
                    onPlayOffline = { viewModel.playDownloadedItem(dl) },
                    onDelete = { viewModel.deleteDownload(dl.id) }
                )
            }
        }

        // Saved Standalone Movies
        if (completedMovies.isNotEmpty()) {
            item {
                Text(
                    text = "Saved",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            itemsIndexed(completedMovies, key = { idx, dl -> "saved_dl_${dl.id}_$idx" }) { _, dl ->
                DownloadTaskCard(
                    item = dl,
                    onPause = { },
                    onResume = { },
                    onCancel = { viewModel.deleteDownload(dl.id) },
                    onPlayOffline = { viewModel.playDownloadedItem(dl) },
                    onDelete = { viewModel.deleteDownload(dl.id) }
                )
            }
        }

        // Minimal Empty State
        if (fastDownloads.isEmpty()) {
            item {
                Surface(
                    color = XtreamSurfaceCard,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .border(0.8.dp, XtreamBorder, RoundedCornerShape(16.dp))
                        .testTag("downloads_empty_state")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(XtreamAmber.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                tint = XtreamAmber,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No Downloads",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Downloaded Movies & Short Dramas save privately inside the app.",
                            color = XtreamTextMuted,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortDramaSeriesFolderCard(
    group: ShortDramaSeriesGroup,
    onPlaySeries: () -> Unit,
    onPauseSeries: () -> Unit,
    onResumeSeries: () -> Unit,
    onRetrySeries: () -> Unit,
    onDeleteSeries: () -> Unit,
    onPlayPart: (FastDownloadItem) -> Unit,
    onPausePart: (FastDownloadItem) -> Unit,
    onResumePart: (FastDownloadItem) -> Unit,
    onCancelPart: (FastDownloadItem) -> Unit,
    onDeletePart: (FastDownloadItem) -> Unit
) {
    var expanded by remember(group.mediaId) { mutableStateOf(true) }
    val allSaved = group.completedCount >= group.totalPartsCount && group.totalPartsCount > 0
    val accentColor = when {
        allSaved || (group.completedCount > 0 && group.activeCount == 0 && group.failedCount == 0 && group.pausedCount == 0) -> LiveGreen
        group.activeCount > 0 -> XtreamAmber
        group.failedCount > 0 -> Color(0xFFEF5350)
        else -> Color(0xFFFFB74D)
    }

    val summaryText = buildString {
        append("${group.completedCount} / ${group.totalPartsCount} Parts Downloaded")
        if (group.activeSpeedBps > 0L) {
            append(" • ${DownloadController.formatSpeed(group.activeSpeedBps)}")
        } else if (group.totalSizeBytes > 0L) {
            append(" • ${DownloadController.formatBytes(group.totalSizeBytes)}")
        }
    }

    Surface(
        color = XtreamSurfaceCard,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .testTag("download_series_card_${group.mediaId}")
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (group.completedCount > 0) {
                            Modifier.clickable { onPlaySeries() }
                        } else {
                            Modifier
                        }
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val seriesPrimaryTag = when {
                    group.completedCount > 0 -> "download_series_play_${group.mediaId}"
                    group.activeCount > 0 -> "download_series_pause_${group.mediaId}"
                    group.pausedCount > 0 -> "download_series_resume_${group.mediaId}"
                    group.failedCount > 0 -> "download_series_retry_${group.mediaId}"
                    else -> "download_series_poster_${group.mediaId}"
                }
                val seriesPrimaryAction: () -> Unit = when {
                    group.completedCount > 0 -> onPlaySeries
                    group.activeCount > 0 -> onPauseSeries
                    group.pausedCount > 0 -> onResumeSeries
                    group.failedCount > 0 -> onRetrySeries
                    else -> { {} }
                }

                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = 54.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(XtreamSurfaceVariant)
                        .clickable(onClick = seriesPrimaryAction)
                        .testTag(seriesPrimaryTag),
                    contentAlignment = Alignment.Center
                ) {
                    if (group.posterUrl.isNotBlank()) {
                        val posterReq = rememberPosterImageRequest(
                            data = group.posterUrl,
                            widthPx = 180,
                            heightPx = 240
                        )
                        AsyncImage(
                            model = posterReq,
                            contentDescription = group.seriesTitle,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            error = painterResource(R.drawable.hero_banner_cinematic),
                            fallback = painterResource(R.drawable.hero_banner_cinematic),
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.FolderSpecial,
                            contentDescription = null,
                            tint = XtreamGoldLight,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(
                                if (group.completedCount > 0) LiveGreen.copy(alpha = 0.92f)
                                else Color.Black.copy(alpha = 0.72f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val badgeIcon = when {
                            group.completedCount > 0 -> Icons.Default.PlayArrow
                            group.activeCount > 0 -> Icons.Default.Pause
                            group.pausedCount > 0 -> Icons.Default.PlayArrow
                            group.failedCount > 0 -> Icons.Default.Refresh
                            else -> Icons.Default.PlayArrow
                        }
                        val badgeDesc = when {
                            group.completedCount > 0 -> "Watch Offline"
                            group.activeCount > 0 -> "Pause All"
                            group.pausedCount > 0 -> "Resume All"
                            group.failedCount > 0 -> "Retry Failed"
                            else -> "Short Drama"
                        }
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = badgeDesc,
                            tint = if (group.completedCount > 0) Color.Black else XtreamAmber,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.seriesTitle,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = summaryText,
                        color = accentColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onDeleteSeries,
                    modifier = Modifier.testTag("download_series_delete_${group.mediaId}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete Entire Series",
                        tint = Color(0xFFEF5350),
                        modifier = Modifier.size(19.dp)
                    )
                }

                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("download_series_expand_${group.mediaId}")
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (expanded) "Collapse Parts" else "Expand Parts",
                        tint = XtreamGoldLight,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                val partsContainerModifier = if (group.parts.size > 2) {
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .heightIn(max = 136.dp)
                        .verticalScroll(rememberScrollState())
                } else {
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                }
                Column(
                    modifier = partsContainerModifier,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    HorizontalDivider(color = XtreamBorder.copy(alpha = 0.45f))
                    group.parts.forEachIndexed { idx, part ->
                        ShortDramaPartRow(
                            item = part,
                            displayIndex = idx + 1,
                            onPause = { onPausePart(part) },
                            onResume = { onResumePart(part) },
                            onCancel = { onCancelPart(part) },
                            onPlayOffline = { onPlayPart(part) },
                            onDelete = { onDeletePart(part) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortDramaPartRow(
    item: FastDownloadItem,
    displayIndex: Int,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onPlayOffline: () -> Unit,
    onDelete: () -> Unit
) {
    val statusColor = when (item.status) {
        DownloadStatus.COMPLETED -> LiveGreen
        DownloadStatus.DOWNLOADING -> XtreamAmber
        DownloadStatus.QUEUED -> Color(0xFF42A5F5)
        DownloadStatus.PAUSED -> Color(0xFFFFB74D)
        DownloadStatus.FAILED, DownloadStatus.CANCELLED -> Color(0xFFEF5350)
    }

    val epNum = item.episodeNumber.takeIf { it > 0 } ?: displayIndex
    val cleanPartTitle = item.episodeTitle.ifBlank {
        item.title.substringAfter(" • ", item.title)
    }
    val formattedTitle = if (cleanPartTitle.contains("Part $epNum", ignoreCase = true)) {
        cleanPartTitle
    } else {
        "Part $epNum: $cleanPartTitle"
    }

    val statusText = when (item.status) {
        DownloadStatus.QUEUED -> "Queued"
        DownloadStatus.DOWNLOADING -> {
            val spd = if (item.speedBytesPerSec > 0L) "${DownloadController.formatSpeed(item.speedBytesPerSec)} • " else ""
            "$spd${item.progressPercent}%"
        }
        DownloadStatus.PAUSED -> "Paused • ${item.progressPercent}%"
        DownloadStatus.COMPLETED -> {
            if (item.totalBytes > 0L) "Offline • ${DownloadController.formatBytes(item.totalBytes)}" else "Offline"
        }
        DownloadStatus.FAILED -> item.errorMessage.ifBlank { "Failed" }
        DownloadStatus.CANCELLED -> "Cancelled"
    }

    Surface(
        color = XtreamSurfaceVariant.copy(alpha = 0.6f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(0.6.dp, statusColor.copy(alpha = 0.3f)),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (item.status == DownloadStatus.COMPLETED) {
                    Modifier.clickable { onPlayOffline() }
                } else {
                    Modifier
                }
            )
            .testTag("download_item_${item.id}")
    ) {
        Column(modifier = Modifier.padding(start = 10.dp, end = 2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = formattedTitle,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = statusText,
                        color = statusColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when (item.status) {
                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                        IconButton(
                            onClick = onPause,
                            modifier = Modifier.testTag("download_pause_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Pause,
                                contentDescription = "Pause",
                                tint = XtreamAmber,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier.testTag("download_cancel_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cancel",
                                tint = Color(0xFFEF5350),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    DownloadStatus.PAUSED, DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                        IconButton(
                            onClick = onResume,
                            modifier = Modifier.testTag("download_resume_${item.id}")
                        ) {
                            Icon(
                                imageVector = if (item.status == DownloadStatus.FAILED) Icons.Default.Refresh else Icons.Default.PlayArrow,
                                contentDescription = if (item.status == DownloadStatus.FAILED) "Retry" else "Resume",
                                tint = XtreamAmber,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier.testTag("download_delete_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = Color(0xFFEF5350),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    DownloadStatus.COMPLETED -> {
                        IconButton(
                            onClick = onPlayOffline,
                            modifier = Modifier.testTag("download_play_${item.id}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(LiveGreen),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Watch Offline",
                                    tint = Color.Black,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("download_delete_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = Color(0xFFEF5350),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (item.status != DownloadStatus.COMPLETED) {
                LinearProgressIndicator(
                    progress = { (item.progressPercent.coerceIn(0, 100) / 100f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp, bottom = 3.dp)
                        .height(2.5.dp)
                        .clip(CircleShape),
                    color = statusColor,
                    trackColor = Color(0xFF282319),
                    strokeCap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
private fun DownloadTaskCard(
    item: FastDownloadItem,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onPlayOffline: () -> Unit,
    onDelete: () -> Unit
) {
    val statusColor by animateColorAsState(
        targetValue = when (item.status) {
            DownloadStatus.COMPLETED -> LiveGreen
            DownloadStatus.DOWNLOADING -> XtreamAmber
            DownloadStatus.QUEUED -> Color(0xFF42A5F5)
            DownloadStatus.PAUSED -> Color(0xFFFFB74D)
            DownloadStatus.FAILED, DownloadStatus.CANCELLED -> Color(0xFFEF5350)
        },
        label = "dl_status_color"
    )

    val statusLine = when (item.status) {
        DownloadStatus.QUEUED -> "Queued"
        DownloadStatus.DOWNLOADING -> {
            val spd = if (item.speedBytesPerSec > 0L) "${DownloadController.formatSpeed(item.speedBytesPerSec)} • " else ""
            "$spd${item.progressPercent}%"
        }
        DownloadStatus.PAUSED -> "Paused • ${item.progressPercent}%"
        DownloadStatus.COMPLETED -> {
            if (item.totalBytes > 0L) "Offline • ${DownloadController.formatBytes(item.totalBytes)}" else "Offline"
        }
        DownloadStatus.FAILED -> item.errorMessage.ifBlank { "Failed" }
        DownloadStatus.CANCELLED -> "Cancelled"
    }

    Surface(
        color = XtreamSurfaceCard,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .border(0.8.dp, statusColor.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
            .testTag("download_item_${item.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(width = 56.dp, height = 76.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF18181E), Color(0xFF101014))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (item.posterUrl.isNotBlank()) {
                        val posterReq = rememberPosterImageRequest(
                            data = item.posterUrl,
                            widthPx = 220,
                            heightPx = 300
                        )
                        AsyncImage(
                            model = posterReq,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            error = painterResource(R.drawable.hero_banner_cinematic),
                            fallback = painterResource(R.drawable.hero_banner_cinematic),
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            tint = XtreamAmber.copy(alpha = 0.7f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = statusLine,
                        color = statusColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.totalBytes > 0L && item.status != DownloadStatus.COMPLETED) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${DownloadController.formatBytes(item.downloadedBytes)} / ${DownloadController.formatBytes(item.totalBytes)}",
                            color = XtreamTextMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            if (item.status != DownloadStatus.COMPLETED) {
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { (item.progressPercent.coerceIn(0, 100) / 100f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    color = statusColor,
                    trackColor = Color(0xFF282319),
                    strokeCap = StrokeCap.Round
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (item.status) {
                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                        OutlinedButton(
                            onClick = onPause,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("download_pause_${item.id}"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Pause, contentDescription = "Pause", tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pause", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF2B1C1E))
                                .testTag("download_cancel_${item.id}")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel", tint = Color(0xFFEF5350))
                        }
                    }

                    DownloadStatus.PAUSED, DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                        Button(
                            onClick = onResume,
                            colors = ButtonDefaults.buttonColors(containerColor = XtreamAmber, contentColor = Color.Black),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("download_resume_${item.id}")
                        ) {
                            Icon(
                                imageVector = if (item.status == DownloadStatus.FAILED) Icons.Default.Refresh else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (item.status == DownloadStatus.FAILED) "Retry" else "Resume",
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF2B1C1E))
                                .testTag("download_delete_${item.id}")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFEF5350))
                        }
                    }

                    DownloadStatus.COMPLETED -> {
                        Button(
                            onClick = onPlayOffline,
                            colors = ButtonDefaults.buttonColors(containerColor = LiveGreen, contentColor = Color.Black),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("download_play_${item.id}")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Play", fontWeight = FontWeight.Bold)
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF2B1C1E))
                                .testTag("download_delete_${item.id}")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFEF5350))
                        }
                    }
                }
            }
        }
    }
}
