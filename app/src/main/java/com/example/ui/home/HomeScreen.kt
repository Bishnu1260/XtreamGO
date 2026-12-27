package com.example.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.painterResource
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
import com.example.data.model.MediaType
import com.example.data.remote.TmdbCastRepository
import com.example.ui.MainViewModel
import com.example.ui.Screen
import com.example.ui.TmdbCatalogUiState
import com.example.ui.components.CinematicHeader
import com.example.ui.components.TmdbErrorBannerCard
import com.example.ui.components.VerifiedVBadge
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamBlack
import com.example.ui.theme.XtreamBorder
import com.example.ui.theme.XtreamGoldLight
import com.example.ui.theme.XtreamSurfaceCard
import com.example.ui.theme.XtreamTextPrimary
import com.example.ui.theme.XtreamTextSecondary
import com.example.util.CleanHeroPosterTransformation
import com.example.util.PosterFocalPoint

private val HomeBackgroundBrush = Brush.verticalGradient(
    0.0f to Color(0xFF18181E),
    0.28f to Color(0xFF0A0A0C),
    1.0f to XtreamBlack
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val announcement by viewModel.mediaRepository.announcement.collectAsState()
    val userProfile by viewModel.userProfile.collectAsState()
    val cloudSyncError by viewModel.cloudSyncError.collectAsState()
    val isOnline by viewModel.isDeviceOnline.collectAsState()

    val allMovies by viewModel.mediaRepository.moviesFlow.collectAsState()
    val allShortDramas by viewModel.mediaRepository.shortDramasFlow.collectAsState()
    val trendingItems by viewModel.mediaRepository.trendingFlow.collectAsState()
    val pinnedFeaturedItems by viewModel.mediaRepository.pinnedFeaturedFlow.collectAsState()
    val liveChannels by viewModel.mediaRepository.liveChannelsFlow.collectAsState()
    val adminCategories by viewModel.mediaRepository.categoriesFlow.collectAsState()
    val adminAddedIds by viewModel.mediaRepository.adminAddedIdsFlow.collectAsState()

    val tmdbUiState by viewModel.homeTmdbUiState.collectAsState()
    val trendingTodayTmdb by viewModel.trendingTodayTmdb.collectAsState()
    val trendingTmdbMovies by viewModel.trendingTmdbMovies.collectAsState()
    val topRatedTmdbMovies by viewModel.topRatedTmdbMovies.collectAsState()
    val topRatedSeriesTmdb by viewModel.topRatedSeriesTmdb.collectAsState()
    val bollywoodMoviesTmdb by viewModel.bollywoodMoviesTmdb.collectAsState()
    val hindiPicksTmdb by viewModel.hindiPicksTmdb.collectAsState()
    val topRatedShortDramasTmdb by viewModel.topRatedShortDramasTmdb.collectAsState()
    val upcomingTmdbMovies by viewModel.upcomingTmdbMovies.collectAsState()
    val enrichedTmdbDetailBanners by viewModel.enrichedTmdbDetailBanners.collectAsState()
    val allAutoTmdbMovies by viewModel.allAutoTmdbMovies.collectAsState()
    val fastDownloads by viewModel.fastDownloads.collectAsState()
    val downloadsByMediaId = remember(fastDownloads) {
        fastDownloads.groupBy { it.mediaId.ifBlank { it.id } }
    }

    var viewAllPayload by remember { mutableStateOf<HomeViewAllPayload?>(null) }

    val nonAnimeMovies = remember(allMovies, adminAddedIds, isOnline) {
        allMovies.filter {
            !TmdbCastRepository.isAnimeItem(it) &&
                (adminAddedIds.contains(it.id) || it.id.startsWith("admin_") || isOnline || (it.tmdbId == null && !it.id.startsWith("tmdb_")))
        }
    }
    val nonAnimeTrending = remember(trendingItems, adminAddedIds, isOnline) {
        trendingItems.filter {
            !TmdbCastRepository.isAnimeItem(it) &&
                (adminAddedIds.contains(it.id) || it.id.startsWith("admin_") || isOnline || (it.tmdbId == null && !it.id.startsWith("tmdb_")))
        }
    }
    val nonAnimeShortDramas = remember(allShortDramas, adminAddedIds, isOnline) {
        allShortDramas.filter {
            !TmdbCastRepository.isAnimeItem(it) &&
                (adminAddedIds.contains(it.id) || it.id.startsWith("admin_") || isOnline || (it.tmdbId == null && !it.id.startsWith("tmdb_")))
        }
    }
    val nonAnimePinnedFeatured = remember(pinnedFeaturedItems, adminAddedIds, isOnline) {
        pinnedFeaturedItems.filter {
            it.pinSection.equals("SPOTLIGHT", ignoreCase = true) &&
                !TmdbCastRepository.isAnimeItem(it) &&
                (adminAddedIds.contains(it.id) || it.id.startsWith("admin_") || isOnline || (it.tmdbId == null && !it.id.startsWith("tmdb_")))
        }
    }
    val activeTmdbPool = remember(allAutoTmdbMovies, isOnline) {
        if (isOnline) allAutoTmdbMovies else emptyList()
    }
    val allVodPool = remember(nonAnimeMovies, nonAnimeShortDramas, nonAnimeTrending, activeTmdbPool) {
        (nonAnimeMovies + nonAnimeShortDramas + nonAnimeTrending + activeTmdbPool)
            .filter { !it.isLive && it.type != MediaType.LIVE_TV && !TmdbCastRepository.isAnimeItem(it) }
            .distinctBy { it.id }
    }
    val latestAdminReleases = remember(nonAnimeMovies, nonAnimeShortDramas, nonAnimeTrending, adminAddedIds) {
        (nonAnimeMovies + nonAnimeShortDramas + nonAnimeTrending)
            .filter {
                !it.isLive &&
                    it.type != MediaType.LIVE_TV &&
                    !TmdbCastRepository.isAnimeItem(it) &&
                    (adminAddedIds.contains(it.id) || it.id.startsWith("admin_"))
            }
            .distinctBy { it.id }
            .sortedByDescending { maxOf(it.updatedAtMs, it.createdAtMs) }
    }

    LaunchedEffect(isOnline) {
        if (isOnline) {
            viewModel.loadTrendingTmdbMovies(forceRefresh = false)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshAllCatalogsFromCloud(includeTmdb = false)
    }

    val initialHomeScroll = remember { viewModel.homeScrollState }
    val homeListState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialHomeScroll.firstVisibleItemIndex,
        initialFirstVisibleItemScrollOffset = initialHomeScroll.firstVisibleItemScrollOffset
    )
    LaunchedEffect(homeListState) {
        snapshotFlow { homeListState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling) {
                viewModel.saveHomeScrollState(
                    homeListState.firstVisibleItemIndex,
                    homeListState.firstVisibleItemScrollOffset
                )
            }
        }
    }
    DisposableEffect(homeListState) {
        onDispose {
            viewModel.saveHomeScrollState(
                homeListState.firstVisibleItemIndex,
                homeListState.firstVisibleItemScrollOffset
            )
        }
    }

    // 1. Single Static Hero Banner (#1 Featured / Pinned HERO or top feature)
    val heroItem = remember(
        nonAnimeTrending,
        nonAnimeMovies,
        nonAnimeShortDramas,
        adminAddedIds,
        trendingTodayTmdb,
        trendingTmdbMovies,
        activeTmdbPool,
        enrichedTmdbDetailBanners,
        isOnline
    ) {
        val enrichedByKey = if (isOnline) {
            enrichedTmdbDetailBanners
                .mapNotNull { m -> m.tmdbId?.let { id -> "${m.mediaKind}_$id" to m } }
                .toMap()
        } else {
            emptyMap()
        }
        val tmdbFeaturePool = if (isOnline) {
            (trendingTodayTmdb + trendingTmdbMovies + activeTmdbPool)
                .filter { !TmdbCastRepository.isAnimeItem(it) && (it.posterUrl.isNotBlank() || it.backdropUrl.isNotBlank()) }
                .distinctBy { "${it.mediaKind}_${it.tmdbId ?: it.id.hashCode()}" }
        } else {
            emptyList()
        }
        val baseAll = (nonAnimeTrending + nonAnimeMovies + nonAnimeShortDramas)
            .filter { !it.isLive && it.type != MediaType.LIVE_TV }
            .distinctBy { it.id }
        val pinnedHigh = baseAll
            .filter { it.showFirstOnHome && !it.pinSection.equals("SPOTLIGHT", ignoreCase = true) }
            .sortedWith(
                compareByDescending<MediaItem> { adminAddedIds.contains(it.id) }
                    .thenBy { if (it.pinOrder > 0) it.pinOrder else Int.MAX_VALUE }
                    .thenByDescending { it.homePriority }
                    .thenByDescending { maxOf(it.updatedAtMs, it.createdAtMs) }
            )
        val picked = pinnedHigh.firstOrNull()
            ?: tmdbFeaturePool.firstOrNull()
        picked?.let { item ->
            val key = item.tmdbId?.let { "${item.mediaKind}_$it" }
            val enriched = if (key != null) enrichedByKey[key] else null
            if (enriched != null && enriched.cleanPosterUrl.isNotBlank()) {
                item.copy(cleanPosterUrl = enriched.cleanPosterUrl)
            } else {
                item
            }
        }
    }

    // 2. Trending Movies (prioritize untagged admin movies so newly added titles are always visible)
    val trendingMoviesList = remember(adminAddedIds, trendingTmdbMovies, trendingTodayTmdb, nonAnimeTrending, nonAnimeMovies, isOnline) {
        val tmdbPart = if (isOnline) trendingTmdbMovies + trendingTodayTmdb.filter { it.type == MediaType.MOVIE } else emptyList()
        val untaggedAdminMovies = (nonAnimeTrending + nonAnimeMovies)
            .filter {
                !it.isLive &&
                    it.type == MediaType.MOVIE &&
                    !TmdbCastRepository.isAnimeItem(it) &&
                    (adminAddedIds.contains(it.id) || it.id.startsWith("admin_")) &&
                    it.categories.isEmpty()
            }
            .sortedByDescending { maxOf(it.updatedAtMs, it.createdAtMs) }
        val baseMovies = (tmdbPart + nonAnimeTrending.filter { it.type == MediaType.MOVIE } + nonAnimeMovies)
            .filter {
                !it.isLive &&
                    it.type != MediaType.LIVE_TV &&
                    !TmdbCastRepository.isAnimeItem(it) &&
                    !adminAddedIds.contains(it.id) &&
                    !it.id.startsWith("admin_")
            }
        (untaggedAdminMovies + baseMovies)
            .distinctBy { "${it.mediaKind}_${it.tmdbId ?: it.id.hashCode()}" }
    }

    // 3. Top Rated Content (include untagged admin items so saved titles are never hidden)
    val topRatedContentList = remember(
        adminAddedIds,
        topRatedTmdbMovies,
        topRatedSeriesTmdb,
        topRatedShortDramasTmdb,
        nonAnimeMovies,
        nonAnimeShortDramas,
        isOnline
    ) {
        val tmdbPart = if (isOnline) topRatedTmdbMovies + topRatedSeriesTmdb + topRatedShortDramasTmdb else emptyList()
        (nonAnimeMovies + nonAnimeShortDramas + tmdbPart)
            .filter {
                val isAdminItem = adminAddedIds.contains(it.id) || it.id.startsWith("admin_")
                !it.isLive &&
                    it.type != MediaType.LIVE_TV &&
                    !TmdbCastRepository.isAnimeItem(it) &&
                    (!isAdminItem || it.categories.isEmpty())
            }
            .distinctBy { "${it.mediaKind}_${it.tmdbId ?: it.id.hashCode()}" }
            .sortedByDescending { it.rating }
    }

    // 4. Bollywood (include untagged Hindi/IN admin movies)
    val bollywoodList = remember(adminAddedIds, bollywoodMoviesTmdb, hindiPicksTmdb, nonAnimeMovies, isOnline) {
        val tmdbPart = if (isOnline) bollywoodMoviesTmdb + hindiPicksTmdb.filter { it.type == MediaType.MOVIE } else emptyList()
        (nonAnimeMovies.filter {
            it.language.contains("Hindi", ignoreCase = true) ||
                it.country.equals("IN", ignoreCase = true)
        } + tmdbPart)
            .filter {
                val isAdminItem = adminAddedIds.contains(it.id) || it.id.startsWith("admin_")
                !it.isLive &&
                    it.type != MediaType.LIVE_TV &&
                    !TmdbCastRepository.isAnimeItem(it) &&
                    (!isAdminItem || it.categories.isEmpty())
            }
            .distinctBy { "${it.mediaKind}_${it.tmdbId ?: it.id.hashCode()}" }
    }

    // 5. Hindi Dubbed Movie (Strictly Admin-added content only)

    // 6. Short Dramas (prioritize untagged admin short dramas)
    val shortDramasList = remember(adminAddedIds, topRatedShortDramasTmdb, nonAnimeTrending, nonAnimeShortDramas, isOnline) {
        val trendingDramas = nonAnimeTrending.filter { it.type == MediaType.SHORT_DRAMA }
        val tmdbPart = if (isOnline) topRatedShortDramasTmdb else emptyList()
        val untaggedAdminDramas = (trendingDramas + nonAnimeShortDramas)
            .filter {
                !it.isLive &&
                    !TmdbCastRepository.isAnimeItem(it) &&
                    (adminAddedIds.contains(it.id) || it.id.startsWith("admin_")) &&
                    it.categories.isEmpty()
            }
            .sortedByDescending { maxOf(it.updatedAtMs, it.createdAtMs) }
        val baseDramas = (trendingDramas + nonAnimeShortDramas + tmdbPart)
            .filter {
                !it.isLive &&
                    it.type != MediaType.LIVE_TV &&
                    !TmdbCastRepository.isAnimeItem(it) &&
                    !adminAddedIds.contains(it.id) &&
                    !it.id.startsWith("admin_")
            }
        (untaggedAdminDramas + baseDramas)
            .distinctBy { "${it.mediaKind}_${it.tmdbId ?: it.id.hashCode()}" }
    }

    // 7. Upcoming Movies (include untagged admin movies with year >= 2026)
    val upcomingMoviesList = remember(adminAddedIds, upcomingTmdbMovies, nonAnimeMovies, isOnline) {
        val tmdbPart = if (isOnline) upcomingTmdbMovies else emptyList()
        (nonAnimeMovies.filter { (it.year.toIntOrNull() ?: 0) >= 2026 } + tmdbPart)
            .filter {
                val isAdminItem = adminAddedIds.contains(it.id) || it.id.startsWith("admin_")
                !it.isLive &&
                    it.type != MediaType.LIVE_TV &&
                    !TmdbCastRepository.isAnimeItem(it) &&
                    (!isAdminItem || it.categories.isEmpty())
            }
            .distinctBy { "${it.mediaKind}_${it.tmdbId ?: it.id.hashCode()}" }
    }

    val precomputedCategories = remember(
        adminCategories,
        allVodPool,
        adminAddedIds
    ) {
        adminCategories
            .filter { it.scope != CategoryScope.LIVE_TV }
            .sortedBy { it.order }
            .map { category ->
                val tagged = allVodPool.filter { item ->
                    val scopeMatches = when (category.scope) {
                        CategoryScope.ALL -> true
                        CategoryScope.MOVIE -> item.type == MediaType.MOVIE
                        CategoryScope.SHORT_DRAMA -> item.type == MediaType.SHORT_DRAMA
                        CategoryScope.LIVE_TV -> false
                    }
                    if (!scopeMatches) return@filter false
                    val isAdminManaged = adminAddedIds.contains(item.id) || item.id.startsWith("admin_")
                    if (isAdminManaged) {
                        item.categories.any { it.equals(category.name, ignoreCase = true) } ||
                            (item.categories.isEmpty() && category.id != "builtin_hindi_dubbed" && item.genres.any { it.equals(category.name, ignoreCase = true) })
                    } else {
                        item.categories.any { it.equals(category.name, ignoreCase = true) } ||
                            item.genres.any { it.equals(category.name, ignoreCase = true) }
                    }
                }
                category to tagged
            }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(HomeBackgroundBrush)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideScreen = maxWidth >= 600.dp
            val posterCardWidth = if (isWideScreen) 158.dp else 136.dp
            val landscapeCardWidth = if (isWideScreen) 296.dp else 256.dp

            Column(modifier = Modifier.fillMaxSize()) {
                CinematicHeader(
                    userName = userProfile.displayName.ifBlank { "Viewer" },
                    locationTag = "4K Ultra HD",
                    avatarUrl = userProfile.avatarUrl,
                    downloadCount = fastDownloads.size,
                    onAvatarClick = { viewModel.navigateTo(Screen.PROFILE) },
                    onDownloadClick = { viewModel.navigateTo(Screen.DOWNLOADS) },
                    showFilterButton = false
                )

                PullToRefreshBox(
                    isRefreshing = false,
                    onRefresh = { viewModel.refreshAllCatalogsFromCloud(includeTmdb = true, bypassCooldown = true) },
                    indicator = {},
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("home_pull_refresh")
                ) {
                    LazyColumn(
                        state = homeListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("home_lazy_column"),
                        contentPadding = PaddingValues(bottom = 96.dp)
                    ) {


                    val activeCloudError = cloudSyncError
                    if (isOnline && !activeCloudError.isNullOrBlank()) {
                        item(key = "home_cloud_sync_error_item") {
                            TmdbErrorBannerCard(
                                title = "Cloud Catalog Sync Issue",
                                message = activeCloudError,
                                onRetry = { viewModel.retryCloudSync() },
                                cardTag = "home_cloud_sync_error_banner",
                                retryTag = "home_cloud_sync_retry_button"
                            )
                        }
                    }

                    // 1. Single Static 1:1.4 Hero Banner
                    val activeHero = heroItem
                    if (activeHero != null || allVodPool.isEmpty() || (isOnline && tmdbUiState is TmdbCatalogUiState.Error)) {
                        item(key = "home_hero_banner") {
                            if (activeHero == null) {
                                if (isOnline && tmdbUiState is TmdbCatalogUiState.Error) {
                                    val err = tmdbUiState as TmdbCatalogUiState.Error
                                    TmdbErrorBannerCard(
                                        title = "Catalog Sync Issue",
                                        message = err.message,
                                        onRetry = { viewModel.loadTrendingTmdbMovies(forceRefresh = true) },
                                        cardTag = "home_tmdb_error_card",
                                        retryTag = "home_tmdb_retry_button"
                                    )
                                } else {
                                    HomeEmptyCatalogCard(
                                        onOpenLiveTv = { viewModel.navigateTo(Screen.LIVE_TV) }
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    SingleHeroBannerSection(
                                        media = activeHero,
                                        onWatchClick = { media ->
                                            if (media.videoUrl.isNotBlank() || media.episodes.isNotEmpty() || media.externalPackageName.isNotBlank()) {
                                                viewModel.openPlayer(media)
                                            } else {
                                                viewModel.openDetail(media)
                                            }
                                        },
                                        onDetailsClick = { media -> viewModel.openDetail(media) },
                                        modifier = if (isWideScreen) Modifier.widthIn(max = 520.dp) else Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }



                    // Admin Pinned / Featured Row (Real-Time Synced)
                    if (nonAnimePinnedFeatured.isNotEmpty()) {
                        item(key = "home_pinned_featured_row") {
                            HomePosterCarouselSection(
                                title = "Pinned / Featured",
                                sectionKey = "pinned_featured",
                                items = nonAnimePinnedFeatured.take(18),
                                onItemClick = { viewModel.openDetail(it) },
                                onViewAllClick = {
                                    viewAllPayload = HomeViewAllPayload(
                                        title = "Pinned / Featured",
                                        items = nonAnimePinnedFeatured
                                    )
                                },
                                viewAllTag = "view_all_pinned_featured",
                                cardWidth = posterCardWidth,
                                downloadsByMediaId = downloadsByMediaId,
                                modifier = Modifier.testTag("home_pinned_featured_section")
                            )
                        }
                    }

                    // Latest Added row ensures every admin/TMDB-saved title appears immediately on Home
                    if (latestAdminReleases.isNotEmpty()) {
                        item(key = "home_latest_added_row") {
                            HomePosterCarouselSection(
                                title = "Latest Added",
                                sectionKey = "latest_added",
                                items = latestAdminReleases.take(18),
                                onItemClick = { viewModel.openDetail(it) },
                                onViewAllClick = {
                                    viewAllPayload = HomeViewAllPayload(
                                        title = "Latest Added",
                                        items = latestAdminReleases
                                    )
                                },
                                viewAllTag = "view_all_latest_added",
                                cardWidth = posterCardWidth,
                                downloadsByMediaId = downloadsByMediaId,
                                modifier = Modifier.testTag("home_latest_added_section")
                            )
                        }
                    }

                    // Dynamic Home Rows controlled in real time by Admin Manage Categories
                    if (isOnline && tmdbUiState is TmdbCatalogUiState.Error && heroItem != null) {
                        item(key = "home_trending_error_banner") {
                            val err = tmdbUiState as TmdbCatalogUiState.Error
                            TmdbErrorBannerCard(
                                title = "Could Not Refresh Movies",
                                message = err.message,
                                onRetry = { viewModel.loadTrendingTmdbMovies(forceRefresh = true) },
                                cardTag = "home_tmdb_error_card",
                                retryTag = "home_tmdb_retry_button"
                            )
                        }
                    }

                    precomputedCategories.forEach { (category, taggedItems) ->
                        when (category.id) {
                                "builtin_trending" -> {
                                    val combined = (taggedItems + trendingMoviesList)
                                        .distinctBy { "${it.mediaKind}_${it.tmdbId ?: it.id.hashCode()}" }
                                    if (combined.isNotEmpty()) {
                                        item(key = "home_cat_${category.id}") {
                                            HomePosterCarouselSection(
                                                title = category.name,
                                                sectionKey = "trending_movies",
                                                items = combined.take(18),
                                                onItemClick = { viewModel.openDetail(it) },
                                                onViewAllClick = {
                                                    viewAllPayload = HomeViewAllPayload(
                                                        title = category.name,
                                                        items = combined
                                                    )
                                                },
                                                viewAllTag = "view_all_trending_movies",
                                                cardWidth = posterCardWidth,
                                                downloadsByMediaId = downloadsByMediaId,
                                                modifier = Modifier.testTag("home_trending_section")
                                            )
                                        }
                                    }
                                }

                                "builtin_top_rated" -> {
                                    val combined = (taggedItems + topRatedContentList)
                                        .distinctBy { "${it.mediaKind}_${it.tmdbId ?: it.id.hashCode()}" }
                                    if (combined.isNotEmpty()) {
                                        item(key = "home_cat_${category.id}") {
                                            HomePosterCarouselSection(
                                                title = category.name,
                                                sectionKey = "top_rated_content",
                                                items = combined.take(18),
                                                onItemClick = { viewModel.openDetail(it) },
                                                onViewAllClick = {
                                                    viewAllPayload = HomeViewAllPayload(
                                                        title = category.name,
                                                        items = combined
                                                    )
                                                },
                                                viewAllTag = "view_all_top_rated_content",
                                                cardWidth = posterCardWidth,
                                                downloadsByMediaId = downloadsByMediaId,
                                                modifier = Modifier.testTag("home_top_rated_content_section")
                                            )
                                        }
                                    }
                                }

                                "builtin_bollywood" -> {
                                    val combined = (taggedItems + bollywoodList)
                                        .distinctBy { "${it.mediaKind}_${it.tmdbId ?: it.id.hashCode()}" }
                                    if (combined.isNotEmpty()) {
                                        item(key = "home_cat_${category.id}") {
                                            HomePosterCarouselSection(
                                                title = category.name,
                                                sectionKey = "bollywood",
                                                items = combined.take(18),
                                                onItemClick = { viewModel.openDetail(it) },
                                                onViewAllClick = {
                                                    viewAllPayload = HomeViewAllPayload(
                                                        title = category.name,
                                                        items = combined
                                                    )
                                                },
                                                viewAllTag = "view_all_bollywood",
                                                cardWidth = posterCardWidth,
                                                downloadsByMediaId = downloadsByMediaId,
                                                modifier = Modifier.testTag("home_bollywood_section")
                                            )
                                        }
                                    }
                                }

                                "builtin_hindi_dubbed" -> {
                                    val adminOnlyItems = taggedItems
                                        .filter { adminAddedIds.contains(it.id) || it.id.startsWith("admin_") }
                                        .distinctBy { it.id }
                                    if (adminOnlyItems.isNotEmpty()) {
                                        item(key = "home_cat_${category.id}") {
                                            HomePosterCarouselSection(
                                                title = category.name,
                                                sectionKey = "hindi_dubbed",
                                                items = adminOnlyItems.take(18),
                                                onItemClick = { viewModel.openDetail(it) },
                                                onViewAllClick = {
                                                    viewAllPayload = HomeViewAllPayload(
                                                        title = category.name,
                                                        items = adminOnlyItems
                                                    )
                                                },
                                                viewAllTag = "view_all_hindi_dubbed",
                                                cardWidth = posterCardWidth,
                                                downloadsByMediaId = downloadsByMediaId,
                                                modifier = Modifier.testTag("home_hindi_dubbed_section")
                                            )
                                        }
                                    }
                                }

                                "builtin_short_dramas" -> {
                                    val combined = (taggedItems + shortDramasList)
                                        .distinctBy { "${it.mediaKind}_${it.tmdbId ?: it.id.hashCode()}" }
                                    if (combined.isNotEmpty()) {
                                        item(key = "home_cat_${category.id}") {
                                            HomePosterCarouselSection(
                                                title = category.name,
                                                sectionKey = "short_dramas",
                                                items = combined.take(18),
                                                onItemClick = { viewModel.openDetail(it) },
                                                onViewAllClick = {
                                                    viewAllPayload = HomeViewAllPayload(
                                                        title = category.name,
                                                        items = combined
                                                    )
                                                },
                                                viewAllTag = "view_all_short_dramas",
                                                cardWidth = posterCardWidth,
                                                downloadsByMediaId = downloadsByMediaId,
                                                modifier = Modifier.testTag("home_short_dramas_section")
                                            )
                                        }
                                    }
                                }

                                "builtin_upcoming" -> {
                                    val combined = (taggedItems + upcomingMoviesList)
                                        .distinctBy { "${it.mediaKind}_${it.tmdbId ?: it.id.hashCode()}" }
                                    if (combined.isNotEmpty()) {
                                        item(key = "home_cat_${category.id}") {
                                            HomeUpcomingLandscapeCarouselSection(
                                                title = category.name,
                                                sectionKey = "upcoming_movies",
                                                items = combined.take(18),
                                                onItemClick = { viewModel.openDetail(it) },
                                                onViewAllClick = {
                                                    viewAllPayload = HomeViewAllPayload(
                                                        title = category.name,
                                                        items = combined,
                                                        isLandscape = true
                                                    )
                                                },
                                                viewAllTag = "view_all_upcoming_movies",
                                                cardWidth = landscapeCardWidth,
                                                modifier = Modifier.testTag("home_upcoming_releases_section")
                                            )
                                        }
                                    }
                                }

                                else -> {
                                    if (taggedItems.isNotEmpty()) {
                                        item(key = "home_custom_category_${category.id}") {
                                            HomePosterCarouselSection(
                                                title = category.name,
                                                sectionKey = "custom_${category.id}",
                                                items = taggedItems.take(18),
                                                onItemClick = { viewModel.openDetail(it) },
                                                onViewAllClick = {
                                                    viewAllPayload = HomeViewAllPayload(
                                                        title = category.name,
                                                        items = taggedItems
                                                    )
                                                },
                                                viewAllTag = "view_all_custom_${category.id}",
                                                cardWidth = posterCardWidth,
                                                downloadsByMediaId = downloadsByMediaId,
                                                modifier = Modifier.testTag("home_custom_category_${category.id}_section")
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

        val activeViewAll = viewAllPayload
        if (activeViewAll != null) {
            HomeViewAllModal(
                payload = activeViewAll,
                downloadsByMediaId = downloadsByMediaId,
                onDismiss = { viewAllPayload = null },
                onItemClick = { item ->
                    viewAllPayload = null
                    viewModel.openDetail(item)
                }
            )
        }
    }
}

@Composable
fun SingleHeroBannerSection(
    media: MediaItem,
    onWatchClick: (MediaItem) -> Unit,
    onDetailsClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .aspectRatio(1f / 1.4f)
            .clip(RoundedCornerShape(24.dp))
            .border(
                width = 1.2.dp,
                color = XtreamAmber.copy(alpha = 0.55f),
                shape = RoundedCornerShape(24.dp)
            )
            .background(XtreamBlack)
            .testTag("featured_banner")
    ) {
        HeroBannerSlideContent(
            media = media,
            isCurrentPage = true,
            onWatchClick = onWatchClick,
            onDetailsClick = onDetailsClick
        )
    }
}

@Composable
private fun HeroBannerSlideContent(
    media: MediaItem,
    isCurrentPage: Boolean,
    onWatchClick: (MediaItem) -> Unit,
    onDetailsClick: (MediaItem) -> Unit
) {
    val context = LocalContext.current
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val posterUrlToUse = media.cleanPosterUrl.ifBlank {
        media.posterUrl.ifBlank { media.backdropUrl }
    }
    val isTextlessPoster = media.cleanPosterUrl.isNotBlank()
    var focalPoint by remember(posterUrlToUse) {
        mutableStateOf(PosterFocalPoint(focalX = 0.50f, focalY = 0.18f))
    }

    val heroImageRequest = remember(posterUrlToUse, media.id, isTextlessPoster) {
        ImageRequest.Builder(context)
            .data(posterUrlToUse.ifBlank { R.drawable.hero_banner_cinematic })
            .size(900, 1260)
            .scale(coil.size.Scale.FILL)
            .precision(coil.size.Precision.INEXACT)
            .allowHardware(false)
            .crossfade(false)
            .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
            .diskCachePolicy(coil.request.CachePolicy.ENABLED)
            .transformations(
                CleanHeroPosterTransformation(
                    posterKey = media.id,
                    isTextlessPoster = isTextlessPoster,
                    onFocalPointDetected = { detected ->
                        mainHandler.post { focalPoint = detected }
                    }
                )
            )
            .error(R.drawable.hero_banner_cinematic)
            .fallback(R.drawable.hero_banner_cinematic)
            .build()
    }

    val focalAlignment = remember(focalPoint) {
        BiasAlignment(
            horizontalBias = (focalPoint.focalX * 2f - 1f).coerceIn(-1f, 1f),
            verticalBias = (focalPoint.focalY * 2f - 1f).coerceIn(-1f, 1f)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("hero_slide_${media.id}")
    ) {
        AsyncImage(
            model = heroImageRequest,
            contentDescription = media.title,
            modifier = Modifier
                .fillMaxSize()
                .clickable { onDetailsClick(media) }
                .then(if (isCurrentPage) Modifier.testTag("hero_single_poster_image") else Modifier),
            contentScale = ContentScale.Crop,
            alignment = focalAlignment
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.60f to Color.Transparent,
                        0.82f to Color(0xFF07080C).copy(alpha = 0.72f),
                        1.0f to Color(0xFF07080C).copy(alpha = 0.96f)
                    )
                )
        )

        VerifiedVBadge(
            size = 22.dp,
            showLabel = true,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(14.dp)
                .then(if (isCurrentPage) Modifier.testTag("hero_v_badge") else Modifier)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .align(Alignment.BottomCenter)
                .padding(bottom = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = media.title,
                style = MaterialTheme.typography.headlineMedium.copy(
                    shadow = androidx.compose.ui.graphics.Shadow(
                        color = Color.Black.copy(alpha = 0.92f),
                        offset = androidx.compose.ui.geometry.Offset(0f, 3f),
                        blurRadius = 12f
                    )
                ),
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 26.sp,
                lineHeight = 30.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            val metaText = listOfNotNull(
                media.year.takeIf { it.isNotBlank() },
                media.genres.take(2).joinToString(" • ").takeIf { it.isNotBlank() },
                media.duration.takeIf { it.isNotBlank() }
            ).joinToString(" • ")
            if (metaText.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelMedium,
                    color = XtreamGoldLight,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                onClick = { onWatchClick(media) },
                shape = RoundedCornerShape(14.dp),
                color = Color.Transparent,
                border = BorderStroke(1.2.dp, Color(0xFFFFF3B8).copy(alpha = 0.85f)),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .height(50.dp)
                    .then(if (isCurrentPage) Modifier.testTag("hero_watch_button") else Modifier)
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xFFFFE57F),
                                    XtreamGoldLight,
                                    XtreamAmber,
                                    Color(0xFFE09600)
                                )
                            )
                        )
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color(0xFF07080C),
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Watch Now",
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF07080C),
                            fontSize = 15.sp,
                            letterSpacing = 0.2.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeEmptyCatalogCard(
    onOpenLiveTv: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("home_empty_catalog_card"),
        color = XtreamSurfaceCard,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, XtreamBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(XtreamAmber.copy(alpha = 0.14f))
                    .border(1.dp, XtreamAmber.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Movie,
                    contentDescription = "Catalog Empty",
                    tint = XtreamAmber,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "No Movies or Dramas Added Yet",
                style = MaterialTheme.typography.titleLarge,
                color = XtreamTextPrimary,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Check back soon or stream Live TV channels anytime.",
                style = MaterialTheme.typography.bodySmall,
                color = XtreamTextSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onOpenLiveTv,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, XtreamAmber.copy(alpha = 0.65f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color(0xFF18181E),
                        contentColor = XtreamGoldLight
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("home_empty_watch_live_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.LiveTv,
                        contentDescription = null,
                        tint = XtreamAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Watch Live TV",
                        fontWeight = FontWeight.SemiBold,
                        color = XtreamTextPrimary
                    )
                }
            }
        }
    }
}
