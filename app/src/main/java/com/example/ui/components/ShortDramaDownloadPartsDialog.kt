package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.download.DownloadController
import com.example.data.model.DownloadStatus
import com.example.data.model.Episode
import com.example.data.model.FastDownloadItem
import com.example.data.model.MediaItem
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamBorder
import com.example.ui.theme.XtreamGoldLight
import com.example.ui.theme.XtreamSurfaceCard
import com.example.ui.theme.XtreamSurfaceVariant
import com.example.ui.theme.XtreamTextMuted
import com.example.ui.theme.XtreamTextPrimary
import com.example.ui.theme.XtreamTextSecondary

/**
 * Multi-select modal dialog allowing users to view all parts/episodes of a Short Drama,
 * choose individual parts or Select All, and queue them concurrently for offline viewing.
 */
@Composable
fun ShortDramaDownloadPartsDialog(
    media: MediaItem,
    existingDownloads: List<FastDownloadItem>,
    onDismiss: () -> Unit,
    onConfirmDownload: (List<Episode>) -> Unit
) {
    val episodes = media.episodes
    val downloadsById = remember(existingDownloads) {
        existingDownloads.associateBy { it.id }
    }
    var selectedIds by remember(media.id, episodes.size) {
        val defaultSelection = episodes
            .filter { ep ->
                val dl = downloadsById[DownloadController.buildDownloadId(media, ep)]
                dl == null || dl.status == DownloadStatus.FAILED || dl.status == DownloadStatus.PAUSED
            }
            .map { it.id }
            .toSet()
        mutableStateOf(defaultSelection.ifEmpty { episodes.map { it.id }.toSet() })
    }
    val allSelected = episodes.isNotEmpty() && selectedIds.size == episodes.size

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("short_drama_download_parts_dialog"),
            shape = RoundedCornerShape(18.dp),
            color = XtreamSurfaceCard,
            border = BorderStroke(1.dp, XtreamGoldLight.copy(alpha = 0.45f)),
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Select Parts to Download",
                            style = MaterialTheme.typography.titleMedium,
                            color = XtreamGoldLight,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = media.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = XtreamTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("download_parts_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = XtreamTextSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${selectedIds.size} of ${episodes.size} parts selected",
                        style = MaterialTheme.typography.labelMedium,
                        color = XtreamTextMuted
                    )
                    TextButton(
                        onClick = {
                            selectedIds = if (allSelected) {
                                emptySet()
                            } else {
                                episodes.map { it.id }.toSet()
                            }
                        },
                        modifier = Modifier.testTag("download_parts_select_all_btn")
                    ) {
                        Text(
                            text = if (allSelected) "Clear All" else "Select All",
                            color = XtreamGoldLight,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                HorizontalDivider(color = XtreamBorder.copy(alpha = 0.6f))
                Spacer(modifier = Modifier.height(8.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        items = episodes,
                        key = { idx, ep -> "${ep.id}_$idx" }
                    ) { idx, ep ->
                        val dlItem = downloadsById[DownloadController.buildDownloadId(media, ep)]
                        val isChecked = selectedIds.contains(ep.id)
                        val isCompleted = dlItem?.status == DownloadStatus.COMPLETED
                        val isDownloading = dlItem?.status == DownloadStatus.DOWNLOADING ||
                            dlItem?.status == DownloadStatus.QUEUED
                        val isPaused = dlItem?.status == DownloadStatus.PAUSED
                        val displayTitle = ep.title.ifBlank { "Part ${ep.episodeNumber.takeIf { it > 0 } ?: (idx + 1)}" }
                        val durationText = ep.duration.ifBlank { "HD" }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    selectedIds = if (isChecked) {
                                        selectedIds - ep.id
                                    } else {
                                        selectedIds + ep.id
                                    }
                                }
                                .testTag("download_part_row_$idx"),
                            shape = RoundedCornerShape(12.dp),
                            color = if (isChecked) {
                                XtreamGoldLight.copy(alpha = 0.12f)
                            } else {
                                XtreamSurfaceVariant.copy(alpha = 0.6f)
                            },
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isChecked) XtreamGoldLight.copy(alpha = 0.6f) else XtreamBorder.copy(alpha = 0.45f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        selectedIds = if (checked) {
                                            selectedIds + ep.id
                                        } else {
                                            selectedIds - ep.id
                                        }
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = XtreamGoldLight,
                                        uncheckedColor = XtreamTextMuted,
                                        checkmarkColor = Color.Black
                                    )
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = displayTitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = XtreamTextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = durationText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = XtreamTextMuted
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                when {
                                    isCompleted -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .background(LiveGreen.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "Downloaded",
                                                tint = LiveGreen,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Saved",
                                                color = LiveGreen,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    isDownloading -> {
                                        Box(
                                            modifier = Modifier
                                                .background(XtreamAmber.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "${dlItem?.progressPercent ?: 0}%",
                                                color = XtreamAmber,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    isPaused -> {
                                        Box(
                                            modifier = Modifier
                                                .background(XtreamAmber.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "Paused",
                                                color = XtreamAmber,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("download_parts_cancel_btn"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, XtreamBorder)
                    ) {
                        Text(
                            text = "Cancel",
                            color = XtreamTextSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Button(
                        onClick = {
                            val chosen = episodes.filter { selectedIds.contains(it.id) }
                            if (chosen.isNotEmpty()) {
                                onConfirmDownload(chosen)
                            }
                        },
                        enabled = selectedIds.isNotEmpty(),
                        modifier = Modifier
                            .weight(1.4f)
                            .height(48.dp)
                            .testTag("download_parts_confirm_btn"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = XtreamGoldLight,
                            contentColor = Color.Black,
                            disabledContainerColor = XtreamSurfaceVariant,
                            disabledContentColor = XtreamTextMuted
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Download (${selectedIds.size})",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
