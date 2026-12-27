package com.example.ui.livetv

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.CategoryScope
import com.example.data.model.MediaItem
import com.example.ui.MainViewModel
import com.example.ui.components.LiveChannelLogoBadge
import com.example.ui.components.PulsingLiveGoldBadge
import com.example.ui.components.TmdbErrorBannerCard
import com.example.ui.components.rememberPosterImageRequest
import kotlinx.coroutines.launch
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamBlack
import com.example.ui.theme.XtreamBorder
import com.example.ui.theme.XtreamBorderGlass
import com.example.ui.theme.XtreamGoldLight
import com.example.ui.theme.XtreamLiveGold
import com.example.ui.theme.XtreamSurfaceCard
import com.example.ui.theme.XtreamSurfaceElevated
import com.example.ui.theme.XtreamTextMuted
import com.example.ui.theme.XtreamTextPrimary
import com.example.ui.theme.XtreamTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveTvScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val categoryFilter by viewModel.liveTvCategory.collectAsState()
    val searchQuery by viewModel.liveTvSearchQuery.collectAsState()
    val roomWatchlist by viewModel.watchlist.collectAsState()
    val allChannels by viewModel.mediaRepository.liveChannelsFlow.collectAsState()
    val adminCategories by viewModel.mediaRepository.categoriesFlow.collectAsState()
    val remoteChannelIds by viewModel.mediaRepository.remoteChannelIds.collectAsState()
    val isIptvLoading by viewModel.mediaRepository.isIptvLoading.collectAsState()
    val isRefreshingCatalog by viewModel.isRefreshingCatalog.collectAsState()
    val cloudSyncError by viewModel.cloudSyncError.collectAsState()
    val isOnline by viewModel.isDeviceOnline.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    var ratingTargetChannel by remember { mutableStateOf<MediaItem?>(null) }
    var selectedStars by remember { mutableIntStateOf(5) }

    LaunchedEffect(adminCategories, categoryFilter) {
        if (categoryFilter != "ALL") {
            val activeLiveCategories = adminCategories
                .filter {
                    it.scope == CategoryScope.LIVE_TV ||
                        (it.scope == CategoryScope.ALL && !it.id.startsWith("builtin_"))
                }
                .map { it.name.trim() }
            if (activeLiveCategories.none { it.equals(categoryFilter, ignoreCase = true) }) {
                viewModel.setLiveTvCategory("ALL")
            }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshAllCatalogsFromCloud(includeTmdb = false)
    }

    val filteredChannels = remember(
        allChannels,
        remoteChannelIds,
        categoryFilter,
        searchQuery
    ) {
        allChannels.filter { channel ->
            val matchesCategory = categoryFilter == "ALL" ||
                channel.categories.any { it.contains(categoryFilter, ignoreCase = true) } ||
                channel.genres.any { it.contains(categoryFilter, ignoreCase = true) } ||
                channel.title.contains(categoryFilter, ignoreCase = true) ||
                channel.synopsis.contains(categoryFilter, ignoreCase = true) ||
                channel.currentShow.contains(categoryFilter, ignoreCase = true) ||
                channel.streamSource.contains(categoryFilter, ignoreCase = true) ||
                channel.cast.any { it.contains(categoryFilter, ignoreCase = true) }

            val matchesQuery = searchQuery.isBlank() ||
                channel.title.contains(searchQuery, ignoreCase = true) ||
                channel.networkOwner.contains(searchQuery, ignoreCase = true) ||
                channel.provider.contains(searchQuery, ignoreCase = true) ||
                channel.synopsis.contains(searchQuery, ignoreCase = true) ||
                channel.currentShow.contains(searchQuery, ignoreCase = true) ||
                channel.nextShow.contains(searchQuery, ignoreCase = true) ||
                channel.channelNumber.contains(searchQuery, ignoreCase = true) ||
                channel.language.contains(searchQuery, ignoreCase = true) ||
                channel.country.contains(searchQuery, ignoreCase = true) ||
                channel.streamSource.contains(searchQuery, ignoreCase = true) ||
                channel.genres.any { it.contains(searchQuery, ignoreCase = true) } ||
                channel.cast.any { it.contains(searchQuery, ignoreCase = true) }

            matchesCategory && matchesQuery
        }.sortedWith(
            compareByDescending<MediaItem> {
                remoteChannelIds.contains(it.id) || it.showFirstOnHome || it.id.startsWith("custom_")
            }
                .thenBy { if (it.homePriority > 0L) it.homePriority else Long.MAX_VALUE }
                .thenByDescending {
                    if (remoteChannelIds.contains(it.id) || it.showFirstOnHome || it.id.startsWith("custom_")) {
                        it.updatedAtMs
                    } else {
                        0L
                    }
                }
                .thenBy { it.title.trim().lowercase(java.util.Locale.ROOT) }
                .thenBy { it.id }
        )
    }

    val initialScroll = remember { viewModel.liveTvScrollState }
    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = initialScroll.firstVisibleItemIndex,
        initialFirstVisibleItemScrollOffset = initialScroll.firstVisibleItemScrollOffset
    )
    val hasFilteredChannels by rememberUpdatedState(filteredChannels.isNotEmpty())

    LaunchedEffect(gridState) {
        snapshotFlow { gridState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling && hasFilteredChannels) {
                viewModel.saveLiveTvScrollState(
                    gridState.firstVisibleItemIndex,
                    gridState.firstVisibleItemScrollOffset
                )
            }
        }
    }

    DisposableEffect(gridState) {
        onDispose {
            if (hasFilteredChannels) {
                viewModel.saveLiveTvScrollState(
                    gridState.firstVisibleItemIndex,
                    gridState.firstVisibleItemScrollOffset
                )
            }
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
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(XtreamLiveGold)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Live TV Guide",
                        style = MaterialTheme.typography.titleLarge,
                        color = XtreamTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "${filteredChannels.size} of ${allChannels.size} Channels",
                    style = MaterialTheme.typography.bodySmall,
                    color = XtreamTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            PulsingLiveGoldBadge(
                isLive = isOnline && (allChannels.isEmpty() || allChannels.any { it.isLive }),
                isSyncing = false,
                compact = false,
                modifier = Modifier.testTag("live_tv_header_badge")
            )
        }

        // Live Channel Search Input Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { viewModel.setLiveTvSearchQuery(it) },
            placeholder = {
                Text(
                    text = "Search channels, sports, network owner or showing content...",
                    style = MaterialTheme.typography.bodySmall,
                    color = XtreamTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search Channels",
                    tint = XtreamAmber
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { viewModel.setLiveTvSearchQuery("") },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = "Clear Search",
                            tint = XtreamTextMuted
                        )
                    }
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("live_tv_search_input"),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = XtreamAmber,
                unfocusedBorderColor = XtreamBorder,
                focusedTextColor = XtreamTextPrimary,
                unfocusedTextColor = XtreamTextPrimary,
                cursorColor = XtreamAmber,
                focusedContainerColor = XtreamSurfaceCard,
                unfocusedContainerColor = XtreamSurfaceCard
            ),
            shape = RoundedCornerShape(14.dp)
        )

        // Channel Genre / Category Filter Bar (Region & Language chips intentionally removed)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val categories = remember(adminCategories) {
                val dynamicLiveNames = adminCategories
                    .filter {
                        it.scope == CategoryScope.LIVE_TV ||
                            (it.scope == CategoryScope.ALL && !it.id.startsWith("builtin_"))
                    }
                    .sortedBy { it.order }
                    .map { it.name.trim() }
                    .filter { it.isNotEmpty() }
                (listOf("ALL") + dynamicLiveNames).distinctBy { it.lowercase() }
            }

            categories.forEach { cat ->
                val isSelected = categoryFilter == cat
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) XtreamAmber else XtreamSurfaceCard)
                        .border(
                            1.dp,
                            if (isSelected) XtreamAmber else XtreamBorder,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { viewModel.setLiveTvCategory(cat) }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("filter_chip_$cat"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (cat == "ALL") "All Genres" else cat,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) Color.Black else XtreamTextPrimary,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        // Live Channels Square Grid (pure vertical scroll, logo + name only)
        PullToRefreshBox(
            isRefreshing = false,
            onRefresh = { viewModel.refreshLiveTvChannels() },
            indicator = {},
            modifier = Modifier
                .fillMaxSize()
                .testTag("live_tv_pull_refresh")
        ) {
            val uniqueChannels = remember(filteredChannels) { filteredChannels.distinctBy { it.id } }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 104.dp),
                state = gridState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("live_tv_lazy_column"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp, top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val activeCloudError = cloudSyncError
                if (isOnline && !activeCloudError.isNullOrBlank()) {
                    item(
                        key = "live_tv_cloud_sync_error_item",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        TmdbErrorBannerCard(
                            title = "Live TV Cloud Sync Issue",
                            message = activeCloudError,
                            onRetry = { viewModel.retryCloudSync() },
                            cardTag = "live_tv_cloud_sync_error_banner",
                            retryTag = "live_tv_cloud_sync_retry_button"
                        )
                    }
                }
                when {
                    allChannels.isEmpty() -> {
                        item(
                            key = "live_tv_empty_offline",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp)
                                    .testTag("live_tv_empty_state"),
                                color = XtreamSurfaceCard,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, XtreamBorder)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tv,
                                        contentDescription = "No channels available",
                                        tint = XtreamAmber,
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "No Live Channels Available",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = XtreamTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    uniqueChannels.isEmpty() -> {
                        item(
                            key = "live_tv_no_matches",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp),
                                color = XtreamSurfaceCard,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, XtreamBorder)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tv,
                                        contentDescription = null,
                                        tint = XtreamTextMuted,
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = if (searchQuery.isNotBlank()) {
                                            "No channels match \"$searchQuery\""
                                        } else {
                                            "No channels match the selected filters"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = XtreamTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        itemsIndexed(
                            items = uniqueChannels,
                            key = { idx, channel -> "livetv_${channel.id}_$idx" }
                        ) { _, channel ->
                            LiveChannelSquareTile(
                                channel = channel,
                                onWatchClick = { viewModel.openPlayer(channel) },
                                onLogoLoadFailed = { failedId ->
                                    if (failedId.startsWith("iptv_")) {
                                        viewModel.mediaRepository.markChannelLogoFailed(failedId)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    val targetForRating = ratingTargetChannel
    if (targetForRating != null) {
        AlertDialog(
            onDismissRequest = { ratingTargetChannel = null },
            containerColor = XtreamSurfaceCard,
            titleContentColor = XtreamTextPrimary,
            textContentColor = XtreamTextSecondary,
            modifier = Modifier.testTag("rate_channel_dialog"),
            title = {
                Text(
                    text = "Rate ${targetForRating.title}",
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column {
                    Text(
                        text = "Network: ${targetForRating.networkOwner.ifBlank { targetForRating.provider.ifBlank { "XtreamGO Broadcast" } }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = XtreamGoldLight
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Now Showing: ${targetForRating.currentShow.ifBlank { "24/7 Live Broadcast" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = XtreamTextMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        (1..5).forEach { star ->
                            IconButton(
                                onClick = { selectedStars = star },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("rate_star_$star")
                            ) {
                                Icon(
                                    imageVector = if (star <= selectedStars) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "Rate $star stars",
                                    tint = if (star <= selectedStars) XtreamAmber else XtreamTextMuted,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Selected: $selectedStars / 5 Stars (${"%.1f".format(selectedStars * 2.0)} / 10)",
                        style = MaterialTheme.typography.labelMedium,
                        color = XtreamAmber,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.rateLiveChannel(targetForRating.id, selectedStars)
                        ratingTargetChannel = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = XtreamAmber,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier.testTag("rate_channel_submit")
                ) {
                    Text("Save Rating", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { ratingTargetChannel = null }) {
                    Text("Cancel", color = XtreamTextMuted)
                }
            }
        )
    }
}

@Composable
fun LiveChannelSquareTile(
    channel: MediaItem,
    onWatchClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLogoLoadFailed: ((String) -> Unit)? = null
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, XtreamBorder, RoundedCornerShape(16.dp))
            .clickable { onWatchClick() }
            .testTag("live_channel_${channel.id}"),
        color = XtreamSurfaceCard.copy(alpha = 0.94f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            LiveChannelLogoBadge(
                channel = channel,
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(1f)
                    .padding(4.dp),
                onLogoLoadFailed = onLogoLoadFailed
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = channel.title,
                style = MaterialTheme.typography.labelSmall,
                color = XtreamTextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun LiveChannelCard(
    channel: MediaItem,
    onWatchClick: () -> Unit,
    onInfoClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSaved: Boolean = false,
    isBackendSyncing: Boolean = false,
    isBackendSynced: Boolean = false,
    onBookmarkClick: () -> Unit = {},
    onRateClick: () -> Unit = {},
    onLogoLoadFailed: ((String) -> Unit)? = null
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, XtreamBorder, RoundedCornerShape(16.dp))
            .clickable { onWatchClick() }
            .testTag("live_channel_${channel.id}"),
        color = XtreamSurfaceCard.copy(alpha = 0.94f)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Channel Backdrop with Logo, Live Badge, Rating & Channel Title
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(134.dp)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF18181E), XtreamBlack)
                        )
                    )
            ) {
                val backdropCandidate = channel.backdropUrl.ifBlank { channel.posterUrl }
                if (backdropCandidate.isNotBlank()) {
                    val backdropReq = rememberPosterImageRequest(
                        data = backdropCandidate,
                        widthPx = 640,
                        heightPx = 360
                    )
                    AsyncImage(
                        model = backdropReq,
                        contentDescription = channel.title,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(if (backdropCandidate == channel.posterUrl) 0.22f else 1f),
                        contentScale = ContentScale.Crop
                    )
                }

                // Dark Vignette Gradient
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.35f),
                                    Color.Black.copy(alpha = 0.90f)
                                )
                            )
                        )
                )

                // LIVE Pulsing Gold Badge synced automatically with backend channel status
                Box(
                    modifier = Modifier
                        .padding(10.dp)
                        .align(Alignment.TopStart)
                ) {
                    PulsingLiveGoldBadge(
                        isLive = channel.isLive,
                        isSyncing = false,
                        compact = false,
                        modifier = Modifier.testTag("live_card_badge_${channel.id}")
                    )
                }

                // Top Right: Interactive Rating Chip
                Box(
                    modifier = Modifier
                        .padding(10.dp)
                        .align(Alignment.TopEnd)
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clickable(onClick = onRateClick)
                        .testTag("rate_channel_${channel.id}"),
                    contentAlignment = Alignment.TopEnd
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(0.8.dp, XtreamAmber.copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = "Rate ${channel.title}",
                                tint = XtreamAmber,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "${channel.rating}",
                                color = XtreamGoldLight,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                // Channel Logo graphic & Channel Title
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LiveChannelLogoBadge(
                        channel = channel,
                        modifier = Modifier.size(52.dp),
                        onLogoLoadFailed = onLogoLoadFailed
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    Text(
                        text = channel.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Compact Action Row (min 48.dp touch targets, no short details clutter)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBookmarkClick,
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .background(
                                if (isSaved) XtreamAmber.copy(alpha = 0.2f) else XtreamSurfaceElevated,
                                RoundedCornerShape(10.dp)
                            )
                            .border(
                                0.8.dp,
                                if (isSaved) XtreamAmber else Color.Transparent,
                                RoundedCornerShape(10.dp)
                            )
                            .testTag("bookmark_channel_${channel.id}")
                    ) {
                        Icon(
                            imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = if (isSaved) "In Watchlist" else "Save to Watchlist",
                            tint = if (isSaved) XtreamAmber else XtreamTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = onInfoClick,
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .background(XtreamSurfaceElevated, RoundedCornerShape(10.dp))
                            .testTag("info_channel_${channel.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Channel Details",
                            tint = XtreamTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Button(
                    onClick = onWatchClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = XtreamAmber,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("watch_channel_${channel.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Watch",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black
                    )
                }
            }
        }
    }
}
