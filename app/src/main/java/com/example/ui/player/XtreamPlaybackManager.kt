package com.example.ui.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultLivePlaybackSpeedControl
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.AdtsExtractor
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import com.example.data.download.DownloadController
import com.example.data.model.Episode
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.data.model.VideoSourceType
import com.example.ui.MainViewModel
import com.example.util.LocalMediaStorage
import com.example.util.MediaUrlResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

internal const val DEFAULT_PLAYER_USER_AGENT = MediaUrlResolver.BROWSER_USER_AGENT

private fun MediaItem.isLivePlayback(): Boolean = isLive || type == MediaType.LIVE_TV

internal fun extractOriginReferer(url: String): String {
    return try {
        val parsed = java.net.URI(url)
        val host = parsed.host ?: return ""
        val port = if (parsed.port > 0 && parsed.port != 80 && parsed.port != 443) ":${parsed.port}" else ""
        "${parsed.scheme ?: "https"}://$host$port/"
    } catch (_: Throwable) {
        ""
    }
}

@OptIn(UnstableApi::class)
internal fun applyHttpHeadersForMedia(
    factory: OkHttpStreamDataSource.Factory,
    media: MediaItem,
    fallbackReferer: String = ""
) {
    try {
        factory.setUserAgent(media.userAgent.ifBlank { DEFAULT_PLAYER_USER_AGENT })
        val effectiveReferer = media.referrer.ifBlank { fallbackReferer }
        val headers = if (effectiveReferer.isNotBlank()) {
            mapOf("Referer" to effectiveReferer)
        } else {
            emptyMap()
        }
        factory.setDefaultRequestProperties(headers)
    } catch (_: Throwable) {}
}

internal fun isLocalMediaSource(url: String): Boolean {
    val normalized = MediaUrlResolver.normalizeUriOrPath(url)
    return normalized.startsWith("file://") || normalized.startsWith("content://")
}

internal fun isPlayableMediaUri(url: String): Boolean {
    val normalized = MediaUrlResolver.normalizeUriOrPath(url)
    if (normalized.isBlank()) return false
    if (normalized.startsWith("file://")) {
        val path = Uri.parse(normalized).path ?: return false
        val file = File(path)
        return file.exists() && file.isFile && file.length() > 0L
    }
    return normalized.startsWith("content://") ||
        normalized.startsWith("http://") ||
        normalized.startsWith("https://")
}

internal fun buildPlaybackCandidates(
    primaryUrl: String,
    isLive: Boolean,
    fallbackUrl: String = ""
): List<String> {
    val candidates = mutableListOf<String>()
    val normalizedPrimary = MediaUrlResolver.normalizeUriOrPath(primaryUrl)
    val isLocalPrimary = isLocalMediaSource(normalizedPrimary)

    if (isPlayableMediaUri(normalizedPrimary)) {
        val resolved = MediaUrlResolver.resolveVideoStreamCandidates(normalizedPrimary)
        resolved.forEach { url ->
            if (isPlayableMediaUri(url)) {
                candidates.add(url)
            }
        }
    }

    val normalizedFallback = MediaUrlResolver.normalizeUriOrPath(fallbackUrl)
    if (isPlayableMediaUri(normalizedFallback)) {
        MediaUrlResolver.resolveVideoStreamCandidates(normalizedFallback).forEach { url ->
            if (isPlayableMediaUri(url)) {
                candidates.add(url)
            }
        }
    }

    if (!isLocalPrimary && !isLive) {
        candidates.add("https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4")
        candidates.add("https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4")
        candidates.add("https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4")
        candidates.add("https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4")
    }
    return candidates.distinct()
}

internal fun buildExoMediaItem(
    url: String,
    isLive: Boolean,
    context: Context? = null,
    forceMimeType: Boolean = true,
    forceHlsMime: Boolean = false
): ExoMediaItem {
    val normalized = MediaUrlResolver.normalizeUriOrPath(url)
    val uri = Uri.parse(normalized)
    val builder = ExoMediaItem.Builder().setUri(uri)
    val displayLower = if (context != null && normalized.startsWith("content://")) {
        LocalMediaStorage.resolveDisplayName(context, uri)?.lowercase().orEmpty()
    } else {
        ""
    }
    val isHls = forceHlsMime || (forceMimeType && MediaUrlResolver.isExplicitHlsUrl(normalized, displayLower))
    val isDash = !isHls && forceMimeType && (MediaUrlResolver.isExplicitDashUrl(normalized) || displayLower.endsWith(".mpd"))

    if (isHls) {
        builder.setMimeType(MimeTypes.APPLICATION_M3U8)
    } else if (isDash) {
        builder.setMimeType(MimeTypes.APPLICATION_MPD)
    }
    if (isLive) {
        builder.setLiveConfiguration(
            ExoMediaItem.LiveConfiguration.Builder()
                .setTargetOffsetMs(6_000L)
                .setMinOffsetMs(3_000L)
                .setMaxOffsetMs(18_000L)
                .setMinPlaybackSpeed(0.97f)
                .setMaxPlaybackSpeed(1.04f)
                .build()
        )
    }
    return builder.build()
}

/**
 * Shared persistent playback coordinator hosting a single reusable ExoPlayer (with 150MB LRU disk cache)
 * and Media3 CastPlayer session handoff so users can smoothly minimize to the in-app Mini-Player,
 * enter system Picture-in-Picture, or cast to a Chromecast TV without restarting or interrupting playback.
 */
@OptIn(UnstableApi::class)
class XtreamPlaybackManager(
    context: Context
) {
    private val appContext = context.applicationContext
    private val downloadController = DownloadController.getInstance(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val httpDataSourceFactory: OkHttpStreamDataSource.Factory = OkHttpStreamDataSource.Factory()
        .setUserAgent(DEFAULT_PLAYER_USER_AGENT)

    // Shared seeking-enabled extractors so MP4, MKV, ADTS, and downloaded raw HLS .ts files seek accurately.
    private val seekingExtractorsFactory: DefaultExtractorsFactory by lazy {
        DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)
            .setAdtsExtractorFlags(AdtsExtractor.FLAG_ENABLE_CONSTANT_BITRATE_SEEKING)
            .setTsExtractorFlags(
                DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS or
                    DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                    DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS
            )
            .setTsExtractorTimestampSearchBytes(TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES * 4)
    }

    // Dedicated direct local factory: never route offline file:// or content:// videos through SimpleCache.
    private val localMediaSourceFactory: DefaultMediaSourceFactory by lazy {
        val directLocalFactory = DefaultDataSource.Factory(appContext)
        DefaultMediaSourceFactory(appContext, seekingExtractorsFactory)
            .setDataSourceFactory(directLocalFactory)
    }

    private val vodMediaSourceFactory: DefaultMediaSourceFactory by lazy {
        val cachedDataSourceFactory = ExoPlayerCacheProvider.buildCachedDataSourceFactory(
            context = appContext,
            upstreamHttpFactory = httpDataSourceFactory
        )
        DefaultMediaSourceFactory(appContext, seekingExtractorsFactory)
            .setDataSourceFactory(cachedDataSourceFactory)
    }

    private val liveMediaSourceFactory: DefaultMediaSourceFactory by lazy {
        val uncachedDataSourceFactory = ExoPlayerCacheProvider.buildUncachedDataSourceFactory(
            context = appContext,
            upstreamHttpFactory = httpDataSourceFactory
        )
        DefaultMediaSourceFactory(appContext, seekingExtractorsFactory)
            .setDataSourceFactory(uncachedDataSourceFactory)
            .setLiveTargetOffsetMs(6_000L)
    }

    val exoPlayer: ExoPlayer? = try {
        // Prefer hardware MediaCodec decoding so 1080p/2x playback stays cool and drop-free;
        // fall back to extension/software decoders only when hardware cannot handle a format.
        val renderersFactory = DefaultRenderersFactory(appContext)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)

        val trackSelector = DefaultTrackSelector(appContext).apply {
            parameters = buildUponParameters()
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .setAllowAudioMixedMimeTypeAdaptiveness(true)
                .setTunnelingEnabled(false)
                .build()
        }

        // Fast startup (500ms bufferForPlaybackMs) + 30s keyframe-aligned back buffer so -10s/scrubs hit memory cleanly.
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(20_000, 120_000, 500, 1_200)
            .setBackBuffer(30_000, true)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val livePlaybackSpeedControl = DefaultLivePlaybackSpeedControl.Builder()
            .setFallbackMinPlaybackSpeed(0.97f)
            .setFallbackMaxPlaybackSpeed(1.04f)
            .setTargetLiveOffsetIncrementOnRebufferMs(2_000L)
            .build()

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()

        ExoPlayer.Builder(appContext, renderersFactory)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(vodMediaSourceFactory)
            .setLoadControl(loadControl)
            .setLivePlaybackSpeedControl(livePlaybackSpeedControl)
            .setAudioAttributes(audioAttributes, true)
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_OFF
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                // Exact seeking prevents +10s/timeline taps from snapping backward to a keyframe at 0:00.
                setSeekParameters(SeekParameters.EXACT)
            }
    } catch (_: Throwable) {
        null
    }

    val castBridge: CastPlaybackBridge = CastPlaybackBridge(
        context = appContext,
        onSessionStarted = { transferLocalToCast() },
        onSessionEnded = { transferCastToLocal() }
    )

    private var loadedMedia: MediaItem? = null
    private var loadedEpisode: Episode? = null
    private var loadedStreamUrl: String = ""
    private var loadedKey: String = ""

    private var mimeSniffAttemptedIndices: Set<Int> = emptySet()
    private var hlsForcedIndices: Set<Int> = emptySet()
    private var failedForbiddenHosts: Set<String> = emptySet()
    private var activeCandidateIndex: Int = 0
    private var pendingLoadJob: Job? = null
    private var pendingErrorSwitchJob: Job? = null
    private var onAutoAdvanceNextEpisode: ((MediaItem, Episode) -> Unit)? = null
    private var progressViewModelRef: MainViewModel? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _isResolvingSource = MutableStateFlow(false)
    val isResolvingSource: StateFlow<Boolean> = _isResolvingSource.asStateFlow()

    private val _isSwitchingSource = MutableStateFlow(false)
    val isSwitchingSource: StateFlow<Boolean> = _isSwitchingSource.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _isCurrentMediaSeekable = MutableStateFlow(true)
    val isCurrentMediaSeekable: StateFlow<Boolean> = _isCurrentMediaSeekable.asStateFlow()

    private val _videoWidth = MutableStateFlow(0)
    val videoWidth: StateFlow<Int> = _videoWidth.asStateFlow()

    private val _videoHeight = MutableStateFlow(0)
    val videoHeight: StateFlow<Int> = _videoHeight.asStateFlow()

    private val _streamError = MutableStateFlow<String?>(null)
    val streamError: StateFlow<String?> = _streamError.asStateFlow()

    private val _resolvedCandidates = MutableStateFlow<List<String>>(emptyList())
    val resolvedCandidates: StateFlow<List<String>> = _resolvedCandidates.asStateFlow()

    private val _selectedQuality = MutableStateFlow(StreamQuality.AUTO)
    val selectedQuality: StateFlow<StreamQuality> = _selectedQuality.asStateFlow()

    private val _basePlaybackSpeed = MutableStateFlow(1.0f)
    val basePlaybackSpeed: StateFlow<Float> = _basePlaybackSpeed.asStateFlow()

    private val _effectivePlaybackSpeed = MutableStateFlow(1.0f)
    val effectivePlaybackSpeed: StateFlow<Float> = _effectivePlaybackSpeed.asStateFlow()

    private var isTempSpeedBoostActive = false

    private val _forceWebEmbedFallback = MutableStateFlow(false)
    val forceWebEmbedFallback: StateFlow<Boolean> = _forceWebEmbedFallback.asStateFlow()

    private val _liveLagStatus = MutableStateFlow(LiveLagStatus())
    val liveLagStatus: StateFlow<LiveLagStatus> = _liveLagStatus.asStateFlow()

    private val _behindLiveWindowRecoveryText = MutableStateFlow<String?>(null)
    val behindLiveWindowRecoveryText: StateFlow<String?> = _behindLiveWindowRecoveryText.asStateFlow()

    private var isUserPausedLive = false
    private var livePausedSinceMs = 0L
    private var livePausedElapsedMs = 0L
    private var liveBufferingSinceMs = 0L
    private var liveBufferingElapsedMs = 0L
    private var lastAutoSyncTickMs = 0L
    private var totalLoopElapsedMs = 0L
    private var liveReconnectAttempt = 0
    private var liveEndedRecoveryCount = 0
    private var hasClearedLegacyLiveCache = false
    private var pendingSeekTargetMs: Long = C.TIME_UNSET
    private var pendingSeekRequestedAtMs: Long = 0L
    private var pendingSeekNeedsApply: Boolean = false
    private var seekRangeRejectedByServer: Boolean = false
    private var lastKnownPositionMs: Long = 0L

    private val activePlayer: Player?
        get() = castBridge.getCurrentCastPlayer() ?: exoPlayer

    private fun setMediaSourceForPlayback(
        player: ExoPlayer,
        url: String,
        isLiveStream: Boolean,
        forceMimeType: Boolean = true,
        forceHlsMime: Boolean = false,
        startPositionMs: Long = C.TIME_UNSET
    ) {
        val exoItem = buildExoMediaItem(
            url = url,
            isLive = isLiveStream,
            context = appContext,
            forceMimeType = forceMimeType,
            forceHlsMime = forceHlsMime
        )
        val factory = when {
            isLiveStream -> liveMediaSourceFactory
            isLocalMediaSource(url) -> localMediaSourceFactory
            else -> vodMediaSourceFactory
        }
        val source = factory.createMediaSource(exoItem)
        if (startPositionMs != C.TIME_UNSET && startPositionMs > 0L) {
            player.setMediaSource(source, startPositionMs)
        } else {
            player.setMediaSource(source)
        }
    }

    private val localListener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            if (castBridge.isCasting.value) return
            handlePlaybackStateChanged(state, exoPlayer)
        }

        override fun onIsPlayingChanged(playing: Boolean) {
            if (castBridge.isCasting.value) return
            handleIsPlayingChanged(playing)
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                _videoWidth.value = videoSize.width
                _videoHeight.value = videoSize.height
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            if (castBridge.isCasting.value) return
            if (loadedMedia?.isLivePlayback() == true) return
            if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                val landedMs = newPosition.positionMs.coerceAtLeast(0L)
                val target = pendingSeekTargetMs
                if (target != C.TIME_UNSET) {
                    if (kotlin.math.abs(landedMs - target) <= 4_000L) {
                        _currentPositionMs.value = landedMs
                        lastKnownPositionMs = landedMs
                        pendingSeekTargetMs = C.TIME_UNSET
                    }
                } else {
                    _currentPositionMs.value = landedMs
                    lastKnownPositionMs = landedMs
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (castBridge.isCasting.value) return
            handleLocalPlayerError(error)
        }
    }

    private val castListener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            if (!castBridge.isCasting.value) return
            handlePlaybackStateChanged(state, castBridge.castPlayer)
        }

        override fun onIsPlayingChanged(playing: Boolean) {
            if (!castBridge.isCasting.value) return
            handleIsPlayingChanged(playing)
        }

        override fun onPlayerError(error: PlaybackException) {
            if (!castBridge.isCasting.value) return
            _isBuffering.value = false
            _isSwitchingSource.value = false
            _streamError.value = "Chromecast playback error (${error.errorCodeName}). Switching back or tap Retry."
        }
    }

    init {
        exoPlayer?.addListener(localListener)
        castBridge.castPlayer?.addListener(castListener)
    }

    private fun handlePlaybackStateChanged(state: Int, player: Player?) {
        val media = loadedMedia
        val isLiveStream = media?.isLivePlayback() == true
        val isLocalActive = !isLiveStream && isLocalMediaSource(loadedStreamUrl)
        _isBuffering.value = (state == Player.STATE_BUFFERING && !isLocalActive) ||
            ((_isSwitchingSource.value || (isLiveStream && liveReconnectAttempt > 0)) && state == Player.STATE_IDLE)
        if (state == Player.STATE_BUFFERING && isLiveStream) {
            if (liveBufferingSinceMs == 0L) {
                liveBufferingSinceMs = System.currentTimeMillis()
            }
        } else if (state == Player.STATE_READY) {
            _isSwitchingSource.value = false
            _streamError.value = null
            liveReconnectAttempt = 0
            liveEndedRecoveryCount = 0
            liveBufferingSinceMs = 0L
            liveBufferingElapsedMs = 0L
            _behindLiveWindowRecoveryText.value = null
            if (player != null) {
                val dur = player.duration.coerceAtLeast(0L)
                if (dur > 0L) _durationMs.value = dur
                val seekable = isPlayerMediaSeekable(player, isLiveStream, dur)
                _isCurrentMediaSeekable.value = seekable
                val actualPos = player.currentPosition.coerceAtLeast(0L)
                val target = pendingSeekTargetMs
                if (target != C.TIME_UNSET && !isLiveStream) {
                    val clampedTarget = if (dur > 0L) target.coerceIn(0L, dur) else target
                    if (pendingSeekNeedsApply && seekable) {
                        pendingSeekNeedsApply = false
                        pendingSeekTargetMs = clampedTarget
                        pendingSeekRequestedAtMs = System.currentTimeMillis()
                        lastKnownPositionMs = clampedTarget
                        _currentPositionMs.value = clampedTarget
                        try {
                            player.seekTo(clampedTarget)
                        } catch (_: Throwable) {}
                    } else if (pendingSeekNeedsApply && !seekable && dur > 0L) {
                        // Source truly lacks seek support; clear queued seek cleanly
                        pendingSeekNeedsApply = false
                        pendingSeekTargetMs = C.TIME_UNSET
                        _currentPositionMs.value = actualPos
                        lastKnownPositionMs = actualPos
                    } else {
                        val elapsed = System.currentTimeMillis() - pendingSeekRequestedAtMs
                        if (kotlin.math.abs(actualPos - clampedTarget) <= 4_000L || elapsed >= 2_500L) {
                            _currentPositionMs.value = actualPos
                            lastKnownPositionMs = actualPos
                            pendingSeekTargetMs = C.TIME_UNSET
                            pendingSeekNeedsApply = false
                        }
                    }
                } else if (!isLiveStream) {
                    _currentPositionMs.value = actualPos
                    lastKnownPositionMs = actualPos
                }
            }
        } else if (state == Player.STATE_ENDED && media != null) {
            if (isLiveStream) {
                val localExo = exoPlayer
                val currentList = _resolvedCandidates.value
                val nextIdx = activeCandidateIndex + 1
                when {
                    player != null && player.isCurrentMediaItemLive && liveEndedRecoveryCount < 2 -> {
                        liveEndedRecoveryCount += 1
                        try {
                            player.seekToDefaultPosition()
                            player.prepare()
                            player.playWhenReady = true
                        } catch (_: Throwable) {}
                    }
                    localExo != null && nextIdx < currentList.size -> {
                        activeCandidateIndex = nextIdx
                        liveEndedRecoveryCount = 0
                        val nextUrl = currentList[nextIdx]
                        _isSwitchingSource.value = true
                        try {
                            localExo.stop()
                            applyHttpHeadersForMedia(httpDataSourceFactory, media)
                            setMediaSourceForPlayback(localExo, nextUrl, isLiveStream = true)
                            localExo.seekToDefaultPosition()
                            localExo.prepare()
                            localExo.playWhenReady = true
                        } catch (_: Throwable) {
                            _isSwitchingSource.value = false
                        }
                    }
                    liveEndedRecoveryCount < 1 -> {
                        liveEndedRecoveryCount += 1
                        retryLiveStream()
                    }
                    else -> {
                        _isBuffering.value = false
                        _isSwitchingSource.value = false
                        _isPlaying.value = false
                        _streamError.value = "Live broadcast ended or paused by broadcaster. Tap Retry or switch channel."
                    }
                }
                return
            }
            if (player != null) {
                try {
                    progressViewModelRef?.recordPlaybackProgress(
                        media = media,
                        episode = loadedEpisode,
                        positionMs = player.duration.coerceAtLeast(0L),
                        durationMs = player.duration.coerceAtLeast(0L)
                    )
                } catch (_: Throwable) {}
            }
            val orderedEpisodes = media.episodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
            val currentEpIdx = if (orderedEpisodes.size > 1) {
                orderedEpisodes.indexOfFirst {
                    it.id == loadedEpisode?.id ||
                        (loadedEpisode != null && it.episodeNumber == loadedEpisode?.episodeNumber)
                }.coerceAtLeast(0)
            } else -1
            val nextEp = if (currentEpIdx >= 0 && currentEpIdx < orderedEpisodes.lastIndex) {
                orderedEpisodes[currentEpIdx + 1]
            } else null
            if (nextEp != null) {
                val localNextUri = downloadController.resolveLocalFileUri(media.id, nextEp)
                val effectiveNextEp = if (localNextUri != null) {
                    nextEp.copy(streamUrl = localNextUri)
                } else {
                    nextEp
                }
                val nextUrl = localNextUri ?: effectiveNextEp.streamUrl.ifBlank { media.videoUrl }
                val localExo = exoPlayer
                if (!castBridge.isCasting.value &&
                    localExo != null &&
                    nextUrl.isNotBlank() &&
                    isLocalMediaSource(nextUrl) &&
                    !LocalMediaStorage.isLocalFileMissing(MediaUrlResolver.normalizeUriOrPath(nextUrl))
                ) {
                    pendingLoadJob?.cancel()
                    pendingErrorSwitchJob?.cancel()
                    loadedEpisode = effectiveNextEp
                    loadedStreamUrl = nextUrl
                    loadedKey = "${media.id}|${effectiveNextEp.id}|$nextUrl"
                    activeCandidateIndex = 0
                    _resolvedCandidates.value = listOf(nextUrl)
                    _currentPositionMs.value = 0L
                    _durationMs.value = 0L
                    _isResolvingSource.value = false
                    _isSwitchingSource.value = false
                    _isBuffering.value = false
                    _streamError.value = null
                    try {
                        setMediaSourceForPlayback(localExo, nextUrl, isLiveStream = false)
                        applyPlaybackSpeedInternal(_basePlaybackSpeed.value)
                        localExo.prepare()
                        localExo.playWhenReady = true
                        _isPlaying.value = true
                    } catch (_: Throwable) {}
                    onAutoAdvanceNextEpisode?.invoke(media, effectiveNextEp)
                } else {
                    onAutoAdvanceNextEpisode?.invoke(media, effectiveNextEp)
                }
            }
        }
    }

    private fun handleIsPlayingChanged(playing: Boolean) {
        _isPlaying.value = playing
        if (playing && loadedMedia?.isLivePlayback() == true) {
            isUserPausedLive = false
            livePausedSinceMs = 0L
            livePausedElapsedMs = 0L
        }
    }

    private fun extractHttpResponseCode(error: PlaybackException): Int? {
        var current: Throwable? = error
        var depth = 0
        while (current != null && depth < 12) {
            if (current is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
                return current.responseCode
            }
            current = current.cause
            depth++
        }
        return null
    }

    private fun extractUrlHost(url: String?): String {
        if (url.isNullOrBlank()) return ""
        return try {
            java.net.URI(url.trim()).host?.lowercase().orEmpty()
        } catch (_: Throwable) {
            ""
        }
    }

    private fun handleLocalPlayerError(error: PlaybackException) {
        val media = loadedMedia ?: return
        val player = exoPlayer ?: return
        val streamUrl = loadedStreamUrl
        val isLiveStream = media.isLivePlayback()
        if (isLiveStream && error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
            _behindLiveWindowRecoveryText.value = null
            liveBufferingSinceMs = 0L
            liveBufferingElapsedMs = 0L
            isUserPausedLive = false
            livePausedSinceMs = 0L
            livePausedElapsedMs = 0L
            try {
                player.seekToDefaultPosition()
                player.prepare()
                player.playWhenReady = true
            } catch (_: Throwable) {}
            return
        }

        val currentList = _resolvedCandidates.value
        val currentIdx = activeCandidateIndex
        val currentUrl = currentList.getOrNull(currentIdx)
        val failedKey = loadedKey

        val httpCode = extractHttpResponseCode(error)
        val isHardHttpRejection = httpCode in setOf(401, 403, 404, 410, 451)
        if (httpCode == 401 || httpCode == 403) {
            val host = extractUrlHost(currentUrl)
            if (host.isNotBlank()) {
                failedForbiddenHosts = failedForbiddenHosts + host
            }
        }

        val normalizedCur = currentUrl?.let { MediaUrlResolver.normalizeUriOrPath(it) }.orEmpty()
        val pathCur = normalizedCur.lowercase().substringBefore('?').substringBefore('#')
        val isKnownProgressive = pathCur.endsWith(".mp4") ||
            pathCur.endsWith(".mkv") ||
            pathCur.endsWith(".webm") ||
            pathCur.endsWith(".mov")
        val isExplicitStream = currentUrl != null &&
            (MediaUrlResolver.isExplicitHlsUrl(normalizedCur, "") ||
                MediaUrlResolver.isExplicitDashUrl(normalizedCur))

        val isVimeoSource = MediaUrlResolver.isVimeoUrl(streamUrl)
        val isWebPageSource = !isLiveStream && MediaUrlResolver.isLikelyWebPageUrl(streamUrl)
        val fallbackReferer = when {
            isVimeoSource -> "https://vimeo.com/"
            isWebPageSource -> extractOriginReferer(MediaUrlResolver.normalizeUriOrPath(streamUrl))
            else -> ""
        }

        if (isHardHttpRejection && isWebPageSource && !isLiveStream) {
            _isBuffering.value = false
            _isSwitchingSource.value = false
            _streamError.value = null
            _forceWebEmbedFallback.value = true
            try {
                player.stop()
                player.clearMediaItems()
            } catch (_: Throwable) {}
            return
        }

        val isSeekRangeError = error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
            httpCode == 416
        if (!isLiveStream && isSeekRangeError) {
            pendingSeekTargetMs = C.TIME_UNSET
            pendingSeekNeedsApply = false
            seekRangeRejectedByServer = true
            _isBuffering.value = false
            _isSwitchingSource.value = false
            _isCurrentMediaSeekable.value = false
            val resumeSafeMs = lastKnownPositionMs.coerceAtLeast(0L)
            try {
                player.prepare()
                if (resumeSafeMs > 0L) {
                    player.seekTo(resumeSafeMs)
                }
                player.playWhenReady = true
            } catch (_: Throwable) {}
            return
        }

        val resumePosMs = if (!isLiveStream) {
            val playerPos = try {
                player.currentPosition.coerceAtLeast(0L)
            } catch (_: Throwable) {
                0L
            }
            val pendingPos = if (pendingSeekTargetMs != C.TIME_UNSET) pendingSeekTargetMs else 0L
            val best = maxOf(pendingPos, playerPos, lastKnownPositionMs, _currentPositionMs.value)
            if (best > 0L) best else C.TIME_UNSET
        } else {
            C.TIME_UNSET
        }

        if (!isHardHttpRejection && currentUrl != null && !mimeSniffAttemptedIndices.contains(currentIdx) && isExplicitStream) {
            mimeSniffAttemptedIndices = mimeSniffAttemptedIndices + currentIdx
            _isSwitchingSource.value = true
            pendingErrorSwitchJob?.cancel()
            pendingErrorSwitchJob = scope.launch {
                delay(250)
                if (loadedKey == failedKey) {
                    try {
                        player.stop()
                        applyHttpHeadersForMedia(httpDataSourceFactory, media, fallbackReferer)
                        setMediaSourceForPlayback(
                            player = player,
                            url = currentUrl,
                            isLiveStream = isLiveStream,
                            forceMimeType = false,
                            startPositionMs = resumePosMs
                        )
                        player.prepare()
                        player.playWhenReady = true
                    } catch (_: Throwable) {}
                }
            }
            return
        }

        if (!isHardHttpRejection &&
            currentUrl != null &&
            !hlsForcedIndices.contains(currentIdx) &&
            !isExplicitStream &&
            !isKnownProgressive &&
            (normalizedCur.startsWith("http://") || normalizedCur.startsWith("https://"))
        ) {
            hlsForcedIndices = hlsForcedIndices + currentIdx
            _isSwitchingSource.value = true
            pendingErrorSwitchJob?.cancel()
            pendingErrorSwitchJob = scope.launch {
                delay(250)
                if (loadedKey == failedKey) {
                    try {
                        player.stop()
                        applyHttpHeadersForMedia(httpDataSourceFactory, media, fallbackReferer)
                        setMediaSourceForPlayback(
                            player = player,
                            url = currentUrl,
                            isLiveStream = isLiveStream,
                            forceHlsMime = true,
                            startPositionMs = resumePosMs
                        )
                        player.prepare()
                        player.playWhenReady = true
                    } catch (_: Throwable) {}
                }
            }
            return
        }

        val nextIdx = ((currentIdx + 1) until currentList.size).firstOrNull { idx ->
            val candidateHost = extractUrlHost(currentList[idx])
            candidateHost.isBlank() || !failedForbiddenHosts.contains(candidateHost)
        }

        if (nextIdx != null) {
            val nextUrl = currentList[nextIdx]
            activeCandidateIndex = nextIdx
            _isSwitchingSource.value = true
            pendingErrorSwitchJob?.cancel()
            pendingErrorSwitchJob = scope.launch {
                delay(300)
                if (loadedKey == failedKey) {
                    try {
                        player.stop()
                        applyHttpHeadersForMedia(httpDataSourceFactory, media, fallbackReferer)
                        setMediaSourceForPlayback(
                            player = player,
                            url = nextUrl,
                            isLiveStream = isLiveStream,
                            startPositionMs = resumePosMs
                        )
                        player.prepare()
                        player.playWhenReady = true
                    } catch (_: Throwable) {}
                }
            }
        } else if (isLiveStream && !isHardHttpRejection && liveReconnectAttempt < 2 && currentList.isNotEmpty()) {
            liveReconnectAttempt += 1
            activeCandidateIndex = 0
            mimeSniffAttemptedIndices = emptySet()
            hlsForcedIndices = emptySet()
            _isSwitchingSource.value = true
            _isBuffering.value = true
            pendingErrorSwitchJob?.cancel()
            pendingErrorSwitchJob = scope.launch {
                delay(3_500L)
                if (loadedKey == failedKey) {
                    try {
                        player.stop()
                        player.repeatMode = Player.REPEAT_MODE_OFF
                        applyHttpHeadersForMedia(httpDataSourceFactory, media, fallbackReferer)
                        setMediaSourceForPlayback(player, currentList.first(), isLiveStream = true)
                        player.seekToDefaultPosition()
                        player.prepare()
                        player.playWhenReady = true
                    } catch (_: Throwable) {}
                }
            }
        } else {
            _isBuffering.value = false
            _isSwitchingSource.value = false
            _streamError.value = when {
                isLocalMediaSource(streamUrl) ->
                    "Could not play selected video file (${error.errorCodeName}). Ensure it is a valid MP4/MKV/WEBM/HLS file and permission wasn't revoked."
                MediaUrlResolver.isGoogleDriveUrl(streamUrl) ->
                    "Could not stream Google Drive movie (${if (httpCode == 403) "HTTP 403 Forbidden" else error.errorCodeName}). Confirm Drive sharing is 'Anyone with the link' and tap Retry."
                isVimeoSource ->
                    "Vimeo video stream failed (${error.errorCodeName}). Check video privacy/embed settings or tap Retry / Demo Stream."
                isWebPageSource ->
                    "Could not play stream from this website URL (${error.errorCodeName}). Tap Retry or Web Player."
                httpCode == 403 || httpCode == 401 ->
                    "Stream server denied access (HTTP $httpCode). Verify the stream URL permissions or tap Retry / Demo Stream."
                else ->
                    "Unable to load stream right now. Tap below to retry HD playback."
            }
        }
    }

    fun attachCallbacks(
        viewModel: MainViewModel,
        onNextEpisode: (MediaItem, Episode) -> Unit
    ) {
        progressViewModelRef = viewModel
        onAutoAdvanceNextEpisode = onNextEpisode
    }

    fun ensureMediaLoaded(
        media: MediaItem,
        episode: Episode?,
        forceReload: Boolean = false
    ) {
        val isLiveStream = media.isLivePlayback()
        val resolvedLocalUri = if (!isLiveStream) {
            downloadController.resolveLocalFileUri(media.id, episode)
        } else null
        val effectiveEpisode = if (episode != null && resolvedLocalUri != null) {
            episode.copy(streamUrl = resolvedLocalUri)
        } else {
            episode
        }
        val streamUrl = if (isLiveStream) {
            media.videoUrl
        } else {
            resolvedLocalUri ?: effectiveEpisode?.streamUrl?.ifBlank { media.videoUrl } ?: media.videoUrl
        }
        val key = "${media.id}|${effectiveEpisode?.id.orEmpty()}|$streamUrl"
        if (!forceReload && loadedKey == key) {
            return
        }

        val isSameMediaSeries = loadedMedia?.id == media.id
        pendingLoadJob?.cancel()
        pendingErrorSwitchJob?.cancel()
        loadedMedia = media
        loadedEpisode = effectiveEpisode
        loadedStreamUrl = streamUrl
        loadedKey = key
        isTempSpeedBoostActive = false
        if (!isSameMediaSeries || isLiveStream) {
            _basePlaybackSpeed.value = 1.0f
            _effectivePlaybackSpeed.value = 1.0f
        } else {
            _effectivePlaybackSpeed.value = _basePlaybackSpeed.value
        }

        activeCandidateIndex = 0
        mimeSniffAttemptedIndices = emptySet()
        hlsForcedIndices = emptySet()
        failedForbiddenHosts = emptySet()
        _currentPositionMs.value = 0L
        _durationMs.value = 0L
        _isCurrentMediaSeekable.value = !isLiveStream
        pendingSeekTargetMs = C.TIME_UNSET
        pendingSeekRequestedAtMs = 0L
        pendingSeekNeedsApply = false
        seekRangeRejectedByServer = false
        lastKnownPositionMs = 0L
        _videoWidth.value = 0
        _videoHeight.value = 0
        _isSwitchingSource.value = false
        _streamError.value = null
        _behindLiveWindowRecoveryText.value = null
        _liveLagStatus.value = LiveLagStatus()
        isUserPausedLive = false
        livePausedSinceMs = 0L
        livePausedElapsedMs = 0L
        liveBufferingElapsedMs = 0L
        lastAutoSyncTickMs = 0L
        liveReconnectAttempt = 0
        liveEndedRecoveryCount = 0

        if (isLiveStream && !hasClearedLegacyLiveCache) {
            hasClearedLegacyLiveCache = true
            ExoPlayerCacheProvider.clearLiveStreamCacheEntries(appContext)
        }

        val isVidsrcOrImdb = !isLiveStream && (
            MediaUrlResolver.isVidsrcEmbedUrl(streamUrl) ||
                MediaUrlResolver.isBareImdbId(streamUrl)
            )
        val isWebEmbed = !isLiveStream && (media.sourceType == VideoSourceType.WEB_EMBED || isVidsrcOrImdb)
        _forceWebEmbedFallback.value = isWebEmbed
        if (isWebEmbed) {
            _isResolvingSource.value = false
            _isBuffering.value = false
            try {
                exoPlayer?.stop()
                exoPlayer?.clearMediaItems()
            } catch (_: Throwable) {}
            return
        }

        val isLocalPrimaryMissing = LocalMediaStorage.isLocalFileMissing(
            MediaUrlResolver.normalizeUriOrPath(streamUrl)
        )
        liveBufferingSinceMs = if (isLiveStream && !isLocalPrimaryMissing) System.currentTimeMillis() else 0L
        if (isLocalPrimaryMissing) {
            _isBuffering.value = false
            _isResolvingSource.value = false
            _resolvedCandidates.value = emptyList()
            _streamError.value = "Local video file was not found on this device. Re-upload it from Files or play demo stream."
            try {
                exoPlayer?.stop()
                exoPlayer?.clearMediaItems()
            } catch (_: Throwable) {}
            return
        }

        val player = exoPlayer
        if (player == null) {
            _isBuffering.value = false
            _isResolvingSource.value = false
            _streamError.value = "Video playback engine could not initialize on this device."
            return
        }

        val isVimeoSource = MediaUrlResolver.isVimeoUrl(streamUrl)
        val isGoogleDriveSource = MediaUrlResolver.isGoogleDriveUrl(streamUrl)
        val isWebPageSource = !isLiveStream && MediaUrlResolver.isLikelyWebPageUrl(streamUrl)
        val requiresAsyncResolution = isVimeoSource || isGoogleDriveSource || isWebPageSource
        val sourceFallbackReferer = when {
            isVimeoSource -> "https://vimeo.com/"
            isWebPageSource -> extractOriginReferer(MediaUrlResolver.normalizeUriOrPath(streamUrl))
            else -> ""
        }

        applyPlaybackSpeedInternal(if (isLiveStream) 1.0f else _basePlaybackSpeed.value)

        pendingLoadJob = scope.launch {
            val candidatesToPlay = if (requiresAsyncResolution) {
                _isResolvingSource.value = true
                _isBuffering.value = true
                _streamError.value = null
                val asyncStreams = MediaUrlResolver.resolvePlayableVideoUrlsAsync(streamUrl)
                _isResolvingSource.value = false
                asyncStreams
            } else {
                _isResolvingSource.value = false
                buildPlaybackCandidates(streamUrl, isLiveStream, media.fallbackUrl)
            }
            _resolvedCandidates.value = candidatesToPlay

            val initialUrl = candidatesToPlay.firstOrNull()
            if (initialUrl != null) {
                _isBuffering.value = !isLocalMediaSource(initialUrl)
                _streamError.value = null
                try {
                    if (castBridge.isCasting.value && castBridge.castPlayer != null) {
                        val cp = castBridge.castPlayer!!
                        val castItem = CastMediaItemBuilder.buildCastMediaItem(
                            url = initialUrl,
                            title = media.title,
                            subtitle = episode?.title ?: media.categoryLabelOrType(),
                            artworkUrl = media.posterUrl
                        )
                        cp.setMediaItem(castItem, 0L)
                        cp.prepare()
                        cp.playWhenReady = true
                        _isPlaying.value = true
                    } else {
                        player.stop()
                        applyHttpHeadersForMedia(httpDataSourceFactory, media, sourceFallbackReferer)
                        player.repeatMode = Player.REPEAT_MODE_OFF
                        setMediaSourceForPlayback(player, initialUrl, isLiveStream)
                        if (isLiveStream) {
                            player.seekToDefaultPosition()
                        }
                        player.prepare()
                        player.playWhenReady = true
                    }
                } catch (t: Throwable) {
                    _isBuffering.value = false
                    _streamError.value = "Unable to open video source (${t.message ?: "unsupported format"})."
                }
            } else {
                _isBuffering.value = false
                _streamError.value = when {
                    isGoogleDriveSource ->
                        "Could not open Google Drive link. Set sharing to 'Anyone with the link' in Google Drive app and retry."
                    isVimeoSource ->
                        "Could not extract an HD stream from this Vimeo link. Make sure the Vimeo video is Public & Embeddable (not password-locked), or tap Play Demo Stream."
                    isWebPageSource ->
                        "Could not extract a direct playable video stream from this webpage URL. Try pasting the direct video link or tap Play Demo Stream."
                    else ->
                        "No playable video source found."
                }
            }
        }
    }

    private fun transferLocalToCast() {
        val cp = castBridge.castPlayer ?: return
        val local = exoPlayer ?: return
        val media = loadedMedia ?: return
        val url = _resolvedCandidates.value.getOrNull(activeCandidateIndex)
            ?: MediaUrlResolver.normalizeUriOrPath(loadedStreamUrl).takeIf {
                it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
            }
            ?: return

        val startPos = if (media.isLivePlayback()) 0L else local.currentPosition.coerceAtLeast(0L)
        val shouldPlay = local.playWhenReady || local.isPlaying
        try {
            local.pause()
        } catch (_: Throwable) {}
        try {
            cp.removeListener(castListener)
            cp.addListener(castListener)
            val castItem = CastMediaItemBuilder.buildCastMediaItem(
                url = url,
                title = media.title,
                subtitle = loadedEpisode?.title ?: media.categoryLabelOrType(),
                artworkUrl = media.posterUrl
            )
            cp.setMediaItem(castItem, startPos)
            cp.prepare()
            cp.playWhenReady = shouldPlay
            _isPlaying.value = shouldPlay
        } catch (_: Throwable) {}
    }

    private fun transferCastToLocal() {
        val local = exoPlayer ?: return
        val cp = castBridge.castPlayer
        val media = loadedMedia ?: return
        val isLiveStream = media.isLivePlayback()
        val pos = try {
            if (isLiveStream) 0L else (cp?.currentPosition ?: _currentPositionMs.value).coerceAtLeast(0L)
        } catch (_: Throwable) {
            _currentPositionMs.value
        }
        val url = _resolvedCandidates.value.getOrNull(activeCandidateIndex) ?: loadedStreamUrl
        if (url.isBlank()) return
        try {
            val streamReferer = if (MediaUrlResolver.isVimeoUrl(loadedStreamUrl)) {
                "https://vimeo.com/"
            } else {
                ""
            }
            applyHttpHeadersForMedia(httpDataSourceFactory, media, streamReferer)
            setMediaSourceForPlayback(
                player = local,
                url = url,
                isLiveStream = isLiveStream,
                startPositionMs = pos
            )
            local.prepare()
            local.playWhenReady = true
            _isPlaying.value = true
        } catch (_: Throwable) {}
    }

    fun togglePlayPause() {
        val player = activePlayer ?: return
        val media = loadedMedia
        val isLiveChannel = media?.isLive == true || media?.type == MediaType.LIVE_TV
        try {
            when {
                player.isPlaying -> {
                    player.pause()
                    _isPlaying.value = false
                    if (isLiveChannel) {
                        isUserPausedLive = true
                        livePausedSinceMs = System.currentTimeMillis()
                        livePausedElapsedMs = 1_500L
                        _liveLagStatus.value = LiveStreamSyncEvaluator.evaluate(
                            isLiveMedia = true,
                            isLiveWindow = true,
                            liveOffsetMs = C.TIME_UNSET,
                            behindDefaultMs = 0L,
                            isUserPaused = true,
                            pausedDurationMs = 1_500L,
                            isBuffering = false,
                            bufferingDurationMs = 0L,
                            hasPlaybackError = _streamError.value != null
                        )
                    }
                }
                player.playbackState == Player.STATE_ENDED -> {
                    if (isLiveChannel) {
                        syncToLiveEdge()
                    } else {
                        player.seekTo(0L)
                        player.play()
                    }
                    _isPlaying.value = true
                }
                isLiveChannel -> {
                    // Jump straight to the live edge when resuming Live TV
                    syncToLiveEdge()
                    _isPlaying.value = true
                }
                player.playbackState == Player.STATE_IDLE -> {
                    player.prepare()
                    player.play()
                    _isPlaying.value = true
                }
                else -> {
                    player.play()
                    _isPlaying.value = true
                }
            }
        } catch (_: Throwable) {}
    }

    fun setPlaying(play: Boolean) {
        val player = activePlayer ?: return
        try {
            if (play && !player.isPlaying) {
                togglePlayPause()
            } else if (!play && player.isPlaying) {
                togglePlayPause()
            }
        } catch (_: Throwable) {}
    }

    private fun isPlayerMediaSeekable(player: Player, isLiveStream: Boolean, knownDurationMs: Long): Boolean {
        if (isLiveStream || seekRangeRejectedByServer) return false
        return try {
            if (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_ENDED) {
                player.isCurrentMediaItemSeekable || knownDurationMs > 0L
            } else {
                true
            }
        } catch (_: Throwable) {
            knownDurationMs > 0L
        }
    }

    fun seekTo(positionMs: Long) {
        if (loadedMedia?.isLive == true || loadedMedia?.type == MediaType.LIVE_TV) return
        val player = activePlayer ?: return
        try {
            val state = player.playbackState
            val playerDuration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
            val knownDuration = maxOf(playerDuration, _durationMs.value)
            if ((state == Player.STATE_READY || state == Player.STATE_ENDED) &&
                knownDuration > 0L &&
                !isPlayerMediaSeekable(player, false, knownDuration)
            ) {
                _isCurrentMediaSeekable.value = false
                return
            }
            val maxPos = if (knownDuration > 0L) knownDuration else Long.MAX_VALUE
            val target = positionMs.coerceIn(0L, maxPos)
            pendingSeekTargetMs = target
            pendingSeekRequestedAtMs = System.currentTimeMillis()
            lastKnownPositionMs = target
            _currentPositionMs.value = target
            if (state == Player.STATE_IDLE) {
                // Timeline not prepared yet: queue target so STATE_READY seeks cleanly instead of resetting to 0:00.
                pendingSeekNeedsApply = true
                return
            }
            pendingSeekNeedsApply = false
            player.seekTo(target)
            if (state == Player.STATE_ENDED) {
                player.playWhenReady = true
            }
        } catch (_: Throwable) {}
    }

    fun seekBy(deltaMs: Long): Long {
        val player = activePlayer ?: return _currentPositionMs.value
        val isLive = loadedMedia?.isLive == true || loadedMedia?.type == MediaType.LIVE_TV
        return try {
            if (isLive) {
                val duration = player.duration
                val isSeekable = try {
                    player.isCurrentMediaItemSeekable || (duration != C.TIME_UNSET && duration > 0L)
                } catch (_: Throwable) {
                    duration != C.TIME_UNSET && duration > 0L
                }
                if (!isSeekable) {
                    return player.currentPosition.coerceAtLeast(0L)
                }
                val currentPos = player.currentPosition.coerceAtLeast(0L)
                val maxPos = if (duration != C.TIME_UNSET && duration > 0L) duration else currentPos
                val target = (currentPos + deltaMs).coerceIn(0L, maxPos)
                player.seekTo(target)
                isUserPausedLive = false
                livePausedSinceMs = 0L
                livePausedElapsedMs = 0L
                liveBufferingSinceMs = 0L
                liveBufferingElapsedMs = 0L
                _currentPositionMs.value = target
                target
            } else {
                val now = System.currentTimeMillis()
                val usePending = pendingSeekTargetMs != C.TIME_UNSET && (now - pendingSeekRequestedAtMs) < 1_800L
                val playerPos = player.currentPosition.coerceAtLeast(0L)
                val basePos = when {
                    usePending -> pendingSeekTargetMs
                    playerPos > 0L -> playerPos
                    lastKnownPositionMs > 0L -> lastKnownPositionMs
                    else -> _currentPositionMs.value.coerceAtLeast(0L)
                }
                val knownDuration = maxOf(player.duration.coerceAtLeast(0L), _durationMs.value)
                val maxPos = if (knownDuration > 0L) knownDuration else Long.MAX_VALUE
                val target = (basePos + deltaMs).coerceIn(0L, maxPos)
                seekTo(target)
                target
            }
        } catch (_: Throwable) {
            _currentPositionMs.value
        }
    }

    private fun applyPlaybackSpeedInternal(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        _effectivePlaybackSpeed.value = clamped
        try {
            // Preserve natural audio pitch (1.0f) so 2x voices stay crisp and clear.
            exoPlayer?.playbackParameters = PlaybackParameters(clamped, 1.0f)
        } catch (_: Throwable) {}
    }

    fun setBasePlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        _basePlaybackSpeed.value = clamped
        if (!isTempSpeedBoostActive) {
            applyPlaybackSpeedInternal(clamped)
        }
    }

    fun setTemporarySpeedBoost(active: Boolean) {
        isTempSpeedBoostActive = active
        if (active) {
            applyPlaybackSpeedInternal(2.0f)
        } else {
            applyPlaybackSpeedInternal(_basePlaybackSpeed.value)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        isTempSpeedBoostActive = false
        _basePlaybackSpeed.value = clamped
        applyPlaybackSpeedInternal(clamped)
    }

    fun applyQuality(quality: StreamQuality) {
        _selectedQuality.value = quality
        val player = exoPlayer ?: return
        try {
            player.trackSelectionParameters = player.trackSelectionParameters
                .buildUpon()
                .setMaxVideoSize(quality.maxWidth, quality.maxHeight)
                .setMaxVideoBitrate(quality.maxBitrate)
                .build()
        } catch (_: Throwable) {}
    }

    fun syncToLiveEdge() {
        val player = activePlayer ?: return
        val wasActivelyBuffering = (_isBuffering.value || _isSwitchingSource.value) &&
            !isUserPausedLive &&
            player.playbackState != Player.STATE_READY &&
            player.playbackState != Player.STATE_ENDED
        isUserPausedLive = false
        livePausedSinceMs = 0L
        livePausedElapsedMs = 0L
        if (!wasActivelyBuffering) {
            liveBufferingSinceMs = 0L
            liveBufferingElapsedMs = 0L
            _behindLiveWindowRecoveryText.value = null
            _liveLagStatus.value = LiveLagStatus()
        }
        _streamError.value = null
        try {
            if (player.isCurrentMediaItemLive) {
                player.seekToDefaultPosition()
            } else if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
            }
            if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                player.prepare()
            }
            player.playWhenReady = true
            player.play()
        } catch (_: Throwable) {}
    }

    fun retryLiveStream() {
        val player = exoPlayer ?: return
        val media = loadedMedia ?: return
        isUserPausedLive = false
        livePausedSinceMs = 0L
        livePausedElapsedMs = 0L
        liveBufferingSinceMs = System.currentTimeMillis()
        liveBufferingElapsedMs = 0L
        _behindLiveWindowRecoveryText.value = null
        _liveLagStatus.value = LiveLagStatus()
        _streamError.value = null
        activeCandidateIndex = 0
        mimeSniffAttemptedIndices = emptySet()
        hlsForcedIndices = emptySet()
        failedForbiddenHosts = emptySet()
        liveReconnectAttempt = 0
        val url = _resolvedCandidates.value.firstOrNull() ?: loadedStreamUrl
        if (url.isBlank()) return
        try {
            _isSwitchingSource.value = true
            player.stop()
            player.repeatMode = Player.REPEAT_MODE_OFF
            applyHttpHeadersForMedia(httpDataSourceFactory, media, "")
            setMediaSourceForPlayback(player, url, isLiveStream = true)
            player.seekToDefaultPosition()
            player.prepare()
            player.playWhenReady = true
        } catch (_: Throwable) {
            _isSwitchingSource.value = false
        }
    }

    fun retryCurrentStream() {
        val media = loadedMedia ?: return
        val player = exoPlayer ?: return
        _streamError.value = null
        activeCandidateIndex = 0
        mimeSniffAttemptedIndices = emptySet()
        hlsForcedIndices = emptySet()
        failedForbiddenHosts = emptySet()
        liveReconnectAttempt = 0
        liveEndedRecoveryCount = 0
        val isLiveStream = media.isLivePlayback()
        val isVimeo = MediaUrlResolver.isVimeoUrl(loadedStreamUrl)
        val isGoogleDrive = MediaUrlResolver.isGoogleDriveUrl(loadedStreamUrl)
        val isWebPage = !isLiveStream && MediaUrlResolver.isLikelyWebPageUrl(loadedStreamUrl)
        val requiresAsync = isVimeo || isGoogleDrive || isWebPage
        val fallbackReferer = when {
            isVimeo -> "https://vimeo.com/"
            isWebPage -> extractOriginReferer(MediaUrlResolver.normalizeUriOrPath(loadedStreamUrl))
            else -> ""
        }
        if (requiresAsync) {
            ensureMediaLoaded(media, loadedEpisode, forceReload = true)
        } else if (_resolvedCandidates.value.isNotEmpty()) {
            _isSwitchingSource.value = true
            try {
                player.stop()
                applyHttpHeadersForMedia(httpDataSourceFactory, media, fallbackReferer)
                setMediaSourceForPlayback(player, _resolvedCandidates.value.first(), isLiveStream)
                if (isLiveStream) {
                    player.seekToDefaultPosition()
                }
                player.prepare()
                player.playWhenReady = true
            } catch (t: Throwable) {
                _isSwitchingSource.value = false
                _streamError.value = "Retry failed: ${t.message}"
            }
        } else {
            playDemoFallback()
        }
    }

    fun playDemoFallback() {
        val media = loadedMedia ?: return
        val player = exoPlayer ?: return
        _streamError.value = null
        _isSwitchingSource.value = true
        try {
            player.stop()
            setMediaSourceForPlayback(
                player = player,
                url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
                isLiveStream = false
            )
            player.prepare()
            player.playWhenReady = true
        } catch (t: Throwable) {
            _isSwitchingSource.value = false
            _streamError.value = "Demo stream error: ${t.message}"
        }
    }

    fun enableWebEmbedFallback() {
        _streamError.value = null
        _forceWebEmbedFallback.value = true
    }

    fun tickPlaybackMonitor(viewModel: MainViewModel) {
        val media = loadedMedia ?: return
        val player = activePlayer ?: return
        try {
            val isLiveMedia = media.isLivePlayback()
            val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
            if (dur > 0L) _durationMs.value = dur
            if (!isLiveMedia && (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_ENDED)) {
                _isCurrentMediaSeekable.value = isPlayerMediaSeekable(player, false, dur)
            }
            if (player.isPlaying) {
                val pos = player.currentPosition.coerceAtLeast(0L)
                val isSeekingInFlight = pendingSeekTargetMs != C.TIME_UNSET &&
                    (System.currentTimeMillis() - pendingSeekRequestedAtMs) < 2_500L
                if (!isSeekingInFlight || kotlin.math.abs(pos - pendingSeekTargetMs) <= 4_000L) {
                    _currentPositionMs.value = pos
                    lastKnownPositionMs = pos
                    if (pendingSeekTargetMs != C.TIME_UNSET && !pendingSeekNeedsApply) {
                        pendingSeekTargetMs = C.TIME_UNSET
                    }
                }
                if (!isLiveMedia && (totalLoopElapsedMs % 10_000L == 0L)) {
                    viewModel.recordPlaybackProgress(media, loadedEpisode, _currentPositionMs.value, dur)
                }
            }
            val isLiveChannel = media.isLive || media.type == MediaType.LIVE_TV
            if (isLiveChannel && !castBridge.isCasting.value) {
                if (isUserPausedLive) {
                    livePausedElapsedMs += 500L
                } else {
                    livePausedElapsedMs = 0L
                }
                val isActivelyBuffering = (_isBuffering.value || _isSwitchingSource.value) && _streamError.value == null
                if (isActivelyBuffering) {
                    liveBufferingElapsedMs += 500L
                } else {
                    liveBufferingElapsedMs = 0L
                }
                val now = System.currentTimeMillis()
                val pausedDuration = maxOf(
                    livePausedElapsedMs,
                    if (isUserPausedLive && livePausedSinceMs > 0L) (now - livePausedSinceMs).coerceAtLeast(0L) else 0L
                )
                val bufferingDuration = maxOf(
                    liveBufferingElapsedMs,
                    if (isActivelyBuffering && liveBufferingSinceMs > 0L) {
                        (now - liveBufferingSinceMs).coerceAtLeast(0L)
                    } else {
                        0L
                    }
                )
                val timeline = player.currentTimeline
                val window = if (!timeline.isEmpty) {
                    timeline.getWindow(
                        player.currentMediaItemIndex.coerceIn(0, timeline.windowCount - 1),
                        Timeline.Window()
                    )
                } else {
                    null
                }
                val isLiveWindow = window?.isLive == true
                val liveOffsetMs = try {
                    player.currentLiveOffset
                } catch (_: Throwable) {
                    C.TIME_UNSET
                }
                val behindDefaultMs = if (window != null && window.defaultPositionMs != C.TIME_UNSET && player.currentPosition >= 0L) {
                    (window.defaultPositionMs - player.currentPosition).coerceAtLeast(0L)
                } else {
                    0L
                }
                val isActivelyPlayingLive = !isActivelyBuffering && player.isPlaying && player.playbackState == Player.STATE_READY
                val effectiveLiveOffsetMs = if (isActivelyPlayingLive && isLiveWindow && liveOffsetMs in 0L until 15_000L) {
                    2_500L
                } else {
                    liveOffsetMs
                }
                val effectiveBehindDefaultMs = if (isActivelyPlayingLive && isLiveWindow && behindDefaultMs in 0L until 15_000L) {
                    2_000L
                } else {
                    behindDefaultMs
                }
                val evaluatedStatus = LiveStreamSyncEvaluator.evaluate(
                    isLiveMedia = true,
                    isLiveWindow = isLiveWindow,
                    liveOffsetMs = effectiveLiveOffsetMs,
                    behindDefaultMs = effectiveBehindDefaultMs,
                    isUserPaused = isUserPausedLive,
                    pausedDurationMs = pausedDuration,
                    isBuffering = isActivelyBuffering,
                    bufferingDurationMs = bufferingDuration,
                    hasPlaybackError = _streamError.value != null
                )
                _liveLagStatus.value = evaluatedStatus
                val rawOffsetLagMs = maxOf(
                    if (liveOffsetMs != C.TIME_UNSET && liveOffsetMs >= 0L) liveOffsetMs else 0L,
                    behindDefaultMs
                )
                // Only jump to live edge on verified sliding live windows after severe stall (>= 12s)
                // or deep drift (>= 22s), preventing segment/clip repeat loops on mobile buffering.
                val shouldExecuteAutoSeek = evaluatedStatus.shouldAutoSyncToLive &&
                    isLiveWindow &&
                    ((isActivelyBuffering && bufferingDuration >= 12_000L) ||
                        (isActivelyPlayingLive && rawOffsetLagMs >= 22_000L)) &&
                    (totalLoopElapsedMs - lastAutoSyncTickMs) >= 15_000L
                if (shouldExecuteAutoSeek) {
                    lastAutoSyncTickMs = totalLoopElapsedMs
                    _behindLiveWindowRecoveryText.value = null
                    try {
                        player.seekToDefaultPosition()
                        if (player.playbackState == Player.STATE_IDLE) {
                            player.prepare()
                        }
                        player.playWhenReady = true
                    } catch (_: Throwable) {}
                }
            }
        } catch (_: Throwable) {}
        totalLoopElapsedMs += 500L
    }

    fun stopAndClear(viewModel: MainViewModel?) {
        pendingLoadJob?.cancel()
        pendingErrorSwitchJob?.cancel()
        val media = loadedMedia
        val player = activePlayer
        if (media != null && !media.isLivePlayback() && player != null && viewModel != null) {
            try {
                viewModel.recordPlaybackProgress(
                    media = media,
                    episode = loadedEpisode,
                    positionMs = player.currentPosition,
                    durationMs = player.duration.coerceAtLeast(0L)
                )
            } catch (_: Throwable) {}
        }
        try {
            isTempSpeedBoostActive = false
            _basePlaybackSpeed.value = 1.0f
            _effectivePlaybackSpeed.value = 1.0f
            exoPlayer?.playbackParameters = PlaybackParameters(1.0f, 1.0f)
            exoPlayer?.stop()
            exoPlayer?.clearMediaItems()
        } catch (_: Throwable) {}
        try {
            if (castBridge.isCasting.value) {
                castBridge.castPlayer?.stop()
                castBridge.castPlayer?.clearMediaItems()
            }
        } catch (_: Throwable) {}
        loadedMedia = null
        loadedEpisode = null
        loadedStreamUrl = ""
        loadedKey = ""
        isUserPausedLive = false
        livePausedSinceMs = 0L
        livePausedElapsedMs = 0L
        liveBufferingSinceMs = 0L
        liveBufferingElapsedMs = 0L
        lastAutoSyncTickMs = 0L
        liveReconnectAttempt = 0
        liveEndedRecoveryCount = 0
        _liveLagStatus.value = LiveLagStatus()
        _behindLiveWindowRecoveryText.value = null
        _isPlaying.value = false
        _isBuffering.value = false
        _isResolvingSource.value = false
        _isSwitchingSource.value = false
        _streamError.value = null
        _currentPositionMs.value = 0L
        _durationMs.value = 0L
        _isCurrentMediaSeekable.value = true
        pendingSeekTargetMs = C.TIME_UNSET
        pendingSeekRequestedAtMs = 0L
        pendingSeekNeedsApply = false
        seekRangeRejectedByServer = false
        lastKnownPositionMs = 0L
        _forceWebEmbedFallback.value = false
    }

    fun release() {
        pendingLoadJob?.cancel()
        pendingErrorSwitchJob?.cancel()
        try {
            exoPlayer?.removeListener(localListener)
            exoPlayer?.release()
        } catch (_: Throwable) {}
        try {
            castBridge.castPlayer?.removeListener(castListener)
            castBridge.release()
        } catch (_: Throwable) {}
        scope.cancel()
    }
}

private fun MediaItem.categoryLabelOrType(): String = when (type) {
    MediaType.LIVE_TV -> "Live TV"
    MediaType.SHORT_DRAMA -> "Short Drama"
    else -> "Movie"
}
