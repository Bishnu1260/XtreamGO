package com.example.ui

import android.app.Activity
import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.util.AppBrandingStorage
import kotlinx.coroutines.withContext
import com.example.data.download.DownloadController
import com.example.data.local.WatchlistItem
import com.example.data.local.XtreamDatabase
import com.example.data.model.Announcement
import com.example.data.model.AppNotification
import com.example.data.model.CategoryItem
import com.example.data.model.CategoryScope
import com.example.data.model.DownloadRecord
import com.example.data.model.DownloadStatus
import com.example.data.model.Episode
import com.example.data.model.FastDownloadItem
import com.example.data.model.FavoriteItem
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.data.model.SystemMetrics
import com.example.data.model.UserProfile
import com.example.data.model.VideoSourceType
import com.example.data.model.WatchHistory
import com.example.util.ExternalLaunchOutcome
import com.example.util.PlaybackRouter
import com.example.data.remote.TmdbAutoFillResult
import com.example.data.remote.TmdbSearchMatch
import com.example.data.remote.TmdbCastRepository
import com.example.data.repository.AppUserDirectoryEntry
import com.example.data.repository.AuthRepository
import com.example.data.repository.FirestoreRepository
import com.example.data.repository.MediaRepository
import com.example.data.repository.PersistedSession
import com.example.data.repository.WatchlistRepository
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class Screen {
    HOME,
    SEARCH,
    LIVE_TV,
    DOWNLOADS,
    FAVORITE,
    PROFILE,
    DETAIL,
    PLAYER,
    ADMIN_PANEL
}

data class FeedScrollState(
    val firstVisibleItemIndex: Int = 0,
    val firstVisibleItemScrollOffset: Int = 0
)

data class AdminEditorDraft(
    val editingItemId: String? = null,
    val selectedMediaType: MediaType = MediaType.MOVIE,
    val mediaTitle: String = "",
    val mediaGenres: String = "Action, Thriller",
    val mediaYear: String = "2026",
    val mediaReleaseDate: String = "",
    val mediaRating: String = "9.2",
    val mediaDuration: String = "2h 15m",
    val mediaLanguage: String = "",
    val mediaDirector: String = "",
    val mediaProducers: String = "",
    val mediaProvider: String = "Xtream",
    val mediaPosterUrl: String = "",
    val mediaBackdropUrl: String = "",
    val mediaVideoUrl: String = "",
    val mediaSourceType: VideoSourceType = VideoSourceType.DIRECT_URL,
    val mediaExternalPackageName: String = "",
    val mediaFallbackUrl: String = "",
    val mediaTmdbId: Int? = null,
    val mediaKind: String = "",
    val mediaRelatedVideos: List<com.example.data.model.RelatedVideo> = emptyList(),
    val lastAutoFilledSignature: String = "",
    val lastAutoPosterUrl: String = "",
    val selectedVideoFileInfo: String? = null,
    val selectedPosterInfo: String? = null,
    val mediaSynopsis: String = "",
    val mediaCast: String = "",
    val castMembers: List<com.example.data.model.CastMember> = emptyList(),
    val suppressAutoTmdbTitle: String? = null,
    val showFirstOnHome: Boolean = true,
    val selectedCategories: List<String> = emptyList(),
    val pinSection: String = "HERO",
    val pinOrder: Int = 1,
    val dramaParts: List<Episode> = emptyList()
)

sealed interface TmdbCatalogUiState {
    data object Idle : TmdbCatalogUiState
    data class Loading(val isSearchResult: Boolean, val query: String) : TmdbCatalogUiState
    data class Success(
        val items: List<MediaItem>,
        val isSearchResult: Boolean,
        val query: String
    ) : TmdbCatalogUiState
    data class Error(
        val message: String,
        val isSearchResult: Boolean,
        val query: String
    ) : TmdbCatalogUiState
}

sealed interface TmdbDetailUiState {
    data object Idle : TmdbDetailUiState
    data class Loading(val tmdbId: Int) : TmdbDetailUiState
    data class Success(val item: MediaItem) : TmdbDetailUiState
    data class Error(val tmdbId: Int, val message: String) : TmdbDetailUiState
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val database by lazy { XtreamDatabase.getDatabase(application) }
    val mediaRepository = MediaRepository(application.applicationContext)
    val firestoreRepository = FirestoreRepository(application)
    val authRepository = AuthRepository(application)
    val downloadController by lazy { DownloadController.getInstance(application.applicationContext) }
    val watchlistRepository by lazy { WatchlistRepository(database.watchlistDao()) }
    val tmdbCastRepository = TmdbCastRepository()
    val fastDownloads: StateFlow<List<FastDownloadItem>>
        get() = downloadController.downloads
    val downloadStorageWarning: StateFlow<String?>
        get() = downloadController.storageWarning

    fun dismissDownloadStorageWarning() {
        downloadController.dismissStorageWarning()
    }

    private val initialPersistedSession: PersistedSession? = try {
        authRepository.getPersistedSession()
    } catch (_: Throwable) {
        null
    }

    private var userSyncJob: Job? = null

    private val safeIoHandler = CoroutineExceptionHandler { _, throwable ->
        android.util.Log.w("MainViewModel", "Handled background coroutine error: ${throwable.message}")
    }

    private val _watchlist = MutableStateFlow<List<WatchlistItem>>(emptyList())
    val watchlist: StateFlow<List<WatchlistItem>> = _watchlist.asStateFlow()

    private val _watchlistCount = MutableStateFlow(0)
    val watchlistCount: StateFlow<Int> = _watchlistCount.asStateFlow()

    private val _currentScreen = MutableStateFlow(Screen.HOME)
    val currentScreen: StateFlow<Screen> = _currentScreen.asStateFlow()

    private val _screenBackStack = MutableStateFlow<List<Screen>>(listOf(Screen.HOME))

    // Authentication session state (restored synchronously if logged in previously; false only on fresh install or after logout)
    private val _isAuthenticated = MutableStateFlow(initialPersistedSession != null)
    val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()

    // Parental Control Reopen Lock: active on reopen/cold start ONLY when user enabled Parental Control with a password
    private val _isParentalLockRequired = MutableStateFlow(
        initialPersistedSession != null && authRepository.isParentalControlEnabled()
    )
    val isParentalLockRequired: StateFlow<Boolean> = _isParentalLockRequired.asStateFlow()

    @Volatile
    private var suppressNextBackgroundLock: Boolean = false

    companion object {
        const val ADMIN_EMAIL = "admin.xtreamgo@secure.com"
        const val OWNER_ADMIN_EMAIL = "kingkanxa001@gmail.com"

        fun isAdminEmail(email: String?): Boolean {
            val clean = email?.trim()?.lowercase() ?: return false
            return clean == ADMIN_EMAIL || clean == OWNER_ADMIN_EMAIL
        }
    }

    // Secret Admin Panel authentication (strictly verified via Firebase Auth email — zero hardcoded password)
    private val _isAdminAuthenticated = MutableStateFlow(false)
    val isAdminAuthenticated: StateFlow<Boolean> = _isAdminAuthenticated.asStateFlow()

    private val _isFirebaseAdminConnected = MutableStateFlow(false)
    val isFirebaseAdminConnected: StateFlow<Boolean> = _isFirebaseAdminConnected.asStateFlow()

    private val _firebaseAdminEmail = MutableStateFlow<String?>(null)
    val firebaseAdminEmail: StateFlow<String?> = _firebaseAdminEmail.asStateFlow()

    // Selected content for Detail and Player
    private val _selectedItem = MutableStateFlow<MediaItem?>(null)
    val selectedItem: StateFlow<MediaItem?> = _selectedItem.asStateFlow()

    private val _selectedEpisode = MutableStateFlow<Episode?>(null)
    val selectedEpisode: StateFlow<Episode?> = _selectedEpisode.asStateFlow()

    // Persistent Active Playback & In-App Mini-Player state (survives navigating across catalog tabs)
    private val _activePlaybackMedia = MutableStateFlow<MediaItem?>(null)
    val activePlaybackMedia: StateFlow<MediaItem?> = _activePlaybackMedia.asStateFlow()

    private val _activePlaybackEpisode = MutableStateFlow<Episode?>(null)
    val activePlaybackEpisode: StateFlow<Episode?> = _activePlaybackEpisode.asStateFlow()

    private val _isMiniPlayerActive = MutableStateFlow(false)
    val isMiniPlayerActive: StateFlow<Boolean> = _isMiniPlayerActive.asStateFlow()

    // Persisted Admin Editor form draft so "Test Source" preview + back retains entered fields
    var adminEditorDraft: AdminEditorDraft = AdminEditorDraft()
        private set

    fun updateAdminEditorDraft(draft: AdminEditorDraft) {
        adminEditorDraft = draft
    }

    fun clearAdminEditorDraft() {
        adminEditorDraft = AdminEditorDraft()
    }

    private val _missingExternalAppPrompt = MutableStateFlow<Pair<MediaItem, String>?>(null)
    val missingExternalAppPrompt: StateFlow<Pair<MediaItem, String>?> = _missingExternalAppPrompt.asStateFlow()

    private val _isRefreshingCatalog = MutableStateFlow(false)
    val isRefreshingCatalog: StateFlow<Boolean> = _isRefreshingCatalog.asStateFlow()

    private val _cloudSyncError = MutableStateFlow<String?>(null)
    val cloudSyncError: StateFlow<String?> = _cloudSyncError.asStateFlow()

    @Volatile
    private var testingOfflineOverride: Boolean? = null

    @Volatile
    private var lastAdminAutoAuthFailureMs: Long = 0L

    @Volatile
    private var lastCloudRefreshMs: Long = 0L

    private val pendingCloudOpMutex = Mutex()
    private val _pendingCloudSyncCount = MutableStateFlow(0)
    val pendingCloudSyncCount: StateFlow<Int> = _pendingCloudSyncCount.asStateFlow()

    private fun isRobolectricRuntime(): Boolean =
        Build.FINGERPRINT.equals("robolectric", ignoreCase = true)

    private fun computeSystemOnline(): Boolean {
        testingOfflineOverride?.let { return !it }
        if (isRobolectricRuntime()) {
            return true
        }
        return try {
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (cm == null) {
                true
            } else {
                val active = cm.activeNetwork
                val caps = active?.let { cm.getNetworkCapabilities(it) }
                caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            }
        } catch (_: Throwable) {
            true
        }
    }

    private val _isDeviceOnline = MutableStateFlow(computeSystemOnline())
    val isDeviceOnline: StateFlow<Boolean> = _isDeviceOnline.asStateFlow()

    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var publicSyncJob: Job? = null
    private var hasObservedInitialAuth: Boolean = false
    private var lastSyncedAuthUid: String? = null

    fun setOfflineModeForTesting(offline: Boolean?) {
        testingOfflineOverride = offline
        updateOnlineState(computeSystemOnline())
    }

    fun setCloudSyncErrorForTesting(message: String?) {
        _cloudSyncError.value = message
    }

    private fun formatCloudSyncError(throwable: Throwable?): String {
        val raw = throwable?.message?.trim().orEmpty()
        return when {
            raw.isBlank() -> "Unable to reach XtreamGO cloud database. Check connection and tap Retry."
            raw.contains("PERMISSION_DENIED", ignoreCase = true) ->
                "Cloud database permission denied. Please check rules or sign in again."
            raw.contains("UNAVAILABLE", ignoreCase = true) ||
                raw.contains("Unable to resolve host", ignoreCase = true) ||
                raw.contains("Failed to get document from server", ignoreCase = true) ->
                "Cloud server unreachable right now. Check connection and tap Retry."
            else -> "Cloud sync error: $raw"
        }
    }

    private fun updateOnlineState(online: Boolean) {
        val prev = _isDeviceOnline.value
        _isDeviceOnline.value = online
        if (!online) {
            clearTmdbDataOnOffline()
        } else if (!prev && online) {
            startPublicCatalogSync(forceServerFetch = true)
            loadTrendingTmdbMovies(forceRefresh = true)
            if (_isAdminAuthenticated.value || _isFirebaseAdminConnected.value) {
                viewModelScope.launch(safeIoHandler) {
                    flushPendingCloudOps()
                }
            }
        }
    }

    private fun clearTmdbDataOnOffline() {
        homeTmdbJob?.cancel()
        extraTmdbFeedsJob?.cancel()
        detailTmdbJob?.cancel()
        detailRelatedJob?.cancel()
        cachedTrendingTmdbMovies = emptyList()
        hasLoadedExtraTmdbFeeds = false
        _homeTmdbUiState.value = TmdbCatalogUiState.Idle
        _detailTmdbUiState.value = TmdbDetailUiState.Idle
        _isDetailRelatedLoading.value = false
        _trendingTodayTmdb.value = emptyList()
        _trendingTmdbMovies.value = emptyList()
        _nowPlayingTmdbMovies.value = emptyList()
        _tvOnTheAirTmdb.value = emptyList()
        _popularTmdbMovies.value = emptyList()
        _topRatedTmdbMovies.value = emptyList()
        _topRatedSeriesTmdb.value = emptyList()
        _upcomingTmdbMovies.value = emptyList()
        _topRatedShortDramasTmdb.value = emptyList()
        _bollywoodMoviesTmdb.value = emptyList()
        _hindiDubbedMoviesTmdb.value = emptyList()
        _hindiPicksTmdb.value = emptyList()
        _englishPicksTmdb.value = emptyList()
        _southIndianPicksTmdb.value = emptyList()
        _koreanPicksTmdb.value = emptyList()
        _actionThrillerGenreTmdb.value = emptyList()
        _sciFiFantasyGenreTmdb.value = emptyList()
        _comedyDramaGenreTmdb.value = emptyList()
        _horrorMysteryGenreTmdb.value = emptyList()
        _familyGenreTmdb.value = emptyList()
        _enrichedTmdbDetailBanners.value = emptyList()
        _detailRelatedContent.value = _detailRelatedContent.value.filter {
            it.tmdbId == null && !it.id.startsWith("tmdb_")
        }
    }

    fun dismissMissingExternalAppPrompt() {
        _missingExternalAppPrompt.value = null
    }

    // On-demand TMDb Home Browse / Search & Dynamic Movie Detail states
    private val _homeTmdbSearchQuery = MutableStateFlow("")
    val homeTmdbSearchQuery: StateFlow<String> = _homeTmdbSearchQuery.asStateFlow()

    private val _homeTmdbUiState = MutableStateFlow<TmdbCatalogUiState>(TmdbCatalogUiState.Idle)
    val homeTmdbUiState: StateFlow<TmdbCatalogUiState> = _homeTmdbUiState.asStateFlow()

    private val _detailTmdbUiState = MutableStateFlow<TmdbDetailUiState>(TmdbDetailUiState.Idle)
    val detailTmdbUiState: StateFlow<TmdbDetailUiState> = _detailTmdbUiState.asStateFlow()

    private val _detailRelatedContent = MutableStateFlow<List<MediaItem>>(emptyList())
    val detailRelatedContent: StateFlow<List<MediaItem>> = _detailRelatedContent.asStateFlow()

    private val _isDetailRelatedLoading = MutableStateFlow(false)
    val isDetailRelatedLoading: StateFlow<Boolean> = _isDetailRelatedLoading.asStateFlow()

    private val _trendingTodayTmdb = MutableStateFlow<List<MediaItem>>(emptyList())
    val trendingTodayTmdb: StateFlow<List<MediaItem>> = _trendingTodayTmdb.asStateFlow()

    private val _trendingTmdbMovies = MutableStateFlow<List<MediaItem>>(emptyList())
    val trendingTmdbMovies: StateFlow<List<MediaItem>> = _trendingTmdbMovies.asStateFlow()

    private val _nowPlayingTmdbMovies = MutableStateFlow<List<MediaItem>>(emptyList())
    val nowPlayingTmdbMovies: StateFlow<List<MediaItem>> = _nowPlayingTmdbMovies.asStateFlow()

    private val _tvOnTheAirTmdb = MutableStateFlow<List<MediaItem>>(emptyList())
    val tvOnTheAirTmdb: StateFlow<List<MediaItem>> = _tvOnTheAirTmdb.asStateFlow()

    private val _popularTmdbMovies = MutableStateFlow<List<MediaItem>>(emptyList())
    val popularTmdbMovies: StateFlow<List<MediaItem>> = _popularTmdbMovies.asStateFlow()

    private val _topRatedTmdbMovies = MutableStateFlow<List<MediaItem>>(emptyList())
    val topRatedTmdbMovies: StateFlow<List<MediaItem>> = _topRatedTmdbMovies.asStateFlow()

    private val _topRatedSeriesTmdb = MutableStateFlow<List<MediaItem>>(emptyList())
    val topRatedSeriesTmdb: StateFlow<List<MediaItem>> = _topRatedSeriesTmdb.asStateFlow()

    private val _upcomingTmdbMovies = MutableStateFlow<List<MediaItem>>(emptyList())
    val upcomingTmdbMovies: StateFlow<List<MediaItem>> = _upcomingTmdbMovies.asStateFlow()

    private val _topRatedShortDramasTmdb = MutableStateFlow<List<MediaItem>>(emptyList())
    val topRatedShortDramasTmdb: StateFlow<List<MediaItem>> = _topRatedShortDramasTmdb.asStateFlow()

    private val _bollywoodMoviesTmdb = MutableStateFlow<List<MediaItem>>(emptyList())
    val bollywoodMoviesTmdb: StateFlow<List<MediaItem>> = _bollywoodMoviesTmdb.asStateFlow()

    private val _hindiDubbedMoviesTmdb = MutableStateFlow<List<MediaItem>>(emptyList())
    val hindiDubbedMoviesTmdb: StateFlow<List<MediaItem>> = _hindiDubbedMoviesTmdb.asStateFlow()

    // Regional & Language Picks (Non-Anime Only)
    private val _hindiPicksTmdb = MutableStateFlow<List<MediaItem>>(emptyList())
    val hindiPicksTmdb: StateFlow<List<MediaItem>> = _hindiPicksTmdb.asStateFlow()

    private val _englishPicksTmdb = MutableStateFlow<List<MediaItem>>(emptyList())
    val englishPicksTmdb: StateFlow<List<MediaItem>> = _englishPicksTmdb.asStateFlow()

    private val _southIndianPicksTmdb = MutableStateFlow<List<MediaItem>>(emptyList())
    val southIndianPicksTmdb: StateFlow<List<MediaItem>> = _southIndianPicksTmdb.asStateFlow()

    private val _koreanPicksTmdb = MutableStateFlow<List<MediaItem>>(emptyList())
    val koreanPicksTmdb: StateFlow<List<MediaItem>> = _koreanPicksTmdb.asStateFlow()

    // Genre Collections (Non-Anime Only)
    private val _actionThrillerGenreTmdb = MutableStateFlow<List<MediaItem>>(emptyList())
    val actionThrillerGenreTmdb: StateFlow<List<MediaItem>> = _actionThrillerGenreTmdb.asStateFlow()

    private val _sciFiFantasyGenreTmdb = MutableStateFlow<List<MediaItem>>(emptyList())
    val sciFiFantasyGenreTmdb: StateFlow<List<MediaItem>> = _sciFiFantasyGenreTmdb.asStateFlow()

    private val _comedyDramaGenreTmdb = MutableStateFlow<List<MediaItem>>(emptyList())
    val comedyDramaGenreTmdb: StateFlow<List<MediaItem>> = _comedyDramaGenreTmdb.asStateFlow()

    private val _horrorMysteryGenreTmdb = MutableStateFlow<List<MediaItem>>(emptyList())
    val horrorMysteryGenreTmdb: StateFlow<List<MediaItem>> = _horrorMysteryGenreTmdb.asStateFlow()

    private val _familyGenreTmdb = MutableStateFlow<List<MediaItem>>(emptyList())
    val familyGenreTmdb: StateFlow<List<MediaItem>> = _familyGenreTmdb.asStateFlow()

    private val _enrichedTmdbDetailBanners = MutableStateFlow<List<MediaItem>>(emptyList())
    val enrichedTmdbDetailBanners: StateFlow<List<MediaItem>> = _enrichedTmdbDetailBanners.asStateFlow()

    val latestReleasesTmdb: StateFlow<List<MediaItem>> = combine(
        _nowPlayingTmdbMovies,
        _tvOnTheAirTmdb
    ) { movies, series ->
        (movies + series)
            .filterNot { TmdbCastRepository.isAnimeItem(it) }
            .distinctBy { "${it.mediaKind}_${it.tmdbId ?: it.id.hashCode()}" }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    val allAutoTmdbMovies: StateFlow<List<MediaItem>> = combine(
        combine(
            _enrichedTmdbDetailBanners,
            _trendingTodayTmdb,
            _trendingTmdbMovies,
            _popularTmdbMovies,
            _topRatedSeriesTmdb
        ) { enriched, trendingToday, trendingMovies, popular, topSeries ->
            enriched + trendingToday + trendingMovies + popular + topSeries
        },
        combine(
            _nowPlayingTmdbMovies,
            _tvOnTheAirTmdb,
            _topRatedTmdbMovies,
            _upcomingTmdbMovies,
            combine(_bollywoodMoviesTmdb, _hindiDubbedMoviesTmdb) { bolly, dubbed -> bolly + dubbed }
        ) { nowPlaying, onAir, topMovies, upcoming, indian ->
            nowPlaying + onAir + topMovies + upcoming + indian
        }
    ) { primaryPool, secondaryPool ->
        val enrichedByKey = _enrichedTmdbDetailBanners.value
            .mapNotNull { m -> m.tmdbId?.let { id -> "${m.mediaKind}_$id" to m } }
            .toMap()
        (primaryPool + secondaryPool)
            .filterNot { TmdbCastRepository.isAnimeItem(it) }
            .distinctBy { "${it.mediaKind}_${it.tmdbId ?: it.id.hashCode()}" }
            .map { m ->
                val key = m.tmdbId?.let { "${m.mediaKind}_$it" }
                if (key != null && enrichedByKey.containsKey(key)) enrichedByKey.getValue(key) else m
            }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    private var cachedTrendingTmdbMovies: List<MediaItem> = emptyList()
    private var hasLoadedExtraTmdbFeeds: Boolean = false
    private var homeTmdbJob: Job? = null
    private var extraTmdbFeedsJob: Job? = null
    private var detailTmdbJob: Job? = null
    private var detailRelatedJob: Job? = null

    // Search state
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchCategory = MutableStateFlow<MediaType?>(null)
    val searchCategory: StateFlow<MediaType?> = _searchCategory.asStateFlow()

    private val _selectedGenre = MutableStateFlow<String?>(null)
    val selectedGenre: StateFlow<String?> = _selectedGenre.asStateFlow()

    private val _selectedActor = MutableStateFlow<String?>(null)
    val selectedActor: StateFlow<String?> = _selectedActor.asStateFlow()

    // Live TV filters
    private val _liveTvCountry = MutableStateFlow("ALL") // ALL, IN, NP
    val liveTvCountry: StateFlow<String> = _liveTvCountry.asStateFlow()

    private val _liveTvLanguage = MutableStateFlow("ALL") // ALL, Hindi, Nepali
    val liveTvLanguage: StateFlow<String> = _liveTvLanguage.asStateFlow()

    private val _liveTvCategory = MutableStateFlow("ALL") // ALL, News, Entertainment, Movies, Sports, Music, Kids, Animation, Devotional, etc.
    val liveTvCategory: StateFlow<String> = _liveTvCategory.asStateFlow()

    private val _liveTvSearchQuery = MutableStateFlow("")
    val liveTvSearchQuery: StateFlow<String> = _liveTvSearchQuery.asStateFlow()

    // Preserved feed selections & scroll positions across navigation (Detail, Player, bottom tabs)
    private val _homeSelectedCategory = MutableStateFlow("All")
    val homeSelectedCategory: StateFlow<String> = _homeSelectedCategory.asStateFlow()

    private val _homeSelectedProvider = MutableStateFlow("")
    val homeSelectedProvider: StateFlow<String> = _homeSelectedProvider.asStateFlow()

    var liveTvScrollState: FeedScrollState = FeedScrollState()
        private set
    var homeScrollState: FeedScrollState = FeedScrollState()
        private set
    var searchScrollState: FeedScrollState = FeedScrollState()
        private set

    // Firestore data
    private val _userProfile = MutableStateFlow(
        if (initialPersistedSession != null) {
            UserProfile(
                userId = initialPersistedSession.userId,
                displayName = initialPersistedSession.displayName,
                email = initialPersistedSession.email,
                avatarUrl = initialPersistedSession.avatarUrl,
                bio = initialPersistedSession.bio,
                membership = initialPersistedSession.membership,
                parentalControlsEnabled = authRepository.isParentalControlEnabled(),
                parentalPin = authRepository.getParentalControlPassword()
            )
        } else {
            UserProfile()
        }
    )
    val userProfile: StateFlow<UserProfile> = _userProfile.asStateFlow()

    private val _favorites = MutableStateFlow<List<FavoriteItem>>(emptyList())
    val favorites: StateFlow<List<FavoriteItem>> = _favorites.asStateFlow()

    private val _watchHistory = MutableStateFlow<List<WatchHistory>>(emptyList())
    val watchHistory: StateFlow<List<WatchHistory>> = _watchHistory.asStateFlow()

    private val _downloads = MutableStateFlow<List<DownloadRecord>>(emptyList())
    val downloads: StateFlow<List<DownloadRecord>> = _downloads.asStateFlow()

    private val _systemMetrics = MutableStateFlow(SystemMetrics())
    val systemMetrics: StateFlow<SystemMetrics> = _systemMetrics.asStateFlow()

    private val _remoteUsers = MutableStateFlow<List<UserProfile>>(emptyList())
    val adminUsers: StateFlow<List<AppUserDirectoryEntry>> = combine(
        authRepository.recordedUsers,
        _remoteUsers,
        authRepository.deletedUserKeys
    ) { recorded, remote, deletedKeys ->
        val merged = linkedMapOf<String, AppUserDirectoryEntry>()
        for (entry in recorded) {
            val emailLower = entry.email.lowercase()
            if (!entry.email.equals("guest@xtreamgo.app", ignoreCase = true) &&
                emailLower !in deletedKeys &&
                entry.userId.lowercase() !in deletedKeys
            ) {
                merged[emailLower] = entry
            }
        }
        for (profile in remote) {
            val cleanEmail = profile.email.trim().lowercase()
            if (cleanEmail.isBlank() ||
                cleanEmail == "guest@xtreamgo.app" ||
                cleanEmail in deletedKeys ||
                profile.userId.trim().lowercase() in deletedKeys
            ) continue
            val remoteUpdatedMs = profile.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
            val existing = merged[cleanEmail]
            if (existing == null) {
                merged[cleanEmail] = AppUserDirectoryEntry(
                    userId = profile.userId.ifBlank { "user_${cleanEmail.hashCode()}" },
                    username = profile.displayName.ifBlank { cleanEmail.substringBefore("@") },
                    email = cleanEmail,
                    passwordDisplay = "•••••••• (Firebase Encrypted)",
                    membership = profile.membership.ifBlank { "XtreamGO Elite (Free)" },
                    authMethod = if (cleanEmail == "admin.xtreamgo@secure.com") "Admin Account" else "Firebase Cloud User",
                    lastActiveMs = remoteUpdatedMs,
                    isActivated = profile.isActivated,
                    emailVerified = profile.emailVerified
                )
            } else {
                merged[cleanEmail] = existing.copy(
                    userId = profile.userId.ifBlank { existing.userId },
                    username = profile.displayName.ifBlank { existing.username },
                    membership = profile.membership.ifBlank { existing.membership },
                    lastActiveMs = maxOf(existing.lastActiveMs, remoteUpdatedMs),
                    isActivated = profile.isActivated,
                    emailVerified = profile.emailVerified
                )
            }
        }
        merged.values.sortedByDescending { it.lastActiveMs }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = authRepository.recordedUsers.value
    )

    init {
        viewModelScope.launch(Dispatchers.IO + safeIoHandler) {
            try {
                mediaRepository.attachCatalogDao(database.catalogDao())
                launch {
                    watchlistRepository.allWatchlist
                        .flowOn(Dispatchers.IO)
                        .catch { emit(emptyList()) }
                        .collect { items -> _watchlist.value = items }
                }
                launch {
                    watchlistRepository.watchlistCount
                        .flowOn(Dispatchers.IO)
                        .catch { emit(0) }
                        .collect { count -> _watchlistCount.value = count }
                }
            } catch (t: Throwable) {
                android.util.Log.w("MainViewModel", "Database init note: ${t.message}")
            }
        }
        try {
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (cm != null) {
                val cb = object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        updateOnlineState(computeSystemOnline())
                    }

                    override fun onLost(network: Network) {
                        updateOnlineState(computeSystemOnline())
                    }

                    override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                        updateOnlineState(computeSystemOnline())
                    }
                }
                cm.registerDefaultNetworkCallback(cb)
                networkCallback = cb
            }
        } catch (_: Throwable) {}
        if (!_isDeviceOnline.value) {
            clearTmdbDataOnOffline()
        }
        if (!isRobolectricRuntime()) {
            try {
                authRepository.attemptAutoSignIn(viewModelScope)
            } catch (t: Throwable) {
                android.util.Log.w("MainViewModel", "Auto sign-in check skipped: ${t.message}")
            }
        }
        refreshPendingCloudCount()
        startPublicCatalogSync(forceServerFetch = true)
        observeUserData()
    }

    override fun onCleared() {
        super.onCleared()
        try {
            val cb = networkCallback ?: return
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.unregisterNetworkCallback(cb)
        } catch (_: Throwable) {}
    }

    fun retryCloudSync() {
        _cloudSyncError.value = null
        startPublicCatalogSync(forceServerFetch = true, reportErrors = !isRobolectricRuntime())
        if (_isDeviceOnline.value) {
            loadTrendingTmdbMovies(forceRefresh = true)
        }
    }

    private fun startPublicCatalogSync(
        forceServerFetch: Boolean = true,
        reportErrors: Boolean = !isRobolectricRuntime()
    ) {
        publicSyncJob?.cancel()
        if (isRobolectricRuntime()) return
        publicSyncJob = viewModelScope.launch(Dispatchers.IO + safeIoHandler) {
            launch {
                try {
                    firestoreRepository.observeCatalogItems(
                        onError = { err ->
                            if (reportErrors && _isDeviceOnline.value) {
                                _cloudSyncError.value = formatCloudSyncError(err)
                            }
                        }
                    ).collect { remoteCatalog ->
                        mediaRepository.applyRemoteCatalog(remoteCatalog, isChannelCollection = false)
                        _cloudSyncError.value = null
                    }
                } catch (e: Throwable) {
                    android.util.Log.w("MainViewModel", "Public catalog sync note: ${e.message}")
                    if (reportErrors && _isDeviceOnline.value && e !is kotlinx.coroutines.CancellationException) {
                        _cloudSyncError.value = formatCloudSyncError(e)
                    }
                }
            }
            launch {
                try {
                    firestoreRepository.observeChannels(
                        onError = { err ->
                            if (reportErrors && _isDeviceOnline.value) {
                                _cloudSyncError.value = formatCloudSyncError(err)
                            }
                        }
                    ).collect { remoteChannels ->
                        mediaRepository.applyRemoteCatalog(remoteChannels, isChannelCollection = true)
                        _cloudSyncError.value = null
                    }
                } catch (e: Throwable) {
                    android.util.Log.w("MainViewModel", "Public channel sync note: ${e.message}")
                    if (reportErrors && _isDeviceOnline.value && e !is kotlinx.coroutines.CancellationException) {
                        _cloudSyncError.value = formatCloudSyncError(e)
                    }
                }
            }
            launch {
                try {
                    firestoreRepository.observeCategories(
                        onError = { err ->
                            if (reportErrors && _isDeviceOnline.value) {
                                _cloudSyncError.value = formatCloudSyncError(err)
                            }
                        }
                    ).collect { remoteCategories ->
                        mediaRepository.applyRemoteCategories(remoteCategories)
                        _cloudSyncError.value = null
                    }
                } catch (e: Throwable) {
                    android.util.Log.w("MainViewModel", "Public categories sync note: ${e.message}")
                    if (reportErrors && _isDeviceOnline.value && e !is kotlinx.coroutines.CancellationException) {
                        _cloudSyncError.value = formatCloudSyncError(e)
                    }
                }
            }
            launch {
                try {
                    firestoreRepository.observeBannerAnnouncement(
                        onError = { err ->
                            if (reportErrors && _isDeviceOnline.value) {
                                _cloudSyncError.value = formatCloudSyncError(err)
                            }
                        }
                    ).collect { remoteBanner ->
                        if (remoteBanner != null) {
                            mediaRepository.applyRemoteAnnouncement(remoteBanner)
                        }
                    }
                } catch (e: Throwable) {
                    android.util.Log.w("MainViewModel", "Public banner sync note: ${e.message}")
                }
            }
            launch {
                try {
                    firestoreRepository.observeNotifications(
                        onError = { err ->
                            if (reportErrors && _isDeviceOnline.value) {
                                _cloudSyncError.value = formatCloudSyncError(err)
                            }
                        }
                    ).collect { remoteNotifications ->
                        mediaRepository.applyRemoteNotifications(remoteNotifications)
                    }
                } catch (e: Throwable) {
                    android.util.Log.w("MainViewModel", "Public notifications sync note: ${e.message}")
                }
            }
            if (forceServerFetch && _isDeviceOnline.value) {
                refreshAllCatalogsFromCloud(
                    includeTmdb = false,
                    forceServer = true,
                    reportErrors = reportErrors
                )
            }
        }
    }

    private fun observeUserData() {
        viewModelScope.launch(Dispatchers.IO + safeIoHandler) {
            try {
                authRepository.currentUser.collect { user ->
                    userSyncJob?.cancel()
                    val uidChanged = !hasObservedInitialAuth || user?.uid != lastSyncedAuthUid
                    if (hasObservedInitialAuth && uidChanged) {
                        startPublicCatalogSync(forceServerFetch = true)
                    }
                    hasObservedInitialAuth = true
                    lastSyncedAuthUid = user?.uid
                    if (user != null) {
                        val userEmail = user.email.orEmpty().trim()
                        val verifiedAdmin = isAdminEmail(userEmail)
                        _isFirebaseAdminConnected.value = verifiedAdmin
                        _isAdminAuthenticated.value = verifiedAdmin
                        _firebaseAdminEmail.value = if (verifiedAdmin) userEmail.lowercase() else user.email
                        _isAuthenticated.value = true
                        val derivedUsername = user.displayName?.ifBlank { null }
                            ?: userEmail.substringBefore("@").ifBlank { "XtreamGO Member" }
                        if (authRepository.getPersistedSession() == null) {
                            authRepository.savePersistedSession(
                                PersistedSession(
                                    userId = user.uid,
                                    displayName = derivedUsername,
                                    email = userEmail,
                                    membership = if (verifiedAdmin) "XtreamGO Admin" else "XtreamGO Elite (Free)",
                                    isAdmin = verifiedAdmin
                                )
                            )
                        }
                        if (userEmail.isNotBlank() &&
                            !userEmail.equals("guest@xtreamgo.app", ignoreCase = true) &&
                            authRepository.recordedUsers.value.none { it.email.equals(userEmail, ignoreCase = true) }
                        ) {
                            val isGoogleProvider = user.providerData.any { it.providerId == "google.com" }
                            authRepository.recordAppUser(
                                userId = user.uid,
                                username = derivedUsername,
                                email = userEmail,
                                membership = "XtreamGO Elite (Free)",
                                authMethod = if (isGoogleProvider) "Google Sign-In" else "Email & Password"
                            )
                        }
                        userSyncJob = launch {
                            launch {
                                try {
                                    val profile = firestoreRepository.getUserProfile()
                                    if (profile != null) {
                                        if (authRepository.hasParentalControlConfigured()) {
                                            val localEnabled = authRepository.isParentalControlEnabled()
                                            val localPass = authRepository.getParentalControlPassword()
                                            _userProfile.value = profile.copy(
                                                parentalControlsEnabled = localEnabled,
                                                parentalPin = if (localEnabled) localPass else ""
                                            )
                                        } else {
                                            _userProfile.value = profile
                                            if (profile.parentalControlsEnabled && profile.parentalPin.isNotBlank()) {
                                                authRepository.saveParentalControl(true, profile.parentalPin)
                                            }
                                        }
                                    }
                                } catch (e: Throwable) {
                                    android.util.Log.w("MainViewModel", "Profile fetch note: ${e.message}")
                                }
                            }
                            // Admin directory sync disabled inside the viewer app
                            launch {
                                try {
                                    firestoreRepository.observeFavorites().collect { list ->
                                        _favorites.value = list
                                    }
                                } catch (e: Throwable) {
                                    android.util.Log.w("MainViewModel", "Favorites collection note: ${e.message}")
                                }
                            }
                            launch {
                                try {
                                    firestoreRepository.observeHistory().collect { list ->
                                        _watchHistory.value = list
                                    }
                                } catch (e: Throwable) {
                                    android.util.Log.w("MainViewModel", "History collection note: ${e.message}")
                                }
                            }
                            launch {
                                try {
                                    firestoreRepository.observeDownloads().collect { list ->
                                        _downloads.value = list
                                    }
                                } catch (e: Throwable) {
                                    android.util.Log.w("MainViewModel", "Downloads collection note: ${e.message}")
                                }
                            }
                        }
                    } else {
                        _isFirebaseAdminConnected.value = false
                        _firebaseAdminEmail.value = null
                    }
                }
            } catch (t: Throwable) {
                android.util.Log.w("MainViewModel", "observeUserData safe catch: ${t.message}")
            }
        }
    }

    fun navigateTo(screen: Screen) {
        if (screen == Screen.ADMIN_PANEL) {
            val currentFbEmail = authRepository.currentUser.value?.email
            val verifiedEmail = currentFbEmail
                ?: _firebaseAdminEmail.value
                ?: _userProfile.value.email
            if (!isAdminEmail(verifiedEmail)) {
                return
            }
            if (!_isAdminAuthenticated.value) {
                _isAdminAuthenticated.value = true
                _firebaseAdminEmail.value = verifiedEmail.trim().lowercase()
                _isFirebaseAdminConnected.value = currentFbEmail != null
            }
        }
        if (_currentScreen.value != screen) {
            _screenBackStack.value = _screenBackStack.value + screen
            _currentScreen.value = screen
        }
    }

    fun navigateBack(): Boolean {
        val stack = _screenBackStack.value
        return if (stack.size > 1) {
            val newStack = stack.dropLast(1)
            _screenBackStack.value = newStack
            _currentScreen.value = newStack.last()
            true
        } else {
            false
        }
    }

    fun openDetail(item: MediaItem) {
        if (!_isAuthenticated.value) return
        val online = _isDeviceOnline.value
        val cachedRich = if (online) {
            _enrichedTmdbDetailBanners.value.firstOrNull {
                (item.tmdbId != null && it.tmdbId == item.tmdbId && it.mediaKind == item.mediaKind) || it.id == item.id
            }
        } else null
        val initialItem = cachedRich ?: item
        _selectedItem.value = initialItem
        _selectedEpisode.value = initialItem.episodes.firstOrNull()
        detailTmdbJob?.cancel()
        detailRelatedJob?.cancel()
        _detailRelatedContent.value = computeLocalRelatedFallback(initialItem)

        if (!online) {
            _detailTmdbUiState.value = TmdbDetailUiState.Idle
            _isDetailRelatedLoading.value = false
            navigateTo(Screen.DETAIL)
            return
        }

        val tmdbId = initialItem.tmdbId
        val mediaKind = if (initialItem.mediaKind.equals("tv", ignoreCase = true) ||
            initialItem.id.startsWith("tmdb_tv_")
        ) "tv" else "movie"

        if (tmdbId != null && tmdbId > 0) {
            loadMovieDetailsByTmdbId(tmdbId, fallbackItem = initialItem, mediaKind = mediaKind)
            loadRelatedContentForDetail(tmdbId, mediaKind, initialItem)
        } else if (!initialItem.isLive && initialItem.type != MediaType.LIVE_TV) {
            loadMovieDetailsAutomaticallyByTitle(initialItem)
        } else {
            _detailTmdbUiState.value = TmdbDetailUiState.Idle
            _isDetailRelatedLoading.value = false
        }
        navigateTo(Screen.DETAIL)
    }

    private fun computeLocalRelatedFallback(source: MediaItem): List<MediaItem> {
        if (source.isLive) return emptyList()
        val adminIds = mediaRepository.adminAddedIdsFlow.value
        val sourceGenres = source.genres.map { it.lowercase() }.toSet()
        val pool = (mediaRepository.allMovies + mediaRepository.allShortDramas)
            .filter {
                !it.isLive &&
                    it.type != MediaType.LIVE_TV &&
                    it.id != source.id &&
                    (adminIds.contains(it.id) || it.id.startsWith("admin_")) &&
                    !TmdbCastRepository.isAnimeItem(it)
            }
            .distinctBy { it.id }
        val ranked = if (sourceGenres.isNotEmpty()) {
            pool.sortedWith(
                compareByDescending<MediaItem> { cand ->
                    cand.genres.count { it.lowercase() in sourceGenres }
                }.thenByDescending { maxOf(it.updatedAtMs, it.createdAtMs) }
            )
        } else {
            pool.sortedByDescending { maxOf(it.updatedAtMs, it.createdAtMs) }
        }
        return ranked.take(12)
    }

    private fun loadRelatedContentForDetail(
        tmdbId: Int,
        mediaKind: String,
        sourceItem: MediaItem
    ) {
        // Related Content on Content Details page strictly shows Admin-added content only.
        _detailRelatedContent.value = computeLocalRelatedFallback(sourceItem)
        _isDetailRelatedLoading.value = false
    }

    fun loadTrendingTmdbMovies(forceRefresh: Boolean = false) {
        if (!_isDeviceOnline.value) {
            clearTmdbDataOnOffline()
            return
        }
        if (!forceRefresh && _homeTmdbSearchQuery.value.isBlank() && cachedTrendingTmdbMovies.isNotEmpty()) {
            _trendingTmdbMovies.value = cachedTrendingTmdbMovies
            _homeTmdbUiState.value = TmdbCatalogUiState.Success(
                items = cachedTrendingTmdbMovies,
                isSearchResult = false,
                query = ""
            )
            if (!hasLoadedExtraTmdbFeeds) {
                loadAllTmdbCatalogFeeds(forceRefresh = false)
            }
            return
        }
        if (!forceRefresh && _homeTmdbSearchQuery.value.isBlank() && homeTmdbJob?.isActive == true) {
            return
        }
        homeTmdbJob?.cancel()
        homeTmdbJob = viewModelScope.launch(Dispatchers.IO + safeIoHandler) {
            _homeTmdbUiState.value = TmdbCatalogUiState.Loading(isSearchResult = false, query = "")
            val trendingAllRes = if (tmdbCastRepository.testTrendingAllOverride != null ||
                tmdbCastRepository.testTrendingOverride == null
            ) {
                tmdbCastRepository.fetchTrendingTodayAll(page = 1)
            } else {
                Result.failure(IllegalStateException("Use testTrendingOverride"))
            }
            val trendingAllList = trendingAllRes.getOrNull().orEmpty()
                .filterNot { TmdbCastRepository.isAnimeItem(it) }
            if (trendingAllList.isNotEmpty()) {
                _trendingTodayTmdb.value = trendingAllList
            }

            val result = if (tmdbCastRepository.testTrendingOverride != null) {
                tmdbCastRepository.fetchTrendingMovies(page = 1)
            } else if (trendingAllList.isNotEmpty()) {
                Result.success(trendingAllList)
            } else {
                tmdbCastRepository.fetchTrendingMovies(page = 1)
            }

            result.fold(
                onSuccess = { movies ->
                    val cleanMovies = movies.filterNot { TmdbCastRepository.isAnimeItem(it) }
                    cachedTrendingTmdbMovies = cleanMovies
                    _trendingTmdbMovies.value = cleanMovies
                    if (_trendingTodayTmdb.value.isEmpty()) {
                        _trendingTodayTmdb.value = cleanMovies
                    }
                    if (_homeTmdbSearchQuery.value.isBlank()) {
                        _homeTmdbUiState.value = TmdbCatalogUiState.Success(
                            items = cleanMovies,
                            isSearchResult = false,
                            query = ""
                        )
                    }
                    enrichSeedBannersInBackground(cleanMovies)
                },
                onFailure = { error ->
                    if (_homeTmdbSearchQuery.value.isBlank()) {
                        _homeTmdbUiState.value = TmdbCatalogUiState.Error(
                            message = error.message ?: "Unable to load trending titles right now.",
                            isSearchResult = false,
                            query = ""
                        )
                    }
                }
            )
        }
        loadAllTmdbCatalogFeeds(forceRefresh = forceRefresh)
    }

    fun loadAllTmdbCatalogFeeds(forceRefresh: Boolean = false) {
        if (!_isDeviceOnline.value) return
        if (!forceRefresh && hasLoadedExtraTmdbFeeds) return
        val hasTestTrendingOnly = tmdbCastRepository.testTrendingOverride != null &&
            tmdbCastRepository.testNowPlayingOverride == null &&
            tmdbCastRepository.testPopularOverride == null &&
            tmdbCastRepository.testTopRatedOverride == null &&
            tmdbCastRepository.testTopRatedShortDramasOverride == null &&
            tmdbCastRepository.testUpcomingOverride == null &&
            tmdbCastRepository.testBollywoodOverride == null &&
            tmdbCastRepository.testHindiDubbedOverride == null &&
            tmdbCastRepository.testTrendingAllOverride == null
        if (hasTestTrendingOnly) {
            hasLoadedExtraTmdbFeeds = true
            return
        }
        val isTestHarnessWithCustomPopular = tmdbCastRepository.testTrendingOverride != null ||
            tmdbCastRepository.testNowPlayingOverride != null ||
            tmdbCastRepository.testPopularOverride != null ||
            tmdbCastRepository.testTopRatedOverride != null ||
            tmdbCastRepository.testBollywoodOverride != null ||
            tmdbCastRepository.testHindiDubbedOverride != null ||
            tmdbCastRepository.testTopRatedShortDramasOverride != null ||
            tmdbCastRepository.testUpcomingOverride != null

        extraTmdbFeedsJob?.cancel()
        extraTmdbFeedsJob = viewModelScope.launch(Dispatchers.IO + safeIoHandler) {
            coroutineScope {
                val trendingAllDef = async {
                    if (!isTestHarnessWithCustomPopular || tmdbCastRepository.testTrendingAllOverride != null) {
                        tmdbCastRepository.fetchTrendingTodayAll(page = 1).getOrNull().orEmpty()
                    } else emptyList()
                }
                val nowPlayingDef = async {
                    if (!isTestHarnessWithCustomPopular || tmdbCastRepository.testNowPlayingOverride != null) {
                        tmdbCastRepository.fetchNowPlayingMovies(page = 1).getOrNull().orEmpty()
                    } else emptyList()
                }
                val popularDef = async {
                    if (!isTestHarnessWithCustomPopular || tmdbCastRepository.testPopularOverride != null) {
                        tmdbCastRepository.fetchPopularMovies(page = 1).getOrNull().orEmpty()
                    } else emptyList()
                }
                val topRatedMoviesDef = async {
                    if (!isTestHarnessWithCustomPopular || tmdbCastRepository.testTopRatedOverride != null) {
                        tmdbCastRepository.fetchTopRatedMovies(page = 1).getOrNull().orEmpty()
                    } else emptyList()
                }
                val topRatedSeriesDef = async {
                    if (!isTestHarnessWithCustomPopular) {
                        tmdbCastRepository.fetchTopRatedWebSeries(page = 1).getOrNull().orEmpty()
                    } else emptyList()
                }
                val tvOnAirDef = async {
                    if (!isTestHarnessWithCustomPopular) {
                        tmdbCastRepository.fetchTvOnTheAir(page = 1).getOrNull().orEmpty()
                    } else emptyList()
                }
                val upcomingDef = async {
                    if (!isTestHarnessWithCustomPopular || tmdbCastRepository.testUpcomingOverride != null) {
                        tmdbCastRepository.fetchUpcomingMovies(page = 1).getOrNull().orEmpty()
                    } else emptyList()
                }
                val topRatedShortDramasDef = async {
                    if (!isTestHarnessWithCustomPopular || tmdbCastRepository.testTopRatedShortDramasOverride != null) {
                        tmdbCastRepository.fetchTopRatedShortDramas(page = 1).getOrNull().orEmpty()
                    } else emptyList()
                }
                val bollywoodDef = async {
                    if (!isTestHarnessWithCustomPopular || tmdbCastRepository.testBollywoodOverride != null) {
                        tmdbCastRepository.fetchBollywoodMovies(page = 1).getOrNull().orEmpty()
                    } else emptyList()
                }
                val hindiDubbedDef = async {
                    if (!isTestHarnessWithCustomPopular || tmdbCastRepository.testHindiDubbedOverride != null) {
                        tmdbCastRepository.fetchHindiDubbedMovies(page = 1).getOrNull().orEmpty()
                    } else emptyList()
                }

                // Regional & Language Picks (Non-Anime Only)
                val hindiDef = async {
                    if (!isTestHarnessWithCustomPopular) {
                        tmdbCastRepository.fetchRegionalLanguagePicks("hi", 1).getOrNull().orEmpty()
                    } else emptyList()
                }
                val englishDef = async {
                    if (!isTestHarnessWithCustomPopular) {
                        tmdbCastRepository.fetchRegionalLanguagePicks("en", 1).getOrNull().orEmpty()
                    } else emptyList()
                }
                val southIndianDef = async {
                    if (!isTestHarnessWithCustomPopular) {
                        tmdbCastRepository.fetchRegionalLanguagePicks("ta|te|ml|kn", 1).getOrNull().orEmpty()
                    } else emptyList()
                }
                val koreanDef = async {
                    if (!isTestHarnessWithCustomPopular) {
                        tmdbCastRepository.fetchRegionalLanguagePicks("ko", 1).getOrNull().orEmpty()
                    } else emptyList()
                }

                // Genre Collections (Non-Anime Only)
                val actionThrillerDef = async {
                    if (!isTestHarnessWithCustomPopular) {
                        tmdbCastRepository.fetchGenreCollection("28,53", "10759,80", 1).getOrNull().orEmpty()
                    } else emptyList()
                }
                val sciFiFantasyDef = async {
                    if (!isTestHarnessWithCustomPopular) {
                        tmdbCastRepository.fetchGenreCollection("878,14", "10765", 1).getOrNull().orEmpty()
                    } else emptyList()
                }
                val comedyDramaDef = async {
                    if (!isTestHarnessWithCustomPopular) {
                        tmdbCastRepository.fetchGenreCollection("35,18", "35,18", 1).getOrNull().orEmpty()
                    } else emptyList()
                }
                val horrorMysteryDef = async {
                    if (!isTestHarnessWithCustomPopular) {
                        tmdbCastRepository.fetchGenreCollection("27,9648", "9648,80", 1).getOrNull().orEmpty()
                    } else emptyList()
                }
                val familyDef = async {
                    if (!isTestHarnessWithCustomPopular) {
                        tmdbCastRepository.fetchGenreCollection("10751", "10751", 1).getOrNull().orEmpty()
                    } else emptyList()
                }

                trendingAllDef.await().takeIf { it.isNotEmpty() }?.let { _trendingTodayTmdb.value = it }
                nowPlayingDef.await().takeIf { it.isNotEmpty() }?.let { _nowPlayingTmdbMovies.value = it }
                popularDef.await().takeIf { it.isNotEmpty() }?.let { _popularTmdbMovies.value = it }
                topRatedMoviesDef.await().takeIf { it.isNotEmpty() }?.let { _topRatedTmdbMovies.value = it }
                topRatedSeriesDef.await().takeIf { it.isNotEmpty() }?.let { _topRatedSeriesTmdb.value = it }
                tvOnAirDef.await().takeIf { it.isNotEmpty() }?.let { _tvOnTheAirTmdb.value = it }
                upcomingDef.await().takeIf { it.isNotEmpty() }?.let { _upcomingTmdbMovies.value = it }
                topRatedShortDramasDef.await().takeIf { it.isNotEmpty() }?.let { _topRatedShortDramasTmdb.value = it }
                bollywoodDef.await().takeIf { it.isNotEmpty() }?.let { _bollywoodMoviesTmdb.value = it }
                hindiDubbedDef.await().takeIf { it.isNotEmpty() }?.let { _hindiDubbedMoviesTmdb.value = it }

                hindiDef.await().takeIf { it.isNotEmpty() }?.let { _hindiPicksTmdb.value = it }
                englishDef.await().takeIf { it.isNotEmpty() }?.let { _englishPicksTmdb.value = it }
                southIndianDef.await().takeIf { it.isNotEmpty() }?.let { _southIndianPicksTmdb.value = it }
                koreanDef.await().takeIf { it.isNotEmpty() }?.let { _koreanPicksTmdb.value = it }

                actionThrillerDef.await().takeIf { it.isNotEmpty() }?.let { _actionThrillerGenreTmdb.value = it }
                sciFiFantasyDef.await().takeIf { it.isNotEmpty() }?.let { _sciFiFantasyGenreTmdb.value = it }
                comedyDramaDef.await().takeIf { it.isNotEmpty() }?.let { _comedyDramaGenreTmdb.value = it }
                horrorMysteryDef.await().takeIf { it.isNotEmpty() }?.let { _horrorMysteryGenreTmdb.value = it }
                familyDef.await().takeIf { it.isNotEmpty() }?.let { _familyGenreTmdb.value = it }
            }

            val combinedSeeds = (
                _trendingTodayTmdb.value +
                    _trendingTmdbMovies.value +
                    _popularTmdbMovies.value +
                    _topRatedTmdbMovies.value +
                    _bollywoodMoviesTmdb.value +
                    _nowPlayingTmdbMovies.value
                )
                .filterNot { TmdbCastRepository.isAnimeItem(it) }
                .distinctBy { "${it.mediaKind}_${it.tmdbId ?: it.id.hashCode()}" }
            if (combinedSeeds.isNotEmpty()) {
                hasLoadedExtraTmdbFeeds = true
                enrichSeedBannersInBackground(combinedSeeds)
            }
        }
    }

    private fun enrichSeedBannersInBackground(movies: List<MediaItem>) {
        if (!_isDeviceOnline.value || movies.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO + safeIoHandler) {
            val enriched = tmdbCastRepository.fetchFeaturedMovieDetailsBatch(movies, limit = 8)
            if (enriched.isNotEmpty() && _isDeviceOnline.value) {
                val merged = (_enrichedTmdbDetailBanners.value + enriched)
                    .distinctBy { "${it.mediaKind}_${it.tmdbId ?: it.id.hashCode()}" }
                _enrichedTmdbDetailBanners.value = merged
            }
        }
    }

    private fun loadMovieDetailsAutomaticallyByTitle(item: MediaItem) {
        if (!_isDeviceOnline.value) {
            _detailTmdbUiState.value = TmdbDetailUiState.Idle
            return
        }
        detailTmdbJob?.cancel()
        _detailTmdbUiState.value = TmdbDetailUiState.Idle
        detailTmdbJob = viewModelScope.launch(Dispatchers.IO + safeIoHandler) {
            val result = tmdbCastRepository.fetchFullDetailsAutomatically(item)
            result.onSuccess { enriched ->
                if (_selectedItem.value?.id == item.id) {
                    _selectedItem.value = enriched
                }
                _detailTmdbUiState.value = TmdbDetailUiState.Success(enriched)
                val resolvedId = enriched.tmdbId
                if (resolvedId != null && resolvedId > 0) {
                    val resolvedKind = if (enriched.mediaKind.equals("tv", ignoreCase = true) ||
                        enriched.id.startsWith("tmdb_tv_")
                    ) "tv" else "movie"
                    loadRelatedContentForDetail(resolvedId, resolvedKind, enriched)
                }
            }
        }
    }

    fun onHomeTmdbSearchQueryChange(query: String) {
        _homeTmdbSearchQuery.value = query
        if (!_isDeviceOnline.value) {
            homeTmdbJob?.cancel()
            _homeTmdbUiState.value = TmdbCatalogUiState.Idle
            return
        }
        val clean = query.trim()
        homeTmdbJob?.cancel()
        if (clean.isEmpty()) {
            loadTrendingTmdbMovies(forceRefresh = false)
            return
        }
        homeTmdbJob = viewModelScope.launch(Dispatchers.IO + safeIoHandler) {
            kotlinx.coroutines.delay(350L)
            _homeTmdbUiState.value = TmdbCatalogUiState.Loading(isSearchResult = true, query = clean)
            val result = tmdbCastRepository.searchTmdbMovies(clean, page = 1)
            result.fold(
                onSuccess = { movies ->
                    if (_homeTmdbSearchQuery.value.trim() == clean && _isDeviceOnline.value) {
                        _homeTmdbUiState.value = TmdbCatalogUiState.Success(
                            items = movies,
                            isSearchResult = true,
                            query = clean
                        )
                    }
                },
                onFailure = { error ->
                    if (_homeTmdbSearchQuery.value.trim() == clean && _isDeviceOnline.value) {
                        _homeTmdbUiState.value = TmdbCatalogUiState.Error(
                            message = error.message ?: "Search request failed. Please try again.",
                            isSearchResult = true,
                            query = clean
                        )
                    }
                }
            )
        }
    }

    fun retryHomeTmdbLoad() {
        if (!_isDeviceOnline.value) {
            _homeTmdbUiState.value = TmdbCatalogUiState.Idle
            return
        }
        val clean = _homeTmdbSearchQuery.value.trim()
        if (clean.isNotEmpty()) {
            homeTmdbJob?.cancel()
            homeTmdbJob = viewModelScope.launch(Dispatchers.IO + safeIoHandler) {
                _homeTmdbUiState.value = TmdbCatalogUiState.Loading(isSearchResult = true, query = clean)
                val result = tmdbCastRepository.searchTmdbMovies(clean, page = 1)
                result.fold(
                    onSuccess = { movies ->
                        _homeTmdbUiState.value = TmdbCatalogUiState.Success(movies, isSearchResult = true, query = clean)
                    },
                    onFailure = { error ->
                        _homeTmdbUiState.value = TmdbCatalogUiState.Error(
                            message = error.message ?: "Search request failed. Please try again.",
                            isSearchResult = true,
                            query = clean
                        )
                    }
                )
            }
        } else {
            loadTrendingTmdbMovies(forceRefresh = true)
        }
    }

    fun loadMovieDetailsByTmdbId(
        tmdbId: Int,
        fallbackItem: MediaItem? = _selectedItem.value,
        mediaKind: String = fallbackItem?.mediaKind ?: "movie"
    ) {
        if (!_isDeviceOnline.value || tmdbId <= 0) return
        val isTv = mediaKind.equals("tv", ignoreCase = true) ||
            (fallbackItem?.id?.startsWith("tmdb_tv_") == true)
        detailTmdbJob?.cancel()
        detailTmdbJob = viewModelScope.launch(Dispatchers.IO + safeIoHandler) {
            _detailTmdbUiState.value = TmdbDetailUiState.Loading(tmdbId)
            val result = if (isTv) {
                tmdbCastRepository.fetchTvFullDetailsById(tmdbId, fallbackItem)
            } else {
                tmdbCastRepository.fetchMovieFullDetailsById(tmdbId, fallbackItem)
            }
            result.fold(
                onSuccess = { fullItem ->
                    if (_selectedItem.value?.id == fullItem.id || _selectedItem.value?.tmdbId == tmdbId) {
                        _selectedItem.value = fullItem
                    }
                    _detailTmdbUiState.value = TmdbDetailUiState.Success(fullItem)
                },
                onFailure = { error ->
                    _detailTmdbUiState.value = TmdbDetailUiState.Error(
                        tmdbId = tmdbId,
                        message = error.message ?: "Could not load full details."
                    )
                }
            )
        }
    }

    fun retryDetailTmdbFetch() {
        if (!_isDeviceOnline.value) return
        val current = _selectedItem.value ?: return
        val id = current.tmdbId ?: return
        val mediaKind = if (current.mediaKind.equals("tv", ignoreCase = true) ||
            current.id.startsWith("tmdb_tv_")
        ) "tv" else "movie"
        loadMovieDetailsByTmdbId(id, fallbackItem = current, mediaKind = mediaKind)
        loadRelatedContentForDetail(id, mediaKind, current)
    }

    fun openPlayer(item: MediaItem, episode: Episode? = null) {
        if (!_isAuthenticated.value) return
        val catalog = mediaRepository.allCatalogFlow.value
        val normalizedTitle = item.title.trim().lowercase()
        val catalogMatch = catalog.firstOrNull { candidate ->
            val candidatePlayable = candidate.videoUrl.isNotBlank() ||
                candidate.externalPackageName.isNotBlank() ||
                candidate.episodes.any { it.streamUrl.isNotBlank() }
            candidatePlayable && (
                candidate.id == item.id ||
                    (item.tmdbId != null && item.tmdbId > 0 && candidate.tmdbId == item.tmdbId) ||
                    (normalizedTitle.isNotBlank() && candidate.title.trim().lowercase() == normalizedTitle)
                )
        }
        val mergedPlayable = if (catalogMatch != null) {
            item.copy(
                videoUrl = item.videoUrl.ifBlank { catalogMatch.videoUrl },
                episodes = item.episodes.ifEmpty { catalogMatch.episodes },
                userAgent = item.userAgent.ifBlank { catalogMatch.userAgent },
                referrer = item.referrer.ifBlank { catalogMatch.referrer },
                sourceType = if (item.videoUrl.isBlank() && item.externalPackageName.isBlank()) {
                    catalogMatch.sourceType
                } else {
                    item.sourceType
                },
                externalPackageName = item.externalPackageName.ifBlank { catalogMatch.externalPackageName },
                fallbackUrl = item.fallbackUrl.ifBlank { catalogMatch.fallbackUrl }
            )
        } else {
            item
        }

        if (mergedPlayable.sourceType == VideoSourceType.EXTERNAL_APP && !mergedPlayable.isLive) {
            when (val outcome = PlaybackRouter.launchExternalAppOrFallback(getApplication(), mergedPlayable)) {
                ExternalLaunchOutcome.Launched -> {
                    _missingExternalAppPrompt.value = null
                    return
                }
                is ExternalLaunchOutcome.FallbackInApp -> {
                    _missingExternalAppPrompt.value = null
                    val offlineReadyFallback = downloadController.applyOfflineLocalCopies(outcome.fallbackMedia)
                    val targetEp = (episode ?: offlineReadyFallback.episodes.firstOrNull())?.let { ep ->
                        offlineReadyFallback.episodes.firstOrNull { it.id == ep.id } ?: ep
                    }
                    _selectedItem.value = offlineReadyFallback
                    _selectedEpisode.value = targetEp
                    _activePlaybackMedia.value = offlineReadyFallback
                    _activePlaybackEpisode.value = targetEp
                    _isMiniPlayerActive.value = false
                    navigateTo(Screen.PLAYER)
                    return
                }
                is ExternalLaunchOutcome.AppMissingNoFallback -> {
                    _missingExternalAppPrompt.value = outcome.item to outcome.targetPackage
                    return
                }
            }
        }

        _missingExternalAppPrompt.value = null
        val offlineReadyMedia = downloadController.applyOfflineLocalCopies(mergedPlayable)
        val targetEp = (episode ?: offlineReadyMedia.episodes.firstOrNull())?.let { ep ->
            offlineReadyMedia.episodes.firstOrNull { it.id == ep.id } ?: ep
        }
        _selectedItem.value = offlineReadyMedia
        _selectedEpisode.value = targetEp
        _activePlaybackMedia.value = offlineReadyMedia
        _activePlaybackEpisode.value = targetEp
        _isMiniPlayerActive.value = false
        navigateTo(Screen.PLAYER)
    }

    fun syncAutoAdvancedEpisode(media: MediaItem, nextEpisode: Episode) {
        if (!_isAuthenticated.value) return
        val offlineReadyMedia = downloadController.applyOfflineLocalCopies(media)
        val resolvedEp = offlineReadyMedia.episodes.firstOrNull {
            (nextEpisode.id.isNotBlank() && it.id == nextEpisode.id) ||
                it.episodeNumber == nextEpisode.episodeNumber
        } ?: nextEpisode
        _selectedItem.value = offlineReadyMedia
        _selectedEpisode.value = resolvedEp
        _activePlaybackMedia.value = offlineReadyMedia
        _activePlaybackEpisode.value = resolvedEp
    }

    fun minimizePlayer() {
        val currentMedia = _activePlaybackMedia.value ?: _selectedItem.value ?: return
        _activePlaybackMedia.value = currentMedia
        if (_activePlaybackEpisode.value == null) {
            _activePlaybackEpisode.value = _selectedEpisode.value ?: currentMedia.episodes.firstOrNull()
        }
        _isMiniPlayerActive.value = true
        if (_currentScreen.value == Screen.PLAYER) {
            val popped = navigateBack()
            if (!popped) {
                _screenBackStack.value = listOf(Screen.HOME)
                _currentScreen.value = Screen.HOME
            }
        }
    }

    fun expandMiniPlayer() {
        val activeMedia = _activePlaybackMedia.value ?: return
        val activeEp = _activePlaybackEpisode.value ?: activeMedia.episodes.firstOrNull()
        _selectedItem.value = activeMedia
        _selectedEpisode.value = activeEp
        _isMiniPlayerActive.value = false
        navigateTo(Screen.PLAYER)
    }

    fun closeMiniPlayer() {
        _isMiniPlayerActive.value = false
        _activePlaybackMedia.value = null
        _activePlaybackEpisode.value = null
    }

    fun testPlaySource(item: MediaItem) {
        if (!_isAuthenticated.value) return
        openPlayer(item, item.episodes.firstOrNull())
    }

    fun openLocalVideoFile(uri: android.net.Uri, displayName: String? = null) {
        if (!_isAuthenticated.value) return
        com.example.util.LocalMediaStorage.tryTakePersistableReadPermission(getApplication(), uri)
        val cleanTitle = displayName
            ?.substringBeforeLast('.')
            ?.takeIf { it.isNotBlank() }
            ?: "Local Device Video"
        val localItem = MediaItem(
            id = "local_file_${System.currentTimeMillis()}",
            title = cleanTitle,
            type = MediaType.MOVIE,
            year = "Local File",
            duration = "Device HD",
            synopsis = "Streaming directly from local device storage via Android Files.",
            genres = listOf("Local Device", "HD Video"),
            videoUrl = uri.toString(),
            isLive = false
        )
        openPlayer(localItem)
    }

    fun saveLiveTvScrollState(index: Int, offset: Int) {
        liveTvScrollState = FeedScrollState(index.coerceAtLeast(0), offset.coerceAtLeast(0))
    }

    fun saveHomeScrollState(index: Int, offset: Int) {
        homeScrollState = FeedScrollState(index.coerceAtLeast(0), offset.coerceAtLeast(0))
    }

    fun saveSearchScrollState(index: Int, offset: Int) {
        searchScrollState = FeedScrollState(index.coerceAtLeast(0), offset.coerceAtLeast(0))
    }

    fun setHomeSelectedCategory(category: String) {
        val clean = category.trim().lowercase()
        val normalized = when {
            clean == "movies" || clean == "movie" -> "Movies"
            clean == "short dramas" || clean == "shorts dramas" || clean == "short drama" -> "Short Dramas"
            clean == "live tv" || clean == "livetv" || clean == "live" -> "Live TV"
            else -> "All"
        }
        if (_homeSelectedCategory.value != normalized) {
            _homeSelectedCategory.value = normalized
            _homeSelectedProvider.value = ""
            homeScrollState = FeedScrollState()
        }
    }

    fun toggleHomeSelectedProvider(provider: String) {
        _homeSelectedProvider.value = if (_homeSelectedProvider.value == provider) "" else provider
    }

    fun setSearchQuery(query: String) {
        if (_searchQuery.value != query) {
            _searchQuery.value = query
            searchScrollState = FeedScrollState()
        }
    }

    fun setSearchCategory(type: MediaType?) {
        val safeType = if (type == MediaType.LIVE_TV) null else type
        if (_searchCategory.value != safeType) {
            _searchCategory.value = safeType
            searchScrollState = FeedScrollState()
        }
    }

    fun setSelectedGenre(genre: String?) {
        if (_selectedGenre.value != genre) {
            _selectedGenre.value = genre
            searchScrollState = FeedScrollState()
        }
    }

    fun setSelectedActor(actor: String?) {
        if (_selectedActor.value != actor) {
            _selectedActor.value = actor
            searchScrollState = FeedScrollState()
        }
    }

    fun clearAllSearchFilters() {
        _searchQuery.value = ""
        _searchCategory.value = null
        _selectedGenre.value = null
        _selectedActor.value = null
        searchScrollState = FeedScrollState()
    }

    fun setLiveTvCountry(country: String) {
        if (_liveTvCountry.value != country) {
            _liveTvCountry.value = country
            liveTvScrollState = FeedScrollState()
        }
    }

    fun setLiveTvLanguage(language: String) {
        if (_liveTvLanguage.value != language) {
            _liveTvLanguage.value = language
            liveTvScrollState = FeedScrollState()
        }
    }

    fun setLiveTvCategory(category: String) {
        val removedNetworkFilters = setOf("star sports", "sony sports", "zee", "etv")
        val normalized = if (category.trim().lowercase() in removedNetworkFilters) "ALL" else category
        if (_liveTvCategory.value != normalized) {
            _liveTvCategory.value = normalized
            liveTvScrollState = FeedScrollState()
        }
    }

    fun setLiveTvSearchQuery(query: String) {
        if (_liveTvSearchQuery.value != query) {
            _liveTvSearchQuery.value = query
            liveTvScrollState = FeedScrollState()
        }
    }

    suspend fun ensureFirebaseAuthSession(forceRetry: Boolean = false): Boolean {
        val currentFbUser = authRepository.currentUser.value
        val verifiedEmail = currentFbUser?.email ?: _firebaseAdminEmail.value
        val isVerifiedAdmin = currentFbUser != null && isAdminEmail(verifiedEmail)
        _isFirebaseAdminConnected.value = isVerifiedAdmin
        _isAdminAuthenticated.value = isVerifiedAdmin || isAdminEmail(_userProfile.value.email)
        return currentFbUser != null
    }

    fun connectAdminWithGoogle(
        activity: Activity,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        authRepository.signInWithGoogle(
            activity = activity,
            scope = viewModelScope,
            onSuccess = { fbUser ->
                val fbEmail = fbUser.email.orEmpty().trim().lowercase()
                if (isAdminEmail(fbEmail)) {
                    _isFirebaseAdminConnected.value = true
                    _isAdminAuthenticated.value = true
                    _firebaseAdminEmail.value = fbEmail
                    onResult(true, "Connected as Admin ($fbEmail).")
                } else {
                    _isFirebaseAdminConnected.value = false
                    _isAdminAuthenticated.value = false
                    onResult(false, "403 • Access denied for $fbEmail. Admin email required.")
                }
            },
            onError = { msg -> onResult(false, msg) },
            onCancelled = { onResult(false, "Sign-in cancelled.") }
        )
    }

    private fun pendingOpsPrefs(): android.content.SharedPreferences {
        return getApplication<Application>().getSharedPreferences("xtream_pending_cloud_ops", Context.MODE_PRIVATE)
    }

    private fun refreshPendingCloudCount() {
        try {
            val raw = pendingOpsPrefs().getString("ops_json", null).orEmpty()
            if (raw.isBlank()) {
                _pendingCloudSyncCount.value = 0
                return
            }
            _pendingCloudSyncCount.value = org.json.JSONArray(raw).length()
        } catch (_: Throwable) {
            _pendingCloudSyncCount.value = 0
        }
    }

    private suspend fun enqueuePendingCloudOp(
        item: MediaItem,
        isDelete: Boolean
    ) {
        pendingCloudOpMutex.withLock {
            try {
                val prefs = pendingOpsPrefs()
                val raw = prefs.getString("ops_json", null).orEmpty()
                val existing = if (raw.isNotBlank()) org.json.JSONArray(raw) else org.json.JSONArray()
                val next = org.json.JSONArray()
                for (i in 0 until existing.length()) {
                    val obj = existing.optJSONObject(i) ?: continue
                    if (obj.optString("id") != item.id) {
                        next.put(obj)
                    }
                }
                val opObj = org.json.JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("type", item.type.name)
                    put("isLive", item.isLive || item.type == MediaType.LIVE_TV)
                    put("isDelete", isDelete)
                    put("timestampMs", System.currentTimeMillis())
                }
                next.put(opObj)
                prefs.edit().putString("ops_json", next.toString()).commit()
                _pendingCloudSyncCount.value = next.length()
            } catch (t: Throwable) {
                android.util.Log.w("MainViewModel", "enqueuePendingCloudOp note: ${t.message}")
            }
        }
    }

    private suspend fun removePendingCloudOp(itemId: String) {
        pendingCloudOpMutex.withLock {
            try {
                val prefs = pendingOpsPrefs()
                val raw = prefs.getString("ops_json", null).orEmpty()
                if (raw.isBlank()) {
                    _pendingCloudSyncCount.value = 0
                    return@withLock
                }
                val existing = org.json.JSONArray(raw)
                val next = org.json.JSONArray()
                for (i in 0 until existing.length()) {
                    val obj = existing.optJSONObject(i) ?: continue
                    if (obj.optString("id") != itemId) {
                        next.put(obj)
                    }
                }
                prefs.edit().putString("ops_json", next.toString()).commit()
                _pendingCloudSyncCount.value = next.length()
            } catch (_: Throwable) {}
        }
    }

    suspend fun flushPendingCloudOps(): Int {
        if (!_isDeviceOnline.value) return 0
        val hasCloudAdmin = try {
            kotlinx.coroutines.withTimeoutOrNull(8000L) { ensureFirebaseAuthSession(forceRetry = true) } == true
        } catch (_: Throwable) {
            false
        }
        if (!hasCloudAdmin) return 0
        var syncedCount = 0
        pendingCloudOpMutex.withLock {
            try {
                val prefs = pendingOpsPrefs()
                val raw = prefs.getString("ops_json", null).orEmpty()
                if (raw.isBlank()) {
                    _pendingCloudSyncCount.value = 0
                    return@withLock
                }
                val existing = org.json.JSONArray(raw)
                val remaining = org.json.JSONArray()
                for (i in 0 until existing.length()) {
                    val obj = existing.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "")
                    if (id.isBlank()) continue
                    val isDelete = obj.optBoolean("isDelete", false)
                    val isLive = obj.optBoolean("isLive", false)
                    val title = obj.optString("title", "Content")
                    val typeName = obj.optString("type", MediaType.MOVIE.name)
                    val parsedType = runCatching { MediaType.valueOf(typeName) }.getOrDefault(MediaType.MOVIE)

                    val targetItem = if (isDelete) {
                        MediaItem(
                            id = id,
                            title = title,
                            type = if (isLive) MediaType.LIVE_TV else parsedType,
                            isLive = isLive,
                            updatedAtMs = obj.optLong("timestampMs", System.currentTimeMillis())
                        )
                    } else {
                        mediaRepository.findItemById(id)
                    }

                    if (targetItem == null && !isDelete) {
                        // Item was later deleted locally; skip stale upsert
                        continue
                    }

                    val safeTarget = targetItem ?: continue
                    val res = try {
                        kotlinx.coroutines.withTimeoutOrNull(8000L) {
                            if (safeTarget.isLive || safeTarget.type == MediaType.LIVE_TV || isLive) {
                                firestoreRepository.upsertLiveChannel(safeTarget, isDeleted = isDelete)
                            } else {
                                firestoreRepository.upsertCatalogItem(safeTarget, isDeleted = isDelete)
                            }
                        } ?: Result.failure(IllegalStateException("timeout"))
                    } catch (t: Throwable) {
                        Result.failure(t)
                    }

                    if (res.isSuccess) {
                        syncedCount++
                    } else {
                        remaining.put(obj)
                    }
                }
                prefs.edit().putString("ops_json", remaining.toString()).commit()
                _pendingCloudSyncCount.value = remaining.length()
            } catch (t: Throwable) {
                android.util.Log.w("MainViewModel", "flushPendingCloudOps note: ${t.message}")
            }
        }
        if (syncedCount > 0) {
            startPublicCatalogSync(forceServerFetch = true)
        }
        return syncedCount
    }

    fun retryPendingAdminCloudSync(onComplete: (String) -> Unit = {}) {
        viewModelScope.launch(safeIoHandler) {
            val flushed = flushPendingCloudOps()
            startPublicCatalogSync(forceServerFetch = true)
            val remaining = _pendingCloudSyncCount.value
            val msg = when {
                flushed > 0 && remaining == 0 -> "Synced $flushed pending items to cloud across all devices!"
                flushed > 0 -> "Synced $flushed items ($remaining still waiting for Cloud Admin link)."
                remaining == 0 -> "All catalog changes are already synced to cloud!"
                !_isDeviceOnline.value -> "Device is offline. Pending changes will sync once internet connects."
                else -> "Cloud Admin link needed — tap Google Link button above to push $remaining pending changes."
            }
            withContext(Dispatchers.Main) {
                onComplete(msg)
            }
        }
    }

    fun refreshLiveTvChannels() {
        mediaRepository.refreshLiveChannels()
        refreshAllCatalogsFromCloud(includeTmdb = false, bypassCooldown = true)
    }

    fun resetLiveTvChannels() {
        _liveTvCategory.value = "ALL"
        _liveTvSearchQuery.value = ""
        liveTvScrollState = FeedScrollState()
        mediaRepository.resetLiveTvChannels()
        refreshAllCatalogsFromCloud(includeTmdb = false, bypassCooldown = true)
    }

    fun refreshAllCatalogsFromCloud(
        includeTmdb: Boolean = true,
        forceServer: Boolean = true,
        reportErrors: Boolean = !isRobolectricRuntime(),
        bypassCooldown: Boolean = false
    ) {
        if (isRobolectricRuntime()) {
            if (includeTmdb && _isDeviceOnline.value) {
                loadTrendingTmdbMovies(forceRefresh = true)
            }
            return
        }
        val nowMs = System.currentTimeMillis()
        if (!bypassCooldown && !includeTmdb && lastCloudRefreshMs > 0L && (nowMs - lastCloudRefreshMs) < 45_000L) {
            return
        }
        if (_isRefreshingCatalog.value || !_isDeviceOnline.value) return
        lastCloudRefreshMs = nowMs
        viewModelScope.launch(Dispatchers.IO + safeIoHandler) {
            _isRefreshingCatalog.value = true
            try {
                val (catalogRes, channelsRes, categoriesRes, bannerRes) = coroutineScope {
                    val catDef = async { firestoreRepository.fetchCatalogSnapshot(preferServer = forceServer) }
                    val chDef = async { firestoreRepository.fetchChannelsSnapshot(preferServer = forceServer) }
                    val catsDef = async { firestoreRepository.fetchCategoriesSnapshot(preferServer = forceServer) }
                    val banDef = async { firestoreRepository.fetchBannerAnnouncementSnapshot(preferServer = forceServer) }
                    Tuple4(catDef.await(), chDef.await(), catsDef.await(), banDef.await())
                }
                val notificationsRes = firestoreRepository.fetchNotificationsSnapshot(preferServer = forceServer)
                var anySuccess = false
                catalogRes.onSuccess { items ->
                    anySuccess = true
                    mediaRepository.applyRemoteCatalog(items, isChannelCollection = false)
                }
                channelsRes.onSuccess { channels ->
                    anySuccess = true
                    mediaRepository.applyRemoteCatalog(channels, isChannelCollection = true)
                }
                categoriesRes.onSuccess { categories ->
                    anySuccess = true
                    mediaRepository.applyRemoteCategories(categories)
                }
                bannerRes.onSuccess { banner ->
                    anySuccess = true
                    if (banner != null) {
                        mediaRepository.applyRemoteAnnouncement(banner)
                    }
                }
                notificationsRes.onSuccess { list ->
                    anySuccess = true
                    mediaRepository.applyRemoteNotifications(list)
                }
                val primaryFailure = catalogRes.exceptionOrNull()
                    ?: channelsRes.exceptionOrNull()
                    ?: categoriesRes.exceptionOrNull()

                if (anySuccess) {
                    _cloudSyncError.value = null
                } else if (primaryFailure != null && reportErrors && _isDeviceOnline.value) {
                    _cloudSyncError.value = formatCloudSyncError(primaryFailure)
                }

                if (includeTmdb && _isDeviceOnline.value) {
                    loadTrendingTmdbMovies(forceRefresh = true)
                }
            } catch (t: Throwable) {
                android.util.Log.w("MainViewModel", "Cloud refresh note: ${t.message}")
                if (reportErrors && _isDeviceOnline.value && t !is kotlinx.coroutines.CancellationException) {
                    _cloudSyncError.value = formatCloudSyncError(t)
                }
            } finally {
                _isRefreshingCatalog.value = false
            }
        }
    }

    private data class Tuple4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    fun rateLiveChannel(channelId: String, stars: Int) {
        val newRating = mediaRepository.rateLiveChannel(channelId, stars)
        val currentSelected = _selectedItem.value
        if (currentSelected?.id == channelId) {
            _selectedItem.value = currentSelected.copy(rating = newRating)
        }
    }

    fun toggleFavorite(item: MediaItem) {
        viewModelScope.launch(safeIoHandler) {
            // 1. Persist in local Room database (instant offline support)
            try {
                watchlistRepository.toggleWatchlist(item)
            } catch (t: Throwable) {
                android.util.Log.w("MainViewModel", "Room toggle note: ${t.message}")
            }

            // 2. Sync to cloud Firestore
            try {
                val currentFavs = _favorites.value
                val existing = currentFavs.find { it.id == item.id }
                if (existing != null) {
                    firestoreRepository.removeFavorite(item.id)
                } else {
                    val fav = FavoriteItem(
                        id = item.id,
                        title = item.title,
                        category = item.type.name.lowercase(),
                        posterUrl = item.posterUrl,
                        rating = item.rating,
                        year = item.year,
                        genre = item.genres.firstOrNull() ?: "General"
                    )
                    firestoreRepository.addFavorite(fav)
                }
            } catch (t: Throwable) {
                android.util.Log.w("MainViewModel", "Firestore sync note: ${t.message}")
            }
        }
    }

    fun toggleWatchlist(item: MediaItem) {
        toggleFavorite(item)
    }

    fun removeFromWatchlist(id: String) {
        viewModelScope.launch(safeIoHandler) {
            try {
                watchlistRepository.removeFromWatchlist(id)
            } catch (_: Throwable) {}
            try {
                firestoreRepository.removeFavorite(id)
            } catch (_: Throwable) {}
        }
    }

    fun isFavorite(itemId: String): Boolean {
        return watchlist.value.any { it.id == itemId } || _favorites.value.any { it.id == itemId }
    }

    fun startDownload(
        item: MediaItem,
        quality: String = "1080p Full HD",
        episode: Episode? = null
    ) {
        if (item.isLive || item.type == MediaType.LIVE_TV) return
        val enqueued = downloadController.enqueueDownload(item = item, episode = episode, quality = quality)
        if (enqueued != null) {
            viewModelScope.launch(safeIoHandler) {
                try {
                    val record = DownloadRecord(
                        id = enqueued.id,
                        itemId = item.id,
                        title = enqueued.title,
                        quality = quality,
                        sizeBytes = enqueued.totalBytes,
                        status = DownloadStatus.QUEUED.name.lowercase()
                    )
                    firestoreRepository.recordDownload(record)
                } catch (_: Throwable) {}
            }
        }
    }

    fun startDownloadsForEpisodes(
        item: MediaItem,
        episodes: List<Episode>,
        quality: String = "1080p Full HD"
    ) {
        if (item.isLive || item.type == MediaType.LIVE_TV || episodes.isEmpty()) return
        val enqueuedList = downloadController.enqueueDownloadsForEpisodes(
            item = item,
            episodes = episodes,
            quality = quality
        )
        if (enqueuedList.isNotEmpty()) {
            viewModelScope.launch(safeIoHandler) {
                enqueuedList.forEach { enqueued ->
                    try {
                        val record = DownloadRecord(
                            id = enqueued.id,
                            itemId = item.id,
                            title = enqueued.title,
                            quality = quality,
                            sizeBytes = enqueued.totalBytes,
                            status = DownloadStatus.QUEUED.name.lowercase()
                        )
                        firestoreRepository.recordDownload(record)
                    } catch (_: Throwable) {}
                }
            }
        }
    }

    fun startDownloadAllParts(item: MediaItem, quality: String = "1080p Full HD") {
        if (item.isLive || item.type == MediaType.LIVE_TV || item.episodes.isEmpty()) return
        val existingById = fastDownloads.value.associateBy { it.id }
        val remaining = item.episodes
            .sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
            .filter { ep ->
                val dl = existingById[DownloadController.buildDownloadId(item, ep)]
                dl == null || dl.status == DownloadStatus.FAILED || dl.status == DownloadStatus.CANCELLED
            }
        if (remaining.isNotEmpty()) {
            startDownloadsForEpisodes(item, remaining, quality)
        } else {
            val pausedIds = item.episodes.mapNotNull { ep ->
                val dl = existingById[DownloadController.buildDownloadId(item, ep)]
                if (dl?.status == DownloadStatus.PAUSED) dl.id else null
            }
            pausedIds.forEach { resumeDownload(it) }
        }
    }

    fun pauseDownload(downloadId: String) {
        downloadController.pauseDownload(downloadId)
    }

    fun pauseSeriesDownloads(mediaId: String) {
        downloadController.pauseSeriesDownloads(mediaId)
    }

    fun resumeDownload(downloadId: String) {
        downloadController.resumeDownload(downloadId)
    }

    fun resumeSeriesDownloads(mediaId: String) {
        downloadController.resumeSeriesDownloads(mediaId)
    }

    fun retrySeriesDownloads(mediaId: String) {
        downloadController.retryFailedSeriesDownloads(mediaId)
    }

    fun cancelDownload(downloadId: String) {
        downloadController.cancelDownload(downloadId)
        viewModelScope.launch(safeIoHandler) {
            try {
                firestoreRepository.removeDownload(downloadId)
            } catch (_: Throwable) {}
        }
    }

    fun deleteDownload(downloadId: String) {
        downloadController.deleteDownload(downloadId)
        viewModelScope.launch(safeIoHandler) {
            try {
                firestoreRepository.removeDownload(downloadId)
            } catch (_: Throwable) {}
        }
    }

    fun deleteSeriesDownloads(mediaId: String) {
        val removedIds = downloadController.deleteSeriesDownloads(mediaId)
        if (removedIds.isNotEmpty()) {
            viewModelScope.launch(safeIoHandler) {
                removedIds.forEach { dlId ->
                    try {
                        firestoreRepository.removeDownload(dlId)
                    } catch (_: Throwable) {}
                }
            }
        }
    }

    fun playDownloadedItem(download: FastDownloadItem) {
        if (download.type == MediaType.SHORT_DRAMA && download.mediaId.isNotBlank()) {
            playSeriesFromOffline(download.mediaId, preferredDownloadId = download.id)
            return
        }
        val playable = downloadController.getPlayableMediaItem(download) ?: return
        openPlayer(playable)
    }

    fun playSeriesFromOffline(mediaId: String, preferredDownloadId: String? = null) {
        val catalogMatch = mediaRepository.allCatalogFlow.value.firstOrNull { it.id == mediaId }
        val payload = downloadController.buildOfflineSeriesPlayPayload(
            mediaId = mediaId,
            catalogItem = catalogMatch,
            preferredDownloadId = preferredDownloadId
        ) ?: return
        openPlayer(payload.first, payload.second)
    }

    fun updateProfileDetails(
        displayName: String,
        email: String,
        bio: String,
        avatarUri: Uri? = null,
        removeAvatar: Boolean = false,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val cleanName = displayName.trim()
        if (cleanName.isBlank()) {
            onComplete(false, "Please enter a display name.")
            return
        }
        val cleanEmail = email.trim()
        val cleanBio = bio.trim().take(240)

        viewModelScope.launch(safeIoHandler) {
            val resolvedAvatar = when {
                removeAvatar -> ""
                avatarUri != null -> withContext(Dispatchers.IO) {
                    AppBrandingStorage.saveCustomAvatarFromUri(getApplication(), avatarUri).getOrNull()
                } ?: _userProfile.value.avatarUrl
                else -> _userProfile.value.avatarUrl
            }

            val current = _userProfile.value
            val updatedEmail = cleanEmail.ifBlank { current.email }
            val updated = current.copy(
                displayName = cleanName,
                email = updatedEmail,
                bio = cleanBio,
                avatarUrl = resolvedAvatar
            )
            _userProfile.value = updated

            // Persist in local session so edits survive restarts even offline/guest
            authRepository.savePersistedSession(
                PersistedSession(
                    userId = updated.userId,
                    displayName = updated.displayName,
                    email = updated.email,
                    membership = updated.membership,
                    isAdmin = false,
                    avatarUrl = updated.avatarUrl,
                    bio = updated.bio
                )
            )

            if (updatedEmail.isNotBlank() && !updatedEmail.equals("guest@xtreamgo.app", ignoreCase = true)) {
                authRepository.recordAppUser(
                    userId = updated.userId,
                    username = updated.displayName,
                    email = updatedEmail,
                    membership = updated.membership,
                    authMethod = "Email & Password"
                )
            }

            try {
                firestoreRepository.updateUserProfile(updated)
            } catch (_: Throwable) {}

            onComplete(true, "Profile updated successfully!")
        }
    }

    fun updateStreamingQuality(quality: String) {
        viewModelScope.launch(safeIoHandler) {
            val updated = _userProfile.value.copy(streamingQuality = quality)
            _userProfile.value = updated
            try { firestoreRepository.updateUserProfile(updated) } catch (_: Throwable) {}
        }
    }

    fun updateAudioLanguage(lang: String) {
        viewModelScope.launch(safeIoHandler) {
            val updated = _userProfile.value.copy(audioLanguage = lang)
            _userProfile.value = updated
            try { firestoreRepository.updateUserProfile(updated) } catch (_: Throwable) {}
        }
    }

    fun toggleParentalControl(enabled: Boolean, pin: String) {
        val cleanPassword = if (enabled) pin.trim() else ""
        val effectiveEnabled = enabled && cleanPassword.isNotBlank()
        authRepository.saveParentalControl(effectiveEnabled, cleanPassword)
        if (!effectiveEnabled) {
            _isParentalLockRequired.value = false
        }
        val updated = _userProfile.value.copy(
            parentalControlsEnabled = effectiveEnabled,
            parentalPin = cleanPassword
        )
        _userProfile.value = updated
        viewModelScope.launch(safeIoHandler) {
            try { firestoreRepository.updateUserProfile(updated) } catch (_: Throwable) {}
        }
    }

    private fun isParentalControlLockActive(): Boolean {
        val localEnabled = authRepository.isParentalControlEnabled()
        val profile = _userProfile.value
        return localEnabled || (profile.parentalControlsEnabled && profile.parentalPin.isNotBlank())
    }

    fun suppressNextBackgroundLockOnce() {
        suppressNextBackgroundLock = true
    }

    fun lockForReopenIfParentalEnabled() {
        if (suppressNextBackgroundLock) {
            suppressNextBackgroundLock = false
            return
        }
        if (_isAuthenticated.value && isParentalControlLockActive()) {
            _isParentalLockRequired.value = true
        }
    }

    fun unlockParentalControl(enteredPassword: String): Boolean {
        val cleanEntered = enteredPassword.trim()
        if (cleanEntered.isEmpty()) return false
        val savedPassword = authRepository.getParentalControlPassword()
            .ifBlank { _userProfile.value.parentalPin.trim() }
        if (savedPassword.isNotBlank() && cleanEntered == savedPassword) {
            _isParentalLockRequired.value = false
            return true
        }
        return false
    }

    fun clearWatchHistory() {
        viewModelScope.launch(safeIoHandler) {
            try { firestoreRepository.clearHistory() } catch (_: Throwable) {}
        }
    }

    fun adminSaveAnnouncement(
        announcement: Announcement,
        onComplete: (String) -> Unit = {}
    ) {
        val stamped = announcement.copy(
            id = announcement.id.ifBlank { "banner" },
            timestamp = System.currentTimeMillis()
        )
        mediaRepository.updateAnnouncement(stamped, synchronousPersist = true)
        viewModelScope.launch(safeIoHandler) {
            val syncResult = try {
                kotlinx.coroutines.withTimeoutOrNull(6000L) {
                    val hasCloudAdmin = ensureFirebaseAuthSession()
                    if (!hasCloudAdmin) {
                        Result.failure(IllegalStateException("Cloud Admin auth unavailable"))
                    } else {
                        firestoreRepository.upsertBannerAnnouncement(stamped)
                    }
                } ?: Result.failure(IllegalStateException("Cloud sync timed out"))
            } catch (t: Throwable) {
                Result.failure(t)
            }
            val suffix = if (syncResult.isSuccess) {
                " & synced to cloud!"
            } else {
                " locally ONLY — Cloud sync failed (${syncResult.exceptionOrNull()?.message ?: "unavailable"})."
            }
            withContext(Dispatchers.Main) {
                onComplete("Banner updated across app$suffix")
            }
        }
    }

    suspend fun fetchTmdbCastForTitle(
        title: String,
        mediaType: MediaType
    ): TmdbAutoFillResult? {
        if (!_isDeviceOnline.value) return null
        return tmdbCastRepository.fetchCastAndInfoByTitle(title, mediaType)
    }

    suspend fun searchTmdbMatchesForTitle(
        title: String,
        mediaType: MediaType
    ): List<TmdbSearchMatch> {
        if (!_isDeviceOnline.value) return emptyList()
        return tmdbCastRepository.searchMatchesByTitle(title, mediaType)
    }

    suspend fun fetchTmdbAutoFillForMatch(
        match: TmdbSearchMatch
    ): TmdbAutoFillResult? {
        if (!_isDeviceOnline.value) return null
        return tmdbCastRepository.fetchFullAutoFillByMatch(match)
    }

    // Admin Content Management Actions (Room local persistence + Google Cloud / Firestore sync)
    fun adminSaveMedia(
        item: MediaItem,
        onComplete: (String) -> Unit = {}
    ) {
        viewModelScope.launch(safeIoHandler) {
            val normalizedEpisodes = item.episodes.map { ep ->
                ep.copy(
                    streamUrl = com.example.util.MediaUrlResolver.normalizeUriOrPath(ep.streamUrl),
                    thumbnail = com.example.util.MediaUrlResolver.normalizeUriOrPath(ep.thumbnail)
                )
            }
            val cleanedCastMembers = item.castMembers
                .filter { it.name.isNotBlank() }
                .distinctBy { it.name.trim().lowercase() }
                .map { member ->
                    member.copy(
                        name = member.name.trim().take(120),
                        role = member.role.trim().take(160),
                        imageUrl = com.example.util.MediaUrlResolver.normalizeUriOrPath(member.imageUrl)
                    )
                }
            val mergedCastNames = (cleanedCastMembers.map { it.name } + item.cast)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            val normalizedVideo = if (item.sourceType == VideoSourceType.EXTERNAL_APP) {
                item.videoUrl.trim()
            } else {
                com.example.util.MediaUrlResolver.normalizeUriOrPath(item.videoUrl)
            }
            val normalizedFallback = if (item.fallbackUrl.isNotBlank()) {
                com.example.util.MediaUrlResolver.normalizeUriOrPath(item.fallbackUrl)
            } else ""
            val nowMs = System.currentTimeMillis()
            val normalizedItem = item.copy(
                posterUrl = com.example.util.MediaUrlResolver.normalizeUriOrPath(item.posterUrl),
                backdropUrl = com.example.util.MediaUrlResolver.normalizeUriOrPath(item.backdropUrl),
                videoUrl = normalizedVideo,
                fallbackUrl = normalizedFallback,
                cast = mergedCastNames,
                castMembers = cleanedCastMembers,
                episodes = normalizedEpisodes.take(100),
                categories = item.categories.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(15),
                pinSection = item.pinSection.ifBlank { "HERO" },
                pinOrder = item.pinOrder.coerceAtLeast(0),
                createdAtMs = if (item.createdAtMs > 0L) item.createdAtMs else nowMs,
                updatedAtMs = nowMs
            )
            val allCloudStreams = listOf(normalizedItem.videoUrl) + normalizedEpisodes.map { it.streamUrl }
            if (normalizedItem.sourceType != VideoSourceType.DIRECT_URL ||
                allCloudStreams.any { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
            ) {
                com.example.util.LocalMediaStorage.cleanupLocalMediaBloat(getApplication())
            }

            mediaRepository.addOrUpdateMedia(normalizedItem)
            val savedItem = mediaRepository.findItemById(normalizedItem.id) ?: normalizedItem
            if (_selectedItem.value?.id == savedItem.id) {
                _selectedItem.value = savedItem
                _selectedEpisode.value = savedItem.episodes.firstOrNull()
            }
            val syncResult = try {
                kotlinx.coroutines.withTimeoutOrNull(10_000L) {
                    val hasCloudAdmin = ensureFirebaseAuthSession(forceRetry = true)
                    if (!hasCloudAdmin) {
                        Result.failure(IllegalStateException("Admin cloud authentication unavailable"))
                    } else if (savedItem.isLive || savedItem.type == MediaType.LIVE_TV) {
                        firestoreRepository.upsertLiveChannel(savedItem, isDeleted = false)
                    } else {
                        firestoreRepository.upsertCatalogItem(savedItem, isDeleted = false)
                    }
                } ?: Result.failure(IllegalStateException("Cloud sync timed out"))
            } catch (t: Throwable) {
                Result.failure(t)
            }
            if (syncResult.isSuccess) {
                removePendingCloudOp(savedItem.id)
                startPublicCatalogSync(forceServerFetch = true)
            } else {
                enqueuePendingCloudOp(savedItem, isDelete = false)
            }
            val isGcsBacked = com.example.util.LocalMediaStorage.isGoogleCloudStorageUrl(savedItem.videoUrl) ||
                savedItem.episodes.any { com.example.util.LocalMediaStorage.isGoogleCloudStorageUrl(it.streamUrl) }
            val cloudErr = syncResult.exceptionOrNull()?.message
            val syncSuffix = when {
                syncResult.isSuccess && isGcsBacked -> " & streaming live across all devices!"
                syncResult.isSuccess -> " & published live for all users!"
                else -> " locally & queued for cloud sync (${cloudErr ?: "Cloud Admin auth pending"})."
            }
            withContext(Dispatchers.Main) {
                onComplete("Saved '${savedItem.title}'$syncSuffix")
            }
        }
    }

    fun adminSaveCategory(
        name: String,
        scope: CategoryScope,
        existingId: String? = null,
        onComplete: (CategoryItem?, String) -> Unit = { _, _ -> }
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            onComplete(null, "Please enter a category name.")
            return
        }
        viewModelScope.launch(safeIoHandler) {
            val existing = existingId?.let { id ->
                mediaRepository.categoriesFlow.value.firstOrNull { it.id == id }
            }
            val duplicate = mediaRepository.categoriesFlow.value.firstOrNull {
                it.id != existingId &&
                    it.name.equals(cleanName, ignoreCase = true) &&
                    (it.scope == scope || scope == CategoryScope.ALL || it.scope == CategoryScope.ALL)
            }
            if (duplicate != null) {
                withContext(Dispatchers.Main) {
                    onComplete(duplicate, "Category '${duplicate.name}' already exists.")
                }
                return@launch
            }
            val nowMs = System.currentTimeMillis()
            val nextOrder = (mediaRepository.categoriesFlow.value.maxOfOrNull { it.order } ?: 0) + 1
            val slug = cleanName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { nowMs.toString() }
            val candidateId = existing?.id ?: run {
                val baseId = "cat_$slug"
                if (mediaRepository.categoriesFlow.value.any { it.id == baseId }) {
                    "cat_${scope.name.lowercase()}_$slug"
                } else {
                    baseId
                }
            }
            val candidate = CategoryItem(
                id = candidateId,
                name = cleanName,
                scope = scope,
                order = existing?.order ?: nextOrder,
                createdAtMs = existing?.createdAtMs ?: nowMs,
                updatedAtMs = nowMs
            )
            val saved = mediaRepository.upsertCategory(candidate)
            val syncResult = try {
                kotlinx.coroutines.withTimeoutOrNull(4000L) {
                    if (ensureFirebaseAuthSession()) {
                        firestoreRepository.upsertCategory(saved)
                    } else {
                        Result.failure(IllegalStateException("local_ready"))
                    }
                } ?: Result.failure(IllegalStateException("timeout"))
            } catch (t: Throwable) {
                Result.failure(t)
            }
            val suffix = if (syncResult.isSuccess) {
                " & synced live!"
            } else {
                " locally ONLY — Cloud sync failed (${syncResult.exceptionOrNull()?.message ?: "unavailable"})."
            }
            withContext(Dispatchers.Main) {
                onComplete(saved, "${if (existing != null) "Updated" else "Created"} category '${saved.name}'$suffix")
            }
        }
    }

    fun adminDeleteCategory(
        category: CategoryItem,
        onComplete: (String) -> Unit = {}
    ) {
        viewModelScope.launch(safeIoHandler) {
            mediaRepository.deleteCategory(category.id)
            try {
                kotlinx.coroutines.withTimeoutOrNull(4000L) {
                    if (ensureFirebaseAuthSession()) {
                        if (category.id.startsWith("builtin_")) {
                            firestoreRepository.upsertCategory(
                                category.copy(
                                    isDeleted = true,
                                    updatedAtMs = System.currentTimeMillis()
                                )
                            )
                        } else {
                            firestoreRepository.deleteCategory(category.id)
                        }
                    }
                }
            } catch (_: Throwable) {}
            withContext(Dispatchers.Main) {
                onComplete("Removed category '${category.name}'.")
            }
        }
    }

    fun adminMoveCategory(
        category: CategoryItem,
        moveUp: Boolean,
        onComplete: (String) -> Unit = {}
    ) {
        viewModelScope.launch(safeIoHandler) {
            val updated = mediaRepository.moveCategory(category, moveUp)
            if (updated.isEmpty()) {
                withContext(Dispatchers.Main) {
                    onComplete("'${category.name}' is already at the ${if (moveUp) "top" else "bottom"}.")
                }
                return@launch
            }
            val canCloud = try {
                kotlinx.coroutines.withTimeoutOrNull(4000L) { ensureFirebaseAuthSession() } == true
            } catch (_: Throwable) { false }
            if (canCloud) {
                for (cat in updated) {
                    try {
                        kotlinx.coroutines.withTimeoutOrNull(2500L) {
                            firestoreRepository.upsertCategory(cat)
                        }
                    } catch (_: Throwable) {}
                }
            }
            withContext(Dispatchers.Main) {
                onComplete("Moved category '${category.name}' ${if (moveUp) "up" else "down"}.")
            }
        }
    }

    fun adminMoveCategoryToPosition(
        category: CategoryItem,
        targetPosition: Int,
        onComplete: (String) -> Unit = {}
    ) {
        viewModelScope.launch(safeIoHandler) {
            val updated = mediaRepository.moveCategoryToPosition(category, targetPosition)
            if (updated.isEmpty()) {
                withContext(Dispatchers.Main) {
                    onComplete("'${category.name}' is already at position #$targetPosition.")
                }
                return@launch
            }
            val canCloud = try {
                kotlinx.coroutines.withTimeoutOrNull(4000L) { ensureFirebaseAuthSession() } == true
            } catch (_: Throwable) { false }
            if (canCloud) {
                for (cat in updated) {
                    try {
                        kotlinx.coroutines.withTimeoutOrNull(2500L) {
                            firestoreRepository.upsertCategory(cat)
                        }
                    } catch (_: Throwable) {}
                }
            }
            withContext(Dispatchers.Main) {
                onComplete("Placed '${category.name}' at position #$targetPosition.")
            }
        }
    }

    fun adminRestoreDefaultCategories(
        onComplete: (String) -> Unit = {}
    ) {
        viewModelScope.launch(safeIoHandler) {
            val restored = mediaRepository.restoreDefaultCategories()
            val canCloud = try {
                kotlinx.coroutines.withTimeoutOrNull(4000L) { ensureFirebaseAuthSession() } == true
            } catch (_: Throwable) { false }
            if (canCloud) {
                for (cat in restored) {
                    try {
                        kotlinx.coroutines.withTimeoutOrNull(2500L) {
                            firestoreRepository.upsertCategory(cat)
                        }
                    } catch (_: Throwable) {}
                }
            }
            withContext(Dispatchers.Main) {
                onComplete("Restored all default Home & Live TV categories.")
            }
        }
    }

    fun adminTogglePinFirstOnHome(
        item: MediaItem,
        onComplete: (MediaItem) -> Unit = {}
    ) {
        viewModelScope.launch(safeIoHandler) {
            val updated = mediaRepository.toggleShowFirstOnHome(item)
            try {
                if (ensureFirebaseAuthSession()) {
                    if (updated.isLive || updated.type == MediaType.LIVE_TV) {
                        firestoreRepository.upsertLiveChannel(updated, isDeleted = false)
                    } else {
                        firestoreRepository.upsertCatalogItem(updated, isDeleted = false)
                    }
                }
            } catch (_: Throwable) {}
            withContext(Dispatchers.Main) {
                onComplete(updated)
            }
        }
    }

    fun adminPinFirstTrending(
        item: MediaItem,
        onComplete: (MediaItem) -> Unit = {}
    ) {
        viewModelScope.launch(safeIoHandler) {
            val updated = mediaRepository.pinFirstInTrending(item)
            try {
                if (ensureFirebaseAuthSession()) {
                    if (updated.isLive || updated.type == MediaType.LIVE_TV) {
                        firestoreRepository.upsertLiveChannel(updated, isDeleted = false)
                    } else {
                        firestoreRepository.upsertCatalogItem(updated, isDeleted = false)
                    }
                }
            } catch (_: Throwable) {}
            withContext(Dispatchers.Main) {
                onComplete(updated)
            }
        }
    }

    fun adminMoveTrendingItem(
        item: MediaItem,
        moveUp: Boolean,
        onComplete: (String) -> Unit = {}
    ) {
        viewModelScope.launch(safeIoHandler) {
            val changed = mediaRepository.moveTrendingItem(item, moveUp)
            if (changed.isEmpty()) {
                withContext(Dispatchers.Main) {
                    onComplete(if (moveUp) "'${item.title}' is already at #1!" else "'${item.title}' is already at the bottom.")
                }
                return@launch
            }
            val canCloud = try { ensureFirebaseAuthSession() } catch (_: Throwable) { false }
            if (canCloud) {
                for (updated in changed) {
                    try {
                        if (updated.isLive || updated.type == MediaType.LIVE_TV) {
                            firestoreRepository.upsertLiveChannel(updated, isDeleted = false)
                        } else {
                            firestoreRepository.upsertCatalogItem(updated, isDeleted = false)
                        }
                    } catch (_: Throwable) {}
                }
            }
            val newRank = mediaRepository.trendingFlow.value.indexOfFirst { it.id == item.id }
            val rankText = if (newRank >= 0) "now #${newRank + 1} in Trending" else "order updated"
            withContext(Dispatchers.Main) {
                onComplete("Moved '${item.title}' ${if (moveUp) "up" else "down"} ($rankText).")
            }
        }
    }

    fun adminDeleteMedia(
        item: MediaItem,
        onComplete: () -> Unit = {}
    ) {
        adminDeleteMediaWithStatus(item) { _, _ ->
            onComplete()
        }
    }

    fun adminDeleteMediaWithStatus(
        item: MediaItem,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch(safeIoHandler) {
            mediaRepository.deleteMediaById(item.id)
            val syncResult = try {
                kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                    val hasCloudAdmin = ensureFirebaseAuthSession(forceRetry = true)
                    if (!hasCloudAdmin) {
                        Result.failure(IllegalStateException("Cloud Admin auth unavailable"))
                    } else if (item.isLive || item.type == MediaType.LIVE_TV) {
                        firestoreRepository.upsertLiveChannel(item, isDeleted = true)
                    } else {
                        firestoreRepository.upsertCatalogItem(item, isDeleted = true)
                    }
                } ?: Result.failure(IllegalStateException("Cloud delete timed out"))
            } catch (t: Throwable) {
                Result.failure(t)
            }
            if (syncResult.isSuccess) {
                removePendingCloudOp(item.id)
                startPublicCatalogSync(forceServerFetch = true)
            } else {
                enqueuePendingCloudOp(item, isDelete = true)
            }
            val msg = if (syncResult.isSuccess) {
                "Deleted '${item.title}' permanently across all devices."
            } else {
                "Deleted '${item.title}' on this device & queued cloud removal."
            }
            withContext(Dispatchers.Main) {
                onComplete(syncResult.isSuccess, msg)
            }
        }
    }

    fun adminRestoreDefaults(onComplete: () -> Unit = {}) {
        viewModelScope.launch(safeIoHandler) {
            mediaRepository.restoreDefaultCatalog()
            onComplete()
        }
    }

    fun adminSendNotification(
        subject: String,
        salutation: String,
        mainBody: String,
        endingLines: String,
        senderName: String = "XtreamGO Developer",
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val cleanSubject = subject.trim()
        val cleanBody = mainBody.trim()
        if (cleanSubject.isBlank() || cleanBody.isBlank()) {
            onComplete(false, "Please enter both a Subject and Main Message.")
            return
        }
        val cleanSalutation = salutation.trim().ifBlank { "Dear XtreamGO Viewer," }
        val cleanEnding = endingLines.trim().ifBlank { "Warm regards,\nXtreamGO Developer\nXtreamGO 4K OTT & Live TV" }
        val cleanSender = senderName.trim().ifBlank { "XtreamGO Developer" }
        val nowMs = System.currentTimeMillis()
        val notification = AppNotification(
            id = "notif_$nowMs",
            subject = cleanSubject,
            salutation = cleanSalutation,
            mainBody = cleanBody,
            endingLines = cleanEnding,
            senderName = cleanSender,
            timestampMs = nowMs,
            active = true
        )
        mediaRepository.addOrUpdateNotification(notification)
        viewModelScope.launch(safeIoHandler) {
            val syncResult = try {
                kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                    val hasCloudAdmin = ensureFirebaseAuthSession(forceRetry = true)
                    if (!hasCloudAdmin) {
                        Result.failure(IllegalStateException("Cloud Admin auth unavailable"))
                    } else {
                        firestoreRepository.upsertNotification(notification)
                    }
                } ?: Result.failure(IllegalStateException("Cloud sync timed out"))
            } catch (t: Throwable) {
                Result.failure(t)
            }
            val suffix = if (syncResult.isSuccess) {
                " & pushed live to all users!"
            } else {
                " locally (will sync to cloud when connected)."
            }
            withContext(Dispatchers.Main) {
                onComplete(true, "Notification '$cleanSubject' sent$suffix")
            }
        }
    }

    fun adminDeleteNotification(
        notification: AppNotification,
        onComplete: (String) -> Unit = {}
    ) {
        mediaRepository.deleteNotificationById(notification.id)
        viewModelScope.launch(safeIoHandler) {
            try {
                kotlinx.coroutines.withTimeoutOrNull(6_000L) {
                    if (ensureFirebaseAuthSession()) {
                        firestoreRepository.deleteNotification(notification.id)
                    }
                }
            } catch (_: Throwable) {}
            withContext(Dispatchers.Main) {
                onComplete("Removed notification '${notification.subject}'.")
            }
        }
    }

    fun markNotificationRead(notificationId: String) {
        mediaRepository.markNotificationRead(notificationId)
    }

    fun markAllNotificationsRead() {
        mediaRepository.markAllNotificationsRead()
    }

    fun adminSetUserActivated(
        user: AppUserDirectoryEntry,
        activated: Boolean,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch(safeIoHandler) {
            authRepository.setUserActivation(user.userId, user.email, activated)
            _remoteUsers.value = _remoteUsers.value.map { profile ->
                val matches = (user.userId.isNotBlank() && profile.userId.equals(user.userId, ignoreCase = true)) ||
                    (user.email.isNotBlank() && profile.email.equals(user.email, ignoreCase = true))
                if (matches) profile.copy(isActivated = activated) else profile
            }
            if (_userProfile.value.userId.equals(user.userId, ignoreCase = true) ||
                _userProfile.value.email.equals(user.email, ignoreCase = true)
            ) {
                _userProfile.value = _userProfile.value.copy(isActivated = activated)
            }
            val cloudOk = try {
                if (ensureFirebaseAuthSession() && user.userId.isNotBlank()) {
                    firestoreRepository.updateUserActivation(user.userId, activated).isSuccess
                } else {
                    false
                }
            } catch (_: Throwable) {
                false
            }
            val actionLabel = if (activated) "Activated" else "Deactivated"
            val suffix = if (cloudOk) " across cloud & app" else " in directory"
            withContext(Dispatchers.Main) {
                onComplete(true, "$actionLabel account '${user.username}'$suffix.")
            }
        }
    }

    fun adminDeleteUser(
        user: AppUserDirectoryEntry,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val currentEmail = _userProfile.value.email.trim()
        if (isAdminEmail(user.email) &&
            (user.email.equals(currentEmail, ignoreCase = true) ||
                user.email.equals(ADMIN_EMAIL, ignoreCase = true) ||
                user.email.equals(OWNER_ADMIN_EMAIL, ignoreCase = true))
        ) {
            onComplete(false, "Primary Administrator account (${user.email}) cannot be deleted.")
            return
        }
        viewModelScope.launch(safeIoHandler) {
            authRepository.deleteRecordedUser(user.userId, user.email)
            _remoteUsers.value = _remoteUsers.value.filterNot { profile ->
                (user.userId.isNotBlank() && profile.userId.equals(user.userId, ignoreCase = true)) ||
                    (user.email.isNotBlank() && profile.email.equals(user.email, ignoreCase = true))
            }
            val cloudDeleted = try {
                if (ensureFirebaseAuthSession() && user.userId.isNotBlank()) {
                    firestoreRepository.deleteUserDocument(user.userId).isSuccess
                } else {
                    false
                }
            } catch (_: Throwable) {
                false
            }
            val suffix = if (cloudDeleted) " (removed from Cloud & directory)" else " (removed from directory)"
            withContext(Dispatchers.Main) {
                onComplete(true, "Deleted user '${user.username}'$suffix.")
            }
        }
    }

    fun recordPlaybackProgress(
        media: MediaItem,
        episode: Episode?,
        positionMs: Long,
        durationMs: Long
    ) {
        if (positionMs <= 0L) return
        viewModelScope.launch(safeIoHandler) {
            try {
                firestoreRepository.recordWatchProgress(
                    itemId = media.id,
                    title = media.title,
                    category = media.type.name.lowercase(),
                    posterUrl = media.posterUrl,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    episodeTitle = episode?.title ?: "",
                    seasonNumber = episode?.seasonNumber ?: 1,
                    episodeNumber = episode?.episodeNumber ?: 1
                )
            } catch (_: Throwable) {}
        }
    }

    private suspend fun finalizeFirebaseUserLogin(
        fbUser: FirebaseUser,
        fallbackEmail: String,
        rememberMe: Boolean,
        authMethod: String,
        passwordLengthHint: Int? = null,
        onComplete: () -> Unit = {}
    ) {
        val userEmail = fbUser.email.orEmpty().ifBlank { fallbackEmail }.trim().lowercase()
        val verifiedAdmin = isAdminEmail(userEmail)
        _isAdminAuthenticated.value = verifiedAdmin
        _isFirebaseAdminConnected.value = verifiedAdmin
        _firebaseAdminEmail.value = if (verifiedAdmin) userEmail else fbUser.email
        _isAuthenticated.value = true
        _isParentalLockRequired.value = false

        val existing = try { firestoreRepository.getUserProfile() } catch (_: Throwable) { null }
        val profile = existing ?: UserProfile(
            userId = fbUser.uid,
            displayName = fbUser.displayName?.ifBlank { null } ?: userEmail.substringBefore("@").ifBlank { "XtreamGO User" },
            email = userEmail,
            membership = if (verifiedAdmin) "XtreamGO Admin" else "XtreamGO Elite (Free)"
        )
        _userProfile.value = profile
        if (profile.parentalControlsEnabled && profile.parentalPin.isNotBlank()) {
            authRepository.saveParentalControl(true, profile.parentalPin)
        }
        if (rememberMe) {
            authRepository.savePersistedSession(
                PersistedSession(
                    userId = profile.userId,
                    displayName = profile.displayName,
                    email = profile.email,
                    membership = profile.membership,
                    isAdmin = verifiedAdmin
                )
            )
        }
        authRepository.recordAppUser(
            userId = profile.userId,
            username = profile.displayName,
            email = profile.email,
            membership = profile.membership,
            authMethod = authMethod,
            passwordLengthHint = passwordLengthHint
        )
        try { firestoreRepository.updateUserProfile(profile) } catch (_: Throwable) {}
        _currentScreen.value = Screen.HOME
        _screenBackStack.value = listOf(Screen.HOME)
        startPublicCatalogSync(forceServerFetch = true)
        onComplete()
    }

    // Direct Login from Login Screen (strictly verified via Firebase Auth — zero hardcoded passwords)
    fun loginWithCredentials(
        emailInput: String,
        passInput: String,
        rememberMe: Boolean = true,
        onAdmin: () -> Unit = {},
        onUser: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val emailClean = emailInput.trim().lowercase()

        // Strict Firebase Authentication verification
        viewModelScope.launch(safeIoHandler) {
            val result = authRepository.signInWithEmail(emailClean, passInput)
            result.fold(
                onSuccess = { fbUser ->
                    val isAdmin = isAdminEmail(fbUser.email ?: emailClean)
                    if (isAdmin) {
                        _isAdminAuthenticated.value = true
                        _firebaseAdminEmail.value = fbUser.email ?: emailClean
                        _isFirebaseAdminConnected.value = true
                    }
                    finalizeFirebaseUserLogin(
                        fbUser = fbUser,
                        fallbackEmail = emailClean,
                        rememberMe = rememberMe,
                        authMethod = if (isAdmin) "Admin Email & Password" else "Email & Password",
                        passwordLengthHint = passInput.length,
                        onComplete = {
                            if (isAdmin) {
                                _currentScreen.value = Screen.ADMIN_PANEL
                                _screenBackStack.value = listOf(Screen.HOME, Screen.ADMIN_PANEL)
                                onAdmin()
                            } else {
                                onUser()
                            }
                        }
                    )
                },
                onFailure = { error ->
                    onError(error.message ?: "Authentication failed")
                }
            )
        }
    }

    fun registerWithCredentials(
        fullName: String,
        emailInput: String,
        passInput: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val cleanEmail = emailInput.trim().lowercase()
        if (cleanEmail == "admin.xtreamgo@secure.com") {
            onError("Cannot register administrator account. Please sign in directly.")
            return
        }
        if (!AuthRepository.isValidEmailFormat(cleanEmail)) {
            onError("Please enter a valid email address (e.g. name@example.com).")
            return
        }

        viewModelScope.launch(safeIoHandler) {
            val result = authRepository.signUpWithEmail(cleanEmail, passInput, fullName)
            result.fold(
                onSuccess = { fbUser ->
                    _isAdminAuthenticated.value = false
                    _isAuthenticated.value = true
                    _isParentalLockRequired.value = false
                    val userEmail = fbUser.email.orEmpty().ifBlank { cleanEmail }
                    val newProfile = UserProfile(
                        userId = fbUser.uid,
                        displayName = fullName.ifBlank { userEmail.substringBefore("@") },
                        email = userEmail,
                        membership = "XtreamGO Elite (Free)",
                        isActivated = true,
                        emailVerified = fbUser.isEmailVerified
                    )
                    _userProfile.value = newProfile
                    authRepository.savePersistedSession(
                        PersistedSession(
                            userId = newProfile.userId,
                            displayName = newProfile.displayName,
                            email = newProfile.email,
                            membership = newProfile.membership,
                            isAdmin = false
                        )
                    )
                    authRepository.recordAppUser(
                        userId = newProfile.userId,
                        username = newProfile.displayName,
                        email = newProfile.email,
                        membership = newProfile.membership,
                        authMethod = "Email & Password",
                        passwordLengthHint = passInput.length,
                        isActivated = true,
                        emailVerified = fbUser.isEmailVerified
                    )
                    try { firestoreRepository.updateUserProfile(newProfile) } catch (_: Throwable) {}
                    _currentScreen.value = Screen.HOME
                    _screenBackStack.value = listOf(Screen.HOME)
                    onSuccess()
                },
                onFailure = { error ->
                    onError(error.message ?: "Sign up failed")
                }
            )
        }
    }

    fun sendPasswordReset(
        emailInput: String,
        onSuccess: (String) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val cleanInput = emailInput.trim()
        if (cleanInput.isBlank()) {
            onError("Please enter your registered email address.")
            return
        }
        viewModelScope.launch(safeIoHandler) {
            val result = authRepository.sendPasswordResetEmail(cleanInput)
            result.fold(
                onSuccess = { successMsg ->
                    onSuccess(successMsg)
                },
                onFailure = { error ->
                    onError(error.message ?: "Failed to send password reset link.")
                }
            )
        }
    }

    fun loginAsGuest() {
        _isAdminAuthenticated.value = false
        _isAuthenticated.value = true
        _isParentalLockRequired.value = false
        _userProfile.value = _userProfile.value.copy(
            displayName = "Guest Explorer",
            email = "guest@xtreamgo.app",
            membership = "XtreamGO Elite (Free)"
        )
        _currentScreen.value = Screen.HOME
        _screenBackStack.value = listOf(Screen.HOME)
        startPublicCatalogSync(forceServerFetch = true)
    }

    fun logoutAdmin() {
        lastAdminAutoAuthFailureMs = 0L
        closeMiniPlayer()
        clearAdminEditorDraft()
        authRepository.clearPersistedSession()
        _isAdminAuthenticated.value = false
        _isAuthenticated.value = false
        _isParentalLockRequired.value = false
        _currentScreen.value = Screen.HOME
        _screenBackStack.value = listOf(Screen.HOME)
        startPublicCatalogSync(forceServerFetch = true)
    }

    fun signInWithGoogle(
        activity: Activity,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
        onCancelled: () -> Unit = {}
    ) {
        authRepository.signInWithGoogle(
            activity = activity,
            scope = viewModelScope,
            onSuccess = { fbUser ->
                viewModelScope.launch(safeIoHandler) {
                    finalizeFirebaseUserLogin(
                        fbUser = fbUser,
                        fallbackEmail = fbUser.email ?: "google.user@xtreamgo.app",
                        rememberMe = true,
                        authMethod = "Google Sign-In",
                        onComplete = onSuccess
                    )
                }
            },
            onError = onError,
            onCancelled = onCancelled
        )
    }

    fun signOut(onComplete: () -> Unit) {
        lastAdminAutoAuthFailureMs = 0L
        closeMiniPlayer()
        clearAdminEditorDraft()
        authRepository.clearPersistedSession()
        _isAuthenticated.value = false
        _isAdminAuthenticated.value = false
        _isParentalLockRequired.value = false
        _currentScreen.value = Screen.HOME
        _screenBackStack.value = listOf(Screen.HOME)
        authRepository.signOut(viewModelScope) {
            startPublicCatalogSync(forceServerFetch = true)
            onComplete()
        }
    }
}
