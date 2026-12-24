package com.example.ui.profile

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.MainViewModel
import com.example.ui.Screen
import com.example.ui.components.VerifiedVBadge
import com.example.ui.components.rememberPosterImageRequest
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveRed
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamBlack
import com.example.ui.theme.XtreamBorder
import com.example.ui.theme.XtreamGoldLight
import com.example.ui.theme.XtreamSurfaceCard
import com.example.ui.theme.XtreamSurfaceGlass
import com.example.ui.theme.XtreamTextMuted
import com.example.ui.theme.XtreamTextPrimary
import com.example.ui.theme.XtreamTextSecondary
import com.example.util.LocalMediaStorage

@Composable
fun ProfileScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val userProfile by viewModel.userProfile.collectAsState()
    val watchHistory by viewModel.watchHistory.collectAsState()
    val watchlistCount by viewModel.watchlistCount.collectAsState()
    val authUser by viewModel.authRepository.currentUser.collectAsState()
    val allCatalog by viewModel.mediaRepository.allCatalogFlow.collectAsState()

    var showQualityDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showParentalDialog by remember { mutableStateOf(false) }
    var parentalPinInput by remember { mutableStateOf("") }
    var parentalEnabledState by remember { mutableStateOf(userProfile.parentalControlsEnabled) }
    var parentalPasswordVisible by remember { mutableStateOf(false) }
    var parentalPasswordError by remember { mutableStateOf<String?>(null) }

    var showEditProfileDialog by remember { mutableStateOf(false) }
    var editNameInput by remember { mutableStateOf("") }
    var editEmailInput by remember { mutableStateOf("") }
    var editBioInput by remember { mutableStateOf("") }
    var pendingAvatarUri by remember { mutableStateOf<Uri?>(null) }
    var removeAvatarRequested by remember { mutableStateOf(false) }
    var editProfileError by remember { mutableStateOf<String?>(null) }
    var profileFeedbackMsg by remember { mutableStateOf<String?>(null) }

    val profileAvatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            pendingAvatarUri = uri
            removeAvatarRequested = false
        }
    }

    val localVideoStreamLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null && LocalMediaStorage.isSupportedVideoUri(context, uri)) {
            val fileName = LocalMediaStorage.resolveDisplayName(context, uri)
            viewModel.openLocalVideoFile(uri, fileName)
        }
    }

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
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Profile & Settings",
                style = MaterialTheme.typography.titleLarge,
                color = XtreamTextPrimary,
                fontWeight = FontWeight.Bold
            )
            Surface(
                color = Color(0xFF261D00),
                shape = RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, XtreamAmber.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = null,
                        tint = XtreamAmber,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "100% Free VIP",
                        style = MaterialTheme.typography.labelSmall,
                        color = XtreamAmber,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("profile_lazy_column"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // Frosted Glass User Identity Card
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.dp, XtreamBorder, RoundedCornerShape(20.dp))
                        .testTag("profile_identity_card"),
                    color = XtreamSurfaceGlass
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Custom Avatar with Gold Glowing Ring
                            Box(
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.radialGradient(
                                            colors = listOf(Color(0xFF3B2A00), Color(0xFF141005))
                                        )
                                    )
                                    .border(2.dp, XtreamAmber, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (userProfile.avatarUrl.isNotBlank()) {
                                    val avatarReq = rememberPosterImageRequest(
                                        data = userProfile.avatarUrl,
                                        widthPx = 240,
                                        heightPx = 240
                                    )
                                    AsyncImage(
                                        model = avatarReq,
                                        contentDescription = "User Avatar",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Verified,
                                        contentDescription = null,
                                        tint = XtreamAmber,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(16.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = userProfile.displayName.ifBlank { authUser?.displayName ?: "Xtream Viewer" },
                                        style = MaterialTheme.typography.titleLarge,
                                        color = XtreamTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f, fill = false)
                                            .testTag("profile_display_name")
                                    )
                                    VerifiedVBadge(
                                        size = 20.dp,
                                        modifier = Modifier.testTag("profile_v_badge")
                                    )
                                }

                                Text(
                                    text = userProfile.email.ifBlank { authUser?.email ?: "Free Account" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = XtreamTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("profile_email_text")
                                )

                                if (userProfile.bio.isNotBlank()) {
                                    Text(
                                        text = userProfile.bio,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = XtreamTextMuted,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .testTag("profile_bio_text")
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                // XtreamGO Elite Badge
                                Surface(
                                    color = Color(0xFF332500),
                                    shape = RoundedCornerShape(6.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, XtreamAmber)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "★ XtreamGO Elite",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = XtreamGoldLight,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            // Pencil Icon on Right Side of Profile Identity Card to Edit Profile Details
                            IconButton(
                                onClick = {
                                    editNameInput = userProfile.displayName.ifBlank { authUser?.displayName ?: "Xtream Viewer" }
                                    editEmailInput = userProfile.email.ifBlank { authUser?.email ?: "" }
                                    editBioInput = userProfile.bio
                                    pendingAvatarUri = null
                                    removeAvatarRequested = false
                                    editProfileError = null
                                    showEditProfileDialog = true
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(XtreamAmber.copy(alpha = 0.14f))
                                    .border(1.dp, XtreamAmber.copy(alpha = 0.55f), CircleShape)
                                    .testTag("profile_edit_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit Profile Details",
                                    tint = XtreamAmber,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Member ID & Plan Details
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF101014))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Member ID",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = XtreamTextMuted,
                                        fontSize = 10.sp
                                    )
                                    Text(
                                        text = "XGO-98472-ELITE",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = XtreamTextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "Status",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = XtreamTextMuted,
                                        fontSize = 10.sp
                                    )
                                    val statusLabel = if (!userProfile.isActivated) "Paused by Admin" else "Active"
                                    val statusColor = if (!userProfile.isActivated) Color(0xFFFF6961) else LiveGreen
                                    Text(
                                        text = statusLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = statusColor,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.testTag("profile_account_status_text")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Local Device File Streaming (Zero-permission SAF Files picker -> ExoPlayer)
            item {
                Spacer(modifier = Modifier.height(14.dp))
                ProfileSettingRow(
                    icon = Icons.Default.VideoFile,
                    title = "Stream Video from Device Files",
                    subtitle = "Open MP4, MKV, MOV, WEBM or HLS (.m3u8) directly in HD player",
                    onClick = {
                        viewModel.suppressNextBackgroundLockOnce()
                        localVideoStreamLauncher.launch(
                            arrayOf(
                                "video/*",
                                "application/x-mpegURL",
                                "application/vnd.apple.mpegurl",
                                "*/*"
                            )
                        )
                    },
                    modifier = Modifier.testTag("profile_stream_local_file_btn")
                )
            }

            // Saved Watchlist Shortcut (since bottom navigation now features Downloads)
            item {
                Spacer(modifier = Modifier.height(6.dp))
                ProfileSettingRow(
                    icon = Icons.Default.Security,
                    title = "My Saved Watchlist ($watchlistCount)",
                    subtitle = "View bookmarked Movies, Short Dramas & Live TV channels",
                    onClick = { viewModel.navigateTo(Screen.FAVORITE) },
                    modifier = Modifier.testTag("profile_watchlist_btn")
                )
            }

            if (MainViewModel.isAdminEmail(userProfile.email)) {
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    ProfileSettingRow(
                        icon = Icons.Default.Security,
                        title = "एडमिन पैनल (Admin Console)",
                        subtitle = "कंटेंट, स्ट्रीमिंग लिंक, लाइव टीवी और उपयोग आँकड़े प्रबंधित करें",
                        onClick = { viewModel.navigateTo(Screen.ADMIN_PANEL) },
                        modifier = Modifier.testTag("profile_secret_admin_btn")
                    )
                }
            }

            // Feedback Banner for Profile / Custom Logo Updates
            if (!profileFeedbackMsg.isNullOrBlank()) {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_feedback_banner"),
                        color = Color(0xFF142419),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = profileFeedbackMsg.orEmpty(),
                                color = LiveGreen,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { profileFeedbackMsg = null }) {
                                Text("OK", color = XtreamAmber, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Watch History Tracker
            item {
                Column(modifier = Modifier.padding(top = 22.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = XtreamAmber,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Watch History (${watchHistory.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = XtreamTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (watchHistory.isNotEmpty()) {
                            Text(
                                text = "Clear All",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFF5252),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clickable { viewModel.clearWatchHistory() }
                                    .padding(4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (watchHistory.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = XtreamSurfaceCard,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = "No watch history recorded yet. Watch movies or shows to resume anytime.",
                                style = MaterialTheme.typography.bodySmall,
                                color = XtreamTextMuted,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            watchHistory.take(4).forEach { item ->
                                val mediaItem = allCatalog.find { it.id == item.itemId }
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(0.5.dp, XtreamBorder, RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (mediaItem != null) viewModel.openPlayer(mediaItem)
                                        },
                                    color = XtreamSurfaceCard
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = XtreamTextPrimary,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (item.episodeTitle.isNotBlank()) item.episodeTitle else "Watched recently",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = XtreamTextMuted,
                                                fontSize = 11.sp
                                            )
                                            LinearProgressIndicator(
                                                progress = { 0.65f },
                                                modifier = Modifier
                                                    .fillMaxWidth(0.85f)
                                                    .padding(top = 6.dp)
                                                    .height(3.dp)
                                                    .clip(RoundedCornerShape(2.dp)),
                                                color = XtreamAmber,
                                                trackColor = Color(0xFF262636),
                                            )
                                        }

                                        IconButton(
                                            onClick = {
                                                if (mediaItem != null) viewModel.openPlayer(mediaItem)
                                            },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = "Resume",
                                                tint = XtreamAmber
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Preferences & Settings List
            item {
                Column(modifier = Modifier.padding(top = 24.dp)) {
                    Text(
                        text = "Streaming Preferences",
                        style = MaterialTheme.typography.titleMedium,
                        color = XtreamTextPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )

                    ProfileSettingRow(
                        icon = Icons.Default.HighQuality,
                        title = "Playback & Streaming Quality",
                        subtitle = userProfile.streamingQuality,
                        onClick = { showQualityDialog = true }
                    )

                    ProfileSettingRow(
                        icon = Icons.Default.Language,
                        title = "Audio & Subtitle Language",
                        subtitle = userProfile.audioLanguage,
                        onClick = { showLanguageDialog = true }
                    )

                    ProfileSettingRow(
                        icon = Icons.Default.FamilyRestroom,
                        title = "Parental Controls (Password Lock)",
                        subtitle = if (userProfile.parentalControlsEnabled) {
                            "Enabled (Password required on reopen)"
                        } else {
                            "Disabled"
                        },
                        onClick = {
                            parentalEnabledState = userProfile.parentalControlsEnabled
                            parentalPinInput = if (userProfile.parentalControlsEnabled) {
                                userProfile.parentalPin
                            } else {
                                ""
                            }
                            parentalPasswordVisible = false
                            parentalPasswordError = null
                            showParentalDialog = true
                        },
                        modifier = Modifier.testTag("profile_parental_row")
                    )
                }
            }

            // App Version & Log Out Button
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 32.dp, bottom = 100.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Button(
                        onClick = {
                            viewModel.signOut {
                                // User signed out
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("logout_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF221111),
                            contentColor = Color(0xFFFF5252)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF442222))
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = null,
                            tint = Color(0xFFFF5252),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Log Out of XtreamGO",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFF5252)
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = "App Version 7.5.0 (Build 7500)",
                        style = MaterialTheme.typography.bodySmall,
                        color = XtreamTextMuted,
                        fontWeight = FontWeight.Medium
                    )

                    Text(
                        text = "Android 7.0+ Compatible • 100% Free",
                        style = MaterialTheme.typography.labelSmall,
                        color = XtreamTextMuted.copy(alpha = 0.7f),
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
    }

    // Quality Selector Dialog
    if (showQualityDialog) {
        val qualities = listOf("Auto (Best for Network)", "1080p Full HD", "720p HD", "Data Saver 480p", "4K Ultra HD")
        AlertDialog(
            onDismissRequest = { showQualityDialog = false },
            confirmButton = {
                TextButton(onClick = { showQualityDialog = false }) {
                    Text("Close", color = XtreamAmber)
                }
            },
            title = { Text("Default Streaming Quality", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    qualities.forEach { q ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.updateStreamingQuality(q)
                                    showQualityDialog = false
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = q,
                                color = if (q == userProfile.streamingQuality) XtreamAmber else XtreamTextPrimary,
                                fontWeight = if (q == userProfile.streamingQuality) FontWeight.Bold else FontWeight.Normal,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            },
            containerColor = XtreamSurfaceCard,
            titleContentColor = XtreamTextPrimary,
            textContentColor = XtreamTextSecondary
        )
    }

    // Language Selector Dialog
    if (showLanguageDialog) {
        val languages = listOf("English / Hindi", "Hindi Only", "Nepali", "Japanese (Original with Subtitles)", "English (US)")
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text("Close", color = XtreamAmber)
                }
            },
            title = { Text("Audio & Subtitle Language", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    languages.forEach { lang ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.updateAudioLanguage(lang)
                                    showLanguageDialog = false
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = lang,
                                color = if (lang == userProfile.audioLanguage) XtreamAmber else XtreamTextPrimary,
                                fontWeight = if (lang == userProfile.audioLanguage) FontWeight.Bold else FontWeight.Normal,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            },
            containerColor = XtreamSurfaceCard,
            titleContentColor = XtreamTextPrimary,
            textContentColor = XtreamTextSecondary
        )
    }

    // Parental Controls Dialog
    if (showParentalDialog) {
        AlertDialog(
            onDismissRequest = { showParentalDialog = false },
            modifier = Modifier.testTag("profile_parental_dialog"),
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = parentalPinInput.trim()
                        if (parentalEnabledState && trimmed.length < 4) {
                            parentalPasswordError = "Please enter a password of at least 4 characters."
                            return@Button
                        }
                        viewModel.toggleParentalControl(parentalEnabledState, trimmed)
                        profileFeedbackMsg = if (parentalEnabledState) {
                            "Parental Control enabled. Password will be required on app reopen."
                        } else {
                            "Parental Control lock disabled."
                        }
                        showParentalDialog = false
                    },
                    modifier = Modifier.testTag("profile_parental_save_btn"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = XtreamAmber,
                        contentColor = Color.Black
                    )
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showParentalDialog = false },
                    modifier = Modifier.testTag("profile_parental_cancel_btn")
                ) {
                    Text("Cancel", color = XtreamTextMuted)
                }
            },
            title = { Text("Parental Controls", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "App Reopen Password Lock",
                                color = XtreamTextPrimary,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Require password when reopening the app",
                                color = XtreamTextMuted,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        Switch(
                            checked = parentalEnabledState,
                            onCheckedChange = { checked ->
                                parentalEnabledState = checked
                                parentalPasswordError = null
                            },
                            modifier = Modifier.testTag("profile_parental_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.Black,
                                checkedTrackColor = XtreamAmber
                            )
                        )
                    }

                    if (parentalEnabledState) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Parental Lock Password",
                            style = MaterialTheme.typography.labelSmall,
                            color = XtreamTextSecondary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = parentalPinInput,
                            onValueChange = { next ->
                                if (next.length <= 32 && !next.contains('\n')) {
                                    parentalPinInput = next
                                    parentalPasswordError = null
                                }
                            },
                            placeholder = { Text("Enter password (min 4 chars)", color = XtreamTextMuted) },
                            singleLine = true,
                            isError = parentalPasswordError != null,
                            visualTransformation = if (parentalPasswordVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                IconButton(
                                    onClick = { parentalPasswordVisible = !parentalPasswordVisible },
                                    modifier = Modifier.testTag("profile_parental_visibility_toggle")
                                ) {
                                    Icon(
                                        imageVector = if (parentalPasswordVisible) {
                                            Icons.Default.VisibilityOff
                                        } else {
                                            Icons.Default.Visibility
                                        },
                                        contentDescription = if (parentalPasswordVisible) {
                                            "Hide password"
                                        } else {
                                            "Show password"
                                        },
                                        tint = XtreamTextMuted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_parental_password_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = XtreamAmber,
                                unfocusedBorderColor = XtreamBorder,
                                errorBorderColor = LiveRed,
                                focusedTextColor = XtreamTextPrimary,
                                unfocusedTextColor = XtreamTextPrimary
                            )
                        )

                        if (!parentalPasswordError.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = parentalPasswordError.orEmpty(),
                                color = LiveRed,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.testTag("profile_parental_error_text")
                            )
                        }
                    }
                }
            },
            containerColor = XtreamSurfaceCard,
            titleContentColor = XtreamTextPrimary,
            textContentColor = XtreamTextSecondary
        )
    }

    // Edit Profile Details Dialog (opened via Pencil icon on right side of Profile card)
    if (showEditProfileDialog) {
        val previewAvatarData: String = when {
            pendingAvatarUri != null -> pendingAvatarUri.toString()
            removeAvatarRequested -> ""
            else -> userProfile.avatarUrl
        }

        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            modifier = Modifier.testTag("edit_profile_dialog"),
            confirmButton = {
                Button(
                    onClick = {
                        if (editNameInput.trim().isBlank()) {
                            editProfileError = "Display name cannot be empty."
                            return@Button
                        }
                        viewModel.updateProfileDetails(
                            displayName = editNameInput,
                            email = editEmailInput,
                            bio = editBioInput,
                            avatarUri = pendingAvatarUri,
                            removeAvatar = removeAvatarRequested
                        ) { ok, message ->
                            if (ok) {
                                profileFeedbackMsg = message
                                showEditProfileDialog = false
                            } else {
                                editProfileError = message
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = XtreamAmber,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("edit_profile_save_button")
                ) {
                    Text("Save Changes", fontWeight = FontWeight.Bold, color = Color.Black)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEditProfileDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = XtreamTextMuted)
                }
            },
            title = {
                Text(
                    text = "Edit Profile Details",
                    fontWeight = FontWeight.Bold,
                    color = XtreamTextPrimary
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF231D10))
                                .border(2.dp, XtreamAmber, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (previewAvatarData.isNotBlank()) {
                                val previewReq = rememberPosterImageRequest(
                                    data = previewAvatarData,
                                    widthPx = 200,
                                    heightPx = 200
                                )
                                AsyncImage(
                                    model = previewReq,
                                    contentDescription = "Profile Photo Preview",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Verified,
                                    contentDescription = null,
                                    tint = XtreamAmber,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = {
                                    viewModel.suppressNextBackgroundLockOnce()
                                    profileAvatarPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = XtreamAmber.copy(alpha = 0.18f),
                                    contentColor = XtreamAmber
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("edit_profile_pick_avatar_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PhotoLibrary,
                                    contentDescription = null,
                                    tint = XtreamAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Choose Photo",
                                    color = XtreamAmber,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }

                            if (previewAvatarData.isNotBlank()) {
                                TextButton(
                                    onClick = {
                                        pendingAvatarUri = null
                                        removeAvatarRequested = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Text("Remove Photo", color = Color(0xFFFF6B6B), fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = editNameInput,
                        onValueChange = {
                            editNameInput = it
                            editProfileError = null
                        },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_profile_name_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = XtreamAmber,
                            unfocusedBorderColor = XtreamBorder,
                            focusedTextColor = XtreamTextPrimary,
                            unfocusedTextColor = XtreamTextPrimary,
                            focusedLabelColor = XtreamAmber,
                            unfocusedLabelColor = XtreamTextMuted
                        )
                    )

                    OutlinedTextField(
                        value = editEmailInput,
                        onValueChange = { editEmailInput = it },
                        label = { Text("Email Address") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_profile_email_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = XtreamAmber,
                            unfocusedBorderColor = XtreamBorder,
                            focusedTextColor = XtreamTextPrimary,
                            unfocusedTextColor = XtreamTextPrimary,
                            focusedLabelColor = XtreamAmber,
                            unfocusedLabelColor = XtreamTextMuted
                        )
                    )

                    OutlinedTextField(
                        value = editBioInput,
                        onValueChange = { if (it.length <= 240) editBioInput = it },
                        label = { Text("Bio / Tagline") },
                        placeholder = { Text("e.g. Cinema & Live Cricket fan", color = XtreamTextMuted) },
                        maxLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_profile_bio_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = XtreamAmber,
                            unfocusedBorderColor = XtreamBorder,
                            focusedTextColor = XtreamTextPrimary,
                            unfocusedTextColor = XtreamTextPrimary,
                            focusedLabelColor = XtreamAmber,
                            unfocusedLabelColor = XtreamTextMuted
                        )
                    )

                    if (!editProfileError.isNullOrBlank()) {
                        Text(
                            text = editProfileError.orEmpty(),
                            color = Color(0xFFFF5252),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            containerColor = XtreamSurfaceCard,
            titleContentColor = XtreamTextPrimary,
            textContentColor = XtreamTextSecondary
        )
    }
}

@Composable
fun ProfileSettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(0.5.dp, XtreamBorder, RoundedCornerShape(12.dp))
            .clickable { onClick() },
        color = XtreamSurfaceCard
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF222230)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = XtreamAmber,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = XtreamTextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = XtreamTextMuted,
                        fontSize = 11.sp
                    )
                }
            }

            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = XtreamTextMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
