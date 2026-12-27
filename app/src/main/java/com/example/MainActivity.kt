package com.example

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import com.example.data.model.DownloadStatus
import com.example.data.model.MediaType
import com.example.ui.MainViewModel
import com.example.ui.Screen
import com.example.ui.admin.AdminPanelScreen
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.ParentalLockScreen
import com.example.ui.components.XtreamBottomBar
import com.example.ui.components.XtreamGoldEdgeGlowOverlay
import com.example.ui.components.XtreamIntroOverlay
import com.example.ui.detail.ContentDetailScreen
import com.example.ui.downloads.DownloadsScreen
import com.example.ui.favorites.FavoritesScreen
import com.example.ui.home.HomeScreen
import com.example.ui.livetv.LiveTvScreen
import com.example.ui.player.MiniPlayerOverlay
import com.example.ui.player.PipHelper
import com.example.ui.player.PipHelper.findComponentActivity
import com.example.ui.player.PlayerGestureHelper
import com.example.ui.player.VideoPlayerScreen
import com.example.ui.player.XtreamPlaybackManager
import com.example.ui.player.rememberIsInPipMode
import com.example.ui.profile.ProfileScreen
import com.example.ui.search.SearchScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamBlack
import com.example.ui.theme.XtreamSurfaceCard
import com.example.ui.theme.XtreamTextPrimary
import com.example.ui.theme.XtreamTextSecondary
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : FragmentActivity() {

    override val defaultViewModelProviderFactory: ViewModelProvider.Factory
        get() {
            val delegate = super.defaultViewModelProviderFactory
            val currentApp = application
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                    if (modelClass == MainViewModel::class.java && currentApp != null) {
                        return MainViewModel(currentApp) as T
                    }
                    return delegate.create(modelClass, extras)
                }

                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass == MainViewModel::class.java && currentApp != null) {
                        return MainViewModel(currentApp) as T
                    }
                    return delegate.create(modelClass)
                }
            }
        }

    private val viewModel: MainViewModel by viewModels()
    private var wentToBackground: Boolean = false

    override fun onStop() {
        super.onStop()
        val inPip = try {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isInPictureInPictureMode
        } catch (_: Throwable) {
            false
        }
        if (!isChangingConfigurations && !inPip) {
            wentToBackground = true
        }
    }

    override fun onStart() {
        super.onStart()
        if (wentToBackground) {
            wentToBackground = false
            try {
                viewModel.lockForReopenIfParentalEnabled()
            } catch (_: Throwable) {}
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
        } catch (_: Throwable) {
            // Firebase initialization handled safely across all Android versions
        }

        try {
            enableEdgeToEdge()
        } catch (_: Throwable) {}
        try {
            PlayerGestureHelper.applyWindowBrightness(this, 1.0f)
        } catch (_: Throwable) {}

        setContent {
            MyApplicationTheme {
                var showSplash by rememberSaveable { mutableStateOf(true) }
                val isAuthenticated by viewModel.isAuthenticated.collectAsState()
                val isParentalLockRequired by viewModel.isParentalLockRequired.collectAsState()
                val currentScreen by viewModel.currentScreen.collectAsState()
                val inPipMode = rememberIsInPipMode()
                val isPlayerActive = !showSplash && isAuthenticated && !isParentalLockRequired && currentScreen == Screen.PLAYER

                Box(modifier = Modifier.fillMaxSize()) {
                    // Always pre-mount the app underneath the intro so Home/Auth loads & decodes
                    // during the 3.45s intro and appears INSTANTLY with zero black screen!
                    MainAppContent(viewModel = viewModel)

                    if (!showSplash && !inPipMode && !isPlayerActive) {
                        XtreamGoldEdgeGlowOverlay(
                            subtleMode = false,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    if (showSplash) {
                        XtreamIntroOverlay(
                            onFinished = { showSplash = false }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MainAppContent(viewModel: MainViewModel) {
    val isAuthenticated by viewModel.isAuthenticated.collectAsState()
    val isParentalLockRequired by viewModel.isParentalLockRequired.collectAsState()
    val userProfile by viewModel.userProfile.collectAsState()
    val currentScreen by viewModel.currentScreen.collectAsState()
    val fastDownloads by viewModel.fastDownloads.collectAsState()
    val missingExternalAppPrompt by viewModel.missingExternalAppPrompt.collectAsState()
    val activePlaybackMedia by viewModel.activePlaybackMedia.collectAsState()
    val activePlaybackEpisode by viewModel.activePlaybackEpisode.collectAsState()
    val isMiniPlayerActive by viewModel.isMiniPlayerActive.collectAsState()

    val context = LocalContext.current
    val activity = remember(context) { context.findComponentActivity() }
    val inPipMode = rememberIsInPipMode()

    LaunchedEffect(activity) {
        try {
            PlayerGestureHelper.applyWindowBrightness(activity, 1.0f)
        } catch (_: Throwable) {}
    }

    // Lazily create XtreamPlaybackManager ONLY when the user actually opens the player or plays media
    // so cold app launch avoids initializing ExoPlayer, MediaCodec renderers, SimpleCache, and CastContext on the main thread.
    val isUnlockedSession = isAuthenticated && !isParentalLockRequired
    val needsPlaybackManager = isUnlockedSession &&
        (currentScreen == Screen.PLAYER || isMiniPlayerActive || activePlaybackMedia != null)

    val playbackManagerHolder = remember(context.applicationContext) {
        object {
            var instance: XtreamPlaybackManager? = null
            fun getOrCreate(): XtreamPlaybackManager {
                return instance ?: XtreamPlaybackManager(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }
    val activePlaybackManager: XtreamPlaybackManager? = if (needsPlaybackManager) {
        playbackManagerHolder.getOrCreate()
    } else {
        playbackManagerHolder.instance
    }

    DisposableEffect(playbackManagerHolder) {
        onDispose {
            playbackManagerHolder.instance?.release()
            playbackManagerHolder.instance = null
        }
    }

    LaunchedEffect(activePlaybackManager, isUnlockedSession, activePlaybackMedia?.id) {
        if (!isUnlockedSession || activePlaybackMedia == null) {
            activePlaybackManager?.stopAndClear(viewModel)
        }
    }

    // Background monitor ticks position, watch history, & direct live-edge catch-up even while minimized
    LaunchedEffect(activePlaybackManager, isUnlockedSession, activePlaybackMedia?.id) {
        if (activePlaybackManager != null && isUnlockedSession && activePlaybackMedia != null) {
            while (true) {
                activePlaybackManager.tickPlaybackMonitor(viewModel)
                delay(500L)
            }
        }
    }

    val emptyBoolFlow = remember { MutableStateFlow(false) }
    val emptyIntFlow = remember { MutableStateFlow(0) }
    val isPlaying by (activePlaybackManager?.isPlaying ?: emptyBoolFlow).collectAsState()
    val isCasting by (activePlaybackManager?.castBridge?.isCasting ?: emptyBoolFlow).collectAsState()
    val isWebEmbed by (activePlaybackManager?.forceWebEmbedFallback ?: emptyBoolFlow).collectAsState()
    val videoWidth by (activePlaybackManager?.videoWidth ?: emptyIntFlow).collectAsState()
    val videoHeight by (activePlaybackManager?.videoHeight ?: emptyIntFlow).collectAsState()
    var playerSourceRect by remember { mutableStateOf<Rect?>(null) }

    val activeMediaRef = activePlaybackMedia
    val isLiveChannel = activeMediaRef?.isLive == true || activeMediaRef?.type == MediaType.LIVE_TV
    val isPortraitDrama = activeMediaRef != null && !isLiveChannel && activeMediaRef.type == MediaType.SHORT_DRAMA
    val shouldAutoEnterPip = isUnlockedSession &&
        currentScreen == Screen.PLAYER &&
        activeMediaRef != null &&
        isPlaying &&
        !isCasting &&
        !isWebEmbed

    // Keep Android PiP params (aspect ratio, Play/Pause RemoteAction, autoEnter on S+) in sync
    LaunchedEffect(
        activity,
        isPlaying,
        shouldAutoEnterPip,
        videoWidth,
        videoHeight,
        isPortraitDrama,
        playerSourceRect
    ) {
        PipHelper.tryUpdatePipParams(
            activity = activity,
            isPlaying = isPlaying,
            shouldAutoEnter = shouldAutoEnterPip,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            isPortraitDefault = isPortraitDrama,
            sourceRectHint = playerSourceRect
        )
    }

    // Pre-Android 12 (API 26–30) Home button PiP entry
    val latestShouldAutoEnterPip by rememberUpdatedState(shouldAutoEnterPip)
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestVideoWidth by rememberUpdatedState(videoWidth)
    val latestVideoHeight by rememberUpdatedState(videoHeight)
    val latestPortraitDrama by rememberUpdatedState(isPortraitDrama)
    val latestSourceRect by rememberUpdatedState(playerSourceRect)

    if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S) {
        DisposableEffect(activity) {
            val onUserLeaveBehavior = Runnable {
                if (latestShouldAutoEnterPip) {
                    PipHelper.tryEnterPip(
                        activity = activity,
                        isPlaying = latestIsPlaying,
                        videoWidth = latestVideoWidth,
                        videoHeight = latestVideoHeight,
                        isPortraitDefault = latestPortraitDrama,
                        sourceRectHint = latestSourceRect
                    )
                }
            }
            try {
                activity?.addOnUserLeaveHintListener(onUserLeaveBehavior)
            } catch (_: Throwable) {}
            onDispose {
                try {
                    activity?.removeOnUserLeaveHintListener(onUserLeaveBehavior)
                } catch (_: Throwable) {}
            }
        }
    }

    // PiP RemoteAction Play/Pause BroadcastReceiver
    DisposableEffect(context, activePlaybackManager, isAuthenticated) {
        if (!isAuthenticated || activePlaybackManager == null) {
            onDispose {}
        } else {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    if (intent?.action != PipHelper.ACTION_PIP_MEDIA_CONTROL) return
                    when (intent.getIntExtra(PipHelper.EXTRA_CONTROL_TYPE, 0)) {
                        PipHelper.CONTROL_PLAY -> activePlaybackManager.setPlaying(true)
                        PipHelper.CONTROL_PAUSE -> activePlaybackManager.setPlaying(false)
                    }
                }
            }
            try {
                ContextCompat.registerReceiver(
                    context,
                    receiver,
                    IntentFilter(PipHelper.ACTION_PIP_MEDIA_CONTROL),
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
            } catch (_: Throwable) {}
            onDispose {
                try {
                    context.unregisterReceiver(receiver)
                } catch (_: Throwable) {}
            }
        }
    }

    val activeDownloadCount = fastDownloads.count {
        it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
    }

    if (!isAuthenticated) {
        // Direct Auth / Login / Sign-up / Instant Preview
        AuthScreen(viewModel = viewModel)
    } else if (isParentalLockRequired) {
        // Password Lock Gate when Parental Control was enabled from Profile
        ParentalLockScreen(
            userEmail = userProfile.email,
            onUnlock = { entered -> viewModel.unlockParentalControl(entered) },
            onSignOut = { viewModel.signOut {} }
        )
    } else {
        // Authenticated & Unlocked Session
        BackHandler(enabled = currentScreen != Screen.HOME) {
            viewModel.navigateBack()
        }

        when (currentScreen) {
            Screen.PLAYER -> {
                VideoPlayerScreen(
                    viewModel = viewModel,
                    playbackManager = playbackManagerHolder.getOrCreate(),
                    onSourceRectChanged = { rect -> playerSourceRect = rect }
                )
            }
            Screen.ADMIN_PANEL -> {
                AdminPanelScreen(viewModel = viewModel)
            }
            else -> {
                // Persistent 5-Tab Navigation Layout + Floating Mini-Player Overlay
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = XtreamBlack,
                    bottomBar = {
                        XtreamBottomBar(
                            currentScreen = currentScreen,
                            onTabSelected = { targetScreen ->
                                viewModel.navigateTo(targetScreen)
                            },
                            downloadCount = activeDownloadCount
                        )
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = innerPadding.calculateBottomPadding())
                    ) {
                        when (currentScreen) {
                            Screen.HOME -> HomeScreen(viewModel = viewModel)
                            Screen.SEARCH -> SearchScreen(viewModel = viewModel)
                            Screen.LIVE_TV -> LiveTvScreen(viewModel = viewModel)
                            Screen.DOWNLOADS -> DownloadsScreen(viewModel = viewModel)
                            Screen.FAVORITE -> FavoritesScreen(viewModel = viewModel)
                            Screen.PROFILE -> ProfileScreen(viewModel = viewModel)
                            Screen.DETAIL -> ContentDetailScreen(viewModel = viewModel)
                            else -> HomeScreen(viewModel = viewModel)
                        }

                        if (!inPipMode && isMiniPlayerActive && activeMediaRef != null) {
                            val miniManager = playbackManagerHolder.getOrCreate()
                            MiniPlayerOverlay(
                                media = activeMediaRef,
                                episode = activePlaybackEpisode,
                                playbackManager = miniManager,
                                onExpand = { viewModel.expandMiniPlayer() },
                                onClose = {
                                    miniManager.stopAndClear(viewModel)
                                    viewModel.closeMiniPlayer()
                                },
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 12.dp, bottom = 12.dp)
                            )
                        }
                    }
                }
            }
        }

        val missingPrompt = missingExternalAppPrompt
        if (missingPrompt != null) {
            val (missingItem, targetPkg) = missingPrompt
            AlertDialog(
                onDismissRequest = { viewModel.dismissMissingExternalAppPrompt() },
                modifier = Modifier.testTag("missing_external_app_dialog"),
                containerColor = XtreamSurfaceCard,
                title = {
                    Text(
                        text = "External App Required",
                        color = XtreamTextPrimary
                    )
                },
                text = {
                    Text(
                        text = if (targetPkg.isNotBlank()) {
                            "'${missingItem.title}' requires the app ($targetPkg), which is not installed on this device."
                        } else {
                            "No installed app can open '${missingItem.title}', and no fallback stream URL was provided."
                        },
                        color = XtreamTextSecondary
                    )
                },
                confirmButton = {
                    if (targetPkg.isNotBlank()) {
                        Button(
                            onClick = {
                                viewModel.dismissMissingExternalAppPrompt()
                                try {
                                    val storeIntent = Intent(
                                        Intent.ACTION_VIEW,
                                        android.net.Uri.parse("market://details?id=$targetPkg")
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    context.startActivity(storeIntent)
                                } catch (_: Throwable) {
                                    try {
                                        val webStoreIntent = Intent(
                                            Intent.ACTION_VIEW,
                                            android.net.Uri.parse("https://play.google.com/store/apps/details?id=$targetPkg")
                                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        context.startActivity(webStoreIntent)
                                    } catch (_: Throwable) {}
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = XtreamAmber,
                                contentColor = Color.Black
                            )
                        ) {
                            Text("Get App")
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { viewModel.dismissMissingExternalAppPrompt() },
                        modifier = Modifier.testTag("missing_external_app_dismiss")
                    ) {
                        Text(
                            text = "Close",
                            color = XtreamTextSecondary
                        )
                    }
                }
            )
        }
    }
}
