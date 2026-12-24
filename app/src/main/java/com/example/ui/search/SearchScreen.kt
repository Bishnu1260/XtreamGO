package com.example.ui.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.ui.MainViewModel
import com.example.ui.components.MediaCard
import com.example.ui.components.ShortDramaDownloadPartsDialog
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamBlack
import com.example.ui.theme.XtreamBorder
import com.example.ui.theme.XtreamGoldLight
import com.example.ui.theme.XtreamSurfaceCard
import com.example.ui.theme.XtreamTextMuted
import com.example.ui.theme.XtreamTextPrimary
import com.example.ui.theme.XtreamTextSecondary

enum class SearchFacet(val label: String) {
    ALL("All"),
    TITLE("Title"),
    GENRE("Genre"),
    ACTOR("Cast")
}

private data class SearchCategoryTab(
    val type: MediaType?,
    val label: String,
    val icon: ImageVector
)

@Composable
fun SearchScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchCategory by viewModel.searchCategory.collectAsState()
    val selectedGenre by viewModel.selectedGenre.collectAsState()
    val selectedActor by viewModel.selectedActor.collectAsState()

    var activeFacet by remember { mutableStateOf(SearchFacet.ALL) }
    var showAdvancedFilters by remember { mutableStateOf(false) }
    var downloadPickerMedia by remember { mutableStateOf<MediaItem?>(null) }
    val fastDownloads by viewModel.fastDownloads.collectAsState()

    val allCatalogItems by viewModel.mediaRepository.allCatalogFlow.collectAsState()
    val adminAddedIds by viewModel.mediaRepository.adminAddedIdsFlow.collectAsState()
    val allItems = remember(allCatalogItems, adminAddedIds) {
        allCatalogItems
            .filter { item ->
                !item.isLive &&
                    (item.type == MediaType.MOVIE || item.type == MediaType.SHORT_DRAMA) &&
                    (adminAddedIds.contains(item.id) ||
                        item.id.startsWith("admin_") ||
                        (!item.id.startsWith("tmdb_") && item.tmdbId == null))
            }
            .sortedWith(
                compareByDescending<com.example.data.model.MediaItem> { adminAddedIds.contains(it.id) }
                    .thenByDescending { maxOf(it.updatedAtMs, it.createdAtMs) }
                    .thenByDescending { it.homePriority }
            )
            .distinctBy { it.id }
    }
    val queryTrimmed = searchQuery.trim()

    val filteredItems = remember(
        allItems,
        queryTrimmed,
        searchCategory,
        selectedGenre,
        selectedActor,
        activeFacet
    ) {
        allItems.filter { item ->
            val matchesCategory = searchCategory == null || item.type == searchCategory
            val activeGenre = selectedGenre
            val matchesSelectedGenre = activeGenre == null ||
                item.genres.any { it.contains(activeGenre, ignoreCase = true) } ||
                item.language.contains(activeGenre, ignoreCase = true)

            val activeActor = selectedActor
            val matchesSelectedActor = activeActor == null ||
                item.cast.any { it.contains(activeActor, ignoreCase = true) }

            if (!matchesCategory || !matchesSelectedGenre || !matchesSelectedActor) {
                return@filter false
            }

            if (queryTrimmed.isBlank()) {
                return@filter true
            }

            val titleMatches = item.title.contains(queryTrimmed, ignoreCase = true)
            val genreMatches = item.genres.any { it.contains(queryTrimmed, ignoreCase = true) }
            val actorMatches = item.cast.any { it.contains(queryTrimmed, ignoreCase = true) }
            val extraMatches = item.country.contains(queryTrimmed, ignoreCase = true) ||
                item.language.contains(queryTrimmed, ignoreCase = true) ||
                item.provider.contains(queryTrimmed, ignoreCase = true)

            when (activeFacet) {
                SearchFacet.ALL -> titleMatches || genreMatches || actorMatches || extraMatches
                SearchFacet.TITLE -> titleMatches
                SearchFacet.GENRE -> genreMatches
                SearchFacet.ACTOR -> actorMatches
            }
        }
    }

    val initialSearchScroll = remember { viewModel.searchScrollState }
    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = initialSearchScroll.firstVisibleItemIndex,
        initialFirstVisibleItemScrollOffset = initialSearchScroll.firstVisibleItemScrollOffset
    )
    val hasSearchResults by rememberUpdatedState(filteredItems.isNotEmpty())
    LaunchedEffect(gridState) {
        snapshotFlow {
            gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
        }.collect { (index, offset) ->
            if (hasSearchResults) {
                viewModel.saveSearchScrollState(index, offset)
            }
        }
    }
    DisposableEffect(gridState) {
        onDispose {
            if (hasSearchResults) {
                viewModel.saveSearchScrollState(
                    gridState.firstVisibleItemIndex,
                    gridState.firstVisibleItemScrollOffset
                )
            }
        }
    }

    val (titleCount, genreCount, actorCount) = remember(allItems, queryTrimmed) {
        if (queryTrimmed.isBlank()) {
            Triple(0, 0, 0)
        } else {
            Triple(
                allItems.count { it.title.contains(queryTrimmed, ignoreCase = true) },
                allItems.count { it.genres.any { gen -> gen.contains(queryTrimmed, ignoreCase = true) } },
                allItems.count { it.cast.any { act -> act.contains(queryTrimmed, ignoreCase = true) } }
            )
        }
    }

    val categoryTabs = remember {
        listOf(
            SearchCategoryTab(null, "All", Icons.Default.Search),
            SearchCategoryTab(MediaType.MOVIE, "Movies", Icons.Default.Movie),
            SearchCategoryTab(MediaType.SHORT_DRAMA, "Short Dramas", Icons.Default.AutoAwesome)
        )
    }

    val quickGenres = remember {
        listOf(
            "Action",
            "Short Drama",
            "Romance",
            "Drama",
            "Crime",
            "Thriller",
            "Comedy",
            "Sci-Fi",
            "Mystery"
        )
    }

    val popularActors = remember(allItems) {
        allItems
            .flatMap { it.cast }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(10)
    }

    val advancedFilterCount = (if (activeFacet != SearchFacet.ALL) 1 else 0) + (if (selectedActor != null) 1 else 0)
    val isAnyFilterActive = queryTrimmed.isNotEmpty() ||
        searchCategory != null ||
        selectedGenre != null ||
        selectedActor != null ||
        activeFacet != SearchFacet.ALL

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF18181E), XtreamBlack, XtreamBlack)
                )
            )
            .statusBarsPadding()
    ) {
        // Clean, Spacious Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Discover",
                    style = MaterialTheme.typography.headlineSmall,
                    color = XtreamTextPrimary,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Movies & Short Dramas",
                    style = MaterialTheme.typography.bodySmall,
                    color = XtreamTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isAnyFilterActive) {
                Surface(
                    onClick = {
                        viewModel.clearAllSearchFilters()
                        activeFacet = SearchFacet.ALL
                    },
                    color = XtreamAmber.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, XtreamAmber.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("search_reset_header_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reset Search Filters",
                            tint = XtreamAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Reset",
                            color = XtreamAmber,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Focused Rounded Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { viewModel.setSearchQuery(it) },
            placeholder = {
                Text(
                    text = when (activeFacet) {
                        SearchFacet.ALL -> "Search movies and short dramas..."
                        SearchFacet.TITLE -> "Search by title..."
                        SearchFacet.GENRE -> "Search by genre (Action, Romance, Thriller)..."
                        SearchFacet.ACTOR -> "Search by star cast..."
                    },
                    color = XtreamTextMuted,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search Catalog",
                    tint = XtreamAmber
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { viewModel.setSearchQuery("") },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = "Clear Search",
                            tint = XtreamTextMuted
                        )
                    }
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("global_search_input"),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = XtreamAmber,
                unfocusedBorderColor = XtreamBorder,
                focusedTextColor = XtreamTextPrimary,
                unfocusedTextColor = XtreamTextPrimary,
                cursorColor = XtreamAmber,
                focusedContainerColor = XtreamSurfaceCard,
                unfocusedContainerColor = XtreamSurfaceCard
            )
        )

        // Single Clean Category Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categoryTabs.forEach { tab ->
                val isSelected = searchCategory == tab.type
                Surface(
                    onClick = { viewModel.setSearchCategory(if (isSelected && tab.type != null) null else tab.type) },
                    color = if (isSelected) XtreamAmber else XtreamSurfaceCard,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) XtreamAmber else XtreamBorder
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("search_cat_${tab.type?.name ?: "ALL"}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = if (isSelected) Color.Black else XtreamTextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tab.label,
                            color = if (isSelected) Color.Black else XtreamTextPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        // Quick Genre Chips + Collapsible Filters Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = { showAdvancedFilters = !showAdvancedFilters },
                color = if (showAdvancedFilters || advancedFilterCount > 0) XtreamAmber.copy(alpha = 0.16f) else XtreamSurfaceCard,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    1.dp,
                    if (showAdvancedFilters || advancedFilterCount > 0) XtreamAmber else XtreamBorder
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("search_filters_toggle")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "More Search Filters",
                        tint = XtreamAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (advancedFilterCount > 0) "Filters ($advancedFilterCount)" else "Filters",
                        color = XtreamAmber,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            quickGenres.forEach { genre ->
                val isSelected = selectedGenre?.equals(genre, ignoreCase = true) == true
                Surface(
                    onClick = { viewModel.setSelectedGenre(if (isSelected) null else genre) },
                    color = if (isSelected) XtreamAmber.copy(alpha = 0.2f) else Color.Transparent,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) XtreamAmber else XtreamBorder.copy(alpha = 0.65f)
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("search_genre_${genre.lowercase()}")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = genre,
                            color = if (isSelected) XtreamAmber else XtreamTextSecondary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }

        // Collapsible Scope & Star Cast Filters (keeps default UI uncluttered)
        AnimatedVisibility(
            visible = showAdvancedFilters,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                color = XtreamSurfaceCard,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, XtreamBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Search Scope",
                        style = MaterialTheme.typography.labelSmall,
                        color = XtreamGoldLight,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SearchFacet.values().forEach { facet ->
                            val isSelected = activeFacet == facet
                            Surface(
                                onClick = { activeFacet = facet },
                                color = if (isSelected) XtreamAmber else Color(0xFF18181E),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (isSelected) XtreamAmber else XtreamBorder),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("search_facet_${facet.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = when (facet) {
                                            SearchFacet.ALL -> Icons.Default.Search
                                            SearchFacet.TITLE -> Icons.Default.Movie
                                            SearchFacet.GENRE -> Icons.Default.Category
                                            SearchFacet.ACTOR -> Icons.Default.Person
                                        },
                                        contentDescription = null,
                                        tint = if (isSelected) Color.Black else XtreamTextSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = facet.label,
                                        color = if (isSelected) Color.Black else XtreamTextPrimary,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    if (popularActors.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "Popular Star Cast",
                            style = MaterialTheme.typography.labelSmall,
                            color = XtreamGoldLight,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            popularActors.forEach { actor ->
                                val isSelected = selectedActor?.equals(actor, ignoreCase = true) == true
                                Surface(
                                    onClick = { viewModel.setSelectedActor(if (isSelected) null else actor) },
                                    color = if (isSelected) XtreamAmber.copy(alpha = 0.22f) else Color(0xFF18181E),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (isSelected) XtreamAmber else XtreamBorder),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = null,
                                            tint = if (isSelected) XtreamAmber else XtreamTextMuted,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = actor,
                                            color = if (isSelected) XtreamAmber else XtreamTextPrimary,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Chips Bar (Actor / Genre)
        if (selectedActor != null || selectedGenre != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectedActor != null) {
                    Surface(
                        onClick = { viewModel.setSelectedActor(null) },
                        color = XtreamAmber.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, XtreamAmber),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Person, contentDescription = null, tint = XtreamAmber, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(selectedActor ?: "", color = XtreamAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.Default.Close, contentDescription = "Clear Actor Filter", tint = XtreamAmber, modifier = Modifier.size(14.dp))
                        }
                    }
                }
                if (selectedGenre != null) {
                    Surface(
                        onClick = { viewModel.setSelectedGenre(null) },
                        color = XtreamAmber.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, XtreamAmber),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Category, contentDescription = null, tint = XtreamAmber, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(selectedGenre ?: "", color = XtreamAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.Default.Close, contentDescription = "Clear Genre Filter", tint = XtreamAmber, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }

        // Results Summary Header
        if (allItems.isNotEmpty() || isAnyFilterActive) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (!isAnyFilterActive) {
                        "Browse Catalog (${filteredItems.size})"
                    } else {
                        "${filteredItems.size} Results"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = XtreamTextPrimary,
                    fontWeight = FontWeight.Bold
                )

                if (queryTrimmed.isNotEmpty()) {
                    Text(
                        text = "Titles $titleCount • Genres $genreCount • Cast $actorCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = XtreamGoldLight,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Results Poster Grid or Clean Empty State
        if (filteredItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 96.dp)
                    .testTag("search_empty_state"),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(XtreamSurfaceCard)
                            .border(1.dp, XtreamBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = XtreamAmber,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = if (!isAnyFilterActive && allItems.isEmpty()) "No content published yet" else "No results found",
                        style = MaterialTheme.typography.titleMedium,
                        color = XtreamTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (!isAnyFilterActive && allItems.isEmpty()) {
                            "Only Admin-added Movies and Short Dramas appear here. Browse again once Admin publishes new titles."
                        } else {
                            "Try a different keyword or clear active filters."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = XtreamTextMuted,
                        modifier = Modifier.padding(top = 4.dp),
                        textAlign = TextAlign.Center
                    )
                    if (isAnyFilterActive || allItems.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Surface(
                            onClick = {
                                viewModel.clearAllSearchFilters()
                                activeFacet = SearchFacet.ALL
                            },
                            color = XtreamAmber,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("search_reset_button")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Show All Titles",
                                    color = Color.Black,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = 136.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("search_results_grid")
            ) {
                itemsIndexed(
                    filteredItems,
                    key = { idx, item -> "search_${item.id}_$idx" }
                ) { _, item ->
                    Column {
                        MediaCard(
                            item = item,
                            onClick = { viewModel.openDetail(item) },
                            cardWidth = 144.dp,
                            onDownloadClick = {
                                if (item.type == MediaType.SHORT_DRAMA && item.episodes.isNotEmpty()) {
                                    downloadPickerMedia = item
                                } else {
                                    viewModel.startDownload(item)
                                    viewModel.navigateTo(com.example.ui.Screen.DOWNLOADS)
                                }
                            }
                        )

                        if (queryTrimmed.isNotEmpty()) {
                            val matchedActor = item.cast.firstOrNull { it.contains(queryTrimmed, ignoreCase = true) }
                            val matchedGenre = item.genres.firstOrNull { it.contains(queryTrimmed, ignoreCase = true) }

                            if (matchedActor != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = null,
                                        tint = XtreamGoldLight,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = matchedActor,
                                        color = XtreamGoldLight,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else if (matchedGenre != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Category,
                                        contentDescription = null,
                                        tint = LiveGreen,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = matchedGenre,
                                        color = LiveGreen,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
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

    downloadPickerMedia?.let { target ->
        ShortDramaDownloadPartsDialog(
            media = target,
            existingDownloads = fastDownloads,
            onDismiss = { downloadPickerMedia = null },
            onConfirmDownload = { selectedEpisodes ->
                downloadPickerMedia = null
                viewModel.startDownloadsForEpisodes(target, selectedEpisodes)
                viewModel.navigateTo(com.example.ui.Screen.DOWNLOADS)
            }
        )
    }
}
