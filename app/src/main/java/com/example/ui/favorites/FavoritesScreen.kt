package com.example.ui.favorites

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkRemove
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.WatchlistItem
import com.example.data.model.MediaItem
import com.example.ui.MainViewModel
import com.example.ui.Screen
import com.example.ui.components.rememberPosterImageRequest
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamBlack
import com.example.ui.theme.XtreamBorder
import com.example.ui.theme.XtreamBorderGlass
import com.example.ui.theme.XtreamGoldLight
import com.example.ui.theme.XtreamLiveGold
import com.example.ui.theme.XtreamSurfaceCard
import com.example.ui.theme.XtreamTextMuted
import com.example.ui.theme.XtreamTextPrimary
import com.example.ui.theme.XtreamTextSecondary
import coil.compose.AsyncImage

@Composable
fun FavoritesScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val roomWatchlist by viewModel.watchlist.collectAsState()
    val cloudFavorites by viewModel.favorites.collectAsState()
    val allCatalog by viewModel.mediaRepository.allCatalogFlow.collectAsState()

    // Combine Room local watchlist items with any cloud favorites, keyed uniquely by ID
    val mergedWatchlist = remember(roomWatchlist, cloudFavorites, allCatalog) {
        val map = LinkedHashMap<String, WatchlistItem>()
        // Local Room entries take precedence
        for (item in roomWatchlist) {
            map[item.id] = item
        }
        for (fav in cloudFavorites) {
            if (!map.containsKey(fav.id)) {
                val media = allCatalog.find { it.id == fav.id }
                map[fav.id] = WatchlistItem(
                    id = fav.id,
                    title = fav.title,
                    type = fav.category.uppercase(),
                    posterUrl = fav.posterUrl,
                    backdropUrl = media?.backdropUrl ?: fav.posterUrl,
                    rating = fav.rating,
                    year = fav.year,
                    genre = fav.genre,
                    synopsis = media?.synopsis ?: "Saved in user library.",
                    isLive = media?.isLive ?: fav.category.contains("live", ignoreCase = true),
                    videoUrl = media?.videoUrl ?: "",
                    channelNumber = media?.channelNumber ?: ""
                )
            }
        }
        map.values.toList()
    }

    var selectedFilter by remember { mutableStateOf("All") }
    val filterTabs = listOf("All", "Movies", "Short Dramas", "Live TV")

    val filteredList = mergedWatchlist.filter { item ->
        when (selectedFilter) {
            "Movies" -> item.type.contains("MOVIE", ignoreCase = true)
            "Short Dramas" -> item.type.contains("SHORT_DRAMA", ignoreCase = true)
            "Live TV" -> item.isLive || item.type.contains("LIVE", ignoreCase = true)
            else -> true
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(XtreamBlack)
            .statusBarsPadding()
    ) {
        // Watchlist Header with Room Persistence Status Badge
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "My Watchlist",
                        style = MaterialTheme.typography.titleLarge,
                        color = XtreamTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        color = Color(0xFF1E2822),
                        shape = RoundedCornerShape(6.dp),
                        border = androidx.compose.foundation.BorderStroke(0.6.dp, Color(0xFF00E676).copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Storage,
                                contentDescription = null,
                                tint = Color(0xFF00E676),
                                modifier = Modifier.size(10.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Room SQLite",
                                color = Color(0xFF00E676),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Text(
                    text = "${mergedWatchlist.size} saved titles & live channels • Available offline",
                    style = MaterialTheme.typography.bodySmall,
                    color = XtreamTextMuted,
                    fontSize = 12.sp
                )
            }
        }

        // Watchlist Category Filter Tabs
        TabRow(
            selectedTabIndex = filterTabs.indexOf(selectedFilter).coerceAtLeast(0),
            containerColor = Color.Transparent,
            contentColor = XtreamAmber,
            indicator = { tabPositions ->
                val index = filterTabs.indexOf(selectedFilter).coerceAtLeast(0)
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[index]),
                    color = XtreamAmber,
                    height = 2.5.dp
                )
            },
            divider = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(XtreamBorder)
                )
            }
        ) {
            filterTabs.forEach { tabName ->
                val isSelected = selectedFilter == tabName
                Tab(
                    selected = isSelected,
                    onClick = { selectedFilter = tabName },
                    text = {
                        Text(
                            text = tabName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) XtreamAmber else XtreamTextSecondary
                        )
                    }
                )
            }
        }

        // Watchlist Content Body
        if (filteredList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Outlined.BookmarkBorder,
                        contentDescription = null,
                        tint = XtreamTextMuted,
                        modifier = Modifier.size(60.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "No Items in $selectedFilter Watchlist",
                        style = MaterialTheme.typography.titleMedium,
                        color = XtreamTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap the bookmark icon or '+ Watchlist' on any Movie, Short Drama, or Live TV Channel to save it to your local Room database.",
                        style = MaterialTheme.typography.bodySmall,
                        color = XtreamTextMuted,
                        modifier = Modifier.padding(top = 6.dp, bottom = 18.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { viewModel.navigateTo(Screen.HOME) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = XtreamAmber,
                                contentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Explore Movies", fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = { viewModel.navigateTo(Screen.LIVE_TV) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF18181E),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Browse Live TV", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 90.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    filteredList,
                    key = { idx, item -> "fav_${item.id}_$idx" }
                ) { _, item ->
                    val mediaItem = allCatalog.find { it.id == item.id } ?: item.toMediaItem()
                    WatchlistCard(
                        item = item,
                        mediaItem = mediaItem,
                        onPlayClick = {
                            viewModel.openPlayer(mediaItem)
                        },
                        onDetailClick = {
                            if (item.isLive) {
                                viewModel.openPlayer(mediaItem)
                            } else {
                                viewModel.openDetail(mediaItem)
                            }
                        },
                        onRemoveClick = {
                            viewModel.removeFromWatchlist(item.id)
                        },
                        onLogoLoadFailed = { failedId ->
                            viewModel.mediaRepository.markChannelLogoFailed(failedId)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun WatchlistCard(
    item: WatchlistItem,
    onPlayClick: () -> Unit,
    onDetailClick: () -> Unit,
    onRemoveClick: () -> Unit,
    modifier: Modifier = Modifier,
    mediaItem: MediaItem = item.toMediaItem(),
    onLogoLoadFailed: ((String) -> Unit)? = null
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, XtreamBorderGlass.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
            .clickable { onDetailClick() }
            .testTag("watchlist_item_${item.id}"),
        color = XtreamSurfaceCard
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Poster / Channel Logo thumbnail
            Box(
                modifier = Modifier
                    .width(74.dp)
                    .height(98.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF18181E), Color(0xFF101014))
                        )
                    )
            ) {
                if (item.isLive) {
                    com.example.ui.components.LiveChannelLogoBadge(
                        channel = mediaItem,
                        modifier = Modifier.fillMaxSize(),
                        compact = true,
                        onLogoLoadFailed = onLogoLoadFailed
                    )
                } else if (item.posterUrl.isNotBlank()) {
                    val req = rememberPosterImageRequest(
                        data = item.posterUrl,
                        widthPx = 260,
                        heightPx = 360
                    )
                    AsyncImage(
                        model = req,
                        contentDescription = item.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        error = painterResource(R.drawable.hero_banner_cinematic),
                        fallback = painterResource(R.drawable.hero_banner_cinematic)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Tv,
                        contentDescription = null,
                        tint = XtreamAmber.copy(alpha = 0.7f),
                        modifier = Modifier
                            .size(28.dp)
                            .align(Alignment.Center)
                    )
                }

                if (item.isLive) {
                    Surface(
                        modifier = Modifier
                            .padding(4.dp)
                            .align(Alignment.TopStart),
                        color = XtreamLiveGold,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "LIVE",
                            color = XtreamBlack,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Black,
                            fontSize = 8.sp,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Details Column
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = XtreamTextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.isLive) {
                        val displayChannelNum = mediaItem.channelNumber.ifEmpty { item.channelNumber }
                        Text(
                            text = if (displayChannelNum.isNotEmpty()) "CH $displayChannelNum" else "Live TV",
                            color = XtreamAmber,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "•", color = XtreamTextMuted)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = item.genre,
                            style = MaterialTheme.typography.bodySmall,
                            color = XtreamTextSecondary,
                            fontSize = 11.sp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = XtreamAmber,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "${item.rating} • ${item.year}",
                            style = MaterialTheme.typography.bodySmall,
                            color = XtreamTextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        color = Color(0xFF18181E),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = if (item.isLive) "LIVE TV" else item.type.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (item.isLive) XtreamLiveGold else XtreamGoldLight,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    Surface(
                        color = Color(0xFF1B2620),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "ROOM SAVED",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF00E676),
                            fontSize = 8.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Quick Play & Remove actions (48.dp accessible touch targets)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onPlayClick,
                    modifier = Modifier
                        .size(48.dp)
                        .background(XtreamAmber, RoundedCornerShape(10.dp))
                        .testTag("play_watchlist_${item.id}")
                ) {
                    Icon(
                        imageVector = if (item.isLive) Icons.Default.Tv else Icons.Default.PlayArrow,
                        contentDescription = "Play Content",
                        tint = Color.Black,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                IconButton(
                    onClick = onRemoveClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("remove_watchlist_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.BookmarkRemove,
                        contentDescription = "Remove from Watchlist",
                        tint = XtreamTextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
