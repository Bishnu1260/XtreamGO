package com.example.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.remote.TmdbCastRepository
import com.example.data.remote.TmdbSearchMatch
import com.example.ui.components.rememberPosterImageRequest
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamBlack
import com.example.ui.theme.XtreamBorder
import com.example.ui.theme.XtreamGoldLight
import com.example.ui.theme.XtreamSurfaceCard
import com.example.ui.theme.XtreamTextMuted
import com.example.ui.theme.XtreamTextPrimary
import com.example.ui.theme.XtreamTextSecondary
import java.util.Locale

internal fun normalizeTmdbTitleForMatch(raw: String): String {
    return raw.trim()
        .lowercase(Locale.ROOT)
        .replace(Regex("""\s+"""), " ")
}

@Composable
fun AdminTmdbMatchPickerDialog(
    queryTitle: String,
    matches: List<TmdbSearchMatch>,
    selectedKey: String? = null,
    defaultShowExactOnly: Boolean = false,
    onSelect: (TmdbSearchMatch) -> Unit,
    onDismiss: () -> Unit
) {
    val normalizedQuery = remember(queryTitle) { normalizeTmdbTitleForMatch(queryTitle) }
    val exactMatches = remember(matches, normalizedQuery) {
        if (normalizedQuery.isBlank()) emptyList()
        else matches.filter { normalizeTmdbTitleForMatch(it.matchedTitle) == normalizedQuery }
    }
    val hasExactFilter = exactMatches.size >= 2 && exactMatches.size < matches.size
    var showExactOnly by remember(queryTitle, hasExactFilter, defaultShowExactOnly) {
        mutableStateOf(hasExactFilter && defaultShowExactOnly)
    }
    val displayedMatches = if (showExactOnly && hasExactFilter) exactMatches else matches

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .heightIn(max = 620.dp)
                .testTag("admin_tmdb_match_picker_dialog"),
            shape = RoundedCornerShape(18.dp),
            color = XtreamSurfaceCard,
            border = BorderStroke(1.dp, XtreamAmber.copy(alpha = 0.45f))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(XtreamBlack)
                        .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Choose Movie from TMDB",
                            color = XtreamGoldLight,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (showExactOnly && hasExactFilter) {
                                "${exactMatches.size} movies with title \"$queryTitle\" — choose one"
                            } else {
                                "${displayedMatches.size} results found for \"$queryTitle\" — tap one to fill details"
                            },
                            color = XtreamTextSecondary,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("admin_tmdb_match_picker_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close TMDB movie list",
                            tint = XtreamTextSecondary
                        )
                    }
                }

                if (hasExactFilter) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(XtreamBlack)
                            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = { showExactOnly = true },
                            shape = RoundedCornerShape(20.dp),
                            color = if (showExactOnly) XtreamAmber.copy(alpha = 0.22f) else Color(0xFF18181E),
                            border = BorderStroke(
                                1.dp,
                                if (showExactOnly) XtreamAmber else XtreamBorder
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("admin_tmdb_filter_exact_btn")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = "Same Title (${exactMatches.size})",
                                    color = if (showExactOnly) XtreamGoldLight else XtreamTextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Surface(
                            onClick = { showExactOnly = false },
                            shape = RoundedCornerShape(20.dp),
                            color = if (!showExactOnly) XtreamAmber.copy(alpha = 0.22f) else Color(0xFF18181E),
                            border = BorderStroke(
                                1.dp,
                                if (!showExactOnly) XtreamAmber else XtreamBorder
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("admin_tmdb_filter_all_btn")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = "All Results (${matches.size})",
                                    color = if (!showExactOnly) XtreamGoldLight else XtreamTextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = XtreamBorder, thickness = 1.dp)

                // List of matching TMDB movies/shows
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .testTag("admin_tmdb_match_picker_list"),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(
                        items = displayedMatches,
                        key = { index, item -> "${item.resolvedMediaKind}_${item.tmdbId}_$index" }
                    ) { index, match ->
                        val itemKey = "${match.resolvedMediaKind}_${match.tmdbId}"
                        val isSelected = selectedKey != null && selectedKey == itemKey
                        val isTv = match.resolvedMediaKind.equals("tv", ignoreCase = true)
                        val yearLabel = match.releaseYear.ifBlank { "Year N/A" }
                        val langLabel = match.originalLanguage
                            .takeIf { it.isNotBlank() }
                            ?.let { TmdbCastRepository.formatLanguageName(it) }
                            .orEmpty()

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelect(match) }
                                .testTag("admin_tmdb_match_item_$index"),
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) XtreamAmber.copy(alpha = 0.14f) else Color(0xFF141418),
                            border = BorderStroke(
                                width = if (isSelected) 1.4.dp else 1.dp,
                                color = if (isSelected) XtreamAmber else XtreamBorder
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                // Poster Thumbnail
                                Box(
                                    modifier = Modifier
                                        .width(64.dp)
                                        .height(94.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF1F1F26)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (match.posterUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = rememberPosterImageRequest(
                                                data = match.posterUrl,
                                                widthPx = 192,
                                                heightPx = 282
                                            ),
                                            contentDescription = match.matchedTitle,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (isTv) Icons.Default.Tv else Icons.Default.Movie,
                                            contentDescription = null,
                                            tint = XtreamTextMuted,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                // Metadata Column
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = match.matchedTitle,
                                            color = XtreamTextPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isSelected) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "Selected",
                                                tint = LiveGreen,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))

                                    // Badges row: Year • Type • Language • Rating
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            color = XtreamAmber.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = yearLabel,
                                                color = XtreamAmber,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Surface(
                                            color = Color(0xFF23262E),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = if (isTv) "SERIES" else "MOVIE",
                                                color = XtreamTextSecondary,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        if (langLabel.isNotBlank()) {
                                            Text(
                                                text = langLabel,
                                                color = XtreamTextSecondary,
                                                fontSize = 11.sp,
                                                maxLines = 1
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (match.rating != null && match.rating > 0.0) {
                                            Icon(
                                                imageVector = Icons.Default.Star,
                                                contentDescription = null,
                                                tint = XtreamAmber,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = String.format(Locale.US, "%.1f", match.rating),
                                                color = XtreamGoldLight,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                        }
                                        Text(
                                            text = "TMDB #${match.tmdbId}",
                                            color = XtreamTextMuted,
                                            fontSize = 10.sp
                                        )
                                    }

                                    if (match.overview.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(5.dp))
                                        Text(
                                            text = match.overview,
                                            color = XtreamTextSecondary,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = XtreamBorder, thickness = 1.dp)

                // Footer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(XtreamBlack)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("admin_tmdb_match_picker_cancel_btn")
                    ) {
                        Text(
                            text = "Cancel",
                            color = XtreamTextSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
