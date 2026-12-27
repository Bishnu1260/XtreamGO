package com.example.ui.player

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Rect
import android.media.AudioManager
import android.os.Build
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DataSaverOn
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.StayCurrentLandscape
import androidx.compose.material.icons.filled.StayCurrentPortrait
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.toAndroidRectF
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.toRect
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.mediarouter.app.MediaRouteButton
import com.example.R
import com.example.data.download.DownloadController
import com.example.data.model.CategoryScope
import com.example.data.model.DownloadStatus
import com.example.data.model.MediaType
import com.example.ui.MainViewModel
import com.example.ui.components.PulsingLiveGoldBadge
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamBlack
import com.example.ui.theme.XtreamBorder
import com.example.ui.theme.XtreamGoldLight
import com.example.ui.theme.XtreamLiveGold
import com.example.ui.theme.XtreamSurface
import com.example.ui.theme.XtreamSurfaceCard
import com.example.ui.theme.XtreamSurfaceElevated
import com.example.ui.theme.XtreamTextMuted
import com.example.ui.theme.XtreamTextPrimary
import com.example.ui.theme.XtreamTextSecondary
import com.example.util.MediaUrlResolver
import com.example.util.PlaybackRouter
import kotlinx.coroutines.delay
import java.io.ByteArrayInputStream

enum class StreamQuality(
    val label: String,
    val shortLabel: String,
    val description: String,
    val maxWidth: Int,
    val maxHeight: Int,
    val maxBitrate: Int
) {
    AUTO("Auto (Adaptive)", "Auto", "Adaptive bitrate matching connection", Int.MAX_VALUE, Int.MAX_VALUE, Int.MAX_VALUE),
    FHD_1080P("1080p Full HD", "1080p", "High-definition crisp stream", 1920, 1080, 6_000_000),
    HD_720P("720p HD", "720p", "Smooth HD playback", 1280, 720, 2_500_000),
    SD_480P("480p Standard", "480p", "Balanced quality & bandwidth", 854, 480, 1_000_000),
    DATA_SAVER("Data Saver (360p)", "Data Saver", "Minimizes mobile data consumption", 640, 360, 450_000)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun applyImmersiveSystemBars(activity: Activity?, hideBars: Boolean) {
    val window = activity?.window ?: return
    try {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (hideBars) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val params = window.attributes
                params.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                window.attributes = params
            }
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                window.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_FULLSCREEN
                    )
            }
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val params = window.attributes
                params.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                window.attributes = params
            }
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                window.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    )
            }
        }
    } catch (_: Throwable) {}
}

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    viewModel: MainViewModel,
    playbackManager: XtreamPlaybackManager? = null,
    onSourceRectChanged: ((Rect) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val fragmentActivity = activity as? FragmentActivity
    val isAuthenticated by viewModel.isAuthenticated.collectAsState()
    val inPipMode = rememberIsInPipMode()

    // Use shared playback manager when provided (preserving Mini-Player & Cast session across screens),
    // otherwise maintain an isolated fallback instance cleanly for standalone tests.
    val ownManager = remember(playbackManager == null) {
        if (playbackManager == null) XtreamPlaybackManager(context) else null
    }
    DisposableEffect(ownManager) {
        onDispose {
            ownManager?.release()
        }
    }
    val manager = playbackManager ?: ownManager ?: return

    if (!isAuthenticated) {
        LaunchedEffect(Unit) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            applyImmersiveSystemBars(activity, hideBars = false)
            viewModel.navigateBack()
        }
        return
    }

    val activeItem by viewModel.activePlaybackMedia.collectAsState()
    val activeEpisode by viewModel.activePlaybackEpisode.collectAsState()
    val selectedItem by viewModel.selectedItem.collectAsState()
    val selectedEpisode by viewModel.selectedEpisode.collectAsState()
    val allChannels by viewModel.mediaRepository.liveChannelsFlow.collectAsState()
    val adminCategories by viewModel.mediaRepository.categoriesFlow.collectAsState()
    val fastDownloads by viewModel.fastDownloads.collectAsState()

    val media = activeItem ?: selectedItem ?: return
    val episode = if (activeItem != null) activeEpisode else selectedEpisode
    val isLiveChannel = media.isLive || media.type == MediaType.LIVE_TV
    val isVodContent = !isLiveChannel && (
        media.type == MediaType.MOVIE ||
            media.type == MediaType.SHORT_DRAMA
        )
    val sortedEpisodes = remember(media.episodes) {
        media.episodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
    }

    val currentStreamUrl = remember(media.id, media.videoUrl, episode?.streamUrl, isLiveChannel) {
        if (isLiveChannel) {
            media.videoUrl
        } else {
            episode?.streamUrl?.ifBlank { media.videoUrl } ?: media.videoUrl
        }
    }
    val isLocalOfflinePlayback = remember(currentStreamUrl, fastDownloads, media.id, episode?.id, isLiveChannel) {
        !isLiveChannel && (
            isLocalMediaSource(currentStreamUrl) ||
                fastDownloads.any { dl ->
                    dl.mediaId == media.id &&
                        dl.status == DownloadStatus.COMPLETED &&
                        (episode == null ||
                            dl.episodeId == episode.id ||
                            (episode.episodeNumber > 0 && dl.episodeNumber == episode.episodeNumber) ||
                            dl.id == DownloadController.buildDownloadId(media, episode))
                }
            )
    }

    LaunchedEffect(manager, viewModel) {
        manager.attachCallbacks(viewModel) { nextMedia, nextEp ->
            viewModel.syncAutoAdvancedEpisode(nextMedia, nextEp)
        }
    }

    LaunchedEffect(manager, media.id, episode?.id, currentStreamUrl) {
        manager.ensureMediaLoaded(media, episode)
    }

    var hasPausedLivePlayback by remember(media.id) { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        if (isLiveChannel && !inPipMode) {
            hasPausedLivePlayback = true
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (isLiveChannel && hasPausedLivePlayback) {
            hasPausedLivePlayback = false
            if (!manager.isPlaying.value) {
                manager.syncToLiveEdge()
            }
        }
    }

    // Standalone monitor loop only if caller did not pass shared playbackManager
    if (ownManager != null) {
        LaunchedEffect(ownManager, media.id, currentStreamUrl) {
            while (true) {
                ownManager.tickPlaybackMonitor(viewModel)
                delay(500L)
            }
        }
    }

    val forceWebEmbedFallback by manager.forceWebEmbedFallback.collectAsState()
    val isPlaying by manager.isPlaying.collectAsState()
    val isBuffering by manager.isBuffering.collectAsState()
    val isResolvingSource by manager.isResolvingSource.collectAsState()
    val isSwitchingSource by manager.isSwitchingSource.collectAsState()
    val currentPosition by manager.currentPositionMs.collectAsState()
    val duration by manager.durationMs.collectAsState()
    val isCurrentMediaSeekable by manager.isCurrentMediaSeekable.collectAsState()
    val videoWidth by manager.videoWidth.collectAsState()
    val videoHeight by manager.videoHeight.collectAsState()
    val streamError by manager.streamError.collectAsState()
    val selectedQuality by manager.selectedQuality.collectAsState()
    val basePlaybackSpeed by manager.basePlaybackSpeed.collectAsState()
    val liveLagStatus by manager.liveLagStatus.collectAsState()

    val isCastSdkAvailable by manager.castBridge.isCastSdkAvailable.collectAsState()
    val isCasting by manager.castBridge.isCasting.collectAsState()
    val castDeviceName by manager.castBridge.castDeviceName.collectAsState()
    val discoveredCastRoutes by manager.castBridge.discoveredRoutes.collectAsState()

    val isShortDrama = !isLiveChannel && media.type == MediaType.SHORT_DRAMA
    var isShortDramaLandscape by rememberSaveable(media.id) { mutableStateOf(false) }
    val isPortraitShortDrama = isShortDrama && !isShortDramaLandscape
    val targetOrientation = if (isPortraitShortDrama) {
        ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
    } else {
        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    // Orientation-Enforced Immersive Controller & Brightness Restore
    val initialWindowBrightness = remember(activity) {
        try {
            activity?.window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        } catch (_: Throwable) {
            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
    }
    DisposableEffect(activity) {
        onDispose {
            try {
                manager.setTemporarySpeedBoost(false)
                activity?.window?.let { win ->
                    val params = win.attributes
                    params.screenBrightness = if (initialWindowBrightness > 0f) initialWindowBrightness else 1.0f
                    win.attributes = params
                    win.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            } catch (_: Throwable) {}
            applyImmersiveSystemBars(activity, hideBars = false)
        }
    }

    DisposableEffect(activity, targetOrientation, inPipMode) {
        try {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (!inPipMode) {
                activity?.requestedOrientation = targetOrientation
                applyImmersiveSystemBars(activity, hideBars = true)
            }
        } catch (_: Throwable) {}

        val decorView = try { activity?.window?.decorView } catch (_: Throwable) { null }
        val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (hasFocus && !inPipMode) {
                activity?.requestedOrientation = targetOrientation
                applyImmersiveSystemBars(activity, hideBars = true)
            }
        }
        try {
            decorView?.viewTreeObserver?.addOnWindowFocusChangeListener(focusListener)
        } catch (_: Throwable) {}

        onDispose {
            try {
                decorView?.viewTreeObserver?.removeOnWindowFocusChangeListener(focusListener)
            } catch (_: Throwable) {}
        }
    }

    fun minimizeToMiniPlayer() {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        applyImmersiveSystemBars(activity, hideBars = false)
        viewModel.minimizePlayer()
    }

    fun exitPlayer() {
        manager.stopAndClear(viewModel)
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        applyImmersiveSystemBars(activity, hideBars = false)
        viewModel.closeMiniPlayer()
        viewModel.navigateBack()
    }

    if (forceWebEmbedFallback) {
        BackHandler {
            exitPlayer()
        }
        InAppWebEmbedPlayer(
            title = media.title,
            url = currentStreamUrl,
            onBack = { exitPlayer() },
            onMinimize = { minimizeToMiniPlayer() },
            modifier = modifier.fillMaxSize()
        )
        return
    }

    val isWebPageSource = remember(currentStreamUrl, isLiveChannel) {
        !isLiveChannel && MediaUrlResolver.isLikelyWebPageUrl(currentStreamUrl)
    }

    // Unkeyed MutableState holders keep pointerInput closures in sync across media switches
    var showControls by remember { mutableStateOf(true) }
    var isControlsLocked by remember { mutableStateOf(false) }
    var isLongPress2xActive by remember { mutableStateOf(false) }
    var doubleTapSeekFeedback by remember { mutableStateOf<Pair<Int, Long>?>(null) }
    var viewportWidthPx by remember { mutableFloatStateOf(0f) }
    var viewportHeightPx by remember { mutableFloatStateOf(0f) }
    var sourceRectBounds by remember { mutableStateOf<Rect?>(null) }

    val audioManager = remember(context) {
        try {
            context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        } catch (_: Throwable) {
            null
        }
    }
    var brightnessLevel by remember {
        mutableFloatStateOf(PlayerGestureHelper.readCurrentBrightness(activity, context, 1.0f))
    }
    var volumeLevel by remember {
        mutableFloatStateOf(PlayerGestureHelper.readCurrentVolumeNormalized(audioManager, 0.5f))
    }
    var activeGestureHud by remember { mutableStateOf<PlayerGestureHudState?>(null) }
    var isGestureDragging by remember { mutableStateOf(false) }
    var isTimelineScrubbing by remember { mutableStateOf(false) }
    var gestureHudHideTrigger by remember { mutableIntStateOf(0) }
    var lastPlaybackResetKey by remember { mutableStateOf<String?>(null) }

    val playbackResetKey = "${media.id}|${episode?.id.orEmpty()}|$currentStreamUrl|$isVodContent"
    LaunchedEffect(playbackResetKey) {
        if (lastPlaybackResetKey != null && lastPlaybackResetKey != playbackResetKey) {
            showControls = true
            isControlsLocked = false
            isLongPress2xActive = false
            doubleTapSeekFeedback = null
            activeGestureHud = null
            isGestureDragging = false
            isTimelineScrubbing = false
        }
        lastPlaybackResetKey = playbackResetKey
    }

    val latestActivity by rememberUpdatedState(activity)
    val latestAudioManager by rememberUpdatedState(audioManager)
    val latestIsVodContent by rememberUpdatedState(isVodContent)
    val latestIsControlsLocked by rememberUpdatedState(isControlsLocked)
    val latestIsLongPress2xActive by rememberUpdatedState(isLongPress2xActive)
    val latestIsGestureDragging by rememberUpdatedState(isGestureDragging)
    val latestViewportWidthPx by rememberUpdatedState(viewportWidthPx)
    val latestViewportHeightPx by rememberUpdatedState(viewportHeightPx)
    val latestBrightnessLevel by rememberUpdatedState(brightnessLevel)
    val latestVolumeLevel by rememberUpdatedState(volumeLevel)

    var showEpisodesDrawer by remember { mutableStateOf(false) }
    var showChannelDrawer by remember { mutableStateOf(false) }
    var showQualityDrawer by remember { mutableStateOf(false) }
    var showSettingsDrawer by remember { mutableStateOf(false) }
    var showCastPickerDialog by remember { mutableStateOf(false) }
    var channelZapTarget by remember { mutableStateOf<com.example.data.model.MediaItem?>(null) }
    var nativeMediaRouteButton by remember { mutableStateOf<MediaRouteButton?>(null) }

    // Circular Previous (<) / Next (>) Live TV Channels
    val currentChannelIdx = remember(allChannels, media.id, media.videoUrl, isLiveChannel) {
        if (!isLiveChannel) -1
        else {
            val byId = allChannels.indexOfFirst { it.id == media.id }
            if (byId >= 0) byId else allChannels.indexOfFirst { it.videoUrl == media.videoUrl }
        }
    }
    val prevLiveChannel = remember(allChannels, currentChannelIdx, isLiveChannel) {
        if (!isLiveChannel || allChannels.size <= 1) null
        else if (currentChannelIdx >= 0) allChannels[(currentChannelIdx - 1 + allChannels.size) % allChannels.size]
        else allChannels.lastOrNull()
    }
    val nextLiveChannel = remember(allChannels, currentChannelIdx, isLiveChannel) {
        if (!isLiveChannel || allChannels.size <= 1) null
        else if (currentChannelIdx >= 0) allChannels[(currentChannelIdx + 1) % allChannels.size]
        else allChannels.firstOrNull()
    }
    val latestPrevLiveChannel by rememberUpdatedState(prevLiveChannel)
    val latestNextLiveChannel by rememberUpdatedState(nextLiveChannel)

    // Previous / Next Episode for Multi-Episode Short Dramas (strictly ordered by season/episodeNumber)
    val currentEpIdx = remember(sortedEpisodes, episode?.id, isLiveChannel) {
        if (!isLiveChannel && sortedEpisodes.size > 1) {
            sortedEpisodes.indexOfFirst {
                it.id == episode?.id || (episode != null && it.episodeNumber == episode.episodeNumber)
            }.coerceAtLeast(0)
        } else -1
    }
    val prevEpisode = remember(sortedEpisodes, currentEpIdx, isLiveChannel) {
        if (!isLiveChannel && currentEpIdx > 0) sortedEpisodes[currentEpIdx - 1] else null
    }
    val nextEpisode = remember(sortedEpisodes, currentEpIdx, isLiveChannel) {
        if (!isLiveChannel && currentEpIdx >= 0 && currentEpIdx < sortedEpisodes.lastIndex) sortedEpisodes[currentEpIdx + 1] else null
    }

    fun zapToChannel(target: com.example.data.model.MediaItem) {
        channelZapTarget = target
        showControls = true
        showChannelDrawer = false
        viewModel.openPlayer(target)
    }

    fun enterSystemPipOrMinimize() {
        val entered = PipHelper.tryEnterPip(
            activity = activity,
            isPlaying = isPlaying,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            isPortraitDefault = isPortraitShortDrama,
            sourceRectHint = sourceRectBounds
        )
        if (!entered) {
            minimizeToMiniPlayer()
        }
    }

    fun openCastSelector() {
        val openedNative = manager.castBridge.triggerNativeCastDialog(
            activity = fragmentActivity,
            routeButton = nativeMediaRouteButton
        )
        if (!openedNative) {
            showCastPickerDialog = true
        }
    }

    LaunchedEffect(channelZapTarget?.id) {
        if (channelZapTarget != null) {
            delay(2200L)
            channelZapTarget = null
        }
    }

    LaunchedEffect(doubleTapSeekFeedback) {
        if (doubleTapSeekFeedback != null) {
            delay(900L)
            doubleTapSeekFeedback = null
        }
    }

    LaunchedEffect(gestureHudHideTrigger, isGestureDragging) {
        if (!isGestureDragging && activeGestureHud != null) {
            delay(900L)
            activeGestureHud = null
        }
    }

    // Re-enforce Immersive fullscreen bars whenever HUD or drawers change (skipped during PiP)
    LaunchedEffect(
        activity,
        inPipMode,
        showControls,
        isControlsLocked,
        showChannelDrawer,
        showEpisodesDrawer,
        showQualityDrawer,
        showSettingsDrawer,
        showCastPickerDialog
    ) {
        if (!inPipMode) {
            try {
                applyImmersiveSystemBars(activity, hideBars = true)
            } catch (_: Throwable) {}
        }
    }

    val isAnyDrawerOpen = showEpisodesDrawer || showChannelDrawer || showQualityDrawer || showSettingsDrawer || showCastPickerDialog

    // Auto-hide custom overlay controls after 4.5s when playing & no drawer, scrub, gesture drag, or error is active
    LaunchedEffect(
        showControls,
        isControlsLocked,
        isAnyDrawerOpen,
        isPlaying,
        inPipMode,
        streamError,
        isGestureDragging,
        isTimelineScrubbing,
        isShortDramaLandscape
    ) {
        if (showControls && !isAnyDrawerOpen && !inPipMode && streamError == null && !isGestureDragging && !isTimelineScrubbing) {
            delay(if (isControlsLocked) 2800L else 4500L)
            showControls = false
        }
    }

    BackHandler {
        if (isAnyDrawerOpen) {
            showEpisodesDrawer = false
            showChannelDrawer = false
            showQualityDrawer = false
            showSettingsDrawer = false
            showCastPickerDialog = false
        } else if (isControlsLocked) {
            isControlsLocked = false
            showControls = true
        } else {
            exitPlayer()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(XtreamBlack)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onGloballyPositioned { coords ->
                    val rect = coords.boundsInWindow().toAndroidRectF().toRect()
                    sourceRectBounds = rect
                    onSourceRectChanged?.invoke(rect)
                }
                .onSizeChanged {
                    viewportWidthPx = it.width.toFloat()
                    viewportHeightPx = it.height.toFloat()
                }
                .pointerInput(manager, inPipMode) {
                    if (inPipMode) return@pointerInput
                    detectTapGestures(
                        onTap = {
                            if (!latestIsGestureDragging) {
                                showControls = !showControls
                                applyImmersiveSystemBars(latestActivity, hideBars = true)
                            }
                        },
                        onDoubleTap = { offset ->
                            if (!latestIsControlsLocked && !latestIsGestureDragging) {
                                val midX = if (latestViewportWidthPx > 0f) latestViewportWidthPx / 2f else size.width / 2f
                                val isLeftHalf = offset.x < midX
                                val deltaMs = if (isLeftHalf) -10_000L else 10_000L
                                manager.seekBy(deltaMs)
                                doubleTapSeekFeedback = (if (isLeftHalf) -10 else 10) to System.currentTimeMillis()
                            }
                        },
                        onLongPress = {
                            if (latestIsVodContent && !latestIsControlsLocked && !latestIsGestureDragging) {
                                manager.setTemporarySpeedBoost(true)
                                isLongPress2xActive = true
                            }
                        }
                    )
                }
                .pointerInput(manager, inPipMode) {
                    if (inPipMode) return@pointerInput
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        if (latestIsControlsLocked || latestIsLongPress2xActive) return@awaitEachGesture
                        val widthPx = if (latestViewportWidthPx > 0f) latestViewportWidthPx else size.width.toFloat()
                        val heightPx = if (latestViewportHeightPx > 0f) latestViewportHeightPx else size.height.toFloat()
                        val side = PlayerGestureHelper.classifySide(down.position.x, widthPx)
                        var totalDx = 0f
                        var totalDy = 0f
                        var gestureMode = 0
                        var currentDragLevel = 0.5f

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount == 0) break
                                if (pressedCount > 1 || latestIsControlsLocked || latestIsLongPress2xActive) {
                                    break
                                }
                                val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.first()
                                if (change.isConsumed) {
                                    break
                                }
                                val delta = change.positionChange()
                                totalDx += delta.x
                                totalDy += delta.y

                                if (gestureMode == 0) {
                                    when {
                                        PlayerGestureHelper.isHorizontalSwipeDominant(totalDx, totalDy, touchSlop) -> {
                                            gestureMode = -1
                                            break
                                        }
                                        PlayerGestureHelper.isVerticalSwipeDominant(totalDx, totalDy, touchSlop) -> {
                                            gestureMode = 1
                                            isGestureDragging = true
                                            currentDragLevel = if (side == PlayerGestureSide.BRIGHTNESS) {
                                                PlayerGestureHelper.readCurrentBrightness(
                                                    latestActivity,
                                                    context,
                                                    latestBrightnessLevel
                                                ).also { brightnessLevel = it }
                                            } else {
                                                PlayerGestureHelper.readCurrentVolumeNormalized(
                                                    latestAudioManager,
                                                    latestVolumeLevel
                                                ).also { volumeLevel = it }
                                            }
                                            // Apply accumulated initial drag delta immediately so short swipes stay responsive
                                            currentDragLevel = PlayerGestureHelper.adjustNormalizedLevel(
                                                currentDragLevel,
                                                totalDy,
                                                heightPx
                                            )
                                            if (side == PlayerGestureSide.BRIGHTNESS) {
                                                brightnessLevel = currentDragLevel
                                                PlayerGestureHelper.applyWindowBrightness(latestActivity, currentDragLevel)
                                            } else {
                                                volumeLevel = currentDragLevel
                                                PlayerGestureHelper.applyMediaVolume(latestAudioManager, currentDragLevel)
                                            }
                                            change.consume()
                                            activeGestureHud = PlayerGestureHudState(
                                                side = side,
                                                level = currentDragLevel,
                                                timestampMs = System.currentTimeMillis()
                                            )
                                        }
                                    }
                                } else if (gestureMode == 1) {
                                    if (delta.y != 0f) {
                                        change.consume()
                                        currentDragLevel = PlayerGestureHelper.adjustNormalizedLevel(
                                            currentDragLevel,
                                            delta.y,
                                            heightPx
                                        )
                                        if (side == PlayerGestureSide.BRIGHTNESS) {
                                            brightnessLevel = currentDragLevel
                                            PlayerGestureHelper.applyWindowBrightness(latestActivity, currentDragLevel)
                                        } else {
                                            volumeLevel = currentDragLevel
                                            PlayerGestureHelper.applyMediaVolume(latestAudioManager, currentDragLevel)
                                        }
                                        activeGestureHud = PlayerGestureHudState(
                                            side = side,
                                            level = currentDragLevel,
                                            timestampMs = System.currentTimeMillis()
                                        )
                                    }
                                }
                            }
                        } finally {
                            if (gestureMode == 1 || isGestureDragging) {
                                isGestureDragging = false
                                gestureHudHideTrigger++
                            }
                        }
                    }
                }
                .pointerInput(manager, inPipMode) {
                    if (inPipMode) return@pointerInput
                    awaitEachGesture {
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Final)
                        } while (event.changes.any { it.pressed })
                        if (latestIsLongPress2xActive) {
                            isLongPress2xActive = false
                            manager.setTemporarySpeedBoost(false)
                        }
                    }
                }
                .testTag("video_player_root")
        ) {
            // Video Surface (TextureView-backed PlayerView avoids SurfaceView Z-order blanking behind Compose overlays)
            AndroidView(
                factory = { ctx ->
                    val inflatedView = try {
                        LayoutInflater.from(ctx).inflate(R.layout.xtream_texture_player_view, null) as? PlayerView
                    } catch (_: Throwable) {
                        null
                    }
                    (inflatedView ?: PlayerView(ctx)).apply {
                        player = manager.exoPlayer
                        useController = false
                        scaleX = 1f
                        scaleY = 1f
                        isClickable = false
                        isFocusable = false
                        keepScreenOn = true
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { playerView ->
                    if (playerView.player !== manager.exoPlayer) {
                        playerView.player = manager.exoPlayer
                    }
                    if (playerView.scaleX != 1f || playerView.scaleY != 1f) {
                        playerView.scaleX = 1f
                        playerView.scaleY = 1f
                    }
                    val lastSize = playerView.tag as? Pair<*, *>
                    if (videoWidth > 0 && videoHeight > 0 && lastSize != (videoWidth to videoHeight)) {
                        playerView.tag = videoWidth to videoHeight
                        playerView.requestLayout()
                    }
                },
                onRelease = { playerView ->
                    try {
                        playerView.player = null
                    } catch (_: Throwable) {}
                },
                modifier = Modifier.fillMaxSize()
            )

            // Hidden native MediaRouteButton host wired to CastButtonFactory ONLY when a real AppCompat theme resolves;
            // otherwise falls back seamlessly to Compose showCastPickerDialog without throwing IllegalArgumentException.
            AndroidView(
                factory = { ctx ->
                    try {
                        val appCompatThemeId = ctx.resources.getIdentifier(
                            "Theme_AppCompat_NoActionBar",
                            "style",
                            ctx.packageName
                        )
                        val lightAttrId = ctx.resources.getIdentifier(
                            "isLightTheme",
                            "attr",
                            ctx.packageName
                        )
                        if (appCompatThemeId != 0 && lightAttrId != 0) {
                            val themedCtx = android.view.ContextThemeWrapper(ctx, appCompatThemeId)
                            val tv = android.util.TypedValue()
                            if (themedCtx.theme.resolveAttribute(lightAttrId, tv, true)) {
                                MediaRouteButton(themedCtx).apply {
                                    manager.castBridge.bindMediaRouteButton(this)
                                    nativeMediaRouteButton = this
                                }
                            } else {
                                android.view.View(ctx)
                            }
                        } else {
                            android.view.View(ctx)
                        }
                    } catch (_: Throwable) {
                        android.view.View(ctx)
                    }
                },
                update = { view ->
                    (view as? MediaRouteButton)?.let { btn ->
                        manager.castBridge.bindMediaRouteButton(btn)
                        nativeMediaRouteButton = btn
                    }
                },
                modifier = Modifier
                    .size(1.dp)
                    .alpha(0f)
            )

            // Chromecast Active Session Backdrop Overlay (when mirroring to TV)
            if (isCasting && !inPipMode) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xD908080A), Color(0xEC101014))
                            )
                        )
                        .testTag("player_casting_banner"),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = Color(0xEE101014),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.2.dp, XtreamAmber.copy(alpha = 0.78f)),
                        shadowElevation = 12.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.CastConnected,
                                contentDescription = "Connected to Chromecast",
                                tint = XtreamAmber,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Casting to ${castDeviceName ?: "Smart TV"}",
                                color = XtreamGoldLight,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = media.title,
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Surface(
                                onClick = { manager.castBridge.stopCasting() },
                                color = XtreamSurfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, XtreamAmber.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("player_stop_cast_button")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Stop Casting",
                                        color = XtreamAmber,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // All HUD overlays are hidden while inside System Picture-in-Picture window
            if (!inPipMode) {
                // VOD-Only Long-Press 2x Speed Indicator Pill
                if (isLongPress2xActive && isVodContent) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 20.dp)
                            .testTag("player_speed_2x_badge"),
                        color = XtreamAmber,
                        shape = RoundedCornerShape(20.dp),
                        shadowElevation = 6.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.FastForward,
                                contentDescription = "2x Playback Speed",
                                tint = Color.Black,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "2x Speed",
                                color = Color.Black,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }

                // Double-Tap ±10s Seek Visual Feedback (Left: -10s, Right: +10s)
                val seekFeedback = doubleTapSeekFeedback
                if (seekFeedback != null) {
                    val isForward = seekFeedback.first > 0
                    Surface(
                        modifier = Modifier
                            .align(if (isForward) Alignment.CenterEnd else Alignment.CenterStart)
                            .padding(horizontal = 42.dp)
                            .testTag("player_double_tap_feedback"),
                        color = Color(0xCC101014),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.5.dp, XtreamAmber)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isForward) Icons.Default.Forward10 else Icons.Default.Replay10,
                                contentDescription = if (isForward) "Skip forward 10 seconds" else "Skip back 10 seconds",
                                tint = XtreamAmber,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isForward) "+10s" else "-10s",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Custom Modern Circular Loading Animation (zero loading text overlays; skipped for instant local offline playback)
                if ((isBuffering || isSwitchingSource || isResolvingSource) && streamError == null && !isLocalOfflinePlayback) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.36f)),
                        contentAlignment = Alignment.Center
                    ) {
                        PlayerCircularLoadingAnimation(
                            modifier = Modifier
                                .size(84.dp)
                                .testTag("player_loading_animation")
                        )
                    }
                }

                // Sleek Animated Gesture Level HUD (Brightness: XX% / Volume: XX% or Muted)
                val gestureHud = activeGestureHud
                AnimatedVisibility(
                    visible = gestureHud != null && !isControlsLocked,
                    enter = fadeIn(animationSpec = tween(120)),
                    exit = fadeOut(animationSpec = tween(240)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 68.dp)
                ) {
                    if (gestureHud != null) {
                        val isBrightness = gestureHud.side == PlayerGestureSide.BRIGHTNESS
                        val percent = PlayerGestureHelper.toPercent(gestureHud.level)
                        val hudIcon = if (isBrightness) {
                            when {
                                percent >= 70 -> Icons.Default.BrightnessHigh
                                percent >= 30 -> Icons.Default.BrightnessMedium
                                else -> Icons.Default.BrightnessLow
                            }
                        } else {
                            when {
                                percent == 0 -> Icons.AutoMirrored.Filled.VolumeOff
                                percent < 45 -> Icons.AutoMirrored.Filled.VolumeDown
                                else -> Icons.AutoMirrored.Filled.VolumeUp
                            }
                        }
                        val hudLabel = if (isBrightness) {
                            "Brightness: $percent%"
                        } else if (percent == 0) {
                            "Muted"
                        } else {
                            "Volume: $percent%"
                        }
                        Surface(
                            modifier = Modifier
                                .testTag(if (isBrightness) "player_brightness_hud" else "player_volume_hud"),
                            color = Color(0xE6101014),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, XtreamAmber.copy(alpha = 0.72f)),
                            shadowElevation = 8.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .width(210.dp)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = hudIcon,
                                        contentDescription = hudLabel,
                                        tint = XtreamAmber,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = hudLabel,
                                        color = XtreamAmber,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(XtreamBorder)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(gestureHud.level.coerceIn(0f, 1f))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(50))
                                            .background(XtreamAmber)
                                    )
                                }
                            }
                        }
                    }
                }

                // Stream Error Display
                val currentErrorText = streamError
                if (currentErrorText != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.78f))
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = currentErrorText,
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Surface(
                                    onClick = { manager.retryCurrentStream() },
                                    color = XtreamAmber,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = if (manager.resolvedCandidates.value.isNotEmpty()) "Retry Stream" else "Play Demo Stream",
                                        color = Color.Black,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                                    )
                                }
                                if (isWebPageSource && currentStreamUrl.startsWith("http", ignoreCase = true)) {
                                    Surface(
                                        onClick = { manager.enableWebEmbedFallback() },
                                        color = Color(0xFF1F3424),
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.7f)),
                                        modifier = Modifier.testTag("player_switch_web_embed_btn")
                                    ) {
                                        Text(
                                            text = "Open In-App Web Player",
                                            color = LiveGreen,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                                        )
                                    }
                                }
                                Surface(
                                    onClick = { manager.playDemoFallback() },
                                    color = Color(0xFF3A2F12),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "Play Demo Stream",
                                        color = XtreamGoldLight,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                                    )
                                }
                                Surface(
                                    onClick = { exitPlayer() },
                                    color = XtreamSurfaceElevated,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "Exit Player",
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Locked Minimal Overlay Controller
                AnimatedVisibility(
                    visible = showControls && isControlsLocked,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(20.dp)
                ) {
                    Surface(
                        onClick = { isControlsLocked = false },
                        color = Color(0xCC000000),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, XtreamAmber),
                        modifier = Modifier.testTag("player_unlock_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.LockOpen,
                                contentDescription = "Unlock Player Controls",
                                tint = XtreamAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Screen Locked • Tap to Unlock",
                                color = XtreamAmber,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Full Custom Overlay Controller (Simple & Classical Black & Gold HUD)
                AnimatedVisibility(
                    visible = showControls && !isControlsLocked,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Top gradient scrim (keeps center video crystal clear)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp)
                                .align(Alignment.TopCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.78f),
                                            Color.Black.copy(alpha = 0.36f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                        // Bottom gradient scrim
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.42f),
                                            Color.Black.copy(alpha = 0.86f)
                                        )
                                    )
                                )
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .safeDrawingPadding()
                                .padding(horizontal = if (isPortraitShortDrama) 14.dp else 20.dp, vertical = 14.dp)
                        ) {
                        // Top Bar Controls
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                IconButton(
                                    onClick = { exitPlayer() },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .background(Color(0x88000000), CircleShape)
                                        .testTag("player_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        tint = Color.White
                                    )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = media.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isLiveChannel) {
                                        Text(
                                            text = listOfNotNull(
                                                media.channelNumber.takeIf { it.isNotBlank() }?.let { "CH $it" },
                                                media.country.takeIf { it.isNotBlank() }
                                            ).joinToString(" • ").ifBlank { "Live TV" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.7f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontSize = 11.sp
                                        )
                                    } else if (!episode?.title.isNullOrBlank()) {
                                        Text(
                                            text = episode?.title.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.72f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontSize = 11.sp
                                        )
                                    }
                                    if (isLocalOfflinePlayback) {
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Surface(
                                            color = LiveGreen.copy(alpha = 0.2f),
                                            shape = RoundedCornerShape(4.dp),
                                            border = BorderStroke(0.8.dp, LiveGreen.copy(alpha = 0.75f)),
                                            modifier = Modifier.testTag("player_offline_badge")
                                        ) {
                                            Text(
                                                text = "OFFLINE • IN-APP",
                                                color = LiveGreen,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Top Right Overlay Controls (Channels/Parts, Minimize, Lock -> PiP -> Settings)
                            Row(
                                modifier = Modifier
                                    .then(
                                        if (isPortraitShortDrama) {
                                            Modifier.widthIn(max = 156.dp)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isLiveChannel) {
                                    Surface(
                                        onClick = { showChannelDrawer = true },
                                        color = Color(0x99000000),
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, XtreamAmber),
                                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.Tv, contentDescription = null, tint = XtreamAmber, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("Channels", color = XtreamAmber, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                } else if (media.episodes.isNotEmpty()) {
                                    Surface(
                                        onClick = { showEpisodesDrawer = true },
                                        color = Color(0x99000000),
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, XtreamAmber),
                                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, tint = XtreamAmber, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = if (media.type == MediaType.SHORT_DRAMA) "Parts" else "Episodes",
                                                color = XtreamAmber,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                // Minimal Icon-Only Minimize Button
                                IconButton(
                                    onClick = { minimizeToMiniPlayer() },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("player_minimize_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Minimize to Mini Player",
                                        tint = Color.White.copy(alpha = 0.88f),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }

                                // Lock Screen Controls Button (Left of PiP)
                                IconButton(
                                    onClick = {
                                        isControlsLocked = true
                                        showChannelDrawer = false
                                        showEpisodesDrawer = false
                                        showQualityDrawer = false
                                        showSettingsDrawer = false
                                        showCastPickerDialog = false
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("player_lock_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "Lock Screen",
                                        tint = Color.White.copy(alpha = 0.88f),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }

                                // System Picture-in-Picture Button (Left of Settings, Right of Lock)
                                IconButton(
                                    onClick = { enterSystemPipOrMinimize() },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("player_pip_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PictureInPictureAlt,
                                        contentDescription = "Picture in Picture",
                                        tint = Color.White.copy(alpha = 0.88f),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }

                                // Player Settings Button (Cast and Quality Control)
                                IconButton(
                                    onClick = {
                                        showChannelDrawer = false
                                        showEpisodesDrawer = false
                                        showQualityDrawer = false
                                        showSettingsDrawer = true
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("player_settings_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Settings,
                                        contentDescription = "Player Settings",
                                        tint = if (showSettingsDrawer || isCasting) XtreamAmber else Color.White.copy(alpha = 0.92f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        // Channel Zap OSD Banner when zapping Live TV
                        val zapped = channelZapTarget
                        if (zapped != null && isLiveChannel) {
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 56.dp)
                                    .testTag("live_channel_zap_osd"),
                                color = Color(0xDD101014),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, XtreamAmber)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(color = XtreamAmber, shape = RoundedCornerShape(4.dp)) {
                                        Text(
                                            text = "CH ${zapped.channelNumber.ifBlank { "•" }}",
                                            color = Color.Black,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = zapped.title,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Center Custom Playback Controls:
                        // Live TV -> Previous Channel Icon, Play/Pause, Next Channel Icon (icon-only, no text)
                        // VOD     -> Rewind 10s, Play/Pause, Forward 10s
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalArrangement = Arrangement.spacedBy(if (isLiveChannel) 18.dp else if (isPortraitShortDrama) 12.dp else 28.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isLiveChannel) {
                                IconButton(
                                    onClick = { latestPrevLiveChannel?.let { zapToChannel(it) } },
                                    enabled = latestPrevLiveChannel != null,
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xB3101014), CircleShape)
                                        .border(
                                            1.dp,
                                            XtreamAmber.copy(alpha = if (latestPrevLiveChannel != null) 0.78f else 0.25f),
                                            CircleShape
                                        )
                                        .testTag("live_prev_channel_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SkipPrevious,
                                        contentDescription = "Previous Channel",
                                        tint = if (latestPrevLiveChannel != null) XtreamGoldLight else XtreamTextMuted,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            } else {
                                IconButton(
                                    onClick = { manager.seekBy(-10_000L) },
                                    modifier = Modifier
                                        .size(54.dp)
                                        .background(Color(0x88000000), CircleShape)
                                        .border(1.dp, XtreamAmber.copy(alpha = 0.5f), CircleShape)
                                        .testTag("player_rewind_10")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Replay10,
                                        contentDescription = "Rewind 10 Seconds",
                                        tint = Color.White,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(if (isLiveChannel) 56.dp else 68.dp)
                                    .clip(CircleShape)
                                    .background(XtreamAmber)
                                    .clickable { manager.togglePlayPause() }
                                    .testTag("player_play_pause_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.Black,
                                    modifier = Modifier.size(if (isLiveChannel) 30.dp else 38.dp)
                                )
                            }

                            if (isLiveChannel) {
                                IconButton(
                                    onClick = { latestNextLiveChannel?.let { zapToChannel(it) } },
                                    enabled = latestNextLiveChannel != null,
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xB3101014), CircleShape)
                                        .border(
                                            1.dp,
                                            XtreamAmber.copy(alpha = if (latestNextLiveChannel != null) 0.78f else 0.25f),
                                            CircleShape
                                        )
                                        .testTag("live_next_channel_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SkipNext,
                                        contentDescription = "Next Channel",
                                        tint = if (latestNextLiveChannel != null) XtreamGoldLight else XtreamTextMuted,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            } else {
                                IconButton(
                                    onClick = { manager.seekBy(10_000L) },
                                    modifier = Modifier
                                        .size(54.dp)
                                        .background(Color(0x88000000), CircleShape)
                                        .border(1.dp, XtreamAmber.copy(alpha = 0.5f), CircleShape)
                                        .testTag("player_forward_10")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Forward10,
                                        contentDescription = "Fast Forward 10 Seconds",
                                        tint = Color.White,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                        }

                        // Bottom Timeline & Controls Overlay
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                        ) {
                            if (isLiveChannel) {
                                if (media.nextShow.isNotBlank()) {
                                    Text(
                                        text = "Up Next: ${media.nextShow}",
                                        color = XtreamTextMuted,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 4.dp)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        IconButton(
                                            onClick = { manager.togglePlayPause() },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("player_bottom_play_pause_button")
                                        ) {
                                            Icon(
                                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                contentDescription = if (isPlaying) "Pause" else "Play",
                                                tint = Color.White,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(4.dp))
                                        val livePulseTransition = rememberInfiniteTransition(label = "player_live_dot_pulse")
                                        val liveDotAlpha by livePulseTransition.animateFloat(
                                            initialValue = 1f,
                                            targetValue = 0.35f,
                                            animationSpec = infiniteRepeatable(
                                                animation = tween(durationMillis = 1050),
                                                repeatMode = RepeatMode.Reverse
                                            ),
                                            label = "player_live_dot_alpha"
                                        )
                                        Surface(
                                            color = XtreamLiveGold,
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier
                                                .sizeIn(minWidth = 48.dp, minHeight = 30.dp)
                                                .testTag("live_status_badge")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(6.dp)
                                                        .alpha(liveDotAlpha)
                                                        .clip(CircleShape)
                                                        .background(Color.Black)
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    text = "Live",
                                                    color = Color.Black,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = media.currentShow.ifBlank { media.title },
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f, fill = false)
                                                .testTag("live_bottom_current_show")
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    Surface(
                                        color = Color(0x9908080A),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(0.5.dp, LiveGreen.copy(alpha = 0.5f)),
                                        modifier = Modifier.testTag("live_hd_badge")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(LiveGreen)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "HD Live",
                                                color = LiveGreen,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            } else {
                                var scrubFraction by remember(media.id, episode?.id) { mutableFloatStateOf(0f) }
                                var hasScrubbedSinceDown by remember(media.id, episode?.id) { mutableStateOf(false) }
                                val currentFraction = if (duration > 0L) {
                                    (currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                                if (!isTimelineScrubbing) {
                                    scrubFraction = currentFraction
                                }
                                val sliderValue = if (isTimelineScrubbing) scrubFraction else currentFraction
                                val displayPosMs = if (isTimelineScrubbing && duration > 0L) {
                                    (scrubFraction * duration).toLong()
                                } else {
                                    currentPosition
                                }

                                if (isTimelineScrubbing && duration > 0L) {
                                    Surface(
                                        color = Color(0xE6101014),
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, XtreamAmber.copy(alpha = 0.75f)),
                                        modifier = Modifier
                                            .align(Alignment.CenterHorizontally)
                                            .padding(bottom = 4.dp)
                                    ) {
                                        Text(
                                            text = "${formatTime(displayPosMs)} / ${formatTime(duration)}",
                                            color = XtreamGoldLight,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Slider(
                                    value = sliderValue,
                                    enabled = duration > 0L && isCurrentMediaSeekable,
                                    onValueChange = { frac ->
                                        isTimelineScrubbing = true
                                        hasScrubbedSinceDown = true
                                        scrubFraction = frac.coerceIn(0f, 1f)
                                    },
                                    onValueChangeFinished = {
                                        val effectiveDur = maxOf(duration, manager.durationMs.value)
                                        if (hasScrubbedSinceDown && effectiveDur > 0L && isCurrentMediaSeekable) {
                                            manager.seekTo((scrubFraction * effectiveDur).toLong())
                                        }
                                        hasScrubbedSinceDown = false
                                        isTimelineScrubbing = false
                                    },
                                    colors = SliderDefaults.colors(
                                        thumbColor = XtreamAmber,
                                        activeTrackColor = XtreamAmber,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("player_timeline_slider")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { manager.togglePlayPause() },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("player_bottom_play_pause_button")
                                        ) {
                                            Icon(
                                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                contentDescription = if (isPlaying) "Pause" else "Play",
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "${formatTime(displayPosMs)} / ${formatTime(duration)}",
                                            color = if (isTimelineScrubbing) XtreamGoldLight else Color.White,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        if (prevEpisode != null) {
                                            IconButton(
                                                onClick = { viewModel.openPlayer(media, prevEpisode) },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(Icons.Default.SkipPrevious, contentDescription = "Previous Part", tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(20.dp))
                                            }
                                        }

                                        if (nextEpisode != null) {
                                            IconButton(
                                                onClick = { viewModel.openPlayer(media, nextEpisode) },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(Icons.Default.SkipNext, contentDescription = "Next Part", tint = XtreamGoldLight, modifier = Modifier.size(20.dp))
                                            }
                                        }

                                        if (isShortDrama) {
                                            val orientationDescription = if (isShortDramaLandscape) {
                                                stringResource(R.string.player_switch_to_portrait)
                                            } else {
                                                stringResource(R.string.player_switch_to_landscape)
                                            }
                                            IconButton(
                                                onClick = {
                                                    isShortDramaLandscape = !isShortDramaLandscape
                                                    showControls = true
                                                },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("player_orientation_toggle_button")
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(Color(0x99101014))
                                                        .border(
                                                            width = 0.8.dp,
                                                            color = XtreamAmber.copy(alpha = 0.72f),
                                                            shape = RoundedCornerShape(10.dp)
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = if (isShortDramaLandscape) {
                                                            Icons.Default.StayCurrentPortrait
                                                        } else {
                                                            Icons.Default.StayCurrentLandscape
                                                        },
                                                        contentDescription = orientationDescription,
                                                        tint = XtreamGoldLight,
                                                        modifier = Modifier.size(19.dp)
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
        }

        if (!inPipMode) {
            // JioTV-Style Live Channel Guide Drawer
            AnimatedVisibility(
                visible = showChannelDrawer,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(330.dp)
            ) {
                var drawerSearch by remember { mutableStateOf("") }
                var drawerCategory by remember { mutableStateOf("ALL") }
                val drawerCategories = remember(adminCategories) {
                    val liveCats = adminCategories
                        .filter { it.scope == CategoryScope.LIVE_TV || (it.scope == CategoryScope.ALL && !it.id.startsWith("builtin_")) }
                        .map { it.name.trim() }
                        .filter { it.isNotEmpty() }
                    (listOf("ALL") + liveCats).distinctBy { it.lowercase() }
                }
                val filteredDrawerChannels = remember(allChannels, drawerSearch, drawerCategory) {
                    allChannels.filter { ch ->
                        val catOk = drawerCategory == "ALL" ||
                            ch.categories.any { it.contains(drawerCategory, ignoreCase = true) } ||
                            ch.genres.any { it.contains(drawerCategory, ignoreCase = true) } ||
                            ch.title.contains(drawerCategory, ignoreCase = true) ||
                            ch.currentShow.contains(drawerCategory, ignoreCase = true)
                        val qOk = drawerSearch.isBlank() ||
                            ch.title.contains(drawerSearch, ignoreCase = true) ||
                            ch.currentShow.contains(drawerSearch, ignoreCase = true) ||
                            ch.nextShow.contains(drawerSearch, ignoreCase = true) ||
                            ch.channelNumber.contains(drawerSearch, ignoreCase = true)
                        catOk && qOk
                    }
                }

                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(1.dp, XtreamBorder),
                    color = Color(0xF508080A)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Live TV Guide (${filteredDrawerChannels.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = XtreamAmber,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Tap any channel for instant zap",
                                    color = XtreamTextMuted,
                                    fontSize = 10.sp
                                )
                            }
                            IconButton(
                                onClick = { showChannelDrawer = false },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = XtreamTextMuted)
                            }
                        }

                        OutlinedTextField(
                            value = drawerSearch,
                            onValueChange = { drawerSearch = it },
                            placeholder = { Text("Search channel or show...", fontSize = 12.sp, color = XtreamTextMuted) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = XtreamAmber, modifier = Modifier.size(16.dp)) },
                            trailingIcon = {
                                if (drawerSearch.isNotEmpty()) {
                                    IconButton(onClick = { drawerSearch = "" }, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Default.Clear, contentDescription = "Clear", tint = XtreamTextMuted, modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 8.dp)
                                .testTag("player_channel_guide_search"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = XtreamAmber,
                                unfocusedBorderColor = XtreamBorder,
                                focusedTextColor = XtreamTextPrimary,
                                unfocusedTextColor = XtreamTextPrimary,
                                focusedContainerColor = XtreamSurface,
                                unfocusedContainerColor = XtreamSurface
                            )
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            drawerCategories.forEach { cat ->
                                val isSel = drawerCategory.equals(cat, ignoreCase = true)
                                Surface(
                                    onClick = { drawerCategory = cat },
                                    color = if (isSel) XtreamAmber else XtreamSurface,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(0.8.dp, if (isSel) XtreamAmber else XtreamBorder)
                                ) {
                                    Text(
                                        text = if (cat == "ALL") "All" else cat,
                                        color = if (isSel) Color.Black else XtreamTextPrimary,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val uniqueDrawerChannels = filteredDrawerChannels.distinctBy { it.id }
                            itemsIndexed(uniqueDrawerChannels, key = { idx, ch -> "player_ch_${ch.id}_$idx" }) { _, ch ->
                                val isCurrent = ch.id == media.id
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(1.dp, if (isCurrent) XtreamAmber else XtreamBorder, RoundedCornerShape(10.dp))
                                        .clickable { zapToChannel(ch) },
                                    color = if (isCurrent) XtreamAmber.copy(alpha = 0.16f) else XtreamSurfaceCard
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        com.example.ui.components.LiveChannelLogoBadge(
                                            channel = ch,
                                            modifier = Modifier.size(40.dp),
                                            compact = true
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (ch.channelNumber.isNotEmpty()) {
                                                    Text(
                                                        text = "CH ${ch.channelNumber}",
                                                        color = XtreamAmber,
                                                        fontWeight = FontWeight.Black,
                                                        fontSize = 10.sp
                                                    )
                                                }
                                                PulsingLiveGoldBadge(
                                                    isLive = ch.isLive,
                                                    compact = true
                                                )
                                            }
                                            Text(
                                                text = ch.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Now: ${ch.currentShow.ifBlank { "24/7 Live Broadcast" }}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = XtreamGoldLight,
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (ch.nextShow.isNotBlank()) {
                                                Text(
                                                    text = "Next: ${ch.nextShow}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = XtreamTextMuted,
                                                    fontSize = 9.sp,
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

            // Episodes Drawer
            AnimatedVisibility(
                visible = showEpisodesDrawer,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(290.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(1.dp, XtreamBorder),
                    color = Color(0xF508080A)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (media.type == MediaType.SHORT_DRAMA) "Drama Parts" else "Episodes List",
                                style = MaterialTheme.typography.titleMedium,
                                color = XtreamAmber,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(onClick = { showEpisodesDrawer = false }) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = XtreamTextMuted)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(sortedEpisodes, key = { idx, ep -> "player_ep_${ep.id}_$idx" }) { _, ep ->
                                val isCurrent = ep.id == episode?.id
                                val isPartOffline = fastDownloads.any { dl ->
                                    dl.mediaId == media.id &&
                                        dl.status == DownloadStatus.COMPLETED &&
                                        (dl.episodeId == ep.id ||
                                            (ep.episodeNumber > 0 && dl.episodeNumber == ep.episodeNumber) ||
                                            dl.id == DownloadController.buildDownloadId(media, ep))
                                }
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .border(
                                            1.dp,
                                            when {
                                                isCurrent -> XtreamAmber
                                                isPartOffline -> LiveGreen.copy(alpha = 0.6f)
                                                else -> XtreamBorder
                                            },
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable {
                                            viewModel.openPlayer(media, ep)
                                            showEpisodesDrawer = false
                                        },
                                    color = if (isCurrent) XtreamAmber.copy(alpha = 0.2f) else XtreamSurfaceCard
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (media.type == MediaType.SHORT_DRAMA) {
                                                    "Part ${ep.episodeNumber}: ${ep.title}"
                                                } else {
                                                    "Ep ${ep.episodeNumber}: ${ep.title}"
                                                },
                                                color = Color.White,
                                                fontWeight = FontWeight.SemiBold,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (isPartOffline) "${ep.duration} • Instant Offline" else "${ep.duration} • 1080p HD",
                                                color = if (isPartOffline) LiveGreen else XtreamTextMuted,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 11.sp
                                            )
                                        }
                                        if (isPartOffline) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                color = LiveGreen.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(4.dp),
                                                border = BorderStroke(0.7.dp, LiveGreen.copy(alpha = 0.65f)),
                                                modifier = Modifier.testTag("player_drawer_ep_offline_${ep.episodeNumber}")
                                            ) {
                                                Text(
                                                    text = "Offline",
                                                    color = LiveGreen,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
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

            // Stream Quality & Data Saver Drawer
            AnimatedVisibility(
                visible = showQualityDrawer,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(290.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(1.dp, XtreamBorder),
                    color = Color(0xF508080A)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.HighQuality, contentDescription = null, tint = XtreamAmber, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Stream Quality",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = XtreamAmber,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            IconButton(onClick = { showQualityDrawer = false }) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = XtreamTextMuted)
                            }
                        }

                        Text(
                            text = "Choose resolution or enable Data Saver mode on mobile networks.",
                            style = MaterialTheme.typography.labelSmall,
                            color = XtreamTextMuted,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )

                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(StreamQuality.entries, key = { it.name }) { q ->
                                val isSelected = q == selectedQuality
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(
                                            1.dp,
                                            if (isSelected) (if (q == StreamQuality.DATA_SAVER) Color(0xFF4CAF50) else XtreamAmber) else XtreamBorder,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable {
                                            manager.applyQuality(q)
                                            showQualityDrawer = false
                                        },
                                    color = if (isSelected) {
                                        if (q == StreamQuality.DATA_SAVER) Color(0x334CAF50) else XtreamAmber.copy(alpha = 0.2f)
                                    } else XtreamSurfaceCard
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = q.label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = q.description,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = XtreamTextMuted,
                                                fontSize = 10.sp
                                            )
                                        }
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "Selected",
                                                tint = if (q == StreamQuality.DATA_SAVER) Color(0xFF81C784) else XtreamAmber,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Unified Player Settings Drawer (Cast and Stream Quality Control)
            AnimatedVisibility(
                visible = showSettingsDrawer,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(310.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(1.dp, XtreamBorder)
                        .testTag("player_settings_drawer"),
                    color = Color(0xF508080A)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Settings, contentDescription = null, tint = XtreamAmber, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Player Settings",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = XtreamAmber,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            IconButton(
                                onClick = { showSettingsDrawer = false },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close Settings", tint = XtreamTextMuted)
                            }
                        }

                        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            // 1. Cast to TV
                            item(key = "settings_cast_item") {
                                Surface(
                                    onClick = {
                                        showSettingsDrawer = false
                                        openCastSelector()
                                    },
                                    color = if (isCasting) XtreamAmber.copy(alpha = 0.2f) else XtreamSurfaceCard,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (isCasting) XtreamAmber else XtreamBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .sizeIn(minHeight = 48.dp)
                                        .testTag("player_settings_cast_item")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isCasting) Icons.Default.CastConnected else Icons.Default.Cast,
                                            contentDescription = "Cast to TV",
                                            tint = XtreamAmber,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Cast",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = if (isCasting) "Connected to ${castDeviceName ?: "Smart TV"}" else "Stream to Chromecast or Smart TV",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = XtreamTextMuted,
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                }
                            }

                            // 2. Playback Speed Control (VOD only: Movies & Short Dramas)
                            if (isVodContent) {
                                item(key = "settings_speed_section") {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = "Playback Speed",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = XtreamGoldLight,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.testTag("player_settings_speed_section")
                                        )
                                        val speedOptions = listOf(
                                            0.5f to "0.5x",
                                            1.0f to "1x",
                                            1.25f to "1.25x",
                                            1.5f to "1.5x",
                                            2.0f to "2x"
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            speedOptions.forEach { (speedVal, speedLabel) ->
                                                val isSpeedSelected = kotlin.math.abs(basePlaybackSpeed - speedVal) < 0.01f
                                                Surface(
                                                    onClick = { manager.setBasePlaybackSpeed(speedVal) },
                                                    color = if (isSpeedSelected) XtreamAmber.copy(alpha = 0.22f) else XtreamSurfaceCard,
                                                    shape = RoundedCornerShape(8.dp),
                                                    border = BorderStroke(
                                                        1.dp,
                                                        if (isSpeedSelected) XtreamAmber else XtreamBorder
                                                    ),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .sizeIn(minHeight = 48.dp)
                                                        .testTag("player_speed_option_$speedLabel")
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(
                                                            text = speedLabel,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontSize = 11.sp,
                                                            color = if (isSpeedSelected) XtreamGoldLight else Color.White,
                                                            fontWeight = if (isSpeedSelected) FontWeight.Bold else FontWeight.Medium,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // 3. Stream Quality Control
                            item(key = "settings_quality_header") {
                                Text(
                                    text = "Quality Control",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = XtreamGoldLight,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("player_settings_quality_section")
                                )
                            }

                            items(StreamQuality.entries, key = { "settings_${it.name}" }) { q ->
                                val isSelected = q == selectedQuality
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .sizeIn(minHeight = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(
                                            1.dp,
                                            if (isSelected) (if (q == StreamQuality.DATA_SAVER) Color(0xFF4CAF50) else XtreamAmber) else XtreamBorder,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { manager.applyQuality(q) }
                                        .testTag("player_quality_option_${q.name}"),
                                    color = if (isSelected) {
                                        if (q == StreamQuality.DATA_SAVER) Color(0x334CAF50) else XtreamAmber.copy(alpha = 0.2f)
                                    } else XtreamSurfaceCard
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = q.label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = q.description,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = XtreamTextMuted,
                                                fontSize = 10.sp
                                            )
                                        }
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "Selected",
                                                tint = if (q == StreamQuality.DATA_SAVER) Color(0xFF81C784) else XtreamAmber,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Google Cast Route & Session Picker Sheet (fallback when native GMS Cast dialog isn't active)
            if (showCastPickerDialog) {
                AlertDialog(
                    onDismissRequest = { showCastPickerDialog = false },
                    modifier = Modifier.testTag("cast_device_picker_dialog"),
                    containerColor = XtreamSurfaceCard,
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (isCasting) Icons.Default.CastConnected else Icons.Default.Cast,
                                contentDescription = "Cast to TV",
                                tint = XtreamAmber,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Cast to TV / Receiver",
                                color = XtreamTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isCasting) {
                                Text(
                                    text = "Currently casting to ${castDeviceName ?: "Smart TV"}.",
                                    color = XtreamGoldLight,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else if (discoveredCastRoutes.isEmpty()) {
                                Text(
                                    text = if (isCastSdkAvailable) {
                                        "Searching for Chromecast or Google Cast TVs on your Wi-Fi network..."
                                    } else {
                                        "Connect your device and smart TV to the same Wi-Fi network with Google Play Services enabled to cast."
                                    },
                                    color = XtreamTextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            } else {
                                Text(
                                    text = "Select a nearby Cast device:",
                                    color = XtreamTextSecondary,
                                    style = MaterialTheme.typography.labelMedium
                                )
                                discoveredCastRoutes.forEach { route ->
                                    Surface(
                                        onClick = {
                                            manager.castBridge.selectRouteById(route.id)
                                            showCastPickerDialog = false
                                        },
                                        color = if (route.isSelected) XtreamAmber.copy(alpha = 0.2f) else XtreamSurfaceElevated,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (route.isSelected) XtreamAmber else XtreamBorder
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Tv,
                                                contentDescription = route.name,
                                                tint = XtreamAmber,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = route.name,
                                                    color = XtreamTextPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    style = MaterialTheme.typography.bodyMedium
                                                )
                                                Text(
                                                    text = route.description,
                                                    color = XtreamTextMuted,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        if (isCasting) {
                            Button(
                                onClick = {
                                    manager.castBridge.stopCasting()
                                    showCastPickerDialog = false
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = XtreamAmber,
                                    contentColor = Color.Black
                                )
                            ) {
                                Text("Disconnect", fontWeight = FontWeight.Bold)
                            }
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { showCastPickerDialog = false },
                            modifier = Modifier.testTag("cast_device_picker_close_btn")
                        ) {
                            Text("Close", color = XtreamTextSecondary)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun PlayerCircularLoadingAnimation(
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "player_circular_loader")
    val outerAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "outer_ring"
    )
    val innerAngle by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1650, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "inner_ring"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_core"
    )

    Canvas(modifier = modifier) {
        val diameter = size.minDimension
        val center = Offset(size.width / 2f, size.height / 2f)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    XtreamAmber.copy(alpha = 0.28f * pulse),
                    Color.Transparent
                ),
                center = center,
                radius = diameter * 0.56f
            ),
            radius = diameter * 0.56f,
            center = center
        )

        drawCircle(
            color = Color.White.copy(alpha = 0.14f),
            radius = diameter * 0.43f,
            center = center,
            style = Stroke(width = diameter * 0.055f)
        )

        val outerRadius = diameter * 0.43f
        rotate(degrees = outerAngle, pivot = center) {
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color.Transparent,
                        XtreamAmber.copy(alpha = 0.45f),
                        XtreamGoldLight,
                        Color.White
                    ),
                    center = center
                ),
                startAngle = 0f,
                sweepAngle = 250f,
                useCenter = false,
                topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                size = Size(outerRadius * 2f, outerRadius * 2f),
                style = Stroke(width = diameter * 0.068f, cap = StrokeCap.Round)
            )
        }

        val innerRadius = diameter * 0.28f
        rotate(degrees = innerAngle, pivot = center) {
            drawArc(
                color = XtreamGoldLight.copy(alpha = 0.85f),
                startAngle = 25f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(center.x - innerRadius, center.y - innerRadius),
                size = Size(innerRadius * 2f, innerRadius * 2f),
                style = Stroke(width = diameter * 0.05f, cap = StrokeCap.Round)
            )
            drawArc(
                color = XtreamAmber.copy(alpha = 0.65f),
                startAngle = 205f,
                sweepAngle = 120f,
                useCenter = false,
                topLeft = Offset(center.x - innerRadius, center.y - innerRadius),
                size = Size(innerRadius * 2f, innerRadius * 2f),
                style = Stroke(width = diameter * 0.05f, cap = StrokeCap.Round)
            )
        }

        drawCircle(
            color = XtreamAmber.copy(alpha = 0.85f * pulse),
            radius = diameter * 0.085f * pulse,
            center = center
        )
    }
}

private fun formatTime(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val hours = minutes / 60
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes % 60, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun InAppWebEmbedPlayer(
    title: String,
    url: String,
    onBack: () -> Unit,
    onMinimize: () -> Unit,
    modifier: Modifier = Modifier
) {
    val resolvedEmbedUrl = remember(url) {
        MediaUrlResolver.buildVidsrcEmbedUrl(url) ?: MediaUrlResolver.normalizeUriOrPath(url)
    }
    val isVidsrcEmbed = remember(resolvedEmbedUrl) {
        MediaUrlResolver.isVidsrcEmbedUrl(resolvedEmbedUrl)
    }
    var isPageLoading by remember(resolvedEmbedUrl) { mutableStateOf(true) }
    var showChromeBar by remember { mutableStateOf(true) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(showChromeBar, isPageLoading) {
        if (showChromeBar && !isPageLoading) {
            delay(3500L)
            showChromeBar = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                webViewRef?.stopLoading()
                webViewRef?.loadUrl("about:blank")
                webViewRef?.destroy()
            } catch (_: Throwable) {}
            webViewRef = null
        }
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .testTag("player_web_embed_view")
    ) {
        if (resolvedEmbedUrl.startsWith("http://", ignoreCase = true) || resolvedEmbedUrl.startsWith("https://", ignoreCase = true)) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setBackgroundColor(android.graphics.Color.BLACK)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.setSupportZoom(false)
                        settings.builtInZoomControls = false
                        settings.displayZoomControls = false
                        settings.textZoom = 100
                        settings.setSupportMultipleWindows(false)
                        settings.javaScriptCanOpenWindowsAutomatically = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        settings.userAgentString = MediaUrlResolver.BROWSER_USER_AGENT
                        webChromeClient = object : WebChromeClient() {
                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: android.os.Message?
                            ): Boolean = false
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val reqUrl = request?.url?.toString().orEmpty()
                                if (PlaybackRouter.isAdOrTrackerHost(reqUrl)) {
                                    return WebResourceResponse(
                                        "text/plain",
                                        "utf-8",
                                        ByteArrayInputStream(ByteArray(0))
                                    )
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val nextUrl = request?.url?.toString().orEmpty()
                                if (PlaybackRouter.isAdOrTrackerHost(nextUrl)) return true
                                return !nextUrl.startsWith("http://", ignoreCase = true) &&
                                    !nextUrl.startsWith("https://", ignoreCase = true)
                            }

                            override fun onPageStarted(view: WebView?, pageUrl: String?, favicon: android.graphics.Bitmap?) {
                                isPageLoading = true
                            }

                            override fun onPageFinished(view: WebView?, pageUrl: String?) {
                                isPageLoading = false
                            }
                        }
                        if (isVidsrcEmbed) {
                            loadDataWithBaseURL(
                                "https://vidsrc.sh/",
                                MediaUrlResolver.buildVidsrcIframeHtml(resolvedEmbedUrl),
                                "text/html",
                                "utf-8",
                                null
                            )
                        } else {
                            loadUrl(resolvedEmbedUrl)
                        }
                        webViewRef = this
                    }
                },
                update = { wv ->
                    val currentTag = wv.tag as? String
                    if (currentTag != resolvedEmbedUrl) {
                        wv.tag = resolvedEmbedUrl
                        if (isVidsrcEmbed) {
                            wv.loadDataWithBaseURL(
                                "https://vidsrc.sh/",
                                MediaUrlResolver.buildVidsrcIframeHtml(resolvedEmbedUrl),
                                "text/html",
                                "utf-8",
                                null
                            )
                        } else if (wv.url != resolvedEmbedUrl) {
                            wv.loadUrl(resolvedEmbedUrl)
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Invalid embed URL",
                    color = XtreamTextSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        if (isPageLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                PlayerCircularLoadingAnimation(modifier = Modifier.size(56.dp))
            }
        }

        // Invisible tap strip along the top edge to reveal Back / Reload when hidden
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .align(Alignment.TopCenter)
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null
                ) { showChromeBar = true }
        )

        // Ultra-minimal top bar: Back, Title, Reload only
        AnimatedVisibility(
            visible = showChromeBar,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xAA000000), Color.Transparent)
                        )
                    )
                    .safeDrawingPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("player_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = {
                        if (isVidsrcEmbed) {
                            webViewRef?.loadDataWithBaseURL(
                                "https://vidsrc.sh/",
                                MediaUrlResolver.buildVidsrcIframeHtml(resolvedEmbedUrl),
                                "text/html",
                                "utf-8",
                                null
                            )
                        } else {
                            webViewRef?.reload()
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("player_web_reload_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Reload",
                        tint = Color.White.copy(alpha = 0.9f)
                    )
                }
            }
        }
    }
}

