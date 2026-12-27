package com.example.ui.admin

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.Announcement
import com.example.data.model.CastMember
import com.example.data.model.DownloadStatus
import com.example.data.model.CategoryScope
import com.example.data.model.Episode
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.data.model.RelatedVideo
import com.example.data.model.VideoSourceType
import com.example.data.remote.TmdbAutoFillResult
import com.example.data.remote.TmdbCastRepository
import com.example.data.remote.TmdbSearchMatch
import com.example.data.repository.AppUserDirectoryEntry
import com.example.ui.MainViewModel
import com.example.ui.Screen
import com.example.ui.components.rememberPosterImageRequest
import com.example.ui.theme.*
import com.example.util.FirebaseCloudUploadResult
import com.example.util.LocalMediaStorage
import com.example.util.MediaUrlResolver
import com.google.firebase.storage.UploadTask
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class AdminTab {
    ADDING_CONTENT,
    ADDED_CONTENT,
    DOWNLOADS,
    USERS
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminContent(viewModel: MainViewModel) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val allCatalogItems by viewModel.mediaRepository.allCatalogFlow.collectAsState()
    val trendingItems by viewModel.mediaRepository.trendingFlow.collectAsState()
    val adminCategories by viewModel.mediaRepository.categoriesFlow.collectAsState()
    val isOnline by viewModel.isDeviceOnline.collectAsState()
    val adminVodCatalogItems = remember(allCatalogItems) {
        allCatalogItems.filter { !it.isLive && it.type != MediaType.LIVE_TV }
    }
    val adminAddedIds by viewModel.mediaRepository.adminAddedIdsFlow.collectAsState()
    val adminAddedCount = adminVodCatalogItems.size
    val announcement by viewModel.mediaRepository.announcement.collectAsState()
    val adminDownloads by viewModel.fastDownloads.collectAsState()
    val adminLiveChannels by viewModel.mediaRepository.liveChannelsFlow.collectAsState()
    val adminUsers by viewModel.adminUsers.collectAsState()
    val deletedIds by viewModel.mediaRepository.deletedIds.collectAsState()
    val listState = rememberLazyListState()

    var activeAdminTab by remember { mutableStateOf(AdminTab.ADDING_CONTENT) }
    var usersSearchQuery by remember { mutableStateOf("") }
    var pendingDeleteUser by remember { mutableStateOf<AppUserDirectoryEntry?>(null) }
    var gcsBucketInput by remember { mutableStateOf(LocalMediaStorage.getConfiguredGcsBucket(context)) }
    var showGcsConfigPanel by remember { mutableStateOf(false) }

    // Form state for adding or editing VOD content (persisted in viewModel.adminEditorDraft across Test Source preview)
    val initialDraft = remember { viewModel.adminEditorDraft }
    var editingItemId by remember { mutableStateOf(initialDraft.editingItemId) }
    var selectedMediaType by remember { mutableStateOf(initialDraft.selectedMediaType) }
    var mediaTitle by remember { mutableStateOf(initialDraft.mediaTitle) }
    var mediaGenres by remember { mutableStateOf(initialDraft.mediaGenres) }
    var mediaYear by remember { mutableStateOf(initialDraft.mediaYear) }
    var mediaReleaseDate by remember { mutableStateOf(initialDraft.mediaReleaseDate) }
    var mediaRating by remember { mutableStateOf(initialDraft.mediaRating) }
    var mediaDuration by remember { mutableStateOf(initialDraft.mediaDuration) }
    var mediaLanguage by remember { mutableStateOf(initialDraft.mediaLanguage) }
    var mediaDirector by remember { mutableStateOf(initialDraft.mediaDirector) }
    var mediaProducers by remember { mutableStateOf(initialDraft.mediaProducers) }
    var mediaProvider by remember { mutableStateOf(initialDraft.mediaProvider) }
    var mediaPosterUrl by remember { mutableStateOf(initialDraft.mediaPosterUrl) }
    var mediaBackdropUrl by remember { mutableStateOf(initialDraft.mediaBackdropUrl) }
    var mediaVideoUrl by remember { mutableStateOf(initialDraft.mediaVideoUrl) }
    var mediaSourceType by remember { mutableStateOf(initialDraft.mediaSourceType) }
    var mediaExternalPackageName by remember { mutableStateOf(initialDraft.mediaExternalPackageName) }
    var mediaFallbackUrl by remember { mutableStateOf(initialDraft.mediaFallbackUrl) }
    var mediaTmdbId by remember { mutableStateOf(initialDraft.mediaTmdbId) }
    var mediaKind by remember { mutableStateOf(initialDraft.mediaKind) }
    var mediaRelatedVideos by remember { mutableStateOf(initialDraft.mediaRelatedVideos) }
    var showWebGrabberDialog by remember { mutableStateOf(false) }
    var showInstalledAppsDialog by remember { mutableStateOf(false) }
    var lastAutoFilledSignature by remember { mutableStateOf(initialDraft.lastAutoFilledSignature) }
    var lastAutoPosterUrl by remember { mutableStateOf(initialDraft.lastAutoPosterUrl) }
    var selectedVideoFileInfo by remember { mutableStateOf(initialDraft.selectedVideoFileInfo) }
    var selectedPosterInfo by remember { mutableStateOf(initialDraft.selectedPosterInfo) }
    var mediaSynopsis by remember { mutableStateOf(initialDraft.mediaSynopsis) }
    var mediaCast by remember { mutableStateOf(initialDraft.mediaCast) }
    var castMembers by remember { mutableStateOf(initialDraft.castMembers) }
    var isFetchingTmdbCast by remember { mutableStateOf(false) }
    var tmdbAutoFillNote by remember { mutableStateOf<String?>(null) }
    var tmdbMatchedResult by remember { mutableStateOf<TmdbAutoFillResult?>(null) }
    var tmdbSearchCandidates by remember { mutableStateOf<List<TmdbSearchMatch>>(emptyList()) }
    var showTmdbMatchPicker by remember { mutableStateOf(false) }
    var tmdbPickerTitleQuery by remember { mutableStateOf("") }
    var selectedTmdbMatchKey by remember { mutableStateOf<String?>(null) }
    var lastCandidateSearchSig by remember { mutableStateOf("") }
    var isTitleFieldFocused by remember { mutableStateOf(false) }
    var hasEditedTitleSinceFocus by remember { mutableStateOf(false) }
    var titleCompleteTrigger by remember { mutableIntStateOf(0) }
    var suppressAutoTmdbTitle by remember { mutableStateOf(initialDraft.suppressAutoTmdbTitle) }
    var manualTmdbTrigger by remember { mutableIntStateOf(0) }
    var showAddActorDialog by remember { mutableStateOf(false) }
    var newActorName by remember { mutableStateOf("") }
    var newActorRole by remember { mutableStateOf("") }
    var newActorImageUrl by remember { mutableStateOf("") }
    var showFirstOnHome by remember { mutableStateOf(initialDraft.showFirstOnHome) }
    var selectedCategories by remember { mutableStateOf(initialDraft.selectedCategories) }
    var pinSection by remember { mutableStateOf(initialDraft.pinSection) }
    var pinOrder by remember { mutableIntStateOf(initialDraft.pinOrder.coerceIn(1, 20)) }

    var isCopyingPoster by remember { mutableStateOf(false) }
    var isSavingMedia by remember { mutableStateOf(false) }
    var isUploadingVideo by remember { mutableStateOf(false) }
    var videoUploadProgress by remember { mutableFloatStateOf(0f) }
    var videoUploadStatusText by remember { mutableStateOf("") }
    var activeVideoUploadTask by remember { mutableStateOf<UploadTask?>(null) }

    // Multi-part Short Drama Episodes Builder state
    var dramaParts by remember { mutableStateOf(initialDraft.dramaParts) }

    LaunchedEffect(
        editingItemId,
        selectedMediaType,
        mediaTitle,
        mediaGenres,
        mediaYear,
        mediaReleaseDate,
        mediaRating,
        mediaDuration,
        mediaLanguage,
        mediaDirector,
        mediaProducers,
        mediaProvider,
        mediaPosterUrl,
        mediaBackdropUrl,
        mediaVideoUrl,
        mediaSourceType,
        mediaExternalPackageName,
        mediaFallbackUrl,
        mediaTmdbId,
        mediaKind,
        mediaRelatedVideos,
        lastAutoFilledSignature,
        lastAutoPosterUrl,
        selectedVideoFileInfo,
        selectedPosterInfo,
        mediaSynopsis,
        mediaCast,
        castMembers,
        suppressAutoTmdbTitle,
        showFirstOnHome,
        selectedCategories,
        pinSection,
        pinOrder,
        dramaParts
    ) {
        viewModel.updateAdminEditorDraft(
            com.example.ui.AdminEditorDraft(
                editingItemId = editingItemId,
                selectedMediaType = selectedMediaType,
                mediaTitle = mediaTitle,
                mediaGenres = mediaGenres,
                mediaYear = mediaYear,
                mediaReleaseDate = mediaReleaseDate,
                mediaRating = mediaRating,
                mediaDuration = mediaDuration,
                mediaLanguage = mediaLanguage,
                mediaDirector = mediaDirector,
                mediaProducers = mediaProducers,
                mediaProvider = mediaProvider,
                mediaPosterUrl = mediaPosterUrl,
                mediaBackdropUrl = mediaBackdropUrl,
                mediaVideoUrl = mediaVideoUrl,
                mediaSourceType = mediaSourceType,
                mediaExternalPackageName = mediaExternalPackageName,
                mediaFallbackUrl = mediaFallbackUrl,
                mediaTmdbId = mediaTmdbId,
                mediaKind = mediaKind,
                mediaRelatedVideos = mediaRelatedVideos,
                lastAutoFilledSignature = lastAutoFilledSignature,
                lastAutoPosterUrl = lastAutoPosterUrl,
                selectedVideoFileInfo = selectedVideoFileInfo,
                selectedPosterInfo = selectedPosterInfo,
                mediaSynopsis = mediaSynopsis,
                mediaCast = mediaCast,
                castMembers = castMembers,
                suppressAutoTmdbTitle = suppressAutoTmdbTitle,
                showFirstOnHome = showFirstOnHome,
                selectedCategories = selectedCategories,
                pinSection = pinSection,
                pinOrder = pinOrder,
                dramaParts = dramaParts
            )
        )
    }

    var newAnnouncementTitle by remember { mutableStateOf(announcement.title) }
    var newAnnouncementMsg by remember { mutableStateOf(announcement.message) }
    var newAnnouncementActive by remember { mutableStateOf(announcement.active) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var lastSavedMediaItem by remember { mutableStateOf<MediaItem?>(null) }

    LaunchedEffect(announcement.id, announcement.title, announcement.message, announcement.active) {
        newAnnouncementTitle = announcement.title
        newAnnouncementMsg = announcement.message
        newAnnouncementActive = announcement.active
    }

    fun applyTmdbAutoFillResult(
        fetched: TmdbAutoFillResult,
        cleanTitle: String,
        forceOverwrite: Boolean
    ) {
        tmdbMatchedResult = fetched
        val isManualOrNewLookup = forceOverwrite ||
            manualTmdbTrigger > 0 ||
            !lastAutoFilledSignature.equals("${cleanTitle.lowercase()}_${selectedMediaType.name}", ignoreCase = true)
        lastAutoFilledSignature = "${cleanTitle.lowercase()}_${selectedMediaType.name}"

        if (fetched.tmdbId > 0) {
            mediaTmdbId = fetched.tmdbId
        }
        if (fetched.mediaKind.isNotBlank()) {
            mediaKind = fetched.mediaKind
        }
        if (fetched.castMembers.isNotEmpty() || forceOverwrite) {
            val distinctCast = fetched.castMembers.distinctBy { it.name.trim().lowercase() }
            castMembers = distinctCast
            mediaCast = distinctCast.joinToString(", ") { it.name }
        }
        if (fetched.posterUrl.isNotBlank() &&
            (mediaPosterUrl.isBlank() || mediaPosterUrl == lastAutoPosterUrl || manualTmdbTrigger > 0 || forceOverwrite)
        ) {
            mediaPosterUrl = fetched.posterUrl
            lastAutoPosterUrl = fetched.posterUrl
            selectedPosterInfo = "Auto-detected poster"
        }
        if (fetched.backdropUrl.isNotBlank() && (mediaBackdropUrl.isBlank() || isManualOrNewLookup)) {
            mediaBackdropUrl = fetched.backdropUrl
        }
        if (fetched.duration.isNotBlank() &&
            (mediaDuration.isBlank() || mediaDuration == "2h 15m" || isManualOrNewLookup)
        ) {
            mediaDuration = fetched.duration
        }
        if (fetched.director.isNotBlank() && (mediaDirector.isBlank() || isManualOrNewLookup)) {
            mediaDirector = fetched.director
        } else if (forceOverwrite) {
            mediaDirector = ""
        }
        if (fetched.producers.isNotEmpty() && (mediaProducers.isBlank() || isManualOrNewLookup)) {
            mediaProducers = fetched.producers.joinToString(", ")
        } else if (forceOverwrite) {
            mediaProducers = ""
        }
        if (fetched.language.isNotBlank() && (mediaLanguage.isBlank() || isManualOrNewLookup)) {
            mediaLanguage = fetched.language
        }
        if (fetched.releaseDate.isNotBlank() && (mediaReleaseDate.isBlank() || isManualOrNewLookup)) {
            mediaReleaseDate = fetched.releaseDate
        }
        if (fetched.releaseYear.isNotBlank() && (mediaYear == "2026" || mediaYear.isBlank() || isManualOrNewLookup)) {
            mediaYear = fetched.releaseYear
        }
        if (fetched.rating != null && (mediaRating == "9.2" || mediaRating.isBlank() || isManualOrNewLookup)) {
            mediaRating = fetched.rating.toString()
        }
        if (fetched.genres.isNotEmpty() && (mediaGenres == "Action, Thriller" || mediaGenres.isBlank() || isManualOrNewLookup)) {
            mediaGenres = fetched.genres.joinToString(", ")
        }
        if (fetched.overview.isNotBlank() && (mediaSynopsis.isBlank() || isManualOrNewLookup)) {
            mediaSynopsis = fetched.overview
        }
        if (fetched.relatedVideos.isNotEmpty() || forceOverwrite) {
            mediaRelatedVideos = fetched.relatedVideos
        }

        val summaryParts = buildList {
            if (fetched.releaseYear.isNotBlank()) add(fetched.releaseYear)
            if (fetched.duration.isNotBlank()) add(fetched.duration)
            if (fetched.director.isNotBlank()) add("Dir: ${fetched.director}")
            if (fetched.castMembers.isNotEmpty()) add("${fetched.castMembers.size} Actors")
        }
        tmdbAutoFillNote = if (summaryParts.isNotEmpty()) {
            "Auto-detected (${fetched.matchedTitle}): ${summaryParts.joinToString(" • ")}"
        } else {
            "Matched '${fetched.matchedTitle}'"
        }
    }

    suspend fun handleTmdbMatchesOutcome(
        matches: List<TmdbSearchMatch>,
        cleanTitle: String,
        expectedSig: String,
        titleCompleted: Boolean,
        forceOverwrite: Boolean
    ) {
        val normalizedQuery = normalizeTmdbTitleForMatch(cleanTitle)
        val exactMatches = matches.filter {
            normalizeTmdbTitleForMatch(it.matchedTitle) == normalizedQuery
        }

        when {
            matches.isEmpty() -> {
                isFetchingTmdbCast = false
                tmdbSearchCandidates = emptyList()
                lastCandidateSearchSig = expectedSig
                showTmdbMatchPicker = false
                tmdbMatchedResult = null
                tmdbAutoFillNote = if (titleCompleted) {
                    "No TMDB match found for '$cleanTitle'"
                } else {
                    null
                }
            }
            exactMatches.size == 1 || (exactMatches.isEmpty() && matches.size == 1) -> {
                val singleMatch = exactMatches.firstOrNull() ?: matches.first()
                tmdbSearchCandidates = matches
                tmdbPickerTitleQuery = cleanTitle
                lastCandidateSearchSig = expectedSig
                showTmdbMatchPicker = false
                val targetKey = "${singleMatch.resolvedMediaKind}_${singleMatch.tmdbId}"
                val alreadyLoadedSame = selectedTmdbMatchKey == targetKey &&
                    lastAutoFilledSignature.equals(expectedSig, ignoreCase = true) &&
                    !forceOverwrite
                if (alreadyLoadedSame) {
                    isFetchingTmdbCast = false
                    return
                }
                selectedTmdbMatchKey = targetKey
                val fetched = try {
                    viewModel.fetchTmdbAutoFillForMatch(singleMatch)
                } catch (_: Throwable) {
                    null
                }
                isFetchingTmdbCast = false
                if (fetched != null) {
                    applyTmdbAutoFillResult(fetched, cleanTitle = cleanTitle, forceOverwrite = forceOverwrite)
                } else {
                    tmdbMatchedResult = null
                    tmdbAutoFillNote = null
                }
            }
            else -> {
                isFetchingTmdbCast = false
                tmdbSearchCandidates = matches
                tmdbPickerTitleQuery = cleanTitle
                lastCandidateSearchSig = expectedSig
                lastAutoFilledSignature = expectedSig
                val sameTitleCount = exactMatches.size
                tmdbAutoFillNote = if (sameTitleCount >= 2) {
                    if (titleCompleted) {
                        "$sameTitleCount movies titled '$cleanTitle' — choose the right one"
                    } else {
                        "$sameTitleCount movies titled '$cleanTitle' — finish title & tap Done or Choose"
                    }
                } else {
                    if (titleCompleted) {
                        "${matches.size} matches found on TMDB — choose the right movie"
                    } else {
                        "${matches.size} matches found — finish title & tap Done or Choose"
                    }
                }
                if (titleCompleted) {
                    showTmdbMatchPicker = true
                }
            }
        }
    }

    // Quiet background lookup while typing: auto-fills ONLY when a single movie matches the title;
    // never interrupts typing with a popup dialog until the full title is completed.
    LaunchedEffect(mediaTitle, selectedMediaType, manualTmdbTrigger, isOnline) {
        if (!isOnline) {
            isFetchingTmdbCast = false
            tmdbMatchedResult = null
            tmdbAutoFillNote = null
            tmdbSearchCandidates = emptyList()
            lastCandidateSearchSig = ""
            showTmdbMatchPicker = false
            return@LaunchedEffect
        }
        val cleanTitle = mediaTitle.trim()
        if (cleanTitle.length < 2) {
            isFetchingTmdbCast = false
            tmdbMatchedResult = null
            tmdbAutoFillNote = null
            tmdbSearchCandidates = emptyList()
            lastCandidateSearchSig = ""
            showTmdbMatchPicker = false
            return@LaunchedEffect
        }
        val suppressed = suppressAutoTmdbTitle
        if (suppressed != null && suppressed.equals(cleanTitle, ignoreCase = true) && manualTmdbTrigger == 0) {
            return@LaunchedEffect
        }
        val expectedSig = "${cleanTitle.lowercase()}_${selectedMediaType.name}"
        if (manualTmdbTrigger == 0 && lastAutoFilledSignature.equals(expectedSig, ignoreCase = true)) {
            return@LaunchedEffect
        }
        suppressAutoTmdbTitle = null
        val isManual = manualTmdbTrigger > 0
        if (!isManual) {
            delay(650L)
        }
        isFetchingTmdbCast = true
        val matches = try {
            viewModel.searchTmdbMatchesForTitle(cleanTitle, selectedMediaType)
        } catch (_: Throwable) {
            emptyList()
        }
        handleTmdbMatchesOutcome(
            matches = matches,
            cleanTitle = cleanTitle,
            expectedSig = expectedSig,
            titleCompleted = isManual || !isTitleFieldFocused,
            forceOverwrite = isManual
        )
    }

    // Fired when Admin finishes the full title (keyboard Search/Done, focus leaves title field, or search icon tapped)
    LaunchedEffect(titleCompleteTrigger) {
        if (titleCompleteTrigger == 0) return@LaunchedEffect
        if (!isOnline) return@LaunchedEffect
        val cleanTitle = mediaTitle.trim()
        if (cleanTitle.length < 2) return@LaunchedEffect
        val expectedSig = "${cleanTitle.lowercase()}_${selectedMediaType.name}"
        suppressAutoTmdbTitle = null
        val matches = if (lastCandidateSearchSig.equals(expectedSig, ignoreCase = true) && tmdbSearchCandidates.isNotEmpty()) {
            tmdbSearchCandidates
        } else {
            isFetchingTmdbCast = true
            try {
                viewModel.searchTmdbMatchesForTitle(cleanTitle, selectedMediaType)
            } catch (_: Throwable) {
                emptyList()
            }
        }
        handleTmdbMatchesOutcome(
            matches = matches,
            cleanTitle = cleanTitle,
            expectedSig = expectedSig,
            titleCompleted = true,
            forceOverwrite = false
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                activeVideoUploadTask?.cancel()
            } catch (_: Throwable) {}
        }
    }

    var catalogSearchQuery by remember { mutableStateOf("") }
    var catalogTypeFilter by remember { mutableStateOf("ALL") }

    fun resetEditorForm() {
        try {
            activeVideoUploadTask?.cancel()
        } catch (_: Throwable) {}
        activeVideoUploadTask = null
        isUploadingVideo = false
        videoUploadProgress = 0f
        videoUploadStatusText = ""
        dramaParts = emptyList()
        editingItemId = null
        suppressAutoTmdbTitle = null
        lastAutoFilledSignature = ""
        lastAutoPosterUrl = ""
        mediaTitle = ""
        mediaGenres = "Action, Thriller"
        mediaYear = "2026"
        mediaReleaseDate = ""
        mediaRating = "9.2"
        mediaDuration = "2h 15m"
        mediaLanguage = ""
        mediaDirector = ""
        mediaProducers = ""
        mediaProvider = "Xtream"
        mediaPosterUrl = ""
        mediaBackdropUrl = ""
        mediaVideoUrl = ""
        mediaSourceType = VideoSourceType.DIRECT_URL
        mediaExternalPackageName = ""
        mediaFallbackUrl = ""
        mediaTmdbId = null
        mediaKind = ""
        mediaRelatedVideos = emptyList()
        selectedPosterInfo = null
        selectedVideoFileInfo = null
        mediaSynopsis = ""
        mediaCast = ""
        castMembers = emptyList()
        tmdbAutoFillNote = null
        tmdbMatchedResult = null
        tmdbSearchCandidates = emptyList()
        showTmdbMatchPicker = false
        tmdbPickerTitleQuery = ""
        selectedTmdbMatchKey = null
        lastCandidateSearchSig = ""
        hasEditedTitleSinceFocus = false
        showFirstOnHome = true
        selectedCategories = emptyList()
        pinSection = "HERO"
        pinOrder = 1
        viewModel.clearAdminEditorDraft()
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            LocalMediaStorage.tryTakePersistableReadPermission(context, uri)
            isCopyingPoster = true
            val name = LocalMediaStorage.resolveDisplayName(context, uri) ?: "Gallery Image"
            statusMessage = "Uploading poster '$name' to Google Cloud Storage..."
            scope.launch {
                val uploadResult = LocalMediaStorage.uploadPosterContentUriToFirebaseStorage(
                    context = context,
                    sourceUri = uri,
                    subfolder = "posters",
                    prefix = "poster",
                    ensureAuth = { viewModel.ensureFirebaseAuthSession() },
                    onProgress = { _ -> }
                )
                isCopyingPoster = false
                when (uploadResult) {
                    is FirebaseCloudUploadResult.Success -> {
                        mediaPosterUrl = uploadResult.downloadUrl
                        selectedPosterInfo = "$name • Google Cloud Storage (0 MB Load)"
                        statusMessage = "Poster uploaded to Google Cloud Storage (0 MB mobile storage)!"
                    }
                    is FirebaseCloudUploadResult.Failure -> {
                        val localFallback = LocalMediaStorage.copyUriToPersistentStorage(
                            context = context,
                            sourceUri = uri,
                            subfolder = "posters",
                            prefix = "poster",
                            defaultExtension = "jpg"
                        )
                        localFallback.fold(
                            onSuccess = { localUri ->
                                mediaPosterUrl = localUri
                                selectedPosterInfo = "$name • This device only (Cloud Storage blocked)"
                                statusMessage = "Poster saved on this device ONLY — link Cloud Admin or paste a web URL so all devices see it."
                            },
                            onFailure = {
                                statusMessage = "Could not read selected poster image."
                            }
                        )
                    }
                }
            }
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            LocalMediaStorage.tryTakePersistableReadPermission(context, uri)
            try {
                activeVideoUploadTask?.cancel()
            } catch (_: Throwable) {}
            val displayName = LocalMediaStorage.resolveDisplayName(context, uri) ?: "Gallery Video"
            if (mediaTitle.isBlank()) {
                mediaTitle = displayName.substringBeforeLast('.').ifBlank { "Gallery Video" }
            }
            isUploadingVideo = true
            videoUploadProgress = 0f
            videoUploadStatusText = "Uploading '$displayName' to Google Cloud Storage..."
            statusMessage = "Uploading '$displayName' to Google Cloud Storage..."

            scope.launch {
                val uploadResult = LocalMediaStorage.uploadVideoContentUriToFirebaseStorage(
                    context = context,
                    sourceUri = uri,
                    subfolder = "videos",
                    prefix = "video",
                    ensureAuth = { viewModel.ensureFirebaseAuthSession() },
                    onTaskCreated = { task -> activeVideoUploadTask = task },
                    onProgress = { fraction, transferred, total ->
                        videoUploadProgress = fraction
                        val pct = (fraction * 100).toInt().coerceIn(0, 100)
                        videoUploadStatusText = if (total > 0L) {
                            "Google Cloud Storage... $pct% (${LocalMediaStorage.formatBytes(transferred)} / ${LocalMediaStorage.formatBytes(total)})"
                        } else {
                            "Google Cloud Storage... ${LocalMediaStorage.formatBytes(transferred)}"
                        }
                    }
                )
                activeVideoUploadTask = null
                when (uploadResult) {
                    is FirebaseCloudUploadResult.Success -> {
                        isUploadingVideo = false
                        mediaVideoUrl = uploadResult.downloadUrl
                        selectedVideoFileInfo = if (LocalMediaStorage.isFirebaseStorageUrl(uploadResult.downloadUrl)) {
                            "Firebase Cloud Permanent • $displayName (0 MB Phone Storage)"
                        } else {
                            "Google Cloud Storage • $displayName (0 MB Phone Load — Safe to delete from mobile)"
                        }
                        videoUploadProgress = 1f
                        videoUploadStatusText = "Saved on Google Cloud Storage!"
                        statusMessage = "Uploaded '$displayName' to Google Cloud Storage (${LocalMediaStorage.formatBytes(uploadResult.uploadedBytes)}). You can safely delete it from your phone!"
                    }
                    is FirebaseCloudUploadResult.Failure -> {
                        isUploadingVideo = false
                        videoUploadProgress = 0f
                        videoUploadStatusText = ""
                        statusMessage = "Cloud storage bucket unavailable for '$displayName'. Zero local video files are saved — paste a direct .m3u8/.mp4 cloud URL or configure Google Cloud Storage."
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XtreamBlack)
            .statusBarsPadding()
    ) {
        // Admin Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = { viewModel.navigateTo(Screen.HOME) },
                    modifier = Modifier
                        .size(48.dp)
                        .background(XtreamSurfaceElevated, CircleShape)
                        .testTag("admin_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Home",
                        tint = Color.White
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column {
                    Text(
                        text = "Admin Console",
                        style = MaterialTheme.typography.titleMedium,
                        color = XtreamGoldLight,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = "Catalog & Cloud Streaming Authority",
                        style = MaterialTheme.typography.labelSmall,
                        color = LiveGreen,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    onClick = { viewModel.navigateTo(Screen.HOME) },
                    color = XtreamSurfaceElevated,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, XtreamAmber.copy(alpha = 0.6f)),
                    modifier = Modifier.testTag("admin_preview_home_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Home, contentDescription = null, tint = XtreamAmber, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Home", color = XtreamAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                TextButton(
                    onClick = { viewModel.logoutAdmin() },
                    modifier = Modifier.testTag("admin_lock_button")
                ) {
                    Text("Log Out", color = Color(0xFFFF5252), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        // Tabs & Filters
        val filteredUsers = remember(adminUsers, usersSearchQuery) {
            val q = usersSearchQuery.trim()
            if (q.isBlank()) adminUsers
            else adminUsers.filter { user ->
                user.username.contains(q, ignoreCase = true) ||
                    user.email.contains(q, ignoreCase = true) ||
                    user.membership.contains(q, ignoreCase = true) ||
                    user.authMethod.contains(q, ignoreCase = true)
            }
        }

        val filteredCatalogItems = remember(adminVodCatalogItems, catalogSearchQuery, catalogTypeFilter, adminAddedIds, trendingItems) {
            val trendingIds = trendingItems.map { it.id }.toSet()
            val q = catalogSearchQuery.trim()
            val baseList = when (catalogTypeFilter) {
                "TRENDING" -> trendingItems
                "ADMIN_ADDED" -> adminVodCatalogItems.filter { adminAddedIds.contains(it.id) || it.id.startsWith("admin_") }
                "MOVIE" -> adminVodCatalogItems.filter { it.type == MediaType.MOVIE }
                "SHORT_DRAMA" -> adminVodCatalogItems.filter { it.type == MediaType.SHORT_DRAMA }
                else -> adminVodCatalogItems
            }
            if (q.isBlank()) baseList
            else baseList.filter { item ->
                item.title.contains(q, ignoreCase = true) ||
                    item.provider.contains(q, ignoreCase = true) ||
                    item.year.contains(q, ignoreCase = true) ||
                    item.mediaKind.contains(q, ignoreCase = true) ||
                    item.synopsis.contains(q, ignoreCase = true) ||
                    item.genres.any { it.contains(q, ignoreCase = true) } ||
                    item.cast.any { it.contains(q, ignoreCase = true) } ||
                    item.castMembers.any {
                        it.name.contains(q, ignoreCase = true) ||
                            it.role.contains(q, ignoreCase = true)
                    }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                onClick = {
                    activeAdminTab = AdminTab.ADDING_CONTENT
                    scope.launch { listState.scrollToItem(0) }
                },
                color = if (activeAdminTab == AdminTab.ADDING_CONTENT) XtreamAmber else XtreamSurfaceCard,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (activeAdminTab == AdminTab.ADDING_CONTENT) XtreamAmber else XtreamBorder),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("admin_tab_adding")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (editingItemId != null) Icons.Default.Edit else Icons.Default.Add,
                        contentDescription = null,
                        tint = if (activeAdminTab == AdminTab.ADDING_CONTENT) Color.Black else XtreamAmber,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = if (editingItemId != null) "Edit" else "Add",
                        color = if (activeAdminTab == AdminTab.ADDING_CONTENT) Color.Black else XtreamTextPrimary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                onClick = {
                    activeAdminTab = AdminTab.ADDED_CONTENT
                    scope.launch { listState.scrollToItem(0) }
                },
                color = if (activeAdminTab == AdminTab.ADDED_CONTENT) XtreamAmber else XtreamSurfaceCard,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (activeAdminTab == AdminTab.ADDED_CONTENT) XtreamAmber else XtreamBorder),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("admin_tab_added")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Movie,
                        contentDescription = null,
                        tint = if (activeAdminTab == AdminTab.ADDED_CONTENT) Color.Black else XtreamGoldLight,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "Added ($adminAddedCount)",
                        color = if (activeAdminTab == AdminTab.ADDED_CONTENT) Color.Black else XtreamTextPrimary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                onClick = {
                    activeAdminTab = AdminTab.DOWNLOADS
                    scope.launch { listState.scrollToItem(0) }
                },
                color = if (activeAdminTab == AdminTab.DOWNLOADS) XtreamAmber else XtreamSurfaceCard,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (activeAdminTab == AdminTab.DOWNLOADS) XtreamAmber else XtreamBorder),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("admin_tab_downloads")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "Downloads and Usage Stats Tab",
                        tint = if (activeAdminTab == AdminTab.DOWNLOADS) Color.Black else XtreamAmber,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "Downloads (${adminDownloads.size})",
                        color = if (activeAdminTab == AdminTab.DOWNLOADS) Color.Black else XtreamTextPrimary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                onClick = {
                    activeAdminTab = AdminTab.USERS
                    scope.launch { listState.scrollToItem(0) }
                },
                color = if (activeAdminTab == AdminTab.USERS) XtreamAmber else XtreamSurfaceCard,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (activeAdminTab == AdminTab.USERS) XtreamAmber else XtreamBorder),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("admin_tab_users")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Group,
                        contentDescription = null,
                        tint = if (activeAdminTab == AdminTab.USERS) Color.Black else XtreamAmber,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "Users (${adminUsers.size})",
                        color = if (activeAdminTab == AdminTab.USERS) Color.Black else XtreamTextPrimary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .testTag("admin_catalog_lazy_column"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // Status Notification Banner
            if (statusMessage != null) {
                item(key = "admin_status_banner") {
                    val isWarningStatus = statusMessage.orEmpty().contains("failed", ignoreCase = true) ||
                        statusMessage.orEmpty().contains("ONLY", ignoreCase = false)
                    val bannerBg = if (isWarningStatus) Color(0xFF331B12) else Color(0xFF1B3820)
                    val bannerAccent = if (isWarningStatus) Color(0xFFFFB74D) else LiveGreen
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .testTag("admin_status_banner"),
                        color = bannerBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, bannerAccent.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = statusMessage ?: "",
                                color = bannerAccent,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            val savedItem = lastSavedMediaItem
                            if (savedItem != null) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = { viewModel.openPlayer(savedItem) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = XtreamAmber,
                                        contentColor = Color.Black
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("admin_play_last_saved_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Play Saved Content",
                                        tint = Color.Black,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Play Now",
                                        color = Color.Black,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (activeAdminTab == AdminTab.ADDING_CONTENT) {
                item(key = "admin_manage_categories_item") {
                    AdminManageCategoriesCard(
                        categories = adminCategories,
                        onSaveCategory = { name, scopeChoice, existingCatId ->
                            viewModel.adminSaveCategory(name, scopeChoice, existingCatId) { _, msg ->
                                statusMessage = msg
                            }
                        },
                        onDeleteCategory = { cat ->
                            viewModel.adminDeleteCategory(cat) { msg ->
                                selectedCategories = selectedCategories.filterNot { it.equals(cat.name, ignoreCase = true) }
                                statusMessage = msg
                            }
                        },
                        onMoveCategory = { cat, moveUp ->
                            viewModel.adminMoveCategory(cat, moveUp) { msg ->
                                statusMessage = msg
                            }
                        },
                        onMoveCategoryToPosition = { cat, targetPos ->
                            viewModel.adminMoveCategoryToPosition(cat, targetPos) { msg ->
                                statusMessage = msg
                            }
                        },
                        onRestoreDefaultCategories = {
                            viewModel.adminRestoreDefaultCategories { msg ->
                                statusMessage = msg
                            }
                        }
                    )
                }

                // Media Creator & Editor
                item(key = "admin_creator_card") {
                    val isEditing = editingItemId != null
                    Column(modifier = Modifier.padding(top = 4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = if (isEditing) Icons.Default.Edit else Icons.Default.Movie,
                                    contentDescription = null,
                                    tint = XtreamAmber,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isEditing) "Edit Content Details" else "Add Content (Movie or Short Drama)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isEditing) XtreamGoldLight else XtreamTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (isEditing) {
                                TextButton(
                                    onClick = {
                                        resetEditorForm()
                                        statusMessage = "Edit cancelled."
                                    },
                                    modifier = Modifier.testTag("admin_cancel_edit_button")
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = null, tint = Color(0xFFFF6961), modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Cancel", color = Color(0xFFFF6961), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.dp, XtreamBorder, RoundedCornerShape(16.dp)),
                            color = XtreamSurfaceCard
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "Select Content Type:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = XtreamTextSecondary,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = selectedMediaType == MediaType.MOVIE,
                                        onClick = { selectedMediaType = MediaType.MOVIE },
                                        label = { Text("Movie") },
                                        leadingIcon = { Icon(Icons.Default.Movie, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        modifier = Modifier.testTag("admin_type_MOVIE")
                                    )
                                    FilterChip(
                                        selected = selectedMediaType == MediaType.SHORT_DRAMA,
                                        onClick = { selectedMediaType = MediaType.SHORT_DRAMA },
                                        label = { Text("Short Drama") },
                                        leadingIcon = { Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        modifier = Modifier.testTag("admin_type_SHORT_DRAMA")
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                OutlinedTextField(
                                    value = mediaTitle,
                                    onValueChange = {
                                        mediaTitle = it
                                        hasEditedTitleSinceFocus = true
                                    },
                                    label = {
                                        Text(
                                            if (isOnline) "Content Title (Press Done to Search TMDB)"
                                            else "Content Title"
                                        )
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(
                                        onSearch = {
                                            hasEditedTitleSinceFocus = false
                                            focusManager.clearFocus()
                                            if (isOnline && mediaTitle.trim().length >= 2) {
                                                titleCompleteTrigger += 1
                                            }
                                        }
                                    ),
                                    trailingIcon = {
                                        if (isOnline && isFetchingTmdbCast) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                color = XtreamAmber,
                                                strokeWidth = 2.dp
                                            )
                                        } else if (isOnline && mediaTitle.trim().length >= 2) {
                                            IconButton(
                                                onClick = {
                                                    hasEditedTitleSinceFocus = false
                                                    focusManager.clearFocus()
                                                    titleCompleteTrigger += 1
                                                },
                                                modifier = Modifier.testTag("admin_tmdb_title_search_btn")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Search,
                                                    contentDescription = "Search TMDB for title",
                                                    tint = XtreamAmber
                                                )
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 6.dp)
                                        .onFocusChanged { focusState ->
                                            val hadFocus = isTitleFieldFocused
                                            isTitleFieldFocused = focusState.isFocused
                                            if (hadFocus && !focusState.isFocused && hasEditedTitleSinceFocus) {
                                                hasEditedTitleSinceFocus = false
                                                if (isOnline && mediaTitle.trim().length >= 2) {
                                                    titleCompleteTrigger += 1
                                                }
                                            }
                                        }
                                        .testTag("admin_media_title_input"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = XtreamAmber,
                                        unfocusedBorderColor = XtreamBorder,
                                        focusedTextColor = XtreamTextPrimary,
                                        unfocusedTextColor = XtreamTextPrimary
                                    )
                                )

                                // Automatic TMDB Starring Actors Status + Quick Info Apply
                                if (isOnline && (isFetchingTmdbCast || tmdbAutoFillNote != null)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AutoAwesome,
                                                contentDescription = null,
                                                tint = XtreamAmber,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (isFetchingTmdbCast) {
                                                    "Fetching starring actors & roles..."
                                                } else {
                                                    tmdbAutoFillNote.orEmpty()
                                                },
                                                color = XtreamGoldLight,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (tmdbSearchCandidates.size >= 2) {
                                            val exactCount = remember(tmdbSearchCandidates, tmdbPickerTitleQuery) {
                                                val norm = normalizeTmdbTitleForMatch(tmdbPickerTitleQuery.ifBlank { mediaTitle })
                                                tmdbSearchCandidates.count { normalizeTmdbTitleForMatch(it.matchedTitle) == norm }
                                            }
                                            val chipCount = if (exactCount >= 2) exactCount else tmdbSearchCandidates.size
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                onClick = { showTmdbMatchPicker = true },
                                                color = XtreamAmber.copy(alpha = 0.22f),
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(0.9.dp, XtreamAmber.copy(alpha = 0.75f)),
                                                modifier = Modifier
                                                    .heightIn(min = 36.dp)
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("admin_choose_tmdb_match_btn")
                                            ) {
                                                Text(
                                                    text = "Choose ($chipCount)",
                                                    color = XtreamGoldLight,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                                )
                                            }
                                        }
                                        val match = tmdbMatchedResult
                                        if (match != null && match.posterUrl.isNotBlank() && mediaPosterUrl.isBlank()) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                onClick = {
                                                    mediaPosterUrl = match.posterUrl
                                                    if (match.backdropUrl.isNotBlank()) mediaBackdropUrl = match.backdropUrl
                                                    if (match.releaseYear.isNotBlank()) mediaYear = match.releaseYear
                                                    if (match.releaseDate.isNotBlank()) mediaReleaseDate = match.releaseDate
                                                    if (match.duration.isNotBlank()) mediaDuration = match.duration
                                                    if (match.director.isNotBlank()) mediaDirector = match.director
                                                    if (match.producers.isNotEmpty()) mediaProducers = match.producers.joinToString(", ")
                                                    if (match.language.isNotBlank()) mediaLanguage = match.language
                                                    if (match.genres.isNotEmpty()) mediaGenres = match.genres.joinToString(", ")
                                                    if (match.overview.isNotBlank()) mediaSynopsis = match.overview
                                                    if (match.rating != null) mediaRating = match.rating.toString()
                                                    statusMessage = "Applied poster & metadata for '${match.matchedTitle}'!"
                                                },
                                                color = XtreamAmber.copy(alpha = 0.18f),
                                                shape = RoundedCornerShape(6.dp),
                                                border = BorderStroke(0.8.dp, XtreamAmber.copy(alpha = 0.65f)),
                                                modifier = Modifier.testTag("admin_apply_tmdb_poster_btn")
                                            ) {
                                                Text(
                                                    text = "Use Poster",
                                                    color = XtreamAmber,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(modifier = Modifier.height(4.dp))
                                }

                                // Visual Starring Actors Cards (Image, Actor Name, Role)
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 12.dp)
                                        .testTag("admin_cast_members_section"),
                                    color = Color(0xFF101014),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, XtreamBorder)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Starring Actors & Roles (${castMembers.size})",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = XtreamGoldLight,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = if (isOnline) {
                                                        "Auto-filled with actor photo, name & character role on title entry"
                                                    } else {
                                                        "Add actor names & roles manually while offline"
                                                    },
                                                    color = XtreamTextMuted,
                                                    fontSize = 10.sp,
                                                    lineHeight = 13.sp
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                if (isOnline) {
                                                    Surface(
                                                        onClick = {
                                                            suppressAutoTmdbTitle = null
                                                            manualTmdbTrigger += 1
                                                        },
                                                        color = Color(0xFF201C14),
                                                        shape = RoundedCornerShape(8.dp),
                                                        modifier = Modifier.testTag("admin_fetch_tmdb_cast_btn")
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.Refresh,
                                                                contentDescription = "Auto-Fill Cast",
                                                                tint = XtreamAmber,
                                                                modifier = Modifier.size(14.dp)
                                                            )
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text(
                                                                text = "AUTO",
                                                                color = XtreamAmber,
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                        }
                                                    }
                                                }
                                                Surface(
                                                    onClick = {
                                                        newActorName = ""
                                                        newActorRole = ""
                                                        newActorImageUrl = ""
                                                        showAddActorDialog = true
                                                    },
                                                    color = XtreamAmber,
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.testTag("admin_add_actor_btn")
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.PersonAdd,
                                                            contentDescription = "Add Actor",
                                                            tint = Color.Black,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(
                                                            text = "+ Actor",
                                                            color = Color.Black,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        if (castMembers.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(10.dp))
                                            LazyRow(
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                itemsIndexed(
                                                    items = castMembers,
                                                    key = { idx, actor -> "admin_cast_${actor.name}_$idx" }
                                                ) { idx, actor ->
                                                    Surface(
                                                        modifier = Modifier
                                                            .width(114.dp)
                                                            .testTag("admin_cast_card_$idx"),
                                                        color = Color(0xFF18181E),
                                                        shape = RoundedCornerShape(12.dp),
                                                        border = BorderStroke(0.8.dp, XtreamAmber.copy(alpha = 0.35f))
                                                    ) {
                                                        Box(modifier = Modifier.fillMaxWidth()) {
                                                            Column(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                                                horizontalAlignment = Alignment.CenterHorizontally
                                                            ) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .size(56.dp)
                                                                        .clip(CircleShape)
                                                                        .background(XtreamAmber.copy(alpha = 0.16f))
                                                                        .border(1.2.dp, XtreamAmber.copy(alpha = 0.7f), CircleShape),
                                                                    contentAlignment = Alignment.Center
                                                                ) {
                                                                    Text(
                                                                        text = actor.name.take(1).uppercase(),
                                                                        color = XtreamAmber,
                                                                        fontWeight = FontWeight.Black,
                                                                        fontSize = 20.sp
                                                                    )
                                                                    if (actor.imageUrl.isNotBlank()) {
                                                                        val actorReq = rememberPosterImageRequest(
                                                                            data = actor.imageUrl,
                                                                            widthPx = 200,
                                                                            heightPx = 200
                                                                        )
                                                                        AsyncImage(
                                                                            model = actorReq,
                                                                            contentDescription = actor.name,
                                                                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                                                                            contentScale = ContentScale.Crop
                                                                        )
                                                                    }
                                                                }
                                                                Spacer(modifier = Modifier.height(6.dp))
                                                                Text(
                                                                    text = actor.name,
                                                                    color = XtreamTextPrimary,
                                                                    fontSize = 11.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                                Text(
                                                                    text = actor.role.ifBlank { "Starring" },
                                                                    color = XtreamAmber,
                                                                    fontSize = 10.sp,
                                                                    fontWeight = FontWeight.Medium,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                            IconButton(
                                                                onClick = {
                                                                    val updated = castMembers.toMutableList().apply { removeAt(idx) }
                                                                    castMembers = updated
                                                                    mediaCast = updated.joinToString(", ") { it.name }
                                                                },
                                                                modifier = Modifier
                                                                    .align(Alignment.TopEnd)
                                                                    .size(26.dp)
                                                                    .testTag("admin_remove_cast_$idx")
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Default.Close,
                                                                    contentDescription = "Remove ${actor.name}",
                                                                    tint = Color(0xFFFF8A80),
                                                                    modifier = Modifier.size(14.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = mediaCast,
                                    onValueChange = { updatedText ->
                                        mediaCast = updatedText
                                        val typedNames = updatedText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                                        val existingByName = castMembers.associateBy { it.name.lowercase() }
                                        castMembers = typedNames.map { actorName ->
                                            existingByName[actorName.lowercase()] ?: CastMember(
                                                name = actorName,
                                                role = "Starring",
                                                imageUrl = ""
                                            )
                                        }
                                    },
                                    label = { Text("Starring Cast Names (comma separated)") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp)
                                        .testTag("admin_cast_names_input"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = XtreamAmber,
                                        unfocusedBorderColor = XtreamBorder,
                                        focusedTextColor = XtreamTextPrimary,
                                        unfocusedTextColor = XtreamTextPrimary
                                    )
                                )

                                OutlinedTextField(
                                    value = mediaGenres,
                                    onValueChange = { mediaGenres = it },
                                    label = { Text("Genres (comma separated)") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = XtreamAmber,
                                        unfocusedBorderColor = XtreamBorder,
                                        focusedTextColor = XtreamTextPrimary,
                                        unfocusedTextColor = XtreamTextPrimary
                                    )
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = mediaYear,
                                        onValueChange = { mediaYear = it },
                                        label = { Text("Year") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = XtreamAmber,
                                            unfocusedBorderColor = XtreamBorder,
                                            focusedTextColor = XtreamTextPrimary,
                                            unfocusedTextColor = XtreamTextPrimary
                                        )
                                    )
                                    OutlinedTextField(
                                        value = mediaRating,
                                        onValueChange = { mediaRating = it },
                                        label = { Text("Rating") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = XtreamAmber,
                                            unfocusedBorderColor = XtreamBorder,
                                            focusedTextColor = XtreamTextPrimary,
                                            unfocusedTextColor = XtreamTextPrimary
                                        )
                                    )
                                    OutlinedTextField(
                                        value = mediaDuration,
                                        onValueChange = { mediaDuration = it },
                                        label = { Text("Duration") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_duration_input"),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = XtreamAmber,
                                            unfocusedBorderColor = XtreamBorder,
                                            focusedTextColor = XtreamTextPrimary,
                                            unfocusedTextColor = XtreamTextPrimary
                                        )
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = mediaReleaseDate,
                                        onValueChange = { mediaReleaseDate = it },
                                        label = { Text("Release Date") },
                                        placeholder = { Text("YYYY-MM-DD") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_release_date_input"),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = XtreamAmber,
                                            unfocusedBorderColor = XtreamBorder,
                                            focusedTextColor = XtreamTextPrimary,
                                            unfocusedTextColor = XtreamTextPrimary
                                        )
                                    )
                                    OutlinedTextField(
                                        value = mediaLanguage,
                                        onValueChange = { mediaLanguage = it },
                                        label = { Text("Language") },
                                        placeholder = { Text("Hindi / English") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_language_input"),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = XtreamAmber,
                                            unfocusedBorderColor = XtreamBorder,
                                            focusedTextColor = XtreamTextPrimary,
                                            unfocusedTextColor = XtreamTextPrimary
                                        )
                                    )
                                }

                                OutlinedTextField(
                                    value = mediaDirector,
                                    onValueChange = { mediaDirector = it },
                                    label = { Text("Director") },
                                    placeholder = { Text("Auto-detected on title entry") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp)
                                        .testTag("admin_director_input"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = XtreamAmber,
                                        unfocusedBorderColor = XtreamBorder,
                                        focusedTextColor = XtreamTextPrimary,
                                        unfocusedTextColor = XtreamTextPrimary
                                    )
                                )

                                OutlinedTextField(
                                    value = mediaProducers,
                                    onValueChange = { mediaProducers = it },
                                    label = { Text("Producers (comma separated)") },
                                    placeholder = { Text("Auto-detected on title entry") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp)
                                        .testTag("admin_producers_input"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = XtreamAmber,
                                        unfocusedBorderColor = XtreamBorder,
                                        focusedTextColor = XtreamTextPrimary,
                                        unfocusedTextColor = XtreamTextPrimary
                                    )
                                )

                                OutlinedTextField(
                                    value = mediaProvider,
                                    onValueChange = { mediaProvider = it },
                                    label = { Text("Studio / Channel Label (XtreamGO / Cinema)") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = XtreamAmber,
                                        unfocusedBorderColor = XtreamBorder,
                                        focusedTextColor = XtreamTextPrimary,
                                        unfocusedTextColor = XtreamTextPrimary
                                    )
                                )

                                // Poster Art
                                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Poster Art (Gallery / URL)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = XtreamGoldLight,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Button(
                                            onClick = {
                                                photoPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            enabled = !isCopyingPoster,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF201C14),
                                                contentColor = XtreamAmber
                                            ),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("admin_pick_poster_gallery_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PhotoLibrary,
                                                contentDescription = "Pick Poster",
                                                modifier = Modifier.size(16.dp),
                                                tint = XtreamAmber
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Select from Gallery", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    OutlinedTextField(
                                        value = mediaPosterUrl,
                                        onValueChange = {
                                            mediaPosterUrl = it
                                            if (it.startsWith("http")) selectedPosterInfo = null
                                        },
                                        label = { Text("Poster Image URL or Gallery Path") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = XtreamAmber,
                                            unfocusedBorderColor = XtreamBorder,
                                            focusedTextColor = XtreamTextPrimary,
                                            unfocusedTextColor = XtreamTextPrimary
                                        )
                                    )

                                    val resolvedPreviewUrl = remember(mediaPosterUrl) {
                                        MediaUrlResolver.resolveDirectImageUrl(mediaPosterUrl)
                                    }
                                    if (resolvedPreviewUrl.isNotBlank()) {
                                        var previewFailed by remember(resolvedPreviewUrl) { mutableStateOf(false) }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFF14141A))
                                                .border(1.dp, XtreamBorder, RoundedCornerShape(10.dp))
                                                .padding(8.dp)
                                                .testTag("admin_poster_live_preview"),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 48.dp, height = 68.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0xFF1C1C24)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                val previewReq = rememberPosterImageRequest(
                                                    data = resolvedPreviewUrl,
                                                    widthPx = 200,
                                                    heightPx = 280
                                                )
                                                AsyncImage(
                                                    model = previewReq,
                                                    contentDescription = "Poster Live Preview",
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop,
                                                    error = painterResource(R.drawable.hero_banner_cinematic),
                                                    fallback = painterResource(R.drawable.hero_banner_cinematic),
                                                    onError = { previewFailed = true },
                                                    onSuccess = { previewFailed = false }
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = when {
                                                        previewFailed -> "Poster failed to load — showing fallback"
                                                        resolvedPreviewUrl.startsWith("file://") -> "Local device poster preview"
                                                        else -> "Live Poster Preview Ready"
                                                    },
                                                    color = when {
                                                        previewFailed -> Color(0xFFFF8A80)
                                                        resolvedPreviewUrl.startsWith("file://") -> XtreamAmber
                                                        else -> LiveGreen
                                                    },
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = resolvedPreviewUrl,
                                                    color = XtreamTextMuted,
                                                    fontSize = 10.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }

                                // Multi-Source Movie Importer + GCS Bucket Settings + Source Badge
                                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                                    Text(
                                        text = "Source Type (Zero Local Storage Cloud Streaming)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = XtreamGoldLight,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(bottom = 6.dp)
                                    )

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(
                                            VideoSourceType.DIRECT_URL to "Direct URL",
                                            VideoSourceType.WEB_EMBED to "Website Embed",
                                            VideoSourceType.EXTERNAL_APP to "External App"
                                        ).forEach { (sourceOption, optionLabel) ->
                                            val isSelected = mediaSourceType == sourceOption
                                            Surface(
                                                onClick = { mediaSourceType = sourceOption },
                                                color = if (isSelected) XtreamAmber else Color(0xFF18181E),
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (isSelected) XtreamAmber else XtreamBorder
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 44.dp)
                                                    .testTag("admin_source_type_${sourceOption.name}")
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                                                ) {
                                                    Text(
                                                        text = optionLabel,
                                                        color = if (isSelected) Color.Black else XtreamTextPrimary,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (mediaSourceType == VideoSourceType.DIRECT_URL) {
                                            Button(
                                                onClick = {
                                                    videoPickerLauncher.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                                    )
                                                },
                                                enabled = !isUploadingVideo,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = Color(0xFF201C14),
                                                    contentColor = XtreamAmber
                                                ),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                modifier = Modifier.testTag("admin_pick_video_gallery_btn")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Movie,
                                                    contentDescription = "Upload Video",
                                                    modifier = Modifier.size(15.dp),
                                                    tint = XtreamAmber
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(if (isUploadingVideo) "Uploading" else "Gallery", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }

                                        if (mediaSourceType != VideoSourceType.EXTERNAL_APP) {
                                            Button(
                                                onClick = { showWebGrabberDialog = true },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = Color(0xFF201C14),
                                                    contentColor = XtreamAmber
                                                ),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                modifier = Modifier.testTag("admin_browse_grab_btn")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Language,
                                                    contentDescription = "Browse & Grab Link",
                                                    modifier = Modifier.size(15.dp),
                                                    tint = XtreamAmber
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Browse & Grab Link", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        } else {
                                            Button(
                                                onClick = { showInstalledAppsDialog = true },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = Color(0xFF201C14),
                                                    contentColor = XtreamAmber
                                                ),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                modifier = Modifier.testTag("admin_pick_installed_app_btn")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Apps,
                                                    contentDescription = "Pick Installed App",
                                                    modifier = Modifier.size(15.dp),
                                                    tint = XtreamAmber
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Pick Installed App", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }

                                        Button(
                                            onClick = {
                                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                val clipText = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                                                if (clipText.isNotBlank()) {
                                                    mediaVideoUrl = clipText
                                                    selectedVideoFileInfo = null
                                                    statusMessage = "Stream / deep link pasted (0 MB local load)."
                                                } else {
                                                    statusMessage = "Copy a URL or deep link first, then tap Paste Link."
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF201C14),
                                                contentColor = XtreamAmber
                                            ),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("admin_paste_drive_url_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ContentPaste,
                                                contentDescription = "Paste URL",
                                                modifier = Modifier.size(15.dp),
                                                tint = XtreamAmber
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Paste Link", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    if (isUploadingVideo) {
                                        Surface(
                                            color = Color(0xFF18181E),
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, XtreamAmber.copy(alpha = 0.6f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(bottom = 8.dp)
                                                .testTag("admin_video_upload_progress_card")
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp)) {
                                                Text(
                                                    text = videoUploadStatusText.ifBlank { "Uploading to Google Cloud Storage..." },
                                                    color = XtreamGoldLight,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Spacer(modifier = Modifier.height(6.dp))
                                                LinearProgressIndicator(
                                                    progress = { videoUploadProgress.coerceIn(0f, 1f) },
                                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                                    color = XtreamAmber,
                                                    trackColor = Color(0xFF282319)
                                                )
                                            }
                                        }
                                    }

                                    if (mediaSourceType == VideoSourceType.DIRECT_URL) {
                                        // Google Cloud Storage Bucket Config Card
                                        Surface(
                                            color = Color(0xFF101014),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(0.8.dp, XtreamAmber.copy(alpha = 0.32f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = "Cloud Streaming • Strict 150MB LRU Cache",
                                                        color = XtreamGoldLight,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    TextButton(
                                                        onClick = { showGcsConfigPanel = !showGcsConfigPanel },
                                                        modifier = Modifier
                                                            .heightIn(min = 48.dp)
                                                            .testTag("admin_gcs_settings_toggle_btn")
                                                    ) {
                                                        Text(
                                                            text = if (showGcsConfigPanel) "Hide Bucket" else "GCS Bucket",
                                                            color = XtreamAmber,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = "Supports .m3u8 HLS, .mp4, CDN links (Bunny/B2/S3) & gs:// GCS streams with zero permanent device video bloat.",
                                                    color = XtreamTextSecondary,
                                                    fontSize = 11.sp,
                                                    lineHeight = 15.sp
                                                )
                                                if (showGcsConfigPanel) {
                                                    Spacer(modifier = Modifier.height(8.dp))
                                                    OutlinedTextField(
                                                        value = gcsBucketInput,
                                                        onValueChange = { gcsBucketInput = it },
                                                        label = { Text("Google Cloud Storage Bucket Name (Optional)") },
                                                        placeholder = { Text("e.g. xtreamgo-stream-bucket or gs://my-bucket") },
                                                        singleLine = true,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .testTag("admin_gcs_bucket_input"),
                                                        colors = OutlinedTextFieldDefaults.colors(
                                                            focusedBorderColor = XtreamAmber,
                                                            unfocusedBorderColor = XtreamBorder,
                                                            focusedTextColor = XtreamTextPrimary,
                                                            unfocusedTextColor = XtreamTextPrimary
                                                        )
                                                    )
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    Row(
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Button(
                                                            onClick = {
                                                                val saved = LocalMediaStorage.saveConfiguredGcsBucket(context, gcsBucketInput)
                                                                gcsBucketInput = saved
                                                                statusMessage = if (saved.isNotBlank()) {
                                                                    "Google Cloud Storage bucket '$saved' connected (0 MB mobile load)!"
                                                                } else {
                                                                    "Using default XtreamGO Cloud Storage bucket."
                                                                }
                                                            },
                                                            colors = ButtonDefaults.buttonColors(
                                                                containerColor = XtreamAmber,
                                                                contentColor = Color.Black
                                                            ),
                                                            shape = RoundedCornerShape(8.dp),
                                                            modifier = Modifier
                                                                .heightIn(min = 48.dp)
                                                                .testTag("admin_save_gcs_bucket_btn")
                                                        ) {
                                                            Text("Save Bucket", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                        }
                                                        OutlinedButton(
                                                            onClick = {
                                                                val freed = LocalMediaStorage.cleanupLocalMediaBloat(context)
                                                                statusMessage = if (freed > 0L) {
                                                                    "Cleaned ${LocalMediaStorage.formatBytes(freed)} cached phone video storage!"
                                                                } else {
                                                                    "App storage is already at 0 MB video bloat!"
                                                                }
                                                            },
                                                            shape = RoundedCornerShape(8.dp),
                                                            border = BorderStroke(1.dp, XtreamBorder),
                                                            modifier = Modifier
                                                                .heightIn(min = 48.dp)
                                                                .testTag("admin_clean_cache_btn")
                                                        ) {
                                                            Text("Free App Cache", color = XtreamGoldLight, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    } else if (mediaSourceType == VideoSourceType.WEB_EMBED) {
                                        Surface(
                                            color = Color(0xFF101014),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(0.8.dp, XtreamAmber.copy(alpha = 0.32f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "Website / Web Embed URL plays inside XtreamGO's ad-filtered full-screen Web Player. Use 'Browse & Grab Link' to sniff direct .m3u8/.mp4 streams or capture the page URL.",
                                                color = XtreamTextSecondary,
                                                fontSize = 11.sp,
                                                lineHeight = 15.sp,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                            )
                                        }
                                    } else {
                                        OutlinedTextField(
                                            value = mediaExternalPackageName,
                                            onValueChange = { mediaExternalPackageName = it },
                                            label = { Text("Target App Package ID (e.g. com.netflix.mediaclient)") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(bottom = 6.dp)
                                                .testTag("admin_external_package_input"),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = XtreamAmber,
                                                unfocusedBorderColor = XtreamBorder,
                                                focusedTextColor = XtreamTextPrimary,
                                                unfocusedTextColor = XtreamTextPrimary
                                            )
                                        )
                                    }

                                    if (mediaVideoUrl.isNotBlank()) {
                                        val trimmedPreview = mediaVideoUrl.trim()
                                        val isFirebaseCloud = LocalMediaStorage.isFirebaseStorageUrl(trimmedPreview)
                                        val isGoogleCloud = LocalMediaStorage.isGoogleCloudStorageUrl(trimmedPreview)
                                        val isVimeoInput = MediaUrlResolver.isVimeoUrl(trimmedPreview)
                                        val isDriveInput = MediaUrlResolver.isGoogleDriveUrl(trimmedPreview)
                                        val isDriveFolder = MediaUrlResolver.isGoogleDriveFolderUrl(trimmedPreview)
                                        val isLocalFile = trimmedPreview.startsWith("file://")
                                        val isLocalEphemeral = trimmedPreview.startsWith("content://")
                                        val isWebPageInput = mediaSourceType == VideoSourceType.WEB_EMBED ||
                                            (!isGoogleCloud && !isDriveInput && !isVimeoInput && MediaUrlResolver.isLikelyWebPageUrl(trimmedPreview))
                                        val isWarningBadge = isDriveFolder || isLocalEphemeral
                                        val badgeBg = if (isWarningBadge) Color(0xFF2B1B1B) else Color(0xFF162518)
                                        val badgeFg = if (isWarningBadge) Color(0xFFFF8A80) else LiveGreen
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(badgeBg)
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                                .testTag("admin_video_source_badge"),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    imageVector = if (isWarningBadge) Icons.Default.Warning else Icons.Default.CloudDone,
                                                    contentDescription = null,
                                                    tint = badgeFg,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = when {
                                                        mediaSourceType == VideoSourceType.EXTERNAL_APP ->
                                                            "External App Route${if (mediaExternalPackageName.isNotBlank()) " (${mediaExternalPackageName.trim()})" else ""}"
                                                        isDriveFolder -> "Folder link detected — copy the video FILE link instead"
                                                        isLocalEphemeral -> "Temporary Gallery URI — tap Gallery to import cleanly"
                                                        isLocalFile -> selectedVideoFileInfo ?: "Saved on Device • Ready to Play"
                                                        isFirebaseCloud -> selectedVideoFileInfo ?: "Firebase Cloud Permanent • 0 MB Storage • Streams Everywhere"
                                                        isGoogleCloud -> selectedVideoFileInfo ?: "Google Cloud Storage • 0 MB App Load • Safe to Delete From Mobile"
                                                        isDriveInput -> "Google Drive Cloud • 0 MB Storage • Ready for All Users"
                                                        isVimeoInput -> "Vimeo Cloud Stream • 0 MB Storage"
                                                        isWebPageInput -> "In-App Web Embed Ready • Ad-Filtered"
                                                        else -> "Direct Stream Ready • 150MB LRU Cache"
                                                    },
                                                    color = badgeFg,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    OutlinedTextField(
                                        value = mediaVideoUrl,
                                        onValueChange = {
                                            mediaVideoUrl = it
                                            if (!LocalMediaStorage.isGoogleCloudStorageUrl(it)) {
                                                selectedVideoFileInfo = null
                                            }
                                        },
                                        label = {
                                            Text(
                                                when (mediaSourceType) {
                                                    VideoSourceType.WEB_EMBED -> "Website / Embed URL"
                                                    VideoSourceType.EXTERNAL_APP -> "Deep Link / Intent URI / Custom Scheme"
                                                    VideoSourceType.DIRECT_URL -> if (selectedMediaType == MediaType.SHORT_DRAMA) {
                                                        "Part 1 / HLS (.m3u8) / MP4 / Cloud URL"
                                                    } else {
                                                        "Direct Video URL (.m3u8, .mp4, CDN / GCS)"
                                                    }
                                                }
                                            )
                                        },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_video_url_input"),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = XtreamAmber,
                                            unfocusedBorderColor = XtreamBorder,
                                            focusedTextColor = XtreamTextPrimary,
                                            unfocusedTextColor = XtreamTextPrimary
                                        )
                                    )

                                    if (mediaSourceType == VideoSourceType.EXTERNAL_APP) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        OutlinedTextField(
                                            value = mediaFallbackUrl,
                                            onValueChange = { mediaFallbackUrl = it },
                                            label = { Text("Optional Fallback Video / Web URL (if app missing)") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_fallback_url_input"),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = XtreamAmber,
                                                unfocusedBorderColor = XtreamBorder,
                                                focusedTextColor = XtreamTextPrimary,
                                                unfocusedTextColor = XtreamTextPrimary
                                            )
                                        )
                                    }
                                }

                                // Short Drama Multi-Part Builder
                                if (selectedMediaType == MediaType.SHORT_DRAMA) {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 12.dp)
                                            .testTag("admin_drama_parts_section"),
                                        color = Color(0xFF101014),
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, XtreamAmber.copy(alpha = 0.45f))
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "Short Drama Parts (${dramaParts.size})",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        color = XtreamGoldLight,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        text = "Add Part 1, Part 2, Part 3... (Portrait Mode)",
                                                        color = XtreamTextMuted,
                                                        fontSize = 11.sp
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Button(
                                                    onClick = {
                                                        val baseTitle = mediaTitle.trim().ifBlank { "Drama" }
                                                        if (dramaParts.isEmpty()) {
                                                            val firstPart = Episode(
                                                                id = "${editingItemId ?: "part"}_ep1_${System.currentTimeMillis()}",
                                                                episodeNumber = 1,
                                                                seasonNumber = 1,
                                                                title = "$baseTitle: Part 1",
                                                                duration = mediaDuration.ifBlank { "3m" },
                                                                streamUrl = mediaVideoUrl.trim(),
                                                                thumbnail = mediaPosterUrl.trim()
                                                            )
                                                            val secondPart = Episode(
                                                                id = "${editingItemId ?: "part"}_ep2_${System.currentTimeMillis() + 1}",
                                                                episodeNumber = 2,
                                                                seasonNumber = 1,
                                                                title = "$baseTitle: Part 2",
                                                                duration = "3m",
                                                                streamUrl = "",
                                                                thumbnail = mediaPosterUrl.trim()
                                                            )
                                                            dramaParts = listOf(firstPart, secondPart)
                                                        } else {
                                                            val nextNum = dramaParts.size + 1
                                                            dramaParts = dramaParts + Episode(
                                                                id = "${editingItemId ?: "part"}_ep${nextNum}_${System.currentTimeMillis()}",
                                                                episodeNumber = nextNum,
                                                                seasonNumber = 1,
                                                                title = "$baseTitle: Part $nextNum",
                                                                duration = "3m",
                                                                streamUrl = "",
                                                                thumbnail = mediaPosterUrl.trim()
                                                            )
                                                        }
                                                    },
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = XtreamAmber,
                                                        contentColor = Color.Black
                                                    ),
                                                    shape = RoundedCornerShape(8.dp),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("admin_add_drama_part_btn")
                                                ) {
                                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color.Black)
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Add Part", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                                                }
                                            }

                                            dramaParts.forEachIndexed { idx, part ->
                                                Spacer(modifier = Modifier.height(10.dp))
                                                Surface(
                                                    color = Color(0xFF18181E),
                                                    shape = RoundedCornerShape(10.dp),
                                                    border = BorderStroke(0.8.dp, XtreamBorder),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Column(modifier = Modifier.padding(10.dp)) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                        ) {
                                                            OutlinedTextField(
                                                                value = part.title,
                                                                onValueChange = { newVal ->
                                                                    dramaParts = dramaParts.mapIndexed { i, ep ->
                                                                        if (i == idx) ep.copy(title = newVal) else ep
                                                                    }
                                                                },
                                                                label = { Text("Part Title") },
                                                                singleLine = true,
                                                                modifier = Modifier
                                                                    .weight(1.6f)
                                                                    .testTag("admin_part_title_${idx + 1}"),
                                                                colors = OutlinedTextFieldDefaults.colors(
                                                                    focusedBorderColor = XtreamAmber,
                                                                    unfocusedBorderColor = XtreamBorder,
                                                                    focusedTextColor = XtreamTextPrimary,
                                                                    unfocusedTextColor = XtreamTextPrimary
                                                                )
                                                            )
                                                            OutlinedTextField(
                                                                value = part.duration,
                                                                onValueChange = { newVal ->
                                                                    dramaParts = dramaParts.mapIndexed { i, ep ->
                                                                        if (i == idx) ep.copy(duration = newVal) else ep
                                                                    }
                                                                },
                                                                label = { Text("Time") },
                                                                singleLine = true,
                                                                modifier = Modifier
                                                                    .weight(0.75f)
                                                                    .testTag("admin_part_duration_${idx + 1}"),
                                                                colors = OutlinedTextFieldDefaults.colors(
                                                                    focusedBorderColor = XtreamAmber,
                                                                    unfocusedBorderColor = XtreamBorder,
                                                                    focusedTextColor = XtreamTextPrimary,
                                                                    unfocusedTextColor = XtreamTextPrimary
                                                                )
                                                            )
                                                        }
                                                        Spacer(modifier = Modifier.height(6.dp))
                                                        OutlinedTextField(
                                                            value = part.streamUrl,
                                                            onValueChange = { newVal ->
                                                                dramaParts = dramaParts.mapIndexed { i, ep ->
                                                                    if (i == idx) ep.copy(streamUrl = newVal) else ep
                                                                }
                                                            },
                                                            label = { Text("Part ${idx + 1} Stream / GCS URL") },
                                                            singleLine = true,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .testTag("admin_part_url_${idx + 1}"),
                                                            colors = OutlinedTextFieldDefaults.colors(
                                                                focusedBorderColor = XtreamAmber,
                                                                unfocusedBorderColor = XtreamBorder,
                                                                focusedTextColor = XtreamTextPrimary,
                                                                unfocusedTextColor = XtreamTextPrimary
                                                            )
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = mediaSynopsis,
                                    onValueChange = { mediaSynopsis = it },
                                    label = { Text("Synopsis / Storyline") },
                                    maxLines = 3,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = XtreamAmber,
                                        unfocusedBorderColor = XtreamBorder,
                                        focusedTextColor = XtreamTextPrimary,
                                        unfocusedTextColor = XtreamTextPrimary
                                    )
                                )

                                AdminCategoryMultiSelectSection(
                                    availableCategories = adminCategories,
                                    selectedCategories = selectedCategories,
                                    selectedMediaType = selectedMediaType,
                                    onToggleCategory = { catName ->
                                        selectedCategories = if (selectedCategories.any { it.equals(catName, ignoreCase = true) }) {
                                            selectedCategories.filterNot { it.equals(catName, ignoreCase = true) }
                                        } else {
                                            selectedCategories + catName
                                        }
                                    },
                                    onQuickCreateCategory = { newCatName, newScope ->
                                        val cleanNew = newCatName.trim()
                                        if (cleanNew.isNotEmpty() && selectedCategories.none { it.equals(cleanNew, ignoreCase = true) }) {
                                            selectedCategories = selectedCategories + cleanNew
                                        }
                                        viewModel.adminSaveCategory(cleanNew, newScope) { savedCat, msg ->
                                            val resolvedName = savedCat?.name ?: cleanNew
                                            if (selectedCategories.none { it.equals(resolvedName, ignoreCase = true) }) {
                                                selectedCategories = selectedCategories + resolvedName
                                            }
                                            statusMessage = msg
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                item(key = "admin_pin_and_submit_item") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 12.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, XtreamBorder, RoundedCornerShape(16.dp)),
                        color = XtreamSurfaceCard
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            AdminHomePinConfigCard(
                                showFirstOnHome = showFirstOnHome,
                                onToggleShowFirst = { showFirstOnHome = it },
                                pinSection = pinSection,
                                onSelectPinSection = { pinSection = it },
                                pinOrder = pinOrder,
                                onChangePinOrder = { pinOrder = it }
                            )

                                OutlinedButton(
                                    onClick = {
                                        val rawSource = mediaVideoUrl.trim()
                                        val pkgSource = mediaExternalPackageName.trim()
                                        val partSource = dramaParts.firstOrNull()?.streamUrl?.trim().orEmpty()
                                        val resolvedSource = rawSource.ifBlank { partSource }
                                        if (resolvedSource.isBlank() && pkgSource.isBlank()) {
                                            statusMessage = "Enter a video URL, website URL, or app package to test playback."
                                        } else {
                                            val previewPoster = MediaUrlResolver.resolveDirectImageUrl(mediaPosterUrl.trim())
                                            val previewUrl = if (mediaSourceType == VideoSourceType.DIRECT_URL) {
                                                MediaUrlResolver.resolveDirectVideoUrl(resolvedSource)
                                            } else {
                                                resolvedSource
                                            }
                                            val previewItem = MediaItem(
                                                id = editingItemId ?: "preview_${System.currentTimeMillis()}",
                                                title = mediaTitle.trim().ifBlank { "Source Preview" },
                                                type = selectedMediaType,
                                                posterUrl = previewPoster,
                                                backdropUrl = mediaBackdropUrl.ifBlank { previewPoster },
                                                duration = mediaDuration.ifBlank { "HD" },
                                                director = mediaDirector.trim(),
                                                producers = mediaProducers.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                                                language = mediaLanguage.trim().ifBlank { "Hindi" },
                                                releaseDate = mediaReleaseDate.trim(),
                                                videoUrl = previewUrl,
                                                sourceType = mediaSourceType,
                                                externalPackageName = pkgSource,
                                                fallbackUrl = mediaFallbackUrl.trim()
                                            )
                                            viewModel.testPlaySource(previewItem)
                                        }
                                    },
                                    border = BorderStroke(1.dp, XtreamAmber),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 8.dp)
                                        .height(48.dp)
                                        .testTag("admin_test_source_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Test Source",
                                        tint = XtreamAmber
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Test Source",
                                        color = XtreamAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Button(
                                    onClick = {
                                        val trimmedVideo = mediaVideoUrl.trim()
                                        val hasContentPartUri = dramaParts.any { it.streamUrl.trim().startsWith("content://") }
                                        if (mediaTitle.isBlank()) {
                                            statusMessage = "Please enter a valid title."
                                        } else if (trimmedVideo.startsWith("content://") || hasContentPartUri) {
                                            statusMessage = "Temporary gallery URI detected. Please re-pick or paste a stream URL."
                                        } else if (!isSavingMedia) {
                                            val fallbackPoster = if (selectedMediaType == MediaType.SHORT_DRAMA) {
                                                "https://images.unsplash.com/photo-1518709268805-4e9042af9f23?w=600&auto=format&fit=crop&q=80"
                                            } else {
                                                "https://images.unsplash.com/photo-1509198397868-475647b2a1e5?w=600&auto=format&fit=crop&q=80"
                                            }
                                            val fallbackVideo = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4"

                                            val capturedTitle = mediaTitle.trim()
                                            val capturedType = if (selectedMediaType == MediaType.SHORT_DRAMA) MediaType.SHORT_DRAMA else MediaType.MOVIE
                                            val firstPartUrl = dramaParts.firstOrNull()?.streamUrl?.trim().orEmpty()
                                            val capturedRawVideo = trimmedVideo.ifBlank {
                                                if (mediaSourceType == VideoSourceType.EXTERNAL_APP && mediaExternalPackageName.isNotBlank()) {
                                                    ""
                                                } else {
                                                    firstPartUrl.ifBlank { fallbackVideo }
                                                }
                                            }
                                            val capturedPosterInput = mediaPosterUrl.trim()
                                            val capturedCastMembers = castMembers.toList()
                                            val capturedCastNames = (capturedCastMembers.map { it.name } +
                                                mediaCast.split(",").map { it.trim() })
                                                .filter { it.isNotEmpty() }
                                                .distinct()
                                            val cleanId = editingItemId ?: "admin_${System.currentTimeMillis()}"
                                            val wasEditing = editingItemId != null

                                            isSavingMedia = true
                                            scope.launch {
                                                val autoWebsitePoster = if (
                                                    capturedPosterInput.isBlank() &&
                                                    MediaUrlResolver.isLikelyWebPageUrl(capturedRawVideo)
                                                ) {
                                                    withTimeoutOrNull(2500L) {
                                                        MediaUrlResolver.resolveWebsiteThumbnailAsync(capturedRawVideo)
                                                    }
                                                } else null
                                                val rawPoster = capturedPosterInput.ifBlank { autoWebsitePoster ?: fallbackPoster }
                                                val finalPoster = MediaUrlResolver.resolveDirectImageUrl(rawPoster)
                                                val finalBackdrop = if (mediaBackdropUrl.isNotBlank()) {
                                                    MediaUrlResolver.resolveDirectImageUrl(mediaBackdropUrl)
                                                } else {
                                                    finalPoster
                                                }
                                                val finalVideo = when (mediaSourceType) {
                                                    VideoSourceType.DIRECT_URL -> MediaUrlResolver.resolveDirectVideoUrl(capturedRawVideo)
                                                    VideoSourceType.WEB_EMBED -> MediaUrlResolver.normalizeUriOrPath(capturedRawVideo)
                                                    VideoSourceType.EXTERNAL_APP -> capturedRawVideo
                                                }

                                                val existingItem = if (wasEditing) allCatalogItems.find { it.id == cleanId } else null
                                                val finalEpisodes = when {
                                                    capturedType != MediaType.SHORT_DRAMA -> emptyList()
                                                    dramaParts.isNotEmpty() -> dramaParts.mapIndexed { idx, ep ->
                                                        val partNum = idx + 1
                                                        val rawStream = ep.streamUrl.trim().ifBlank { finalVideo }
                                                        Episode(
                                                            id = ep.id.ifBlank { "${cleanId}_ep$partNum" },
                                                            episodeNumber = partNum,
                                                            seasonNumber = ep.seasonNumber.coerceAtLeast(1),
                                                            title = ep.title.trim().ifBlank { "$capturedTitle: Part $partNum" },
                                                            duration = ep.duration.trim().ifBlank { mediaDuration.ifBlank { "3m" } },
                                                            streamUrl = if (mediaSourceType == VideoSourceType.DIRECT_URL) {
                                                                MediaUrlResolver.resolveDirectVideoUrl(rawStream)
                                                            } else rawStream,
                                                            thumbnail = ep.thumbnail.ifBlank { finalPoster }
                                                        )
                                                    }
                                                    else -> listOf(
                                                        Episode(
                                                            id = "${cleanId}_ep1",
                                                            episodeNumber = 1,
                                                            seasonNumber = 1,
                                                            title = "$capturedTitle - Part 1",
                                                            duration = mediaDuration.ifBlank { "3m" },
                                                            streamUrl = finalVideo,
                                                            thumbnail = finalPoster
                                                        )
                                                    )
                                                }
                                                val resolvedPriority = when {
                                                    !showFirstOnHome -> 0L
                                                    existingItem != null && existingItem.showFirstOnHome && existingItem.homePriority > 0L ->
                                                        existingItem.homePriority
                                                    else -> System.currentTimeMillis()
                                                }
                                                val nowMs = System.currentTimeMillis()
                                                val parsedProducers = mediaProducers.split(",")
                                                    .map { it.trim() }
                                                    .filter { it.isNotEmpty() }

                                                val newItem = MediaItem(
                                                    id = cleanId,
                                                    title = capturedTitle,
                                                    type = capturedType,
                                                    posterUrl = finalPoster,
                                                    backdropUrl = finalBackdrop,
                                                    rating = mediaRating.toDoubleOrNull()?.coerceIn(0.0, 10.0) ?: 9.0,
                                                    year = mediaYear.ifBlank { "2026" },
                                                    releaseDate = mediaReleaseDate.trim(),
                                                    duration = mediaDuration.ifBlank { if (capturedType == MediaType.SHORT_DRAMA) "${finalEpisodes.size} Parts" else "2h 15m" },
                                                    director = mediaDirector.trim(),
                                                    producers = parsedProducers,
                                                    synopsis = mediaSynopsis.ifBlank { "HD content uploaded via XtreamGO Admin Console." },
                                                    genres = mediaGenres.split(",").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("Entertainment") },
                                                    categories = selectedCategories,
                                                    cast = capturedCastNames,
                                                    castMembers = capturedCastMembers,
                                                    videoUrl = finalEpisodes.firstOrNull()?.streamUrl?.ifBlank { finalVideo } ?: finalVideo,
                                                    episodes = finalEpisodes,
                                                    isLive = false,
                                                    country = "IN",
                                                    channelNumber = "",
                                                    language = mediaLanguage.trim().ifBlank { "Hindi" },
                                                    provider = mediaProvider.ifBlank { "Xtream" },
                                                    networkOwner = mediaProvider.ifBlank { "Xtream" },
                                                    tmdbId = mediaTmdbId ?: existingItem?.tmdbId,
                                                    mediaKind = mediaKind.ifBlank { existingItem?.mediaKind.orEmpty() },
                                                    relatedVideos = mediaRelatedVideos.ifEmpty { existingItem?.relatedVideos.orEmpty() },
                                                    sourceType = mediaSourceType,
                                                    externalPackageName = mediaExternalPackageName.trim(),
                                                    fallbackUrl = mediaFallbackUrl.trim(),
                                                    showFirstOnHome = showFirstOnHome,
                                                    homePriority = resolvedPriority,
                                                    pinSection = pinSection,
                                                    pinOrder = if (showFirstOnHome) pinOrder.coerceIn(1, 20) else 0,
                                                    createdAtMs = existingItem?.createdAtMs?.takeIf { it > 0L } ?: nowMs,
                                                    updatedAtMs = nowMs
                                                )

                                                lastSavedMediaItem = null
                                                viewModel.adminSaveMedia(newItem) { msg ->
                                                    isSavingMedia = false
                                                    lastSavedMediaItem = newItem
                                                    statusMessage = if (wasEditing) msg.replace("Saved ", "Updated ") else msg
                                                    resetEditorForm()
                                                }
                                            }
                                        }
                                    },
                                    enabled = !isCopyingPoster && !isUploadingVideo && !isSavingMedia,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("admin_add_media_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = XtreamAmber,
                                        contentColor = Color.Black
                                    ),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    if (isSavingMedia) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.Black, strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Saving Content...", fontWeight = FontWeight.Bold, color = Color.Black)
                                    } else {
                                        Icon(
                                            imageVector = if (editingItemId != null) Icons.Default.Save else Icons.Default.Add,
                                            contentDescription = null,
                                            tint = Color.Black
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (editingItemId != null) "Update Content Details" else "Add to XtreamGO Catalog",
                                            fontWeight = FontWeight.Bold,
                                            color = Color.Black
                                        )
                                    }
                                }
                        }
                    }
                }
            } else if (activeAdminTab == AdminTab.ADDED_CONTENT) {
                // Catalog Management Header + Filter Chips
                item(key = "admin_added_header") {
                    Column(modifier = Modifier.padding(top = 8.dp, bottom = 10.dp)) {
                        Text(
                            text = "Managed Catalog (${filteredCatalogItems.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = XtreamTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = catalogSearchQuery,
                            onValueChange = { catalogSearchQuery = it },
                            label = { Text("Search added content, cast, genres...") },
                            placeholder = { Text("Title, actor, role, genre, year...") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "Search added content",
                                    tint = XtreamAmber
                                )
                            },
                            trailingIcon = {
                                if (catalogSearchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { catalogSearchQuery = "" },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("admin_added_search_clear")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Clear search",
                                            tint = XtreamTextMuted
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .testTag("admin_added_search_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = XtreamAmber,
                                unfocusedBorderColor = XtreamBorder,
                                focusedTextColor = XtreamTextPrimary,
                                unfocusedTextColor = XtreamTextPrimary,
                                focusedLabelColor = XtreamAmber,
                                unfocusedLabelColor = XtreamTextMuted,
                                focusedContainerColor = XtreamSurfaceCard,
                                unfocusedContainerColor = XtreamSurfaceCard
                            )
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "ALL" to "All",
                                "TRENDING" to "Trending Order",
                                "ADMIN_ADDED" to "Admin Added",
                                "MOVIE" to "Movies",
                                "SHORT_DRAMA" to "Short Dramas"
                            ).forEach { (filterKey, label) ->
                                FilterChip(
                                    selected = catalogTypeFilter == filterKey,
                                    onClick = { catalogTypeFilter = filterKey },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("admin_filter_$filterKey")
                                )
                            }
                        }
                    }
                }

                if (filteredCatalogItems.isEmpty()) {
                    item(key = "admin_empty_added") {
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                            color = XtreamSurfaceCard,
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Default.MovieFilter, contentDescription = null, tint = XtreamAmber, modifier = Modifier.size(40.dp))
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("No matching content found", color = XtreamTextPrimary, fontWeight = FontWeight.Bold)
                                Text("Add movies or short dramas using the Add Content tab.", color = XtreamTextSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = filteredCatalogItems,
                        key = { idx, item -> "admin_cat_${item.id}_$idx" }
                    ) { _, item ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, if (item.showFirstOnHome) XtreamAmber.copy(alpha = 0.7f) else XtreamBorder, RoundedCornerShape(12.dp)),
                            color = XtreamSurfaceCard
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 52.dp, height = 74.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF18181E))
                                ) {
                                    if (item.posterUrl.isNotBlank()) {
                                        val posterReq = rememberPosterImageRequest(
                                            data = item.posterUrl,
                                            widthPx = 240,
                                            heightPx = 340
                                        )
                                        AsyncImage(
                                            model = posterReq,
                                            contentDescription = item.title,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop,
                                            alignment = Alignment.TopCenter,
                                            error = painterResource(R.drawable.hero_banner_cinematic),
                                            fallback = painterResource(R.drawable.hero_banner_cinematic)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Movie,
                                            contentDescription = null,
                                            tint = XtreamAmber.copy(alpha = 0.7f),
                                            modifier = Modifier.size(22.dp).align(Alignment.Center)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = XtreamTextPrimary,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (item.showFirstOnHome) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            val orderNum = if (item.pinOrder > 0) item.pinOrder else 1
                                            val badgeLabel = if (item.pinSection.equals("SPOTLIGHT", ignoreCase = true)) {
                                                "SPOTLIGHT #$orderNum"
                                            } else {
                                                "HERO #$orderNum"
                                            }
                                            Surface(
                                                color = XtreamAmber.copy(alpha = 0.2f),
                                                shape = RoundedCornerShape(4.dp)
                                            ) {
                                                Text(
                                                    text = badgeLabel,
                                                    color = XtreamAmber,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Black,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = "${item.type.name} • ${item.year} • ★ ${item.rating}" +
                                            if (item.castMembers.isNotEmpty()) " • ${item.castMembers.size} Cast" else "",
                                        color = XtreamTextMuted,
                                        fontSize = 11.sp
                                    )
                                }

                                Spacer(modifier = Modifier.width(4.dp))

                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    if (catalogTypeFilter == "TRENDING") {
                                        IconButton(
                                            onClick = {
                                                viewModel.adminMoveTrendingItem(item, moveUp = true) { msg ->
                                                    statusMessage = msg
                                                }
                                            },
                                            modifier = Modifier
                                                .size(36.dp)
                                                .testTag("admin_trend_up_${item.id}")
                                        ) {
                                            Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up", tint = XtreamAmber, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = {
                                                viewModel.adminMoveTrendingItem(item, moveUp = false) { msg ->
                                                    statusMessage = msg
                                                }
                                            },
                                            modifier = Modifier
                                                .size(36.dp)
                                                .testTag("admin_trend_down_${item.id}")
                                        ) {
                                            Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down", tint = XtreamTextSecondary, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            editingItemId = item.id
                                            selectedMediaType = item.type
                                            suppressAutoTmdbTitle = item.title.trim()
                                            lastAutoFilledSignature = "${item.title.trim().lowercase()}_${item.type.name}"
                                            lastCandidateSearchSig = ""
                                            hasEditedTitleSinceFocus = false
                                            tmdbSearchCandidates = emptyList()
                                            showTmdbMatchPicker = false
                                            selectedTmdbMatchKey = item.tmdbId?.let {
                                                "${item.mediaKind.ifBlank { "movie" }}_$it"
                                            }
                                            mediaTitle = item.title
                                            mediaGenres = item.genres.joinToString(", ")
                                            mediaYear = item.year
                                            mediaReleaseDate = item.releaseDate
                                            mediaRating = item.rating.toString()
                                            mediaDuration = item.duration
                                            mediaLanguage = item.language
                                            mediaDirector = item.director
                                            mediaProducers = item.producers.joinToString(", ")
                                            mediaProvider = item.provider
                                            mediaPosterUrl = item.posterUrl
                                            mediaBackdropUrl = item.backdropUrl
                                            mediaVideoUrl = item.videoUrl
                                            mediaSourceType = item.sourceType
                                            mediaExternalPackageName = item.externalPackageName
                                            mediaFallbackUrl = item.fallbackUrl
                                            mediaTmdbId = item.tmdbId
                                            mediaKind = item.mediaKind
                                            mediaRelatedVideos = item.relatedVideos
                                            mediaSynopsis = item.synopsis
                                            castMembers = if (item.castMembers.isNotEmpty()) {
                                                item.castMembers
                                            } else {
                                                item.cast.map { CastMember(name = it, role = "Starring", imageUrl = "") }
                                            }
                                            mediaCast = (item.cast + item.castMembers.map { it.name })
                                                .map { it.trim() }
                                                .filter { it.isNotBlank() }
                                                .distinct()
                                                .joinToString(", ")
                                            showFirstOnHome = item.showFirstOnHome
                                            selectedCategories = item.categories
                                            pinSection = item.pinSection.ifBlank { "HERO" }
                                            pinOrder = if (item.pinOrder > 0) item.pinOrder.coerceIn(1, 20) else 1
                                            dramaParts = item.episodes
                                            activeAdminTab = AdminTab.ADDING_CONTENT
                                            statusMessage = "Loaded '${item.title}' for editing."
                                        },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("admin_edit_${item.id}")
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit", tint = XtreamAmber, modifier = Modifier.size(18.dp))
                                    }

                                    IconButton(
                                        onClick = {
                                            viewModel.adminDeleteMediaWithStatus(item) { _, msg ->
                                                statusMessage = msg
                                            }
                                        },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("admin_delete_${item.id}")
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFFF6961), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (activeAdminTab == AdminTab.DOWNLOADS) {
                item(key = "admin_usage_stats_item") {
                    val movieCount = adminVodCatalogItems.count { it.type == MediaType.MOVIE }
                    val dramaCount = adminVodCatalogItems.count { it.type == MediaType.SHORT_DRAMA }
                    val liveCount = adminLiveChannels.size
                    val completedDlCount = adminDownloads.count { it.status == DownloadStatus.COMPLETED }
                    val activeDlCount = adminDownloads.count {
                        it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
                    }
                    val totalBytes = adminDownloads.sumOf { it.totalBytes.coerceAtLeast(it.downloadedBytes) }
                    val totalMb = (totalBytes / (1024.0 * 1024.0))

                    Column(
                        modifier = Modifier
                            .padding(top = 8.dp, bottom = 14.dp)
                            .testTag("admin_downloads_stats_card"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                tint = XtreamAmber,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "App Usage Statistics & Downloads",
                                style = MaterialTheme.typography.titleMedium,
                                color = XtreamTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                color = XtreamSurfaceCard,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, XtreamBorder)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("Movies", color = XtreamTextSecondary, fontSize = 11.sp)
                                    Text(
                                        text = "$movieCount",
                                        color = XtreamGoldLight,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 20.sp
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier.weight(1f),
                                color = XtreamSurfaceCard,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, XtreamBorder)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("Short Dramas", color = XtreamTextSecondary, fontSize = 11.sp)
                                    Text(
                                        text = "$dramaCount",
                                        color = XtreamGoldLight,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 20.sp
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                color = XtreamSurfaceCard,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, XtreamBorder)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("Live TV", color = XtreamTextSecondary, fontSize = 11.sp)
                                    Text(
                                        text = "$liveCount",
                                        color = LiveGreen,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 20.sp
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier.weight(1f),
                                color = XtreamSurfaceCard,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, XtreamBorder)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("Users", color = XtreamTextSecondary, fontSize = 11.sp)
                                    Text(
                                        text = "${adminUsers.size}",
                                        color = XtreamAmber,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 20.sp
                                    )
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = XtreamSurfaceCard,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, XtreamBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Offline Download Queue",
                                    color = XtreamTextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Completed: $completedDlCount • Active: $activeDlCount • Total Storage: ${"%.1f".format(totalMb)} MB",
                                    color = XtreamTextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Button(
                                    onClick = { viewModel.navigateTo(Screen.DOWNLOADS) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = XtreamAmber,
                                        contentColor = Color.Black
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("admin_open_downloads_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Download,
                                        contentDescription = null,
                                        tint = Color.Black,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Open Downloads Manager",
                                        fontWeight = FontWeight.Bold,
                                        color = Color.Black
                                    )
                                }
                            }
                        }
                    }
                }

                if (adminDownloads.isEmpty()) {
                    item(key = "admin_empty_downloads") {
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            color = XtreamSurfaceCard,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = "No offline downloads recorded on this device yet.",
                                color = XtreamTextMuted,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = adminDownloads,
                        key = { idx, dl -> "admin_dl_${dl.id}_$idx" }
                    ) { _, dl ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, XtreamBorder, RoundedCornerShape(12.dp)),
                            color = XtreamSurfaceCard
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = dl.title,
                                        color = XtreamGoldLight,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${dl.status.name} • ${dl.progressPercent}%",
                                        color = XtreamTextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = "Download Status",
                                    tint = if (dl.status == DownloadStatus.COMPLETED) LiveGreen else XtreamAmber,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            } else if (activeAdminTab == AdminTab.USERS) {
                // User Management Tab
                item(key = "admin_users_header") {
                    Column(modifier = Modifier.padding(top = 8.dp, bottom = 10.dp)) {
                        Text(
                            text = "Registered Users (${filteredUsers.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = XtreamTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = usersSearchQuery,
                            onValueChange = { usersSearchQuery = it },
                            label = { Text("Search users by name or email...") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_users_search_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = XtreamAmber,
                                unfocusedBorderColor = XtreamBorder,
                                focusedTextColor = XtreamTextPrimary,
                                unfocusedTextColor = XtreamTextPrimary
                            )
                        )
                    }
                }

                if (filteredUsers.isEmpty()) {
                    item(key = "admin_empty_users") {
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                            color = XtreamSurfaceCard,
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Default.People, contentDescription = null, tint = XtreamAmber, modifier = Modifier.size(40.dp))
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("No registered users found", color = XtreamTextPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = filteredUsers,
                        key = { idx, user -> "admin_user_${user.userId}_$idx" }
                    ) { _, user ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, XtreamBorder, RoundedCornerShape(12.dp))
                                .testTag("admin_user_card_${user.userId}"),
                            color = XtreamSurfaceCard
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(XtreamAmber.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = user.username.take(1).uppercase(),
                                        color = XtreamAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = user.username,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = XtreamTextPrimary,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            color = if (user.isActivated) LiveGreen.copy(alpha = 0.16f) else Color(0x33FF5252),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = if (user.isActivated) "ACTIVE" else "PAUSED",
                                                color = if (user.isActivated) LiveGreen else Color(0xFFFF6961),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = user.email,
                                        color = XtreamTextSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "${user.membership} • ${user.authMethod}",
                                        color = XtreamTextMuted,
                                        fontSize = 10.sp
                                    )
                                }

                                Spacer(modifier = Modifier.width(6.dp))

                                TextButton(
                                    onClick = {
                                        viewModel.adminSetUserActivated(user, !user.isActivated) { _, msg ->
                                            statusMessage = msg
                                        }
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("admin_toggle_activate_${user.userId}")
                                ) {
                                    Text(
                                        text = if (user.isActivated) "Pause" else "Activate",
                                        color = if (user.isActivated) XtreamAmber else LiveGreen,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                IconButton(
                                    onClick = { pendingDeleteUser = user },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("admin_delete_user_${user.userId}")
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete User", tint = Color(0xFFFF6961), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Manual Add Actor Dialog
    if (showAddActorDialog) {
        AlertDialog(
            onDismissRequest = { showAddActorDialog = false },
            modifier = Modifier.testTag("admin_add_actor_dialog"),
            title = { Text("Add Starring Actor", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newActorName,
                        onValueChange = { newActorName = it },
                        label = { Text("Actor Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_dialog_actor_name")
                    )
                    OutlinedTextField(
                        value = newActorRole,
                        onValueChange = { newActorRole = it },
                        label = { Text("Character / Role") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_dialog_actor_role")
                    )
                    OutlinedTextField(
                        value = newActorImageUrl,
                        onValueChange = { newActorImageUrl = it },
                        label = { Text("Actor Photo URL (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_dialog_actor_image")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanName = newActorName.trim()
                        if (cleanName.isNotEmpty()) {
                            val cleanRole = newActorRole.trim().ifBlank { "Starring" }
                            val cleanImg = newActorImageUrl.trim()
                            val updated = castMembers.filterNot { it.name.equals(cleanName, ignoreCase = true) } +
                                CastMember(name = cleanName, role = cleanRole, imageUrl = cleanImg)
                            castMembers = updated
                            mediaCast = updated.joinToString(", ") { it.name }
                        }
                        showAddActorDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = XtreamAmber, contentColor = Color.Black),
                    modifier = Modifier.testTag("admin_dialog_actor_save")
                ) {
                    Text("Add Actor", fontWeight = FontWeight.Bold, color = Color.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddActorDialog = false }) {
                    Text("Cancel", color = XtreamTextSecondary)
                }
            },
            containerColor = XtreamSurfaceCard
        )
    }

    // Delete User Confirmation Dialog
    val userToDelete = pendingDeleteUser
    if (userToDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteUser = null },
            modifier = Modifier.testTag("admin_delete_user_confirm_dialog"),
            title = { Text("Delete User Account", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to delete user '${userToDelete.username}' (${userToDelete.email})? This action is permanent and removes all local data and cloud access.") },
            confirmButton = {
                Button(
                    onClick = {
                        val target = userToDelete
                        pendingDeleteUser = null
                        viewModel.adminDeleteUser(target) { _, msg ->
                            statusMessage = msg
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5252)),
                    modifier = Modifier.testTag("admin_delete_user_confirm_btn")
                ) {
                    Text("Delete Account", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteUser = null },
                    modifier = Modifier.testTag("admin_delete_user_cancel_btn")
                ) {
                    Text("Cancel", color = XtreamTextSecondary)
                }
            },
            containerColor = XtreamSurfaceCard
        )
    }

    if (showWebGrabberDialog) {
        AdminWebGrabberDialog(
            initialUrl = mediaVideoUrl,
            onDismiss = { showWebGrabberDialog = false },
            onSelectUrl = { grabbedUrl, detectedType ->
                mediaVideoUrl = grabbedUrl
                mediaSourceType = detectedType
                selectedVideoFileInfo = if (detectedType == VideoSourceType.DIRECT_URL) {
                    "Extracted Cloud Stream • Ready"
                } else {
                    "Website Embed Captured • Ad-Filtered"
                }
                showWebGrabberDialog = false
                statusMessage = if (detectedType == VideoSourceType.DIRECT_URL) {
                    "Grabbed direct stream URL from website!"
                } else {
                    "Captured webpage URL for clean In-App Web Embed playback!"
                }
            }
        )
    }

    if (showInstalledAppsDialog) {
        AdminInstalledAppsPickerDialog(
            onDismiss = { showInstalledAppsDialog = false },
            onAppSelected = { appEntry ->
                mediaExternalPackageName = appEntry.packageName
                mediaSourceType = VideoSourceType.EXTERNAL_APP
                showInstalledAppsDialog = false
                statusMessage = "Selected '${appEntry.appName}' (${appEntry.packageName})"
            }
        )
    }

    if (showTmdbMatchPicker && tmdbSearchCandidates.isNotEmpty()) {
        val pickerQuery = tmdbPickerTitleQuery.ifBlank { mediaTitle.trim() }
        val hasExactDupes = remember(tmdbSearchCandidates, pickerQuery) {
            val norm = normalizeTmdbTitleForMatch(pickerQuery)
            tmdbSearchCandidates.count { normalizeTmdbTitleForMatch(it.matchedTitle) == norm } >= 2
        }
        AdminTmdbMatchPickerDialog(
            queryTitle = pickerQuery,
            matches = tmdbSearchCandidates,
            selectedKey = selectedTmdbMatchKey,
            defaultShowExactOnly = hasExactDupes,
            onDismiss = { showTmdbMatchPicker = false },
            onSelect = { chosen ->
                showTmdbMatchPicker = false
                selectedTmdbMatchKey = "${chosen.resolvedMediaKind}_${chosen.tmdbId}"
                val cleanTitle = mediaTitle.trim().ifBlank { chosen.matchedTitle }
                isFetchingTmdbCast = true
                tmdbAutoFillNote = "Loading details for '${chosen.matchedTitle}'..."
                scope.launch {
                    val fetched = try {
                        viewModel.fetchTmdbAutoFillForMatch(chosen)
                    } catch (_: Throwable) {
                        null
                    }
                    isFetchingTmdbCast = false
                    val resolved = fetched ?: TmdbAutoFillResult(
                        tmdbId = chosen.tmdbId,
                        matchedTitle = chosen.matchedTitle,
                        releaseYear = chosen.releaseYear,
                        posterUrl = chosen.posterUrl,
                        backdropUrl = chosen.backdropUrl,
                        overview = chosen.overview,
                        rating = chosen.rating,
                        castMembers = emptyList(),
                        releaseDate = chosen.releaseDate.ifBlank { chosen.releaseYear },
                        language = chosen.originalLanguage
                            .takeIf { it.isNotBlank() }
                            ?.let { TmdbCastRepository.formatLanguageName(it) }
                            .orEmpty(),
                        mediaKind = chosen.resolvedMediaKind
                    )
                    applyTmdbAutoFillResult(resolved, cleanTitle = cleanTitle, forceOverwrite = true)
                    val yearSuffix = if (resolved.releaseYear.isNotBlank()) " (${resolved.releaseYear})" else ""
                    statusMessage = "Loaded TMDB details for '${resolved.matchedTitle}'$yearSuffix!"
                }
            }
        )
    }
}
