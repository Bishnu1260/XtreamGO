package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.MediaItem
import com.example.data.remote.TmdbCastRepository
import com.example.ui.Screen
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamBlack
import com.example.ui.theme.XtreamBorder
import com.example.ui.theme.XtreamGoldDark
import com.example.ui.theme.XtreamGoldLight
import com.example.ui.theme.XtreamLiveGold
import com.example.ui.theme.XtreamSurfaceCard
import com.example.ui.theme.XtreamSurfaceElevated
import com.example.ui.theme.XtreamSurfaceGlass
import com.example.ui.theme.XtreamTextMuted
import com.example.ui.theme.XtreamTextPrimary
import com.example.ui.theme.XtreamTextSecondary

/**
 * Modern Cinematic Header with Avatar, Quality Tag, Download & Filter pill icons
 */
@Composable
fun CinematicHeader(
    userName: String = "Viewer",
    locationTag: String = "4K Ultra HD",
    avatarUrl: String = "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=200&auto=format&fit=crop&q=80",
    downloadCount: Int = 0,
    onAvatarClick: () -> Unit = {},
    onDownloadClick: () -> Unit = {},
    onFilterClick: () -> Unit = {},
    showFilterButton: Boolean = true,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding(),
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: Circular User Avatar with bottom-right Free Fire-style Verified V Badge + Quality Tag + Greeting
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("home_user_avatar_container"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .border(
                                width = 1.6.dp,
                                brush = Brush.linearGradient(
                                    colors = listOf(XtreamGoldLight, XtreamAmber)
                                ),
                                shape = CircleShape
                            )
                            .background(XtreamSurfaceCard)
                            .clickable { onAvatarClick() }
                            .testTag("home_user_avatar")
                    ) {
                        val avatarReq = rememberPosterImageRequest(
                            data = avatarUrl.ifBlank { R.drawable.avatar_elite_user },
                            widthPx = 180,
                            heightPx = 180
                        )
                        AsyncImage(
                            model = avatarReq,
                            contentDescription = "User Avatar",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }

                    VerifiedVBadge(
                        size = 18.dp,
                        outerBorderColor = XtreamBlack,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = (-1).dp, y = (-1).dp)
                            .testTag("header_v_badge")
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.HighQuality,
                            contentDescription = null,
                            tint = XtreamGoldLight,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = locationTag,
                            style = MaterialTheme.typography.labelSmall,
                            color = XtreamGoldLight,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp
                        )
                    }
                    Text(
                        text = "Hello, $userName",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Right: Downloads & Discover Filter Quick Pills (min 48dp touch targets)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(XtreamSurfaceGlass)
                        .border(0.8.dp, XtreamBorder, CircleShape)
                        .clickable { onDownloadClick() }
                        .testTag("header_download_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (downloadCount > 0) {
                        BadgedBox(
                            badge = {
                                Badge(
                                    containerColor = XtreamLiveGold,
                                    contentColor = Color.Black
                                ) {
                                    Text(
                                        text = if (downloadCount > 99) "99+" else downloadCount.toString(),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = "Downloads ($downloadCount)",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Downloads",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (showFilterButton) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(XtreamSurfaceGlass)
                            .border(0.8.dp, XtreamBorder, CircleShape)
                            .clickable { onFilterClick() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Filters",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Floating Pill Bottom Navigation Bar (Matching Center and Right screens of reference image)
 */
data class NavigationTabItem(
    val screen: Screen,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun FloatingBottomNavBar(
    currentScreen: Screen,
    onTabSelected: (Screen) -> Unit,
    downloadCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val items = listOf(
        NavigationTabItem(Screen.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home, "tab_home"),
        NavigationTabItem(Screen.SEARCH, "Search", Icons.Filled.Search, Icons.Outlined.Search, "tab_search"),
        NavigationTabItem(Screen.LIVE_TV, "Live TV", Icons.Filled.LiveTv, Icons.Outlined.LiveTv, "tab_livetv"),
        NavigationTabItem(Screen.DOWNLOADS, "Downloads", Icons.Filled.Download, Icons.Outlined.Download, "tab_downloads"),
        NavigationTabItem(Screen.PROFILE, "Profile", Icons.Filled.Person, Icons.Outlined.Person, "tab_profile")
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .height(62.dp)
                .clip(CircleShape)
                .border(1.dp, Color(0x52D4AF37), CircleShape),
            color = Color(0xF5101014),
            shadowElevation = 22.dp
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val isSelected = currentScreen == item.screen
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(Color(0xFFFFDE6A), XtreamAmber)
                                    )
                                )
                                .clickable { onTabSelected(item.screen) }
                                .testTag(item.testTag)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = item.selectedIcon,
                                    contentDescription = item.label,
                                    tint = Color(0xFF07080D),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = item.label,
                                    color = Color(0xFF07080D),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { onTabSelected(item.screen) }
                                .testTag(item.testTag),
                            contentAlignment = Alignment.Center
                        ) {
                            BadgedBox(
                                badge = {
                                    if (item.screen == Screen.LIVE_TV) {
                                        Badge(
                                            containerColor = XtreamLiveGold,
                                            modifier = Modifier.size(5.dp)
                                        ) {}
                                    } else if (item.screen == Screen.DOWNLOADS && downloadCount > 0) {
                                        Badge(
                                            containerColor = XtreamAmber,
                                            contentColor = Color.Black
                                        ) {
                                            Text(downloadCount.toString(), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = item.unselectedIcon,
                                    contentDescription = item.label,
                                    tint = XtreamTextMuted,
                                    modifier = Modifier.size(22.dp)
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
fun XtreamBottomBar(
    currentScreen: Screen,
    onTabSelected: (Screen) -> Unit,
    downloadCount: Int = 0,
    modifier: Modifier = Modifier
) {
    FloatingBottomNavBar(
        currentScreen = currentScreen,
        onTabSelected = onTabSelected,
        downloadCount = downloadCount,
        modifier = modifier
    )
}

/**
 * XtreamGO studio badge (all third-party OTT names & logos removed)
 */
@Composable
fun OttBrandLogo(
    provider: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val label = provider.trim().let { raw ->
        if (raw.isBlank() ||
            raw.contains("netflix", ignoreCase = true) ||
            raw.contains("hotstar", ignoreCase = true) ||
            raw.contains("disney", ignoreCase = true) ||
            raw.contains("prime", ignoreCase = true) ||
            raw.contains("tmdb", ignoreCase = true)
        ) {
            "XtreamGO"
        } else {
            raw
        }
    }
    Text(
        text = label.uppercase(),
        color = XtreamAmber,
        fontWeight = FontWeight.Black,
        fontSize = if (compact) 9.sp else 11.sp,
        letterSpacing = 0.6.sp,
        maxLines = 1,
        modifier = modifier
    )
}

@Composable
fun OttBrandMicroBadge(
    provider: String,
    modifier: Modifier = Modifier
) {
    // Only render XtreamGO or neutral label; never third-party OTT or metadata logos
    val raw = provider.trim()
    val cleanLabel = when {
        raw.isBlank() -> return
        raw.contains("netflix", ignoreCase = true) ||
            raw.contains("hotstar", ignoreCase = true) ||
            raw.contains("disney", ignoreCase = true) ||
            raw.contains("prime", ignoreCase = true) ||
            raw.contains("tmdb", ignoreCase = true) ||
            raw.equals("Xtream", ignoreCase = true) ||
            raw.equals("XtreamGO", ignoreCase = true) -> "XtreamGO"
        else -> raw
    }
    Surface(
        modifier = modifier,
        color = Color(0xD90A0A0E),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(0.7.dp, XtreamAmber.copy(alpha = 0.65f))
    ) {
        Text(
            text = cleanLabel,
            color = XtreamAmber,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 8.sp,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

/**
 * Animated Pulsing Gold LIVE badge synced with backend live/syncing/offline status.
 */
@Composable
fun PulsingLiveGoldBadge(
    isLive: Boolean = true,
    isSyncing: Boolean = false,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "live_gold_pulse")
    val pulseDuration = if (isSyncing) 650 else 1150
    val haloScale by infiniteTransition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = pulseDuration, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live_gold_halo_scale"
    )
    val haloAlpha by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 0.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = pulseDuration, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live_gold_halo_alpha"
    )
    val dotScale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = pulseDuration, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live_gold_dot_scale"
    )

    val labelText = if (isLive) "LIVE" else "OFFLINE"
    val containerColor = if (isLive) XtreamLiveGold else Color(0xE618181E)
    val contentColor = if (isLive) XtreamBlack else XtreamTextMuted
    val borderColor = when {
        !isLive -> XtreamBorder
        isSyncing -> XtreamGoldLight
        else -> XtreamAmber
    }
    val dotSize = if (compact) 5.dp else 6.dp

    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {},
        color = containerColor,
        shape = RoundedCornerShape(if (compact) 5.dp else 6.dp),
        border = BorderStroke(0.8.dp, borderColor),
        shadowElevation = if (isLive) 4.dp else 0.dp
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = if (compact) 2.5.dp else 3.5.dp
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(if (compact) 9.dp else 11.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isLive) {
                    Box(
                        modifier = Modifier
                            .size(dotSize + 3.dp)
                            .scale(haloScale)
                            .alpha(haloAlpha)
                            .clip(CircleShape)
                            .background(Color(0xFF3A2900))
                    )
                }
                Box(
                    modifier = Modifier
                        .size(dotSize)
                        .then(if (isLive) Modifier.scale(dotScale) else Modifier)
                        .clip(CircleShape)
                        .background(if (isLive) XtreamBlack else XtreamTextMuted)
                )
            }
            Spacer(modifier = Modifier.width(if (compact) 3.dp else 4.dp))
            Text(
                text = labelText,
                color = contentColor,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Black,
                fontSize = if (compact) 9.sp else 10.sp,
                letterSpacing = 0.5.sp,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Media Poster Card with dark cinema vignette and rating/quality badges
 */
@Composable
fun MediaCard(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cardWidth: androidx.compose.ui.unit.Dp = 140.dp,
    onDownloadClick: (() -> Unit)? = null,
    onChannelLogoLoadFailed: ((String) -> Unit)? = null
) {
    Column(
        modifier = modifier
            .width(cardWidth)
            .clickable { onClick() }
            .testTag("media_card_${item.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(cardWidth * 1.48f)
                .clip(RoundedCornerShape(12.dp))
                .background(XtreamSurfaceCard)
                .border(0.7.dp, XtreamBorder, RoundedCornerShape(12.dp))
        ) {
            val context = LocalContext.current
            if (item.isLive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(XtreamSurfaceElevated, XtreamBlack)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    LiveChannelLogoBadge(
                        channel = item,
                        modifier = Modifier.size(cardWidth * 0.56f),
                        onLogoLoadFailed = onChannelLogoLoadFailed
                    )
                }
            } else {
                val posterSource = item.posterUrl.ifBlank { item.backdropUrl }
                if (posterSource.isNotBlank()) {
                    val cardRequest = rememberPosterImageRequest(
                        data = posterSource,
                        widthPx = 400,
                        heightPx = 600
                    )
                    AsyncImage(
                        model = cardRequest,
                        contentDescription = item.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        error = painterResource(R.drawable.hero_banner_cinematic),
                        fallback = painterResource(R.drawable.hero_banner_cinematic)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(XtreamSurfaceElevated, XtreamSurfaceCard)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.HighQuality,
                            contentDescription = item.title,
                            tint = XtreamAmber.copy(alpha = 0.6f),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                // Subtle bottom vignette so quality pill & download action remain legible
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.22f),
                                0.35f to Color.Transparent,
                                0.72f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = 0.72f)
                            )
                        )
                )

                // Verified V Badge + XtreamGO micro badge overlay (never external OTT names)
                val normalizedProvider = item.provider.trim()
                Row(
                    modifier = Modifier
                        .padding(6.dp)
                        .align(Alignment.TopStart),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    VerifiedVBadge(size = 16.dp)
                    if (normalizedProvider.isNotBlank() && !normalizedProvider.equals("Xtream", ignoreCase = true)) {
                        OttBrandMicroBadge(provider = normalizedProvider)
                    }
                }
            }

            // Rating or Pulsing Gold Live Badge overlay
            if (item.isLive) {
                PulsingLiveGoldBadge(
                    isLive = item.isLive,
                    compact = true,
                    modifier = Modifier
                        .padding(8.dp)
                        .align(Alignment.TopStart)
                )
            } else {
                Surface(
                    modifier = Modifier
                        .padding(6.dp)
                        .align(Alignment.TopEnd),
                    color = Color.Black.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = "★ ${item.rating}",
                        color = XtreamAmber,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            // Quality or Part Count tag
            Surface(
                modifier = Modifier
                    .padding(6.dp)
                    .align(Alignment.BottomStart),
                color = Color.Black.copy(alpha = 0.72f),
                shape = RoundedCornerShape(4.dp)
            ) {
                val badgeText = when {
                    item.isLive -> if (item.channelNumber.isNotBlank()) "CH ${item.channelNumber}" else "HD"
                    item.type == com.example.data.model.MediaType.SHORT_DRAMA && item.episodes.size > 1 ->
                        "${item.episodes.size} Parts"
                    else -> "4K UHD"
                }
                Text(
                    text = badgeText,
                    color = if (item.type == com.example.data.model.MediaType.SHORT_DRAMA && item.episodes.size > 1) XtreamAmber else XtreamTextPrimary,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (item.type == com.example.data.model.MediaType.SHORT_DRAMA && item.episodes.size > 1) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 9.sp,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }

            // 1-Click Download Pill (Movies & Short Dramas) with 48.dp accessible touch target
            if (onDownloadClick != null && !item.isLive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { onDownloadClick() }
                        .testTag("card_download_${item.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier.size(34.dp),
                        color = XtreamAmber.copy(alpha = 0.92f),
                        shape = CircleShape,
                        shadowElevation = 4.dp
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = androidx.compose.material.icons.Icons.Default.Download,
                                contentDescription = "Download ${item.title}",
                                tint = Color.Black,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium,
            color = XtreamTextPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        val typeLabel = when (item.type) {
            com.example.data.model.MediaType.SHORT_DRAMA -> "Short Drama"
            com.example.data.model.MediaType.MOVIE -> "Movie"
            com.example.data.model.MediaType.LIVE_TV -> "Live TV"
        }
        Text(
            text = if (item.isLive) "${item.language} • ${item.country}" else "${item.year} • ${item.genres.firstOrNull() ?: typeLabel}",
            style = MaterialTheme.typography.bodySmall,
            color = XtreamTextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = 11.sp
        )
    }
}

/**
 * Free Fire-style Verified "V" Emblem Badge:
 * Golden/amber metallic angular shield crest with a crisp high-contrast V chevron inside
 * and an optional dark outer border so it stands out sharply when overlaid on an avatar.
 */
@Composable
fun VerifiedVBadge(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    showLabel: Boolean = false,
    label: String = "VERIFIED",
    outerBorderColor: Color? = null
) {
    if (showLabel) {
        Surface(
            modifier = modifier.semantics { contentDescription = "Verified V Badge" },
            color = Color(0xE6140A12),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, Brush.horizontalGradient(listOf(Color(0xFFFFE57F), XtreamAmber)))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                VerifiedVCrestCanvas(size = size, outerBorderColor = outerBorderColor)
                Text(
                    text = label,
                    color = Color(0xFFFFE57F),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.7.sp,
                    maxLines = 1
                )
            }
        }
    } else {
        Box(
            modifier = modifier
                .size(size)
                .semantics { contentDescription = "Verified V Badge" },
            contentAlignment = Alignment.Center
        ) {
            VerifiedVCrestCanvas(size = size, outerBorderColor = outerBorderColor)
        }
    }
}

@Composable
private fun VerifiedVCrestCanvas(
    size: Dp,
    outerBorderColor: Color? = null
) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        // Angular wing-shield outer polygon inspired by Free Fire V-Badge
        val crestPath = Path().apply {
            moveTo(w * 0.08f, h * 0.16f)
            lineTo(w * 0.34f, h * 0.16f)
            lineTo(w * 0.50f, h * 0.28f)
            lineTo(w * 0.66f, h * 0.16f)
            lineTo(w * 0.92f, h * 0.16f)
            lineTo(w * 0.84f, h * 0.45f)
            lineTo(w * 0.50f, h * 0.92f)
            lineTo(w * 0.16f, h * 0.45f)
            close()
        }

        // Subtle outer border matching dark background when overlaid on profile avatar
        if (outerBorderColor != null) {
            drawPath(
                path = crestPath,
                color = outerBorderColor,
                style = Stroke(
                    width = (w * 0.24f).coerceAtLeast(3.0f),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }

        // Golden/amber metallic shield fill
        drawPath(
            path = crestPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFFFF1A8),
                    Color(0xFFFFB800),
                    Color(0xFFD97706)
                )
            )
        )

        // Bright metallic gold inner rim
        drawPath(
            path = crestPath,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFFFFFAE0),
                    XtreamAmber,
                    Color(0xFFFFD54F)
                )
            ),
            style = Stroke(
                width = (w * 0.085f).coerceAtLeast(1.3f),
                cap = StrokeCap.Round,
                join = StrokeJoin.Miter
            )
        )

        // Crisp dark V letter chevron inside metallic gold shield
        val vPath = Path().apply {
            moveTo(w * 0.28f, h * 0.32f)
            lineTo(w * 0.40f, h * 0.32f)
            lineTo(w * 0.50f, h * 0.60f)
            lineTo(w * 0.60f, h * 0.32f)
            lineTo(w * 0.72f, h * 0.32f)
            lineTo(w * 0.54f, h * 0.76f)
            lineTo(w * 0.46f, h * 0.76f)
            close()
        }
        drawPath(
            path = vPath,
            color = Color(0xFF0A0A0E)
        )
    }
}

/**
 * Reusable Horizontal Scrollable Row Component for Home Feeds
 * (Trending Today, Popular Movies, Top Rated Shorts Dramas, Upcoming Movies).
 * Strictly filters out all Anime content before rendering.
 */
@Composable
fun HorizontalFeedRow(
    title: String,
    items: List<MediaItem>,
    onItemClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    sectionKey: String = title,
    badgeLabel: String? = null,
    showVerifiedVBadge: Boolean = false,
    onSeeAllClick: (() -> Unit)? = null,
    onDownloadClick: ((MediaItem) -> Unit)? = null,
    cardWidth: Dp = 142.dp
) {
    val nonAnimeItems = remember(items) {
        items
            .filterNot { TmdbCastRepository.isAnimeItem(it) }
            .distinctBy { "${it.mediaKind}_${it.tmdbId ?: it.id.hashCode()}" }
    }
    if (nonAnimeItems.isEmpty()) return

    Column(modifier = modifier.padding(top = 18.dp)) {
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
                if (showVerifiedVBadge) {
                    VerifiedVBadge(size = 19.dp)
                }
                if (!badgeLabel.isNullOrBlank()) {
                    Surface(
                        color = XtreamAmber,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = badgeLabel,
                            color = Color.Black,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.6.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = XtreamTextPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onSeeAllClick != null) {
                Text(
                    text = "See All",
                    style = MaterialTheme.typography.labelSmall,
                    color = XtreamAmber,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clickable { onSeeAllClick.invoke() }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }

        LazyRow(
            modifier = Modifier.testTag("horizontal_feed_row_$sectionKey"),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            itemsIndexed(
                nonAnimeItems,
                key = { idx, item -> "feed_${sectionKey}_${item.id}_$idx" }
            ) { _, item ->
                MediaCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    cardWidth = cardWidth,
                    onDownloadClick = if (onDownloadClick != null && !item.isLive) {
                        { onDownloadClick(item) }
                    } else null
                )
            }
        }
    }
}
