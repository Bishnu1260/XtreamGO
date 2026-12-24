package com.example.ui.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.mediarouter.app.MediaRouteButton
import androidx.mediarouter.media.MediaControlIntent
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.SessionAvailabilityListener
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.example.util.MediaUrlResolver
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.framework.CastButtonFactory
import com.google.android.gms.cast.framework.CastContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CastRouteDevice(
    val id: String,
    val name: String,
    val description: String,
    val isSelected: Boolean
)

object CastMediaItemBuilder {
    fun inferCastMimeType(url: String): String {
        val normalized = MediaUrlResolver.normalizeUriOrPath(url)
        val cleanPath = normalized.lowercase().substringBefore('?').substringBefore('#')
        return when {
            MediaUrlResolver.isExplicitHlsUrl(normalized, "") || cleanPath.endsWith(".m3u8") ->
                MimeTypes.APPLICATION_M3U8
            MediaUrlResolver.isExplicitDashUrl(normalized) || cleanPath.endsWith(".mpd") ->
                MimeTypes.APPLICATION_MPD
            cleanPath.endsWith(".webm") -> MimeTypes.VIDEO_WEBM
            cleanPath.endsWith(".mkv") -> MimeTypes.VIDEO_MATROSKA
            else -> MimeTypes.VIDEO_MP4
        }
    }

    fun buildCastMediaItem(
        url: String,
        title: String,
        subtitle: String,
        artworkUrl: String
    ): ExoMediaItem {
        val normalized = MediaUrlResolver.normalizeUriOrPath(url)
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(title.ifBlank { "XtreamGO Stream" })
        if (subtitle.isNotBlank()) {
            metadataBuilder.setSubtitle(subtitle)
        }
        val cleanArt = MediaUrlResolver.resolveDirectImageUrl(artworkUrl)
        if (cleanArt.startsWith("http://", ignoreCase = true) ||
            cleanArt.startsWith("https://", ignoreCase = true)
        ) {
            metadataBuilder.setArtworkUri(Uri.parse(cleanArt))
        }
        return ExoMediaItem.Builder()
            .setUri(Uri.parse(normalized))
            .setMimeType(inferCastMimeType(normalized))
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }
}

@OptIn(UnstableApi::class)
class CastPlaybackBridge(
    private val context: Context,
    private val onSessionStarted: () -> Unit,
    private val onSessionEnded: () -> Unit
) {
    private val appContext = context.applicationContext

    private val _isCastSdkAvailable = MutableStateFlow(false)
    val isCastSdkAvailable: StateFlow<Boolean> = _isCastSdkAvailable.asStateFlow()

    private val _isCasting = MutableStateFlow(false)
    val isCasting: StateFlow<Boolean> = _isCasting.asStateFlow()

    private val _castDeviceName = MutableStateFlow<String?>(null)
    val castDeviceName: StateFlow<String?> = _castDeviceName.asStateFlow()

    private val _discoveredRoutes = MutableStateFlow<List<CastRouteDevice>>(emptyList())
    val discoveredRoutes: StateFlow<List<CastRouteDevice>> = _discoveredRoutes.asStateFlow()

    private val _castStatusText = MutableStateFlow<String?>(null)
    val castStatusText: StateFlow<String?> = _castStatusText.asStateFlow()

    var castContext: CastContext? = null
        private set

    var castPlayer: CastPlayer? = null
        private set

    private var mediaRouter: MediaRouter? = null
    private var mediaRouteSelector: MediaRouteSelector? = null
    private var mediaRouterCallback: MediaRouter.Callback? = null
    private var released = false

    private val isRobolectricEnv: Boolean = try {
        android.os.Build.FINGERPRINT.equals("robolectric", ignoreCase = true) ||
            android.os.Build.PRODUCT.contains("robolectric", ignoreCase = true) ||
            android.os.Build.HARDWARE.contains("robolectric", ignoreCase = true)
    } catch (_: Throwable) {
        false
    }

    init {
        if (!isRobolectricEnv) {
            initializeCast()
            initializeMediaRouter()
        }
    }

    private fun initializeCast() {
        try {
            val executor = ContextCompat.getMainExecutor(appContext)
            CastContext.getSharedInstance(appContext, executor)
                .addOnSuccessListener { ctx ->
                    if (!released) {
                        attachCastContext(ctx)
                    }
                }
                .addOnFailureListener {
                    _isCastSdkAvailable.value = false
                }
        } catch (_: Throwable) {
            try {
                @Suppress("DEPRECATION")
                val ctx = CastContext.getSharedInstance(appContext)
                attachCastContext(ctx)
            } catch (_: Throwable) {
                _isCastSdkAvailable.value = false
            }
        }
    }

    private fun attachCastContext(ctx: CastContext) {
        if (released || castContext != null) return
        castContext = ctx
        _isCastSdkAvailable.value = true
        try {
            val player = CastPlayer(ctx)
            player.setSessionAvailabilityListener(object : SessionAvailabilityListener {
                override fun onCastSessionAvailable() {
                    val friendly = try {
                        ctx.sessionManager.currentCastSession?.castDevice?.friendlyName
                    } catch (_: Throwable) {
                        null
                    } ?: "Smart TV"
                    _castDeviceName.value = friendly
                    _isCasting.value = true
                    _castStatusText.value = "Casting to $friendly"
                    onSessionStarted()
                }

                override fun onCastSessionUnavailable() {
                    _isCasting.value = false
                    _castDeviceName.value = null
                    _castStatusText.value = null
                    onSessionEnded()
                }
            })
            castPlayer = player
            if (player.isCastSessionAvailable) {
                val friendly = try {
                    ctx.sessionManager.currentCastSession?.castDevice?.friendlyName
                } catch (_: Throwable) {
                    null
                } ?: "Smart TV"
                _castDeviceName.value = friendly
                _isCasting.value = true
                _castStatusText.value = "Casting to $friendly"
            }
        } catch (_: Throwable) {
            _isCastSdkAvailable.value = false
        }
    }

    private fun initializeMediaRouter() {
        try {
            val router = MediaRouter.getInstance(appContext)
            val selector = MediaRouteSelector.Builder()
                .addControlCategory(
                    CastMediaControlIntent.categoryForCast(
                        CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID
                    )
                )
                .addControlCategory(MediaControlIntent.CATEGORY_REMOTE_PLAYBACK)
                .build()
            val callback = object : MediaRouter.Callback() {
                override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) {
                    refreshRoutes(router)
                }

                override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) {
                    refreshRoutes(router)
                }

                override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) {
                    refreshRoutes(router)
                }

                override fun onRouteSelected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) {
                    refreshRoutes(router)
                }

                override fun onRouteUnselected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) {
                    refreshRoutes(router)
                }
            }
            router.addCallback(
                selector,
                callback,
                MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY
            )
            mediaRouter = router
            mediaRouteSelector = selector
            mediaRouterCallback = callback
            refreshRoutes(router)
        } catch (_: Throwable) {
            _discoveredRoutes.value = emptyList()
        }
    }

    private fun refreshRoutes(router: MediaRouter) {
        val sel = mediaRouteSelector ?: return
        val devices = router.routes
            .filter { !it.isDefault && it.isEnabled && it.matchesSelector(sel) }
            .map { route ->
                CastRouteDevice(
                    id = route.id,
                    name = route.name.orEmpty().ifBlank { "Cast Receiver" },
                    description = route.description.orEmpty().ifBlank { "Chromecast / Google Cast TV" },
                    isSelected = route.isSelected
                )
            }
        _discoveredRoutes.value = devices
    }

    fun bindMediaRouteButton(button: MediaRouteButton) {
        if (isRobolectricEnv) return
        try {
            mediaRouteSelector?.let { button.routeSelector = it }
            CastButtonFactory.setUpMediaRouteButton(appContext, button)
        } catch (_: Throwable) {}
    }

    fun triggerNativeCastDialog(activity: FragmentActivity?, routeButton: MediaRouteButton?): Boolean {
        if (activity == null || !_isCastSdkAvailable.value || routeButton == null) return false
        return try {
            routeButton.showDialog()
        } catch (_: Throwable) {
            false
        }
    }

    fun selectRouteById(routeId: String): Boolean {
        val router = mediaRouter ?: return false
        val target = router.routes.firstOrNull { it.id == routeId } ?: return false
        return try {
            router.selectRoute(target)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun stopCasting() {
        try {
            castContext?.sessionManager?.endCurrentSession(true)
        } catch (_: Throwable) {}
        try {
            mediaRouter?.unselect(MediaRouter.UNSELECT_REASON_STOPPED)
        } catch (_: Throwable) {}
        _isCasting.value = false
        _castDeviceName.value = null
        _castStatusText.value = null
        onSessionEnded()
    }

    fun getCurrentCastPlayer(): Player? = if (_isCasting.value) castPlayer else null

    fun release() {
        released = true
        try {
            val cb = mediaRouterCallback
            if (cb != null) {
                mediaRouter?.removeCallback(cb)
            }
        } catch (_: Throwable) {}
        try {
            castPlayer?.setSessionAvailabilityListener(null)
            castPlayer?.release()
        } catch (_: Throwable) {}
        castPlayer = null
        castContext = null
        mediaRouter = null
        mediaRouterCallback = null
    }
}
