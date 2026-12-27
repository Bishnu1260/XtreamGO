package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.local.AdminCatalogEntity
import com.example.data.local.AdminCategoryEntity
import com.example.data.local.CatalogDao
import com.example.data.local.DeletedMediaEntity
import com.example.data.local.HomePinEntity
import com.example.data.model.Announcement
import com.example.data.model.AppNotification
import com.example.data.model.CategoryItem
import com.example.data.model.CategoryScope
import com.example.data.model.Episode
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.util.IptvM3uParser
import com.example.util.IptvSource
import com.example.util.MediaUrlResolver
import com.example.util.XtreamNetworkClient
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class MediaRepository(
    private val appContext: Context? = null
) {

    private val repoExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.w("MediaRepository", "Handled background repository error: ${throwable.message}")
    }

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + repoExceptionHandler)
    private val catalogLock = Any()
    private val daoWriteMutex = Mutex()
    private val isSyncRunning = AtomicBoolean(false)
    private val isManualOverride = AtomicBoolean(false)
    private var iptvSyncJob: kotlinx.coroutines.Job? = null

    private val iptvHttpClient: OkHttpClient
        get() = XtreamNetworkClient.sharedHttpClient

    @Volatile
    private var catalogDao: CatalogDao? = null

    @Volatile
    private var isDaoAttached = false

    // Admin created Movies and Short Dramas
    private val _customMediaItems = MutableStateFlow<List<MediaItem>>(emptyList())
    val customMediaItems: StateFlow<List<MediaItem>> = _customMediaItems.asStateFlow()

    // Custom channels (admin added / edited)
    private val _customChannels = MutableStateFlow<List<MediaItem>>(emptyList())
    val customChannels: StateFlow<List<MediaItem>> = _customChannels.asStateFlow()

    // Remote Firestore synced catalog items & channels
    private val _remoteMediaItems = MutableStateFlow<List<MediaItem>>(emptyList())
    private val _remoteChannels = MutableStateFlow<List<MediaItem>>(emptyList())
    private val _remoteChannelIds = MutableStateFlow<Set<String>>(emptySet())
    val remoteChannelIds: StateFlow<Set<String>> = _remoteChannelIds.asStateFlow()
    private val _lastBackendChannelSyncMs = MutableStateFlow(0L)
    val lastBackendChannelSyncMs: StateFlow<Long> = _lastBackendChannelSyncMs.asStateFlow()
    private val _remoteDeletedIds = MutableStateFlow<Set<String>>(emptySet())

    // Local Room deleted IDs + tombstone timestamps & Home Pin Overrides
    private val _deletedIds = MutableStateFlow<Set<String>>(emptySet())
    val deletedIds: StateFlow<Set<String>> = _deletedIds.asStateFlow()
    private val _deletedTimestamps = MutableStateFlow<Map<String, Long>>(emptyMap())
    private val readdedItemTimestamps = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private val _pinOverrides = MutableStateFlow<Map<String, Long>>(emptyMap())

    // Persistent per-channel user ratings (overlayed onto Live TV channels)
    private val _userChannelRatings = MutableStateFlow<Map<String, Double>>(loadPersistedChannelRatings())
    val userChannelRatings: StateFlow<Map<String, Double>> = _userChannelRatings.asStateFlow()

    // Dynamically parsed IPTV channels from IPTV-org playlists (India, Nepal, Hindi, Nepali, World Sports)
    private val _onlineIptvChannels = MutableStateFlow<List<MediaItem>>(emptyList())

    private val _isIptvLoading = MutableStateFlow(false)
    val isIptvLoading: StateFlow<Boolean> = _isIptvLoading.asStateFlow()

    private val _iptvSyncStatus = MutableStateFlow("")
    val iptvSyncStatus: StateFlow<String> = _iptvSyncStatus.asStateFlow()

    private val _announcements = MutableStateFlow(loadPersistedAnnouncement())
    val announcement: StateFlow<Announcement> = _announcements.asStateFlow()

    private val _remoteNotifications = MutableStateFlow<List<AppNotification>>(emptyList())
    private val _localNotifications = MutableStateFlow<List<AppNotification>>(emptyList())
    private val _deletedNotificationIds = MutableStateFlow<Set<String>>(emptySet())
    private val _readNotificationIds = MutableStateFlow<Set<String>>(loadReadNotificationIds())
    val readNotificationIds: StateFlow<Set<String>> = _readNotificationIds.asStateFlow()

    private val _notificationsFlow = MutableStateFlow<List<AppNotification>>(loadPersistedNotifications())
    val notificationsFlow: StateFlow<List<AppNotification>> = _notificationsFlow.asStateFlow()

    private val _unreadNotificationCountFlow = MutableStateFlow(0)
    val unreadNotificationCountFlow: StateFlow<Int> = _unreadNotificationCountFlow.asStateFlow()

    // Reactive catalog flows observed by UI (Movies, Short Dramas, Live TV)
    private val _moviesFlow = MutableStateFlow<List<MediaItem>>(emptyList())
    val moviesFlow: StateFlow<List<MediaItem>> = _moviesFlow.asStateFlow()

    private val _shortDramasFlow = MutableStateFlow<List<MediaItem>>(emptyList())
    val shortDramasFlow: StateFlow<List<MediaItem>> = _shortDramasFlow.asStateFlow()

    private val _liveChannelsFlow = MutableStateFlow<List<MediaItem>>(emptyList())
    val liveChannelsFlow: StateFlow<List<MediaItem>> = _liveChannelsFlow.asStateFlow()

    private val _allCatalogFlow = MutableStateFlow<List<MediaItem>>(emptyList())
    val allCatalogFlow: StateFlow<List<MediaItem>> = _allCatalogFlow.asStateFlow()

    private val _adminAddedIdsFlow = MutableStateFlow<Set<String>>(emptySet())
    val adminAddedIdsFlow: StateFlow<Set<String>> = _adminAddedIdsFlow.asStateFlow()

    // Dynamic Admin Categories (built-in Home & Live TV + local Room + remote Firestore)
    private val _localCategories = MutableStateFlow<List<CategoryItem>>(emptyList())
    private val _remoteCategories = MutableStateFlow<List<CategoryItem>>(emptyList())
    private val _deletedCategoryIds = MutableStateFlow<Set<String>>(loadPersistedDeletedCategoryIds())
    private val _remoteDeletedCategoryIds = MutableStateFlow<Set<String>>(emptySet())
    private val _categoriesFlow = MutableStateFlow<List<CategoryItem>>(emptyList())
    val categoriesFlow: StateFlow<List<CategoryItem>> = _categoriesFlow.asStateFlow()

    val defaultCategories: List<CategoryItem> = listOf(
        // Built-in Home screen rows (order 1..6)
        CategoryItem(id = "builtin_trending", name = "Trending Movies", scope = CategoryScope.ALL, order = 1, createdAtMs = 1L, updatedAtMs = 1L),
        CategoryItem(id = "builtin_top_rated", name = "Top Rated Content", scope = CategoryScope.ALL, order = 2, createdAtMs = 2L, updatedAtMs = 1L),
        CategoryItem(id = "builtin_bollywood", name = "Bollywood", scope = CategoryScope.MOVIE, order = 3, createdAtMs = 3L, updatedAtMs = 1L),
        CategoryItem(id = "builtin_hindi_dubbed", name = "Hindi Dubbed Movie", scope = CategoryScope.MOVIE, order = 4, createdAtMs = 4L, updatedAtMs = 1L),
        CategoryItem(id = "builtin_short_dramas", name = "Short Dramas", scope = CategoryScope.SHORT_DRAMA, order = 5, createdAtMs = 5L, updatedAtMs = 1L),
        CategoryItem(id = "builtin_upcoming", name = "Upcoming Movies", scope = CategoryScope.MOVIE, order = 6, createdAtMs = 6L, updatedAtMs = 1L),
        // Built-in Live TV categories (order 7..17)
        CategoryItem(id = "builtin_live_sports", name = "Sports", scope = CategoryScope.LIVE_TV, order = 7, createdAtMs = 7L, updatedAtMs = 1L),
        CategoryItem(id = "builtin_live_news", name = "News", scope = CategoryScope.LIVE_TV, order = 8, createdAtMs = 8L, updatedAtMs = 1L),
        CategoryItem(id = "builtin_live_entertainment", name = "Entertainment", scope = CategoryScope.LIVE_TV, order = 9, createdAtMs = 9L, updatedAtMs = 1L),
        CategoryItem(id = "builtin_live_movies", name = "Movies", scope = CategoryScope.LIVE_TV, order = 10, createdAtMs = 10L, updatedAtMs = 1L),
        CategoryItem(id = "builtin_live_music", name = "Music", scope = CategoryScope.LIVE_TV, order = 11, createdAtMs = 11L, updatedAtMs = 1L),
        CategoryItem(id = "builtin_live_kids", name = "Kids", scope = CategoryScope.LIVE_TV, order = 12, createdAtMs = 12L, updatedAtMs = 1L),
        CategoryItem(id = "builtin_live_animation", name = "Animation", scope = CategoryScope.LIVE_TV, order = 13, createdAtMs = 13L, updatedAtMs = 1L),
        CategoryItem(id = "builtin_live_devotional", name = "Devotional", scope = CategoryScope.LIVE_TV, order = 14, createdAtMs = 14L, updatedAtMs = 1L),
        CategoryItem(id = "builtin_live_documentary", name = "Documentary", scope = CategoryScope.LIVE_TV, order = 15, createdAtMs = 15L, updatedAtMs = 1L),
        CategoryItem(id = "builtin_live_education", name = "Education", scope = CategoryScope.LIVE_TV, order = 16, createdAtMs = 16L, updatedAtMs = 1L),
        CategoryItem(id = "builtin_live_lifestyle", name = "Lifestyle", scope = CategoryScope.LIVE_TV, order = 17, createdAtMs = 17L, updatedAtMs = 1L)
    )

    private val _pinnedFeaturedFlow = MutableStateFlow<List<MediaItem>>(emptyList())
    val pinnedFeaturedFlow: StateFlow<List<MediaItem>> = _pinnedFeaturedFlow.asStateFlow()

    private val _featuredHomeItemFlow = MutableStateFlow(MediaItem())
    val featuredHomeItemFlow: StateFlow<MediaItem> = _featuredHomeItemFlow.asStateFlow()

    private val _trendingFlow = MutableStateFlow<List<MediaItem>>(emptyList())
    val trendingFlow: StateFlow<List<MediaItem>> = _trendingFlow.asStateFlow()

    // Preloaded failed logo URLs/channel IDs detected at runtime so broken-logo channels drop out cleanly
    private val _failedLogoChannelIds = MutableStateFlow<Set<String>>(emptySet())

    // All VOD content is dynamically managed by Admin & Cloud catalog (no preloaded starter items).
    val baseMovies: List<MediaItem> = emptyList()

    val baseShortDramas: List<MediaItem> = emptyList()

    // All Live TV channels come strictly from official IPTV-Org feeds with working logos + Admin additions.
    val defaultLiveChannels: List<MediaItem> = emptyList()

    init {
        ensureCleanIptvCacheVersion()
        loadPersistedOfflineCatalogCache()
        recomputeCategoriesFlow()
        recomputeCatalogFlows()
        recomputeNotificationsFlow()
        // Load verified Indian, Nepali, and World Sports live streams from IPTV-Org in background
        loadIptvOrgFeedsAsync()
    }

    fun attachCatalogDao(dao: CatalogDao) {
        if (isDaoAttached) return
        synchronized(this) {
            if (isDaoAttached) return
            catalogDao = dao
            isDaoAttached = true
        }
        repoScope.launch {
            launch {
                try {
                    dao.observeAdminCatalog().collect { entities ->
                        synchronized(catalogLock) {
                            val activeDeleted = _deletedIds.value + _remoteDeletedIds.value
                            val items = entities
                                .filter { it.type in setOf(MediaType.MOVIE.name, MediaType.SHORT_DRAMA.name, MediaType.LIVE_TV.name) }
                                .filter { !activeDeleted.contains(it.id) }
                                .map { normalizeMediaForPlayback(it.toMediaItem()) }
                            val memVod = _customMediaItems.value
                            val memCh = _customChannels.value
                            val daoVodIds = items.filter { !it.isLive && it.type != MediaType.LIVE_TV }.map { it.id }.toSet()
                            val daoChIds = items.filter { it.isLive || it.type == MediaType.LIVE_TV }.map { it.id }.toSet()
                            // Preserve any in-memory additions not yet written asynchronously to Room
                            val mergedVod = (items.filter { !it.isLive && it.type != MediaType.LIVE_TV } +
                                memVod.filter { !daoVodIds.contains(it.id) && !activeDeleted.contains(it.id) })
                                .distinctBy { it.id }
                            val mergedCh = (items.filter { it.isLive || it.type == MediaType.LIVE_TV } +
                                memCh.filter { !daoChIds.contains(it.id) && !activeDeleted.contains(it.id) })
                                .distinctBy { it.id }
                            _customMediaItems.value = mergedVod
                            _customChannels.value = mergedCh
                            recomputeCatalogFlows()
                        }
                    }
                } catch (t: Throwable) {
                    Log.w("MediaRepository", "Catalog DAO observation note: ${t.message}")
                }
            }
            launch {
                try {
                    dao.observeDeletedIds().collect { entities ->
                        synchronized(catalogLock) {
                            val mergedMap = LinkedHashMap<String, Long>(_deletedTimestamps.value)
                            for (entity in entities) {
                                val readdedAt = readdedItemTimestamps[entity.id]
                                val delAt = entity.deletedAt.coerceAtLeast(1L)
                                if (readdedAt != null && readdedAt >= delAt) continue
                                val prev = mergedMap[entity.id] ?: 0L
                                if (delAt > prev) {
                                    mergedMap[entity.id] = delAt
                                }
                            }
                            if (mergedMap.isNotEmpty()) {
                                _deletedTimestamps.value = mergedMap
                                val mergedDeleted = _deletedIds.value + mergedMap.keys
                                _deletedIds.value = mergedDeleted
                                _customMediaItems.value = _customMediaItems.value.filter { !mergedDeleted.contains(it.id) }
                                _customChannels.value = _customChannels.value.filter { !mergedDeleted.contains(it.id) }
                                persistOfflineCatalogCache()
                            }
                            recomputeCatalogFlows()
                        }
                    }
                } catch (t: Throwable) {
                    Log.w("MediaRepository", "Deleted IDs observation note: ${t.message}")
                }
            }
            launch {
                try {
                    dao.observePinOverrides().collect { entities ->
                        _pinOverrides.value = entities.associate { it.id to it.homePriority }
                        recomputeCatalogFlows()
                    }
                } catch (t: Throwable) {
                    Log.w("MediaRepository", "Pin overrides observation note: ${t.message}")
                }
            }
            launch {
                try {
                    dao.observeCategories().collect { entities ->
                        _localCategories.value = entities.map { it.toCategoryItem() }
                        recomputeCategoriesFlow()
                    }
                } catch (t: Throwable) {
                    Log.w("MediaRepository", "Categories observation note: ${t.message}")
                }
            }
        }
    }

    private fun loadPersistedDeletedCategoryIds(): Set<String> {
        val ctx = appContext ?: return emptySet()
        return try {
            ctx.getSharedPreferences("xtream_deleted_categories", Context.MODE_PRIVATE)
                .getStringSet("deleted_ids", emptySet())
                ?.toSet()
                ?: emptySet()
        } catch (_: Throwable) {
            emptySet()
        }
    }

    private fun persistDeletedCategoryIds(ids: Set<String>) {
        val ctx = appContext ?: return
        try {
            ctx.getSharedPreferences("xtream_deleted_categories", Context.MODE_PRIVATE)
                .edit()
                .putStringSet("deleted_ids", ids.toSet())
                .apply()
        } catch (_: Throwable) {}
    }

    private fun recomputeCategoriesFlow() = synchronized(catalogLock) {
        val deletedIds = _deletedCategoryIds.value + _remoteDeletedCategoryIds.value
        val merged = LinkedHashMap<String, CategoryItem>()
        for (cat in defaultCategories) {
            if (!deletedIds.contains(cat.id)) {
                merged[cat.id] = cat
            }
        }
        for (cat in _localCategories.value) {
            if (!deletedIds.contains(cat.id) && !cat.isDeleted) {
                merged[cat.id] = cat
            }
        }
        for (cat in _remoteCategories.value) {
            if (!deletedIds.contains(cat.id) && !cat.isDeleted) {
                val existing = merged[cat.id]
                if (existing == null || cat.updatedAtMs >= existing.updatedAtMs) {
                    merged[cat.id] = cat
                }
            }
        }
        _categoriesFlow.value = merged.values
            .sortedWith(
                compareBy<CategoryItem> { it.order }
                    .thenBy { it.createdAtMs }
                    .thenBy { it.name.lowercase() }
            )
    }

    fun applyRemoteCategories(categories: List<CategoryItem>) {
        val activeCategories = categories.filter { !it.isDeleted }
        val activeIds = activeCategories.map { it.id }.toSet()
        val deletedFromRemote = categories.filter { it.isDeleted }.map { it.id }.toSet()
        _remoteDeletedCategoryIds.value = deletedFromRemote
        if (activeIds.isNotEmpty()) {
            val nextDeleted = _deletedCategoryIds.value - activeIds
            if (nextDeleted != _deletedCategoryIds.value) {
                _deletedCategoryIds.value = nextDeleted
                persistDeletedCategoryIds(nextDeleted)
            }
        }
        _remoteCategories.value = activeCategories
        recomputeCategoriesFlow()
        persistOfflineCatalogCache()
        repoScope.launch {
            try {
                if (activeCategories.isNotEmpty()) {
                    catalogDao?.upsertAllCategories(activeCategories.map { AdminCategoryEntity.fromCategoryItem(it) })
                }
                for (delId in deletedFromRemote) {
                    catalogDao?.deleteCategory(delId)
                }
            } catch (_: Throwable) {}
        }
    }

    suspend fun upsertCategory(category: CategoryItem): CategoryItem {
        val now = System.currentTimeMillis()
        val normalized = category.copy(
            name = category.name.trim().ifBlank { "Category" }.take(60),
            isDeleted = false,
            createdAtMs = if (category.createdAtMs > 0L) category.createdAtMs else now,
            updatedAtMs = now
        )
        _remoteDeletedCategoryIds.value = _remoteDeletedCategoryIds.value - normalized.id
        if (_deletedCategoryIds.value.contains(normalized.id)) {
            val nextDeleted = _deletedCategoryIds.value - normalized.id
            _deletedCategoryIds.value = nextDeleted
            persistDeletedCategoryIds(nextDeleted)
        }
        _localCategories.value = (_localCategories.value.filter { it.id != normalized.id } + normalized)
        _remoteCategories.value = if (_remoteCategories.value.any { it.id == normalized.id }) {
            _remoteCategories.value.map { if (it.id == normalized.id) normalized else it }
        } else {
            _remoteCategories.value + normalized
        }
        recomputeCategoriesFlow()
        persistOfflineCatalogCache()
        withContext(Dispatchers.IO) {
            try {
                catalogDao?.upsertCategory(AdminCategoryEntity.fromCategoryItem(normalized))
            } catch (t: Throwable) {
                Log.w("MediaRepository", "Room upsertCategory note: ${t.message}")
            }
        }
        return normalized
    }

    suspend fun deleteCategory(categoryId: String) {
        if (categoryId.startsWith("builtin_")) {
            val nextDeleted = _deletedCategoryIds.value + categoryId
            _deletedCategoryIds.value = nextDeleted
            persistDeletedCategoryIds(nextDeleted)
        }
        _localCategories.value = _localCategories.value.filter { it.id != categoryId }
        _remoteCategories.value = _remoteCategories.value.filter { it.id != categoryId }
        recomputeCategoriesFlow()
        persistOfflineCatalogCache()
        withContext(Dispatchers.IO) {
            try {
                catalogDao?.deleteCategory(categoryId)
            } catch (t: Throwable) {
                Log.w("MediaRepository", "Room deleteCategory note: ${t.message}")
            }
        }
    }

    suspend fun moveCategory(category: CategoryItem, moveUp: Boolean): List<CategoryItem> {
        val currentList = _categoriesFlow.value
        val idx = currentList.indexOfFirst { it.id == category.id }
        if (idx == -1) return emptyList()
        val targetIdx = if (moveUp) idx - 1 else idx + 1
        if (targetIdx !in currentList.indices) return emptyList()
        return moveCategoryToPosition(category, targetIdx + 1)
    }

    suspend fun moveCategoryToPosition(category: CategoryItem, targetOneBasedPosition: Int): List<CategoryItem> {
        val currentList = _categoriesFlow.value
        if (currentList.isEmpty()) return emptyList()
        val idx = currentList.indexOfFirst { it.id == category.id }
        if (idx == -1) return emptyList()
        val targetIdx = (targetOneBasedPosition - 1).coerceIn(0, currentList.lastIndex)
        if (targetIdx == idx) return emptyList()

        val reordered = currentList.toMutableList()
        val item = reordered.removeAt(idx)
        reordered.add(targetIdx, item)
        val now = System.currentTimeMillis()
        val normalizedList = reordered.mapIndexed { i, cat ->
            cat.copy(order = i + 1, updatedAtMs = now)
        }
        _localCategories.value = normalizedList
        _remoteCategories.value = normalizedList
        recomputeCategoriesFlow()
        persistOfflineCatalogCache()
        withContext(Dispatchers.IO) {
            try {
                catalogDao?.upsertAllCategories(normalizedList.map { AdminCategoryEntity.fromCategoryItem(it) })
            } catch (t: Throwable) {
                Log.w("MediaRepository", "Room moveCategoryToPosition note: ${t.message}")
            }
        }
        return normalizedList
    }

    suspend fun restoreDefaultCategories(): List<CategoryItem> {
        _deletedCategoryIds.value = emptySet()
        _remoteDeletedCategoryIds.value = emptySet()
        persistDeletedCategoryIds(emptySet())
        val now = System.currentTimeMillis()
        val customOnly = (_localCategories.value + _remoteCategories.value)
            .filter { !it.id.startsWith("builtin_") }
            .distinctBy { it.id }
        val resetDefaults = defaultCategories.map { it.copy(updatedAtMs = now) }
        val customOffset = resetDefaults.size
        val normalizedCustom = customOnly.mapIndexed { idx, cat ->
            cat.copy(order = customOffset + idx + 1, updatedAtMs = now)
        }
        val combined = resetDefaults + normalizedCustom
        _localCategories.value = combined
        _remoteCategories.value = combined
        recomputeCategoriesFlow()
        persistOfflineCatalogCache()
        withContext(Dispatchers.IO) {
            try {
                catalogDao?.upsertAllCategories(combined.map { AdminCategoryEntity.fromCategoryItem(it) })
            } catch (t: Throwable) {
                Log.w("MediaRepository", "Room restoreDefaultCategories note: ${t.message}")
            }
        }
        return combined
    }

    private fun ensureCleanIptvCacheVersion() {
        val ctx = appContext ?: return
        try {
            val prefs = ctx.getSharedPreferences("xtream_iptv_prefs", Context.MODE_PRIVATE)
            val currentVersion = prefs.getInt("iptv_cache_version", 0)
            if (currentVersion < 2) {
                val cacheDir = File(ctx.filesDir, "iptv_cache")
                if (cacheDir.exists()) {
                    cacheDir.deleteRecursively()
                }
                com.example.ui.player.ExoPlayerCacheProvider.clearLiveStreamCacheEntries(ctx)
                prefs.edit().putInt("iptv_cache_version", 2).apply()
            }
        } catch (_: Throwable) {}
    }

    fun refreshLiveChannels() {
        isManualOverride.set(false)
        loadIptvOrgFeedsAsync()
    }

    fun resetLiveTvChannels() {
        isManualOverride.set(false)
        iptvSyncJob?.cancel()
        isSyncRunning.set(false)
        appContext?.let { ctx ->
            try {
                val cacheDir = File(ctx.filesDir, "iptv_cache")
                if (cacheDir.exists()) {
                    cacheDir.deleteRecursively()
                }
            } catch (_: Throwable) {}
            com.example.ui.player.ExoPlayerCacheProvider.clearLiveStreamCacheEntries(ctx)
        }
        val restoredIptvIds = (_deletedIds.value + _remoteDeletedIds.value).filter { it.startsWith("iptv_") }
        if (restoredIptvIds.isNotEmpty()) {
            val restoreSet = restoredIptvIds.toSet()
            _deletedIds.value = _deletedIds.value - restoreSet
            _remoteDeletedIds.value = _remoteDeletedIds.value - restoreSet
            repoScope.launch {
                for (id in restoreSet) {
                    try {
                        catalogDao?.unmarkDeleted(id)
                    } catch (_: Throwable) {}
                }
            }
        }
        synchronized(catalogLock) {
            _failedLogoChannelIds.value = emptySet()
            _onlineIptvChannels.value = emptyList()
            _iptvSyncStatus.value = "Loading Live TV channels..."
            recomputeCatalogFlows()
        }
        loadIptvOrgFeedsAsync()
    }

    /**
     * Parses raw M3U playlists directly (used by sync pipeline and automated tests).
     * Cancels any in-flight background fetch so injected test/offline playlists stay deterministic
     * until refreshLiveChannels() is called explicitly.
     */
    fun loadM3uPlaylistsFromText(
        playlists: Map<IptvSource, String>,
        filterOfficialLogos: Boolean = false
    ) {
        isManualOverride.set(true)
        iptvSyncJob?.cancel()
        isSyncRunning.set(false)
        _isIptvLoading.value = false
        applyM3uPlaylistsInternal(playlists, filterOfficialLogos = filterOfficialLogos)
    }

    fun markChannelLogoFailed(channelId: String) {
        if (channelId.isBlank()) return
        synchronized(catalogLock) {
            if (_failedLogoChannelIds.value.contains(channelId)) return
            _failedLogoChannelIds.value = _failedLogoChannelIds.value + channelId
            recomputeCatalogFlows()
        }
    }

    private fun applyM3uPlaylistsInternal(
        playlists: Map<IptvSource, String>,
        fromAutoSync: Boolean = false,
        filterOfficialLogos: Boolean = false
    ) {
        val parsedLive = IptvM3uParser.mergePlaylists(playlists)
        val merged = if (fromAutoSync || filterOfficialLogos) {
            parsedLive.filter { IptvM3uParser.hasOfficialLogo(it) }
        } else {
            parsedLive
        }
        synchronized(catalogLock) {
            if (fromAutoSync && isManualOverride.get()) return
            _onlineIptvChannels.value = merged
            if (merged.isNotEmpty()) {
                _lastBackendChannelSyncMs.value = System.currentTimeMillis()
            }
            val inCount = merged.count { it.country == "IN" }
            val npCount = merged.count { it.country == "NP" }
            val sportsCount = merged.count { it.genres.any { g -> g.equals("Sports", ignoreCase = true) } }
            _iptvSyncStatus.value = if (merged.isNotEmpty()) {
                "Synced ${merged.size} live channels (India: $inCount • Nepal: $npCount • World Sports: $sportsCount)"
            } else {
                "No live channels parsed from playlists"
            }
            recomputeCatalogFlows()
        }
    }

    private fun readCachedPlaylist(source: IptvSource): String? {
        val ctx = appContext ?: return null
        return try {
            val file = File(File(ctx.filesDir, "iptv_cache"), source.cacheFileName)
            if (file.exists() && file.length() > 0L) {
                file.readText(Charsets.UTF_8)
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun writeCachedPlaylist(source: IptvSource, content: String) {
        val ctx = appContext ?: return
        if (content.isBlank()) return
        try {
            val dir = File(ctx.filesDir, "iptv_cache")
            if (!dir.exists()) dir.mkdirs()
            File(dir, source.cacheFileName).writeText(content, Charsets.UTF_8)
        } catch (_: Throwable) {}
    }

    private fun fetchPlaylistText(source: IptvSource): String? {
        return try {
            val request = Request.Builder()
                .url(source.url)
                .header("User-Agent", "XtreamGO-Android/7.4 (IPTV-Org Client)")
                .build()
            iptvHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val bytes = response.body?.bytes() ?: return null
                val text = bytes.toString(Charsets.UTF_8)
                if (text.contains("#EXTINF", ignoreCase = true)) {
                    writeCachedPlaylist(source, text)
                    text
                } else {
                    null
                }
            }
        } catch (e: Throwable) {
            try {
                Log.d("MediaRepository", "IPTV fetch note for ${source.shortLabel}: ${e.message}")
            } catch (_: Throwable) {}
            null
        }
    }

    private fun loadIptvOrgFeedsAsync() {
        if (!isSyncRunning.compareAndSet(false, true)) return
        iptvSyncJob = repoScope.launch {
            try {
                if (isManualOverride.get()) return@launch
                _isIptvLoading.value = true
                // 1. Restore any previously cached M3U playlists immediately for zero-wait offline/cold startup
                val cachedMap = LinkedHashMap<IptvSource, String>()
                for (source in IptvSource.entries) {
                    val cached = readCachedPlaylist(source)
                    if (!cached.isNullOrBlank()) {
                        cachedMap[source] = cached
                    }
                }
                if (cachedMap.isNotEmpty() && !isManualOverride.get()) {
                    applyM3uPlaylistsInternal(cachedMap, fromAutoSync = true)
                    if (!isManualOverride.get()) {
                        _iptvSyncStatus.value = "${_onlineIptvChannels.value.size} Live TV channels ready"
                    }
                } else if (_onlineIptvChannels.value.isEmpty() && !isManualOverride.get()) {
                    if (appContext != null) {
                        applyM3uPlaylistsInternal(emptyMap(), fromAutoSync = true)
                    }
                    if (!isManualOverride.get()) {
                        _iptvSyncStatus.value = "India, Nepal & World Sports Live TV"
                    }
                }

                // 2. Fetch all IPTV-Org feeds concurrently with UTF-8 support
                val fetchedPairs = coroutineScope {
                    IptvSource.entries.map { source ->
                        async(Dispatchers.IO) {
                            val liveText = fetchPlaylistText(source)
                            source to (liveText ?: cachedMap[source])
                        }
                    }.awaitAll()
                }

                if (isManualOverride.get()) return@launch

                val mergedInputs = LinkedHashMap<IptvSource, String>()
                for ((source, text) in fetchedPairs) {
                    if (!text.isNullOrBlank()) {
                        mergedInputs[source] = text
                    }
                }

                if (mergedInputs.isNotEmpty() || appContext != null) {
                    applyM3uPlaylistsInternal(mergedInputs, fromAutoSync = true)
                } else if (_onlineIptvChannels.value.isEmpty() && !isManualOverride.get()) {
                    _iptvSyncStatus.value = "Offline — cached & Admin channels available"
                }
            } catch (t: Throwable) {
                try {
                    Log.w("MediaRepository", "IPTV load note: ${t.message}")
                } catch (_: Throwable) {}
                if (_onlineIptvChannels.value.isEmpty() && !isManualOverride.get()) {
                    _iptvSyncStatus.value = "Live TV ready when network connects."
                }
            } finally {
                _isIptvLoading.value = false
                isSyncRunning.set(false)
            }
        }
    }

    private fun mergeAndSortCategory(
        base: List<MediaItem>,
        custom: List<MediaItem>,
        remote: List<MediaItem>,
        type: MediaType,
        deleted: Set<String>,
        pins: Map<String, Long>,
        adminRank: Map<String, Int>
    ): List<MediaItem> {
        val merged = LinkedHashMap<String, MediaItem>()
        for (item in base) {
            merged[item.id] = item
        }
        for (item in remote.filter { it.type == type && !it.isLive }) {
            merged[item.id] = item
        }
        for (item in custom.filter { it.type == type && !it.isLive }) {
            merged[item.id] = item
        }
        return merged.values
            .filter { !deleted.contains(it.id) }
            .map { item ->
                val pinPriority = pins[item.id]
                if (pinPriority != null) {
                    item.copy(showFirstOnHome = true, homePriority = pinPriority)
                } else {
                    item
                }
            }
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<MediaItem> { it.showFirstOnHome }
                    .thenBy { if (it.showFirstOnHome && it.pinOrder > 0) it.pinOrder else Int.MAX_VALUE }
                    .thenByDescending { it.homePriority }
                    .thenByDescending { maxOf(it.updatedAtMs, it.createdAtMs) }
                    .thenByDescending { adminRank[it.id] ?: -1 }
            )
    }

    private fun recomputeCatalogFlows() = synchronized(catalogLock) {
        val allDeleted = _deletedIds.value + _remoteDeletedIds.value
        val pins = _pinOverrides.value
        val customVod = _customMediaItems.value
        val remoteVod = _remoteMediaItems.value
        val customCh = _customChannels.value
        val remoteCh = _remoteChannels.value

        val adminOrderedIds = (customVod.map { it.id } + customCh.map { it.id } + remoteVod.map { it.id } + remoteCh.map { it.id })
            .distinct()
            .filter { !allDeleted.contains(it) }
        val adminRank = HashMap<String, Int>(adminOrderedIds.size)
        val totalRank = adminOrderedIds.size
        adminOrderedIds.forEachIndexed { index, id ->
            adminRank[id] = totalRank - index
        }
        _adminAddedIdsFlow.value = adminOrderedIds.toSet()

        val movies = mergeAndSortCategory(baseMovies, customVod, remoteVod, MediaType.MOVIE, allDeleted, pins, adminRank)
        val shortDramas = mergeAndSortCategory(baseShortDramas, customVod, remoteVod, MediaType.SHORT_DRAMA, allDeleted, pins, adminRank)

        val failedLogoIds = _failedLogoChannelIds.value
        val rawChannels = customCh + remoteCh + _onlineIptvChannels.value
        val channelMap = LinkedHashMap<String, MediaItem>(rawChannels.size)
        val seenUrlKeys = HashMap<String, String>(rawChannels.size)
        val seenTitleKeys = HashMap<String, String>(rawChannels.size)
        for (ch in rawChannels) {
            if (allDeleted.contains(ch.id) || failedLogoIds.contains(ch.id)) continue
            val urlKey = IptvM3uParser.canonicalUrlDedupeKey(ch.videoUrl)
            val titleKey = IptvM3uParser.canonicalTitleDedupeKey(ch.title)
            val matchedKey = when {
                urlKey.isNotBlank() && seenUrlKeys.containsKey(urlKey) -> seenUrlKeys[urlKey]
                titleKey.isNotBlank() && seenTitleKeys.containsKey(titleKey) -> seenTitleKeys[titleKey]
                else -> null
            }
            if (matchedKey != null) {
                continue
            }
            val canonicalKey = "id_${ch.id}"
            channelMap[canonicalKey] = ch
            if (urlKey.isNotBlank()) {
                seenUrlKeys[urlKey] = canonicalKey
            }
            if (titleKey.isNotBlank()) {
                seenTitleKeys[titleKey] = canonicalKey
            }
        }
        val ratingsMap = _userChannelRatings.value
        val adminManagedChannelIds = (customCh.map { it.id } + remoteCh.map { it.id }).toSet()
        val liveChannels = channelMap.values
            .filter { !allDeleted.contains(it.id) && !failedLogoIds.contains(it.id) }
            .map { ch ->
                val pinPriority = pins[ch.id]
                val userRated = ratingsMap[ch.id]
                var updated = if (pinPriority != null) ch.copy(showFirstOnHome = true, homePriority = pinPriority) else ch
                if (userRated != null) {
                    updated = updated.copy(rating = userRated)
                }
                updated
            }
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<MediaItem> { adminManagedChannelIds.contains(it.id) || it.showFirstOnHome }
                    .thenByDescending { it.showFirstOnHome }
                    .thenBy { if (it.showFirstOnHome && it.pinOrder > 0) it.pinOrder else Int.MAX_VALUE }
                    .thenByDescending { it.homePriority }
                    .thenByDescending { if (adminManagedChannelIds.contains(it.id)) maxOf(it.updatedAtMs, it.createdAtMs) else 0L }
                    .thenBy { it.title.trim().lowercase(java.util.Locale.ROOT) }
                    .thenBy { it.id }
            )
            .mapIndexed { index, ch ->
                ch.copy(channelNumber = (index + 1).toString())
            }

        val allVod = (movies + shortDramas).distinctBy { it.id }
        val trendingList = allVod.sortedWith(
            compareByDescending<MediaItem> { it.showFirstOnHome }
                .thenByDescending { it.homePriority }
                .thenByDescending { maxOf(it.updatedAtMs, it.createdAtMs) }
                .thenByDescending { adminRank[it.id] ?: -1 }
                .thenByDescending { it.rating }
        )
        val pinnedFeaturedList = allVod
            .filter { it.showFirstOnHome && it.pinSection.equals("SPOTLIGHT", ignoreCase = true) }
            .sortedWith(
                compareBy<MediaItem> { if (it.pinOrder > 0) it.pinOrder else Int.MAX_VALUE }
                    .thenByDescending { it.homePriority }
                    .thenByDescending { maxOf(it.updatedAtMs, it.createdAtMs) }
            )
        val pinnedHero = (allVod + liveChannels)
            .filter { it.showFirstOnHome && !it.pinSection.equals("SPOTLIGHT", ignoreCase = true) }
            .sortedWith(
                compareBy<MediaItem> { if (it.pinOrder > 0) it.pinOrder else Int.MAX_VALUE }
                    .thenByDescending { it.homePriority }
                    .thenByDescending { maxOf(it.updatedAtMs, it.createdAtMs) }
            )
            .firstOrNull()
            ?: pinnedFeaturedList.firstOrNull()
        val featuredHero = pinnedHero
            ?: trendingList.firstOrNull()
            ?: movies.firstOrNull()
            ?: allVod.firstOrNull()
            ?: MediaItem()

        _moviesFlow.value = movies
        _shortDramasFlow.value = shortDramas
        _liveChannelsFlow.value = liveChannels
        _allCatalogFlow.value = (allVod + liveChannels).distinctBy { it.id }
        _trendingFlow.value = trendingList
        _pinnedFeaturedFlow.value = pinnedFeaturedList
        _featuredHomeItemFlow.value = featuredHero
    }

    // Dynamic Lists backed by synchronized StateFlows
    val allMovies: List<MediaItem>
        get() = _moviesFlow.value

    val allShortDramas: List<MediaItem>
        get() = _shortDramasFlow.value

    fun getAllItems(): List<MediaItem> {
        return _allCatalogFlow.value
    }

    fun getLiveChannels(): List<MediaItem> {
        return _liveChannelsFlow.value
    }

    fun findItemById(id: String): MediaItem? {
        return _allCatalogFlow.value.find { it.id == id }
    }

    private fun normalizeMediaForPlayback(item: MediaItem): MediaItem {
        val rawPrimaryVideo = item.videoUrl.ifBlank { item.episodes.firstOrNull()?.streamUrl.orEmpty() }
        val resolvedVideo = when (item.sourceType) {
            com.example.data.model.VideoSourceType.EXTERNAL_APP -> rawPrimaryVideo.trim()
            com.example.data.model.VideoSourceType.WEB_EMBED -> MediaUrlResolver.normalizeUriOrPath(rawPrimaryVideo)
            com.example.data.model.VideoSourceType.DIRECT_URL -> MediaUrlResolver.resolveDirectVideoUrl(rawPrimaryVideo)
        }
        val resolvedFallback = if (item.fallbackUrl.isNotBlank()) {
            MediaUrlResolver.normalizeUriOrPath(item.fallbackUrl)
        } else ""
        val resolvedPoster = MediaUrlResolver.resolveDirectImageUrl(item.posterUrl)
        val resolvedBackdrop = MediaUrlResolver.resolveDirectImageUrl(item.backdropUrl.ifBlank { resolvedPoster })
        val needsDefaultEpisode = item.type == MediaType.SHORT_DRAMA
        val safeEpisodes = when {
            item.episodes.isEmpty() && needsDefaultEpisode -> {
                listOf(
                    Episode(
                        id = "${item.id}_ep1",
                        episodeNumber = 1,
                        seasonNumber = 1,
                        title = "${item.title} - Part 1",
                        duration = item.duration.ifBlank { "3m" },
                        streamUrl = resolvedVideo,
                        thumbnail = resolvedBackdrop
                    )
                )
            }
            item.episodes.size == 1 && needsDefaultEpisode -> {
                val ep = item.episodes.first()
                listOf(
                    ep.copy(
                        episodeNumber = if (ep.episodeNumber > 0) ep.episodeNumber else 1,
                        seasonNumber = ep.seasonNumber.coerceAtLeast(1),
                        title = ep.title.ifBlank { "${item.title} - Part 1" },
                        duration = ep.duration.ifBlank { item.duration.ifBlank { "3m" } },
                        streamUrl = resolvedVideo.ifBlank { MediaUrlResolver.resolveDirectVideoUrl(ep.streamUrl) },
                        thumbnail = ep.thumbnail.ifBlank { resolvedBackdrop }
                    )
                )
            }
            else -> {
                item.episodes.mapIndexed { idx, ep ->
                    val epNum = if (ep.episodeNumber > 0) ep.episodeNumber else idx + 1
                    ep.copy(
                        id = ep.id.ifBlank { "${item.id}_ep$epNum" },
                        episodeNumber = epNum,
                        seasonNumber = ep.seasonNumber.coerceAtLeast(1),
                        title = ep.title.ifBlank { "${item.title} - Part $epNum" },
                        duration = ep.duration.ifBlank { "3m" },
                        streamUrl = MediaUrlResolver.resolveDirectVideoUrl(ep.streamUrl.ifBlank { resolvedVideo }),
                        thumbnail = ep.thumbnail.ifBlank { resolvedBackdrop }
                    )
                }.sortedBy { it.episodeNumber }
            }
        }
        val normalizedPriority = if (item.showFirstOnHome && item.homePriority <= 0L) {
            System.currentTimeMillis()
        } else {
            item.homePriority
        }
        return item.copy(
            posterUrl = resolvedPoster,
            backdropUrl = resolvedBackdrop,
            videoUrl = resolvedVideo,
            fallbackUrl = resolvedFallback,
            episodes = safeEpisodes,
            homePriority = normalizedPriority
        )
    }

    // Admin Operations (Persisted locally in Room + Offline JSON Cache + Instant StateFlow update)
    suspend fun addOrUpdateMedia(item: MediaItem) {
        val normalized = normalizeMediaForPlayback(item)
        val now = System.currentTimeMillis()
        val idsToClear = tombstoneIdsFor(normalized.id)
        idsToClear.forEach { readdedItemTimestamps[it] = now }
        _deletedIds.value = _deletedIds.value - idsToClear
        _deletedTimestamps.value = _deletedTimestamps.value - idsToClear
        _remoteDeletedIds.value = _remoteDeletedIds.value - idsToClear
        // Clear any stale quick-pin override so Admin edits (including turning showFirstOnHome off
        // or updating hero banner details) are never reverted on reopen.
        _pinOverrides.value = _pinOverrides.value - normalized.id
        if (normalized.isLive || normalized.type == MediaType.LIVE_TV) {
            _customChannels.value = listOf(normalized) + _customChannels.value.filter { it.id != normalized.id }
        } else {
            _customMediaItems.value = listOf(normalized) + _customMediaItems.value.filter { it.id != normalized.id }
        }
        recomputeCatalogFlows()
        persistOfflineCatalogCache()
        withContext(Dispatchers.IO) {
            daoWriteMutex.withLock {
                try {
                    if (!_deletedIds.value.contains(normalized.id)) {
                        idsToClear.forEach { catalogDao?.unmarkDeleted(it) }
                        catalogDao?.removePinOverride(normalized.id)
                        catalogDao?.upsertAdminItem(AdminCatalogEntity.fromMediaItem(normalized))
                    }
                } catch (t: Throwable) {
                    Log.w("MediaRepository", "Room save note: ${t.message}")
                }
            }
        }
    }

    suspend fun toggleShowFirstOnHome(item: MediaItem): MediaItem {
        val nextShow = !item.showFirstOnHome
        val nextPriority = if (nextShow) System.currentTimeMillis() else 0L
        val updated = item.copy(showFirstOnHome = nextShow, homePriority = nextPriority)

        val isCustomVod = _customMediaItems.value.any { it.id == item.id }
        val isCustomChan = _customChannels.value.any { it.id == item.id }

        if (isCustomVod) {
            _customMediaItems.value = _customMediaItems.value.map { if (it.id == item.id) updated else it }
        } else if (isCustomChan) {
            _customChannels.value = _customChannels.value.map { if (it.id == item.id) updated else it }
        } else {
            if (nextShow) {
                _pinOverrides.value = _pinOverrides.value + (item.id to nextPriority)
            } else {
                _pinOverrides.value = _pinOverrides.value - item.id
            }
        }
        recomputeCatalogFlows()
        persistOfflineCatalogCache()

        withContext(Dispatchers.IO) {
            try {
                if (isCustomVod || isCustomChan) {
                    catalogDao?.upsertAdminItem(AdminCatalogEntity.fromMediaItem(updated))
                } else {
                    if (nextShow) {
                        catalogDao?.setPinOverride(HomePinEntity(id = item.id, homePriority = nextPriority))
                    } else {
                        catalogDao?.removePinOverride(item.id)
                    }
                }
            } catch (t: Throwable) {
                Log.w("MediaRepository", "Room pin override note: ${t.message}")
            }
        }
        return updated
    }

    suspend fun pinFirstInTrending(item: MediaItem): MediaItem {
        val currentTop = (_trendingFlow.value + _liveChannelsFlow.value).maxOfOrNull { it.homePriority } ?: 0L
        val nextPriority = maxOf(System.currentTimeMillis(), currentTop + 1000L)
        val updated = item.copy(showFirstOnHome = true, homePriority = nextPriority)

        val isCustomVod = _customMediaItems.value.any { it.id == item.id }
        val isCustomChan = _customChannels.value.any { it.id == item.id }

        if (isCustomVod) {
            _customMediaItems.value = _customMediaItems.value.map { if (it.id == item.id) updated else it }
        } else if (isCustomChan) {
            _customChannels.value = _customChannels.value.map { if (it.id == item.id) updated else it }
        } else {
            _pinOverrides.value = _pinOverrides.value + (item.id to nextPriority)
        }
        recomputeCatalogFlows()
        persistOfflineCatalogCache()

        withContext(Dispatchers.IO) {
            try {
                if (isCustomVod || isCustomChan) {
                    catalogDao?.upsertAdminItem(AdminCatalogEntity.fromMediaItem(updated))
                } else {
                    catalogDao?.setPinOverride(HomePinEntity(id = item.id, homePriority = nextPriority))
                }
            } catch (t: Throwable) {
                Log.w("MediaRepository", "Room pinFirstInTrending note: ${t.message}")
            }
        }
        return updated
    }

    suspend fun moveTrendingItem(item: MediaItem, moveUp: Boolean): List<MediaItem> {
        val isLiveItem = item.isLive || item.type == MediaType.LIVE_TV
        val sourceList = if (isLiveItem) _liveChannelsFlow.value else _trendingFlow.value
        val currentIndex = sourceList.indexOfFirst { it.id == item.id }
        if (currentIndex == -1) return emptyList()

        val targetIndex = if (moveUp) currentIndex - 1 else currentIndex + 1
        if (targetIndex !in sourceList.indices) return emptyList()

        val reordered = sourceList.toMutableList()
        val moved = reordered.removeAt(currentIndex)
        reordered.add(targetIndex, moved)

        val affectedCount = maxOf(currentIndex, targetIndex) + 1
        val maxExistingPriority = sourceList.maxOfOrNull { it.homePriority } ?: 0L
        val basePriority = maxOf(System.currentTimeMillis(), maxExistingPriority + affectedCount * 1000L + 1000L)

        val updatedItems = mutableListOf<MediaItem>()
        var nextCustomVod = _customMediaItems.value
        var nextCustomCh = _customChannels.value
        val nextPins = _pinOverrides.value.toMutableMap()

        for (index in 0 until affectedCount) {
            val candidate = reordered[index]
            val newPriority = basePriority - (index * 1000L)
            val updated = candidate.copy(showFirstOnHome = true, homePriority = newPriority)
            updatedItems.add(updated)

            when {
                nextCustomVod.any { it.id == updated.id } -> {
                    nextCustomVod = nextCustomVod.map { if (it.id == updated.id) updated else it }
                }
                nextCustomCh.any { it.id == updated.id } -> {
                    nextCustomCh = nextCustomCh.map { if (it.id == updated.id) updated else it }
                }
                else -> {
                    nextPins[updated.id] = newPriority
                }
            }
        }

        _customMediaItems.value = nextCustomVod
        _customChannels.value = nextCustomCh
        _pinOverrides.value = nextPins
        recomputeCatalogFlows()
        persistOfflineCatalogCache()

        withContext(Dispatchers.IO) {
            for (updated in updatedItems) {
                try {
                    val isCustom = _customMediaItems.value.any { it.id == updated.id } ||
                        _customChannels.value.any { it.id == updated.id }
                    if (isCustom) {
                        catalogDao?.upsertAdminItem(AdminCatalogEntity.fromMediaItem(updated))
                    } else {
                        catalogDao?.setPinOverride(HomePinEntity(id = updated.id, homePriority = updated.homePriority))
                    }
                } catch (t: Throwable) {
                    Log.w("MediaRepository", "Room moveTrendingItem note: ${t.message}")
                }
            }
        }

        return updatedItems
    }

    private fun tombstoneIdsFor(id: String): Set<String> {
        val clean = id.trim()
        if (clean.isBlank()) return emptySet()
        val sanitized = clean.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .ifBlank { "item_${clean.hashCode()}" }
            .take(128)
        return linkedSetOf(clean, sanitized)
    }

    suspend fun deleteMediaById(id: String) {
        val now = System.currentTimeMillis()
        val idsToDelete = tombstoneIdsFor(id)
        if (idsToDelete.isEmpty()) return
        synchronized(catalogLock) {
            idsToDelete.forEach { readdedItemTimestamps.remove(it) }
            _deletedIds.value = _deletedIds.value + idsToDelete
            _deletedTimestamps.value = _deletedTimestamps.value + idsToDelete.associateWith { now }
            _remoteDeletedIds.value = _remoteDeletedIds.value + idsToDelete
            _customMediaItems.value = _customMediaItems.value.filter { !idsToDelete.contains(it.id) }
            _customChannels.value = _customChannels.value.filter { !idsToDelete.contains(it.id) }
            _remoteMediaItems.value = _remoteMediaItems.value.filter { !idsToDelete.contains(it.id) }
            _remoteChannels.value = _remoteChannels.value.filter { !idsToDelete.contains(it.id) }
            _onlineIptvChannels.value = _onlineIptvChannels.value.filter { !idsToDelete.contains(it.id) }
            _pinOverrides.value = _pinOverrides.value - idsToDelete
            recomputeCatalogFlows()
            persistOfflineCatalogCache()
        }

        withContext(Dispatchers.IO) {
            daoWriteMutex.withLock {
                try {
                    idsToDelete.forEach { delId ->
                        catalogDao?.deleteAdminItem(delId)
                        catalogDao?.removePinOverride(delId)
                        catalogDao?.markDeleted(DeletedMediaEntity(id = delId, deletedAt = now))
                    }
                } catch (t: Throwable) {
                    Log.w("MediaRepository", "Room delete note: ${t.message}")
                }
            }
        }
    }

    suspend fun restoreDefaultCatalog() {
        synchronized(catalogLock) {
            readdedItemTimestamps.clear()
            _deletedIds.value = emptySet()
            _deletedTimestamps.value = emptyMap()
            _remoteDeletedIds.value = emptySet()
            recomputeCatalogFlows()
            persistOfflineCatalogCache()
        }
        withContext(Dispatchers.IO) {
            daoWriteMutex.withLock {
                try {
                    catalogDao?.clearAllDeleted()
                } catch (t: Throwable) {
                    Log.w("MediaRepository", "Room restore note: ${t.message}")
                }
            }
        }
    }

    fun applyRemoteCatalog(items: List<CatalogSyncItem>, isChannelCollection: Boolean) {
        val now = System.currentTimeMillis()
        val remoteIdsToPersistDeleted = LinkedHashMap<String, Long>()
        synchronized(catalogLock) {
            val normalizedActive = ArrayList<MediaItem>(items.size)
            val deletedFromRemote = LinkedHashSet<String>()
            val deletedFromRemoteTs = HashMap<String, Long>()
            val localDeletedIds = _deletedIds.value
            val localDeletedTsMap = _deletedTimestamps.value

            for (entry in items) {
                val normalizedItem = normalizeMediaForPlayback(entry.item)
                val id = normalizedItem.id.trim()
                if (id.isBlank()) continue
                val itemTs = maxOf(normalizedItem.updatedAtMs, normalizedItem.createdAtMs)
                val tombstoneKeys = tombstoneIdsFor(id)
                if (entry.isDeleted) {
                    for (tId in tombstoneKeys) {
                        deletedFromRemote.add(tId)
                        val prevTs = deletedFromRemoteTs[tId] ?: 0L
                        if (itemTs > prevTs) deletedFromRemoteTs[tId] = itemTs
                    }
                    continue
                }
                val tombstoneTs = tombstoneKeys.mapNotNull { localDeletedTsMap[it] }.maxOrNull()
                val isLocallyDeleted = tombstoneKeys.any { localDeletedIds.contains(it) }
                // Only allow a remote active doc to override a local tombstone if it was clearly
                // created/updated AFTER the deletion (60s skew margin protects preloaded deletes
                // from clock drift, stale snapshots, or zero-timestamp docs).
                val isExplicitlyNewer = itemTs > 0L && tombstoneTs != null && itemTs > tombstoneTs + 60_000L
                val isBlockedByLocalDelete = isLocallyDeleted && !isExplicitlyNewer
                if (isBlockedByLocalDelete) {
                    continue
                }
                normalizedActive.add(normalizedItem)
            }

            val acceptedActiveIds = normalizedActive.map { it.id }.toSet()
            val expiredLocalIds = deletedFromRemote.filter { delId ->
                val remoteDelTs = deletedFromRemoteTs[delId] ?: 0L
                val localItem = (_customMediaItems.value + _customChannels.value).firstOrNull { it.id == delId }
                val localItemTs = localItem?.let { maxOf(it.updatedAtMs, it.createdAtMs) } ?: 0L
                val readdedAt = readdedItemTimestamps[delId] ?: 0L
                val latestLocalTs = maxOf(localItemTs, readdedAt)
                latestLocalTs <= 0L || remoteDelTs <= 0L || remoteDelTs >= latestLocalTs
            }.toSet()

            if (isChannelCollection) {
                _remoteChannels.value = normalizedActive
                _remoteChannelIds.value = acceptedActiveIds
                _lastBackendChannelSyncMs.value = now
                if (expiredLocalIds.isNotEmpty()) {
                    _customChannels.value = _customChannels.value.filter { !expiredLocalIds.contains(it.id) }
                    _onlineIptvChannels.value = _onlineIptvChannels.value.filter { !expiredLocalIds.contains(it.id) }
                }
            } else {
                _remoteMediaItems.value = normalizedActive
                if (expiredLocalIds.isNotEmpty()) {
                    _customMediaItems.value = _customMediaItems.value.filter { !expiredLocalIds.contains(it.id) }
                }
            }

            if (expiredLocalIds.isNotEmpty()) {
                val persistedDeletedTs = HashMap<String, Long>(_deletedTimestamps.value)
                for (delId in expiredLocalIds) {
                    val ts = (deletedFromRemoteTs[delId] ?: 0L).coerceAtLeast(now)
                    val mergedTs = maxOf(persistedDeletedTs[delId] ?: 0L, ts)
                    persistedDeletedTs[delId] = mergedTs
                    remoteIdsToPersistDeleted[delId] = mergedTs
                    readdedItemTimestamps.remove(delId)
                }
                _deletedIds.value = _deletedIds.value + expiredLocalIds
                _deletedTimestamps.value = persistedDeletedTs
                _pinOverrides.value = _pinOverrides.value - expiredLocalIds
            }

            val effectiveRemoteDeleted = (_remoteDeletedIds.value + deletedFromRemote) - acceptedActiveIds
            _remoteDeletedIds.value = effectiveRemoteDeleted
            if (acceptedActiveIds.isNotEmpty()) {
                val clearIds = acceptedActiveIds.flatMap { tombstoneIdsFor(it) }.toSet()
                _deletedIds.value = _deletedIds.value - clearIds
                _deletedTimestamps.value = _deletedTimestamps.value - clearIds
            }
            recomputeCatalogFlows()
            persistOfflineCatalogCache()
        }

        if (remoteIdsToPersistDeleted.isNotEmpty() || items.any { !it.isDeleted }) {
            val activeClearIds = items.filter { !it.isDeleted }.map { it.item.id }.filter { id ->
                val keys = tombstoneIdsFor(id)
                keys.none { _deletedIds.value.contains(it) }
            }.flatMap { tombstoneIdsFor(it) }.toSet()
            if (remoteIdsToPersistDeleted.isNotEmpty() || activeClearIds.isNotEmpty()) {
                repoScope.launch {
                    daoWriteMutex.withLock {
                        try {
                            remoteIdsToPersistDeleted.forEach { (delId, delTs) ->
                                catalogDao?.deleteAdminItem(delId)
                                catalogDao?.removePinOverride(delId)
                                catalogDao?.markDeleted(DeletedMediaEntity(id = delId, deletedAt = delTs))
                            }
                            activeClearIds.forEach { id ->
                                catalogDao?.unmarkDeleted(id)
                            }
                        } catch (t: Throwable) {
                            Log.w("MediaRepository", "Room remote delete persist note: ${t.message}")
                        }
                    }
                }
            }
        }
    }

    // Backwards-compatible helpers (used in tests and legacy callers)
    fun addCustomMedia(item: MediaItem) {
        val normalized = normalizeMediaForPlayback(item)
        val now = System.currentTimeMillis()
        val clearIds = tombstoneIdsFor(normalized.id)
        synchronized(catalogLock) {
            clearIds.forEach { readdedItemTimestamps[it] = now }
            _deletedIds.value = _deletedIds.value - clearIds
            _deletedTimestamps.value = _deletedTimestamps.value - clearIds
            _remoteDeletedIds.value = _remoteDeletedIds.value - clearIds
            _customMediaItems.value = listOf(normalized) + _customMediaItems.value.filter { it.id != normalized.id }
            recomputeCatalogFlows()
            persistOfflineCatalogCache()
        }
        repoScope.launch {
            daoWriteMutex.withLock {
                try {
                    if (!_deletedIds.value.contains(normalized.id)) {
                        clearIds.forEach { catalogDao?.unmarkDeleted(it) }
                        catalogDao?.upsertAdminItem(AdminCatalogEntity.fromMediaItem(normalized))
                    }
                } catch (_: Throwable) {}
            }
        }
    }

    fun removeCustomMedia(id: String) {
        val now = System.currentTimeMillis()
        val idsToDelete = tombstoneIdsFor(id)
        if (idsToDelete.isEmpty()) return
        synchronized(catalogLock) {
            idsToDelete.forEach { readdedItemTimestamps.remove(it) }
            _deletedIds.value = _deletedIds.value + idsToDelete
            _deletedTimestamps.value = _deletedTimestamps.value + idsToDelete.associateWith { now }
            _remoteDeletedIds.value = _remoteDeletedIds.value + idsToDelete
            _customMediaItems.value = _customMediaItems.value.filter { !idsToDelete.contains(it.id) }
            _remoteMediaItems.value = _remoteMediaItems.value.filter { !idsToDelete.contains(it.id) }
            _pinOverrides.value = _pinOverrides.value - idsToDelete
            recomputeCatalogFlows()
            persistOfflineCatalogCache()
        }
        repoScope.launch {
            daoWriteMutex.withLock {
                try {
                    idsToDelete.forEach { delId ->
                        catalogDao?.deleteAdminItem(delId)
                        catalogDao?.removePinOverride(delId)
                        catalogDao?.markDeleted(DeletedMediaEntity(id = delId, deletedAt = now))
                    }
                } catch (_: Throwable) {}
            }
        }
    }

    fun addCustomChannel(channel: MediaItem) {
        val normalized = normalizeMediaForPlayback(channel.copy(isLive = true, type = MediaType.LIVE_TV))
        val now = System.currentTimeMillis()
        val clearIds = tombstoneIdsFor(normalized.id)
        synchronized(catalogLock) {
            clearIds.forEach { readdedItemTimestamps[it] = now }
            _deletedIds.value = _deletedIds.value - clearIds
            _deletedTimestamps.value = _deletedTimestamps.value - clearIds
            _remoteDeletedIds.value = _remoteDeletedIds.value - clearIds
            _customChannels.value = listOf(normalized) + _customChannels.value.filter { it.id != normalized.id }
            recomputeCatalogFlows()
            persistOfflineCatalogCache()
        }
        repoScope.launch {
            daoWriteMutex.withLock {
                try {
                    if (!_deletedIds.value.contains(normalized.id)) {
                        clearIds.forEach { catalogDao?.unmarkDeleted(it) }
                        catalogDao?.upsertAdminItem(AdminCatalogEntity.fromMediaItem(normalized))
                    }
                } catch (_: Throwable) {}
            }
        }
    }

    fun removeCustomChannel(id: String) {
        val now = System.currentTimeMillis()
        val idsToDelete = tombstoneIdsFor(id)
        if (idsToDelete.isEmpty()) return
        synchronized(catalogLock) {
            idsToDelete.forEach { readdedItemTimestamps.remove(it) }
            _deletedIds.value = _deletedIds.value + idsToDelete
            _deletedTimestamps.value = _deletedTimestamps.value + idsToDelete.associateWith { now }
            _remoteDeletedIds.value = _remoteDeletedIds.value + idsToDelete
            _customChannels.value = _customChannels.value.filter { !idsToDelete.contains(it.id) }
            _remoteChannels.value = _remoteChannels.value.filter { !idsToDelete.contains(it.id) }
            _onlineIptvChannels.value = _onlineIptvChannels.value.filter { !idsToDelete.contains(it.id) }
            _pinOverrides.value = _pinOverrides.value - idsToDelete
            recomputeCatalogFlows()
            persistOfflineCatalogCache()
        }
        repoScope.launch {
            daoWriteMutex.withLock {
                try {
                    idsToDelete.forEach { delId ->
                        catalogDao?.deleteAdminItem(delId)
                        catalogDao?.removePinOverride(delId)
                        catalogDao?.markDeleted(DeletedMediaEntity(id = delId, deletedAt = now))
                    }
                } catch (_: Throwable) {}
            }
        }
    }

    private fun offlineCatalogPrefs(): android.content.SharedPreferences? {
        val ctx = appContext?.applicationContext ?: appContext ?: return null
        return ctx.getSharedPreferences("xtream_offline_catalog_cache", Context.MODE_PRIVATE)
    }

    private fun jsonArrayFromStrings(items: List<String>): JSONArray = JSONArray().apply {
        items.forEach { put(it) }
    }

    private fun stringListFromJson(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val list = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val s = arr.optString(i, "")
            if (s.isNotBlank()) list.add(s)
        }
        return list
    }

    private fun serializeMediaItemList(items: List<MediaItem>): String {
        val array = JSONArray()
        for (item in items) {
            val obj = JSONObject()
            obj.put("id", item.id)
            if (item.tmdbId != null) obj.put("tmdbId", item.tmdbId)
            obj.put("title", item.title)
            obj.put("type", item.type.name)
            obj.put("posterUrl", item.posterUrl)
            obj.put("cleanPosterUrl", item.cleanPosterUrl)
            obj.put("backdropUrl", item.backdropUrl)
            obj.put("rating", item.rating)
            obj.put("year", item.year)
            obj.put("releaseDate", item.releaseDate)
            obj.put("duration", item.duration)
            obj.put("synopsis", item.synopsis)
            obj.put("genres", jsonArrayFromStrings(item.genres))
            obj.put("categories", jsonArrayFromStrings(item.categories))
            obj.put("director", item.director)
            obj.put("producers", jsonArrayFromStrings(item.producers))
            obj.put("cast", jsonArrayFromStrings(item.cast))
            obj.put("castMembers", JSONArray().apply {
                item.castMembers.forEach { c ->
                    put(JSONObject().apply {
                        put("name", c.name)
                        put("role", c.role)
                        put("imageUrl", c.imageUrl)
                    })
                }
            })
            obj.put("relatedVideos", JSONArray().apply {
                item.relatedVideos.forEach { v ->
                    put(JSONObject().apply {
                        put("id", v.id)
                        put("key", v.key)
                        put("name", v.name)
                        put("site", v.site)
                        put("type", v.type)
                        put("official", v.official)
                        put("thumbnailUrl", v.thumbnailUrl)
                        put("watchUrl", v.watchUrl)
                    })
                }
            })
            obj.put("videoUrl", item.videoUrl)
            obj.put("externalWatchUrl", item.externalWatchUrl)
            obj.put("sourceType", item.sourceType.name)
            obj.put("externalPackageName", item.externalPackageName)
            obj.put("fallbackUrl", item.fallbackUrl)
            obj.put("episodes", JSONArray().apply {
                item.episodes.forEach { ep ->
                    put(JSONObject().apply {
                        put("id", ep.id)
                        put("episodeNumber", ep.episodeNumber)
                        put("seasonNumber", ep.seasonNumber)
                        put("title", ep.title)
                        put("duration", ep.duration)
                        put("streamUrl", ep.streamUrl)
                        put("thumbnail", ep.thumbnail)
                    })
                }
            })
            obj.put("isLive", item.isLive)
            obj.put("country", item.country)
            obj.put("channelNumber", item.channelNumber)
            obj.put("language", item.language)
            obj.put("viewerCount", item.viewerCount)
            obj.put("currentShow", item.currentShow)
            obj.put("nextShow", item.nextShow)
            obj.put("provider", item.provider)
            obj.put("showFirstOnHome", item.showFirstOnHome)
            obj.put("homePriority", item.homePriority)
            obj.put("pinSection", item.pinSection)
            obj.put("pinOrder", item.pinOrder)
            obj.put("createdAtMs", item.createdAtMs)
            obj.put("updatedAtMs", item.updatedAtMs)
            obj.put("userAgent", item.userAgent)
            obj.put("referrer", item.referrer)
            obj.put("streamSource", item.streamSource)
            obj.put("networkOwner", item.networkOwner)
            obj.put("mediaKind", item.mediaKind)
            array.put(obj)
        }
        return array.toString()
    }

    private fun deserializeMediaItemList(raw: String): List<MediaItem> {
        if (raw.isBlank()) return emptyList()
        val array = JSONArray(raw)
        val out = ArrayList<MediaItem>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val typeStr = obj.optString("type", MediaType.MOVIE.name)
            val parsedType = runCatching { MediaType.valueOf(typeStr) }.getOrDefault(MediaType.MOVIE)
            val tmdbVal = if (obj.has("tmdbId") && !obj.isNull("tmdbId")) obj.optInt("tmdbId") else null
            val castArr = obj.optJSONArray("castMembers")
            val castMembers = if (castArr != null) {
                (0 until castArr.length()).mapNotNull { idx ->
                    val c = castArr.optJSONObject(idx) ?: return@mapNotNull null
                    com.example.data.model.CastMember(
                        name = c.optString("name", ""),
                        role = c.optString("role", ""),
                        imageUrl = c.optString("imageUrl", "")
                    )
                }
            } else emptyList()
            val videoArr = obj.optJSONArray("relatedVideos")
            val relatedVideos = if (videoArr != null) {
                (0 until videoArr.length()).mapNotNull { idx ->
                    val v = videoArr.optJSONObject(idx) ?: return@mapNotNull null
                    com.example.data.model.RelatedVideo(
                        id = v.optString("id", ""),
                        key = v.optString("key", ""),
                        name = v.optString("name", ""),
                        site = v.optString("site", "YouTube"),
                        type = v.optString("type", "Trailer"),
                        official = v.optBoolean("official", true),
                        thumbnailUrl = v.optString("thumbnailUrl", ""),
                        watchUrl = v.optString("watchUrl", "")
                    )
                }
            } else emptyList()
            val epArr = obj.optJSONArray("episodes")
            val episodes = if (epArr != null) {
                (0 until epArr.length()).mapNotNull { idx ->
                    val ep = epArr.optJSONObject(idx) ?: return@mapNotNull null
                    Episode(
                        id = ep.optString("id", ""),
                        episodeNumber = ep.optInt("episodeNumber", idx + 1),
                        seasonNumber = ep.optInt("seasonNumber", 1),
                        title = ep.optString("title", ""),
                        duration = ep.optString("duration", "24m"),
                        streamUrl = ep.optString("streamUrl", ""),
                        thumbnail = ep.optString("thumbnail", "")
                    )
                }
            } else emptyList()

            out.add(
                MediaItem(
                    id = obj.optString("id", ""),
                    tmdbId = tmdbVal,
                    title = obj.optString("title", ""),
                    type = parsedType,
                    posterUrl = obj.optString("posterUrl", ""),
                    cleanPosterUrl = obj.optString("cleanPosterUrl", ""),
                    backdropUrl = obj.optString("backdropUrl", ""),
                    rating = obj.optDouble("rating", 8.5),
                    year = obj.optString("year", "2026"),
                    releaseDate = obj.optString("releaseDate", ""),
                    duration = obj.optString("duration", "2h 15m"),
                    synopsis = obj.optString("synopsis", ""),
                    genres = stringListFromJson(obj.optJSONArray("genres")),
                    categories = stringListFromJson(obj.optJSONArray("categories")),
                    director = obj.optString("director", ""),
                    producers = stringListFromJson(obj.optJSONArray("producers")),
                    cast = stringListFromJson(obj.optJSONArray("cast")),
                    castMembers = castMembers,
                    relatedVideos = relatedVideos,
                    videoUrl = obj.optString("videoUrl", ""),
                    externalWatchUrl = obj.optString("externalWatchUrl", ""),
                    sourceType = com.example.data.model.VideoSourceType.fromName(obj.optString("sourceType", "")),
                    externalPackageName = obj.optString("externalPackageName", ""),
                    fallbackUrl = obj.optString("fallbackUrl", ""),
                    episodes = episodes,
                    isLive = obj.optBoolean("isLive", false),
                    country = obj.optString("country", "IN"),
                    channelNumber = obj.optString("channelNumber", ""),
                    language = obj.optString("language", "Hindi"),
                    viewerCount = obj.optString("viewerCount", "124K"),
                    currentShow = obj.optString("currentShow", "Live Broadcast"),
                    nextShow = obj.optString("nextShow", "Upcoming Program"),
                    provider = obj.optString("provider", ""),
                    showFirstOnHome = obj.optBoolean("showFirstOnHome", false),
                    homePriority = obj.optLong("homePriority", 0L),
                    pinSection = obj.optString("pinSection", "HERO"),
                    pinOrder = obj.optInt("pinOrder", 0),
                    createdAtMs = obj.optLong("createdAtMs", 0L),
                    updatedAtMs = obj.optLong("updatedAtMs", 0L),
                    userAgent = obj.optString("userAgent", ""),
                    referrer = obj.optString("referrer", ""),
                    streamSource = obj.optString("streamSource", ""),
                    networkOwner = obj.optString("networkOwner", ""),
                    mediaKind = obj.optString("mediaKind", "movie")
                )
            )
        }
        return out
    }

    private fun serializeCategoryList(items: List<CategoryItem>): String {
        val array = JSONArray()
        for (cat in items) {
            array.put(JSONObject().apply {
                put("id", cat.id)
                put("name", cat.name)
                put("scope", cat.scope.name)
                put("order", cat.order)
                put("isDeleted", cat.isDeleted)
                put("createdAtMs", cat.createdAtMs)
                put("updatedAtMs", cat.updatedAtMs)
            })
        }
        return array.toString()
    }

    private fun deserializeCategoryList(raw: String): List<CategoryItem> {
        if (raw.isBlank()) return emptyList()
        val array = JSONArray(raw)
        val out = ArrayList<CategoryItem>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            out.add(
                CategoryItem(
                    id = obj.optString("id", ""),
                    name = obj.optString("name", ""),
                    scope = CategoryScope.fromName(obj.optString("scope", "")),
                    order = obj.optInt("order", 0),
                    isDeleted = obj.optBoolean("isDeleted", false),
                    createdAtMs = obj.optLong("createdAtMs", 0L),
                    updatedAtMs = obj.optLong("updatedAtMs", 0L)
                )
            )
        }
        return out
    }

    private fun serializeDeletedTimestamps(map: Map<String, Long>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    private fun deserializeDeletedTimestamps(raw: String): Map<String, Long> {
        if (raw.isBlank()) return emptyMap()
        val obj = JSONObject(raw)
        val map = LinkedHashMap<String, Long>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.optLong(k, 0L)
            if (k.isNotBlank() && v > 0L) {
                map[k] = v
            }
        }
        return map
    }

    private fun loadPersistedOfflineCatalogCache() {
        val prefs = offlineCatalogPrefs() ?: return
        try {
            val loadedDelTs = prefs.getString("local_deleted_timestamps_json", null)
                ?.takeIf { it.isNotBlank() }
                ?.let { deserializeDeletedTimestamps(it) }
                ?: emptyMap()
            if (loadedDelTs.isNotEmpty()) {
                _deletedTimestamps.value = loadedDelTs
            }
            prefs.getStringSet("local_deleted_ids", null)?.let { delSet ->
                val mergedIds = delSet.toSet() + loadedDelTs.keys
                if (mergedIds.isNotEmpty()) _deletedIds.value = mergedIds
            }
            prefs.getStringSet("remote_deleted_ids", null)?.let { delSet ->
                if (delSet.isNotEmpty()) _remoteDeletedIds.value = delSet.toSet()
            }
            prefs.getString("remote_vod_json", null)?.takeIf { it.isNotBlank() }?.let { raw ->
                val list = deserializeMediaItemList(raw)
                if (list.isNotEmpty()) _remoteMediaItems.value = list.map { normalizeMediaForPlayback(it) }
            }
            prefs.getString("remote_channels_json", null)?.takeIf { it.isNotBlank() }?.let { raw ->
                val list = deserializeMediaItemList(raw)
                if (list.isNotEmpty()) {
                    _remoteChannels.value = list.map { normalizeMediaForPlayback(it) }
                    _remoteChannelIds.value = list.map { it.id }.toSet()
                }
            }
            prefs.getString("custom_vod_json", null)?.takeIf { it.isNotBlank() }?.let { raw ->
                val list = deserializeMediaItemList(raw)
                if (list.isNotEmpty()) _customMediaItems.value = list.map { normalizeMediaForPlayback(it) }
            }
            prefs.getString("custom_channels_json", null)?.takeIf { it.isNotBlank() }?.let { raw ->
                val list = deserializeMediaItemList(raw)
                if (list.isNotEmpty()) _customChannels.value = list.map { normalizeMediaForPlayback(it) }
            }
            prefs.getString("remote_categories_json", null)?.takeIf { it.isNotBlank() }?.let { raw ->
                val list = deserializeCategoryList(raw)
                if (list.isNotEmpty()) _remoteCategories.value = list
            }
        } catch (t: Throwable) {
            Log.w("MediaRepository", "loadPersistedOfflineCatalogCache note: ${t.message}")
        }
    }

    private fun persistOfflineCatalogCache() {
        val prefs = offlineCatalogPrefs() ?: return
        try {
            prefs.edit()
                .putString("remote_vod_json", serializeMediaItemList(_remoteMediaItems.value))
                .putString("remote_channels_json", serializeMediaItemList(_remoteChannels.value))
                .putString("custom_vod_json", serializeMediaItemList(_customMediaItems.value))
                .putString("custom_channels_json", serializeMediaItemList(_customChannels.value))
                .putString("remote_categories_json", serializeCategoryList(_remoteCategories.value))
                .putString("local_deleted_timestamps_json", serializeDeletedTimestamps(_deletedTimestamps.value))
                .putStringSet("local_deleted_ids", _deletedIds.value.toSet())
                .putStringSet("remote_deleted_ids", _remoteDeletedIds.value.toSet())
                .commit()
        } catch (t: Throwable) {
            Log.w("MediaRepository", "persistOfflineCatalogCache note: ${t.message}")
        }
    }

    fun rateLiveChannel(channelId: String, stars: Int): Double {
        val clampedStars = stars.coerceIn(1, 5)
        val newRating = (clampedStars * 2.0).coerceIn(2.0, 10.0)
        val nextMap = _userChannelRatings.value + (channelId to newRating)
        _userChannelRatings.value = nextMap
        persistChannelRating(channelId, newRating)
        recomputeCatalogFlows()
        return newRating
    }

    private fun loadPersistedChannelRatings(): Map<String, Double> {
        val ctx = appContext ?: return emptyMap()
        return try {
            val prefs = ctx.getSharedPreferences("xtream_channel_ratings", Context.MODE_PRIVATE)
            prefs.all.mapNotNull { (key, value) ->
                val num = when (value) {
                    is Float -> value.toDouble()
                    is Double -> value
                    is Number -> value.toDouble()
                    is String -> value.toDoubleOrNull()
                    else -> null
                }
                if (num != null) key to num else null
            }.toMap()
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    private fun persistChannelRating(channelId: String, rating: Double) {
        val ctx = appContext ?: return
        try {
            ctx.getSharedPreferences("xtream_channel_ratings", Context.MODE_PRIVATE)
                .edit()
                .putFloat(channelId, rating.toFloat())
                .apply()
        } catch (_: Throwable) {}
    }

    private fun defaultAnnouncement(): Announcement = Announcement(
        id = "announcement_1",
        title = "",
        message = "",
        active = false,
        timestamp = 0L
    )

    private fun bannerPrefs(): android.content.SharedPreferences? {
        val ctx = appContext?.applicationContext ?: appContext ?: return null
        return ctx.getSharedPreferences("xtream_banner_prefs", Context.MODE_PRIVATE)
    }

    private fun loadPersistedAnnouncement(): Announcement {
        val prefs = bannerPrefs() ?: return defaultAnnouncement()
        return try {
            if (!prefs.getBoolean("has_custom_banner", false)) {
                defaultAnnouncement()
            } else {
                Announcement(
                    id = prefs.getString("banner_id", "announcement_1") ?: "announcement_1",
                    title = prefs.getString("banner_title", "") ?: "",
                    message = prefs.getString("banner_message", "") ?: "",
                    active = prefs.getBoolean("banner_active", false),
                    timestamp = prefs.getLong("banner_timestamp", 0L)
                )
            }
        } catch (t: Throwable) {
            Log.w("MediaRepository", "loadPersistedAnnouncement note: ${t.message}")
            defaultAnnouncement()
        }
    }

    private fun persistAnnouncement(banner: Announcement, synchronous: Boolean = false) {
        val prefs = bannerPrefs() ?: return
        try {
            val editor = prefs.edit()
                .putBoolean("has_custom_banner", true)
                .putString("banner_id", banner.id.ifBlank { "announcement_1" })
                .putString("banner_title", banner.title)
                .putString("banner_message", banner.message)
                .putBoolean("banner_active", banner.active)
                .putLong("banner_timestamp", banner.timestamp)
            if (synchronous) {
                editor.commit()
            } else {
                editor.apply()
            }
        } catch (t: Throwable) {
            Log.w("MediaRepository", "persistAnnouncement note: ${t.message}")
        }
    }

    fun updateAnnouncement(newAnnouncement: Announcement, synchronousPersist: Boolean = false) {
        val normalized = newAnnouncement.copy(
            id = newAnnouncement.id.ifBlank { "announcement_1" },
            title = newAnnouncement.title.trim(),
            message = newAnnouncement.message.trim(),
            timestamp = if (newAnnouncement.timestamp > 0L) newAnnouncement.timestamp else System.currentTimeMillis()
        )
        _announcements.value = normalized
        persistAnnouncement(normalized, synchronous = synchronousPersist)
    }

    fun applyRemoteAnnouncement(remote: Announcement) {
        val hasLocalCustom = try {
            bannerPrefs()?.getBoolean("has_custom_banner", false) == true
        } catch (_: Throwable) {
            false
        }
        val current = _announcements.value
        if (!hasLocalCustom || remote.timestamp >= current.timestamp) {
            val normalized = remote.copy(
                id = remote.id.ifBlank { "announcement_1" },
                timestamp = if (remote.timestamp > 0L) remote.timestamp else System.currentTimeMillis()
            )
            _announcements.value = normalized
            persistAnnouncement(normalized, synchronous = true)
        }
    }

    private fun notificationsPrefs(): android.content.SharedPreferences? {
        val ctx = appContext?.applicationContext ?: appContext ?: return null
        return ctx.getSharedPreferences("xtream_notifications_cache", Context.MODE_PRIVATE)
    }

    private fun loadReadNotificationIds(): Set<String> {
        return try {
            notificationsPrefs()?.getStringSet("read_ids", emptySet())?.toSet() ?: emptySet()
        } catch (_: Throwable) {
            emptySet()
        }
    }

    private fun loadPersistedNotifications(): List<AppNotification> {
        val prefs = notificationsPrefs() ?: return emptyList()
        return try {
            val deleted = prefs.getStringSet("deleted_ids", emptySet())?.toSet() ?: emptySet()
            _deletedNotificationIds.value = deleted
            val localRaw = prefs.getString("local_notifications_json", null).orEmpty()
            val remoteRaw = prefs.getString("remote_notifications_json", null).orEmpty()
            val local = deserializeNotifications(localRaw)
            val remote = deserializeNotifications(remoteRaw)
            _localNotifications.value = local
            _remoteNotifications.value = remote
            mergeNotificationsInternal(local, remote, deleted)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun serializeNotifications(list: List<AppNotification>): String {
        val arr = JSONArray()
        for (item in list) {
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("subject", item.subject)
                put("salutation", item.salutation)
                put("mainBody", item.mainBody)
                put("endingLines", item.endingLines)
                put("senderName", item.senderName)
                put("timestampMs", item.timestampMs)
                put("active", item.active)
            })
        }
        return arr.toString()
    }

    private fun deserializeNotifications(raw: String): List<AppNotification> {
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<AppNotification>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val subject = obj.optString("subject", "").trim()
                val body = obj.optString("mainBody", "").trim()
                if (subject.isBlank() && body.isBlank()) continue
                out.add(
                    AppNotification(
                        id = obj.optString("id", ""),
                        subject = subject,
                        salutation = obj.optString("salutation", "Dear XtreamGO Viewer,"),
                        mainBody = body,
                        endingLines = obj.optString("endingLines", "Warm regards,\nXtreamGO Developer"),
                        senderName = obj.optString("senderName", "XtreamGO Developer"),
                        timestampMs = obj.optLong("timestampMs", 0L),
                        active = obj.optBoolean("active", true)
                    )
                )
            }
            out
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun mergeNotificationsInternal(
        local: List<AppNotification>,
        remote: List<AppNotification>,
        deletedIds: Set<String>
    ): List<AppNotification> {
        val map = LinkedHashMap<String, AppNotification>()
        for (n in remote) {
            if (n.active && n.id.isNotBlank() && !deletedIds.contains(n.id)) {
                map[n.id] = n
            }
        }
        for (n in local) {
            if (n.active && n.id.isNotBlank() && !deletedIds.contains(n.id)) {
                val existing = map[n.id]
                if (existing == null || n.timestampMs >= existing.timestampMs) {
                    map[n.id] = n
                }
            }
        }
        return map.values.sortedByDescending { it.timestampMs }
    }

    private fun persistNotificationsCache() {
        val prefs = notificationsPrefs() ?: return
        try {
            prefs.edit()
                .putString("local_notifications_json", serializeNotifications(_localNotifications.value))
                .putString("remote_notifications_json", serializeNotifications(_remoteNotifications.value))
                .putStringSet("deleted_ids", _deletedNotificationIds.value.toSet())
                .putStringSet("read_ids", _readNotificationIds.value.toSet())
                .apply()
        } catch (_: Throwable) {}
    }

    private fun recomputeNotificationsFlow() {
        val merged = mergeNotificationsInternal(
            local = _localNotifications.value,
            remote = _remoteNotifications.value,
            deletedIds = _deletedNotificationIds.value
        )
        _notificationsFlow.value = merged
        val readIds = _readNotificationIds.value
        _unreadNotificationCountFlow.value = merged.count { !readIds.contains(it.id) }
    }

    fun addOrUpdateNotification(notification: AppNotification) {
        val cleanId = notification.id.ifBlank { "notif_${System.currentTimeMillis()}" }
        val normalized = notification.copy(
            id = cleanId,
            subject = notification.subject.trim(),
            salutation = notification.salutation.trim(),
            mainBody = notification.mainBody.trim(),
            endingLines = notification.endingLines.trim(),
            senderName = notification.senderName.trim().ifBlank { "XtreamGO Developer" },
            timestampMs = if (notification.timestampMs > 0L) notification.timestampMs else System.currentTimeMillis()
        )
        _deletedNotificationIds.value = _deletedNotificationIds.value - cleanId
        _localNotifications.value = listOf(normalized) + _localNotifications.value.filterNot { it.id == cleanId }
        recomputeNotificationsFlow()
        persistNotificationsCache()
    }

    fun deleteNotificationById(notificationId: String) {
        val cleanId = notificationId.trim()
        if (cleanId.isBlank()) return
        _deletedNotificationIds.value = _deletedNotificationIds.value + cleanId
        _localNotifications.value = _localNotifications.value.filterNot { it.id == cleanId }
        _remoteNotifications.value = _remoteNotifications.value.filterNot { it.id == cleanId }
        recomputeNotificationsFlow()
        persistNotificationsCache()
    }

    fun applyRemoteNotifications(notifications: List<AppNotification>) {
        val remoteIds = notifications.map { it.id }.toSet()
        _remoteNotifications.value = notifications
        // Clear tombstones only if re-created newer or absent
        val cleanedDeleted = _deletedNotificationIds.value.filterNot { id ->
            val rem = notifications.firstOrNull { it.id == id }
            rem != null && rem.timestampMs > 0L && _localNotifications.value.none { it.id == id }
        }
        // Keep deleted notification tombstones for IDs removed in session unless explicitly re-added
        _localNotifications.value = _localNotifications.value.filterNot { local ->
            remoteIds.contains(local.id) && (notifications.firstOrNull { it.id == local.id }?.timestampMs ?: 0L) >= local.timestampMs
        }
        recomputeNotificationsFlow()
        persistNotificationsCache()
        val _unused = cleanedDeleted
    }

    fun markNotificationRead(notificationId: String) {
        if (notificationId.isBlank()) return
        val next = _readNotificationIds.value + notificationId
        _readNotificationIds.value = next
        recomputeNotificationsFlow()
        persistNotificationsCache()
    }

    fun markAllNotificationsRead() {
        val allIds = _notificationsFlow.value.map { it.id }.toSet()
        if (allIds.isEmpty()) return
        _readNotificationIds.value = _readNotificationIds.value + allIds
        recomputeNotificationsFlow()
        persistNotificationsCache()
    }
}