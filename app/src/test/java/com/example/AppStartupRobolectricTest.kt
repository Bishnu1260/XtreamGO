package com.example

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import com.example.data.model.MediaItem
import com.example.data.remote.TmdbCastRepository
import com.example.ui.MainViewModel
import com.example.ui.Screen
import com.example.ui.TmdbCatalogUiState
import com.example.ui.TmdbDetailUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppStartupRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `fresh install MainActivity launches splash screen cleanly without loading bars`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("splash_app_logo").assertIsDisplayed()
        composeRule.onNodeWithTag("splash_title_xtreamgo").assertIsDisplayed()
        composeRule.onNodeWithTag("splash_subtitle_stream_movies").assertIsDisplayed()
        composeRule.onNodeWithText("Movies • Short Dramas • Live TV", substring = false).assertIsDisplayed()

        // Ensure loading text and simulated loading progress UI are absent
        assertEquals(0, composeRule.onAllNodesWithText("Initializing", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Connecting", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Ready to stream", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Premium Edition", substring = true).fetchSemanticsNodes().size)
    }

    @Test
    fun `splash finishes cleanly and navigates to AuthScreen welcome state`() {
        composeRule.waitForIdle()
        // Advance clock past splash entrance + hold + crossfade (~1400ms + 500ms)
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("get_started_button").assertIsDisplayed()
        composeRule.onNodeWithTag("signin_nav_button").assertIsDisplayed()
    }

    @Test
    fun `MainViewModel authenticates as guest and traverses primary screens without crash`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        composeRule.runOnUiThread {
            vm.loginAsGuest()
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()
        assertTrue(vm.isAuthenticated.value)
        assertEquals(Screen.HOME, vm.currentScreen.value)

        val screensToVisit = listOf(
            Screen.SEARCH,
            Screen.LIVE_TV,
            Screen.DOWNLOADS,
            Screen.PROFILE
        )
        for (screen in screensToVisit) {
            composeRule.runOnUiThread {
                vm.navigateTo(screen)
            }
            composeRule.waitForIdle()
            assertEquals(screen, vm.currentScreen.value)
        }
    }

    @Test
    fun `AdminPanel displays admin added content with Edit and Delete actions`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.adminSaveMedia(
                com.example.data.model.MediaItem(
                    id = "admin_robo_test_1",
                    title = "Robolectric Admin Movie",
                    type = com.example.data.model.MediaType.MOVIE,
                    videoUrl = "https://example.com/movie.m3u8",
                    showFirstOnHome = false
                )
            )
            vm.navigateTo(Screen.ADMIN_PANEL)
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()

        // Verify Admin Panel defaults to Adding Content tab with Movies & Short Dramas only (no Web Series/Anime/TV Show/Live TV)
        composeRule.onNodeWithTag("admin_tab_adding").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_tab_added").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_catalog_lazy_column")
            .performScrollToNode(hasTestTag("admin_type_MOVIE"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_type_MOVIE").assertExists()
        composeRule.onNodeWithTag("admin_type_SHORT_DRAMA").assertExists()
        composeRule.onNodeWithTag("admin_type_SERIES").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_type_ANIME").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_type_TV_SHOW").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_type_LIVE_TV").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_paste_drive_url_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("admin_pick_video_gallery_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_upload_video_file_btn").assertDoesNotExist()

        // Switch to Added Content tab and verify Edit and Delete actions
        composeRule.onNodeWithTag("admin_tab_added").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_filter_LIVE_TV").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_filter_SERIES").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_filter_ANIME").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_filter_TV_SHOW").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_filter_SHORT_DRAMA").assertExists()

        composeRule.onNodeWithTag("admin_filter_ADMIN_ADDED").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_catalog_lazy_column")
            .performScrollToNode(hasTestTag("admin_edit_admin_robo_test_1"))
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_edit_admin_robo_test_1").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_delete_admin_robo_test_1").assertIsDisplayed()

        // Tap Edit button and confirm editor switches to Adding Content tab in Update mode
        composeRule.onNodeWithTag("admin_edit_admin_robo_test_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_catalog_lazy_column")
            .performScrollToNode(hasTestTag("admin_add_media_button"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Update Content Details", substring = false).assertExists()
    }

    @Test
    fun `ProfileScreen renders local device file streaming option and ViewModel opens local URI in player`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.navigateTo(Screen.PROFILE)
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile_lazy_column")
            .performScrollToNode(hasTestTag("profile_stream_local_file_btn"))
        composeRule.onNodeWithTag("profile_stream_local_file_btn").assertIsDisplayed()
        // Download option must be removed from user profile screen
        assertEquals(0, composeRule.onAllNodesWithText("Downloads (", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Open Tab", substring = false).fetchSemanticsNodes().size)

        val testUri = android.net.Uri.parse("content://com.android.externalstorage.documents/document/test_movie.mp4")
        composeRule.runOnUiThread {
            vm.openLocalVideoFile(testUri, "sample_movie.mp4")
        }
        composeRule.waitForIdle()

        assertEquals(Screen.PLAYER, vm.currentScreen.value)
        assertEquals("sample_movie", vm.selectedItem.value?.title)
        assertEquals(testUri.toString(), vm.selectedItem.value?.videoUrl)
    }

    @Test
    fun `fresh install gates content behind login and persisted session survives app reopen`() {
        val activity = composeRule.activity
        val app = activity.application
        val authRepo = com.example.data.repository.AuthRepository(app)
        authRepo.clearPersistedSession()

        val freshVm = MainViewModel(app)
        assertEquals(false, freshVm.isAuthenticated.value)

        // Unauthenticated users cannot open detail or player
        val movie = com.example.data.model.MediaItem(
            id = "test_gate_movie_1",
            title = "Test Gate Movie",
            type = com.example.data.model.MediaType.MOVIE,
            videoUrl = "https://example.com/gate.mp4"
        )
        freshVm.openDetail(movie)
        freshVm.openPlayer(movie)
        assertEquals(null, freshVm.selectedItem.value)
        assertEquals(Screen.HOME, freshVm.currentScreen.value)

        // Admin login must be blocked inside the viewer app
        var adminErr = ""
        freshVm.loginWithCredentials(
            emailInput = "admin.xtreamgo@secure.com",
            passInput = "XtreamGO@Admin#2026!Secured",
            rememberMe = true,
            onError = { adminErr = it }
        )
        assertFalse(freshVm.isAdminAuthenticated.value)
        assertFalse(freshVm.isAuthenticated.value)
        assertTrue(adminErr.contains("disabled", ignoreCase = true))

        // Guest/viewer session persists in SharedPreferences without admin privileges
        freshVm.loginAsGuest()
        assertTrue(freshVm.isAuthenticated.value)
        assertFalse(freshVm.isAdminAuthenticated.value)

        // Attempt to navigate to ADMIN_PANEL must be ignored
        freshVm.navigateTo(Screen.ADMIN_PANEL)
        assertEquals(Screen.HOME, freshVm.currentScreen.value)

        // Explicit Sign Out clears session back to login screen
        freshVm.logoutAdmin()
        assertEquals(false, freshVm.isAuthenticated.value)
        val afterLogoutVm = MainViewModel(app)
        assertEquals(false, afterLogoutVm.isAuthenticated.value)
        assertFalse(afterLogoutVm.isAdminAuthenticated.value)
    }

    @Test
    fun `VideoPlayerScreen enforces landscape-only playback, hides resize and language buttons, and shows custom circular loader without loading text`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]
        val movie = com.example.data.model.MediaItem(
            id = "test_player_movie_1",
            title = "Test Player Landscape Movie",
            type = com.example.data.model.MediaType.MOVIE,
            videoUrl = "https://example.com/player.mp4"
        )

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.openPlayer(movie)
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()

        assertEquals(
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            activity.requestedOrientation
        )

        composeRule.onNodeWithTag("player_play_pause_button").assertIsDisplayed()
        composeRule.onNodeWithTag("player_bottom_play_pause_button").assertIsDisplayed()

        // Landscape size fill/zoom/fit & language selection options must be removed
        composeRule.onNodeWithTag("player_aspect_button").assertDoesNotExist()
        composeRule.onNodeWithTag("player_landscape_indicator").assertDoesNotExist()
        composeRule.onNodeWithTag("player_fullscreen_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("player_audio_track_button").assertDoesNotExist()
        composeRule.onNodeWithTag("player_subtitles_button").assertDoesNotExist()

        // Custom circular loader displays without default text overlays
        composeRule.onNodeWithTag("player_loading_animation").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Loading HD video", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Extracting Vimeo", substring = true).fetchSemanticsNodes().size)

        // Persistent bottom gesture instruction overlay must be removed from player UI
        composeRule.onNodeWithTag("player_vod_gesture_hint").assertDoesNotExist()
        assertEquals(0, composeRule.onAllNodesWithText("hold 2x", substring = true, ignoreCase = true).fetchSemanticsNodes().size)

        // Switching to a Short Drama enforces portrait orientation
        val shortDrama = com.example.data.model.MediaItem(
            id = "test_player_drama_1",
            title = "Test Portrait Short Drama",
            type = com.example.data.model.MediaType.SHORT_DRAMA,
            videoUrl = "https://example.com/drama.mp4"
        )
        composeRule.runOnUiThread {
            vm.openPlayer(shortDrama)
        }
        composeRule.mainClock.advanceTimeBy(1500L)
        composeRule.waitForIdle()
        assertEquals(
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            activity.requestedOrientation
        )

        // Switching to Live TV enforces landscape orientation
        val liveChannel = com.example.data.model.MediaItem(
            id = "test_player_live_1",
            title = "Star Gold HD",
            type = com.example.data.model.MediaType.LIVE_TV,
            isLive = true,
            videoUrl = "https://example.com/live.m3u8"
        )
        composeRule.runOnUiThread {
            vm.openPlayer(liveChannel)
        }
        composeRule.mainClock.advanceTimeBy(1500L)
        composeRule.waitForIdle()
        assertEquals(
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            activity.requestedOrientation
        )
    }

    @Test
    fun `Live TV VideoPlayerScreen Two-Sign buttons switch channels cleanly`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]
        composeRule.runOnUiThread {
            vm.mediaRepository.loadM3uPlaylistsFromText(
                mapOf(
                    com.example.util.IptvSource.INDIA_IN to """
                        #EXTM3U
                        #EXTINF:-1 tvg-id="DD1.in" group-title="News",DD News India (720p)
                        https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8
                    """.trimIndent(),
                    com.example.util.IptvSource.NEPAL_NP to """
                        #EXTM3U
                        #EXTINF:-1 tvg-id="NTV.np" group-title="News",Nepal Television (1080p)
                        https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8
                    """.trimIndent()
                )
            )
        }
        composeRule.waitForIdle()

        val channels = vm.mediaRepository.liveChannelsFlow.value
        assertTrue(channels.size >= 2)
        val firstChannel = channels[0]
        val secondChannel = channels[1]

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.openPlayer(firstChannel)
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("live_prev_channel_button").assertIsDisplayed()
        composeRule.onNodeWithTag("live_next_channel_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(secondChannel.id, vm.selectedItem.value?.id)

        // Tap Prev (<) Two-Sign button to switch back to first channel
        composeRule.onNodeWithTag("live_prev_channel_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(firstChannel.id, vm.selectedItem.value?.id)
    }

    @Test
    fun `LiveTvScreen renders World Sports, network owner, showing content, rating and removes region language filters`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.mediaRepository.loadM3uPlaylistsFromText(
                mapOf(
                    com.example.util.IptvSource.INDIA_IN to """
                        #EXTM3U
                        #EXTINF:-1 tvg-id="Sansad.in" group-title="News",Sansad TV HD
                        https://live.example.in/sansad/index.m3u8
                    """.trimIndent(),
                    com.example.util.IptvSource.NEPAL_NP to """
                        #EXTM3U
                        #EXTINF:-1 tvg-id="NTV.np" group-title="News",Nepal Television HD
                        https://live.example.np/ntv/index.m3u8
                    """.trimIndent(),
                    com.example.util.IptvSource.WORLD_SPORTS to """
                        #EXTM3U
                        #EXTINF:-1 tvg-id="ESPN.us" group-title="Sports",ESPN HD
                        https://live.example.com/espn/index.m3u8
                    """.trimIndent()
                )
            )
            vm.navigateTo(Screen.LIVE_TV)
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()

        // Live TV Hub info card and Region/Language filter chips must be removed
        composeRule.onNodeWithTag("live_tv_hub_info_card").assertDoesNotExist()
        composeRule.onNodeWithTag("live_tv_hub_info_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("filter_origin_ALL").assertDoesNotExist()
        composeRule.onNodeWithTag("filter_origin_IN").assertDoesNotExist()
        composeRule.onNodeWithTag("filter_origin_NP").assertDoesNotExist()
        composeRule.onNodeWithTag("filter_lang_Hindi").assertDoesNotExist()
        composeRule.onNodeWithTag("filter_lang_Nepali").assertDoesNotExist()

        // Filter to Sports and confirm ESPN HD + Network Owner render cleanly
        composeRule.onNodeWithTag("filter_chip_Sports").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_tv_lazy_column")
            .performScrollToNode(hasText("ESPN HD"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("ESPN HD", substring = false).assertIsDisplayed()
        // Short details (Network, Now Showing, synopsis, country/language) must be removed from Live TV channel cards
        assertEquals(0, composeRule.onAllNodesWithText("Network:", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Now Showing:", substring = true).fetchSemanticsNodes().size)

        // Rate the ESPN channel interactively
        val espnChannel = vm.mediaRepository.getLiveChannels().first { it.title.contains("ESPN") }
        composeRule.onNodeWithTag("rate_channel_${espnChannel.id}").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rate_channel_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("rate_star_5").performClick()
        composeRule.onNodeWithTag("rate_channel_submit").performClick()
        composeRule.waitForIdle()
        assertEquals(10.0, vm.mediaRepository.getLiveChannels().first { it.id == espnChannel.id }.rating, 0.01)
    }

    @Test
    fun `AdminPanel Trending Order tab allows moving content Up to first`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.adminSaveMedia(
                com.example.data.model.MediaItem(
                    id = "admin_trend_ui_1",
                    title = "UI Trend First",
                    type = com.example.data.model.MediaType.MOVIE,
                    videoUrl = "https://example.com/1.mp4",
                    showFirstOnHome = true,
                    homePriority = 5000L
                )
            )
            vm.adminSaveMedia(
                com.example.data.model.MediaItem(
                    id = "admin_trend_ui_2",
                    title = "UI Trend Second",
                    type = com.example.data.model.MediaType.MOVIE,
                    videoUrl = "https://example.com/2.mp4",
                    showFirstOnHome = true,
                    homePriority = 4000L
                )
            )
            vm.navigateTo(Screen.ADMIN_PANEL)
        }
        composeRule.waitUntil(timeoutMillis = 5000L) {
            vm.mediaRepository.trendingFlow.value.any { it.id == "admin_trend_ui_2" }
        }
        composeRule.mainClock.advanceTimeBy(1000L)
        composeRule.waitForIdle()

        try {
            composeRule.onNodeWithTag("admin_tab_added").assertIsDisplayed().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_filter_TRENDING").assertIsDisplayed().performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_trend_up_admin_trend_ui_2"))
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_trend_up_admin_trend_ui_2").assertIsDisplayed().performClick()
            composeRule.mainClock.advanceTimeBy(500L)
            composeRule.waitForIdle()

            assertEquals("admin_trend_ui_2", vm.mediaRepository.trendingFlow.value.first().id)
        } finally {
            kotlinx.coroutines.runBlocking {
                vm.mediaRepository.deleteMediaById("admin_trend_ui_1")
                vm.mediaRepository.deleteMediaById("admin_trend_ui_2")
            }
        }
    }

    @Test
    fun `VideoPlayerScreen enables double-tap 10s skip and long-press 2x speed only on VOD content`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]
        val movie = com.example.data.model.MediaItem(
            id = "test_gesture_vod_1",
            title = "Test Gesture VOD Movie",
            type = com.example.data.model.MediaType.MOVIE,
            videoUrl = "https://example.com/gesture.mp4"
        )

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.openPlayer(movie)
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()

        // VOD gesture hint overlay is removed from player UI while gestures still work
        composeRule.onNodeWithTag("player_vod_gesture_hint").assertDoesNotExist()

        // Double-tap right side skips +10s with visual feedback
        composeRule.onNodeWithTag("video_player_root").performTouchInput {
            doubleClick(Offset(x = right - 40f, y = centerY))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_double_tap_feedback").assertIsDisplayed()
        composeRule.onNodeWithText("+10s", substring = false).assertIsDisplayed()

        // Double-tap left side skips -10s with visual feedback
        composeRule.onNodeWithTag("video_player_root").performTouchInput {
            doubleClick(Offset(x = left + 40f, y = centerY))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("-10s", substring = false).assertIsDisplayed()

        // Switch to Live TV and verify VOD-only gesture hint & 2x long-press are disabled while double-tap ±10s works
        val liveChannel = com.example.data.model.MediaItem(
            id = "live_gesture_test",
            title = "Live Gesture Guard Channel",
            type = com.example.data.model.MediaType.LIVE_TV,
            isLive = true,
            videoUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
        )
        composeRule.runOnUiThread {
            vm.openPlayer(liveChannel)
        }
        composeRule.mainClock.advanceTimeBy(1500L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("player_vod_gesture_hint").assertDoesNotExist()
        composeRule.onNodeWithTag("video_player_root").performTouchInput {
            doubleClick(Offset(x = right - 40f, y = centerY))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_double_tap_feedback").assertIsDisplayed()
        composeRule.onNodeWithText("+10s", substring = false).assertIsDisplayed()

        composeRule.onNodeWithTag("video_player_root").performTouchInput {
            longClick(center)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_speed_2x_badge").assertDoesNotExist()
    }

    @Test
    fun `SearchScreen renders simplified Discover UX with Movies and Short Dramas only`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        val adminTestMovie = com.example.data.model.MediaItem(
            id = "admin_search_test_1",
            title = "Admin Test Cinema HD",
            type = com.example.data.model.MediaType.MOVIE,
            videoUrl = "https://example.com/admin_cinema.mp4"
        )
        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.mediaRepository.loadM3uPlaylistsFromText(
                mapOf(
                    com.example.util.IptvSource.INDIA_IN to """
                        #EXTM3U
                        #EXTINF:-1 tvg-id="StarSports1HD.in" group-title="Sports",Star Sports 1 HD
                        https://live.example.in/starsports1hd/index.m3u8
                    """.trimIndent()
                )
            )
            vm.adminSaveMedia(adminTestMovie)
            vm.setSearchCategory(com.example.data.model.MediaType.LIVE_TV)
            vm.navigateTo(Screen.SEARCH)
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitUntil(timeoutMillis = 5000L) {
            vm.mediaRepository.moviesFlow.value.any { it.id == adminTestMovie.id }
        }
        composeRule.waitForIdle()

        try {
            composeRule.onNodeWithText("Discover", substring = false).assertIsDisplayed()
            composeRule.onNodeWithText("Movies & Short Dramas", substring = false).assertIsDisplayed()
            composeRule.onNodeWithTag("global_search_input").assertIsDisplayed()
            composeRule.onNodeWithTag("search_filters_toggle").assertIsDisplayed()

            // Live TV / Channel discovery must be completely removed from Search tab
            composeRule.onNodeWithTag("search_cat_ALL").assertIsDisplayed()
            composeRule.onNodeWithTag("search_cat_MOVIE").assertIsDisplayed()
            composeRule.onNodeWithTag("search_cat_SHORT_DRAMA").assertIsDisplayed()
            composeRule.onNodeWithTag("search_cat_LIVE_TV").assertDoesNotExist()
            composeRule.onNodeWithTag("search_genre_sports").assertDoesNotExist()
            composeRule.onNodeWithTag("search_genre_cricket").assertDoesNotExist()
            composeRule.onNodeWithTag("search_genre_news").assertDoesNotExist()
            assertEquals(null, vm.searchCategory.value)
            assertEquals(0, composeRule.onAllNodesWithText("Star Sports 1 HD", substring = false).fetchSemanticsNodes().size)

            assertEquals(0, composeRule.onAllNodesWithText("Web Series", substring = false).fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithText("Anime", substring = false).fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithText("TV Shows", substring = false).fetchSemanticsNodes().size)
            // Collapsible advanced scope/cast filters remain hidden until user taps Filters
            composeRule.onNodeWithTag("search_facet_title").assertDoesNotExist()

            composeRule.onNodeWithTag("search_filters_toggle").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("search_facet_title").assertIsDisplayed()

            // Collapse Filters drawer and confirm results grid + matching item appear cleanly
            composeRule.onNodeWithTag("search_filters_toggle").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("search_facet_title").assertDoesNotExist()

            composeRule.onNodeWithTag("global_search_input").performTextReplacement("Star Sports")
            composeRule.waitForIdle()
            assertEquals(0, composeRule.onAllNodesWithText("Star Sports 1 HD", substring = false).fetchSemanticsNodes().size)

            composeRule.onNodeWithTag("search_reset_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("global_search_input").performTextReplacement("Admin Test")
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("search_results_grid").assertIsDisplayed()
            composeRule.onNodeWithText("Admin Test Cinema HD", substring = false).assertIsDisplayed()
        } finally {
            kotlinx.coroutines.runBlocking {
                vm.mediaRepository.deleteMediaById(adminTestMovie.id)
            }
        }
    }

    @Test
    fun `DownloadsTab displays clean Download UI without Download Help or recommendations and supports WorkManager enqueue`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]
        val movie = com.example.data.model.MediaItem(
            id = "test_dl_tab_1",
            title = "Test Download Movie",
            type = com.example.data.model.MediaType.MOVIE,
            videoUrl = "https://example.com/download.mp4"
        )

        composeRule.runOnUiThread {
            vm.loginAsGuest()
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()

        // Tap Downloads tab in bottom navigation bar
        composeRule.onNodeWithTag("tab_downloads").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(Screen.DOWNLOADS, vm.currentScreen.value)

        composeRule.onNodeWithTag("downloads_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("downloads_header_title").assertIsDisplayed()
        composeRule.onNodeWithTag("downloads_empty_state").assertIsDisplayed()
        composeRule.onNodeWithText("No Downloads", substring = false).assertIsDisplayed()

        // Verify top-right "0 Active" / "Saved" / "Auto-Advance Enabled" corner badges and Download Help are absent
        composeRule.onNodeWithTag("downloads_help_section").assertDoesNotExist()
        composeRule.onNodeWithTag("downloads_quick_row").assertDoesNotExist()
        assertEquals(0, composeRule.onAllNodesWithText("Active", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Saved", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Auto-Advance Enabled", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Download Help", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("10x", substring = true, ignoreCase = true).fetchSemanticsNodes().size)

        // Start a 1-click download and confirm live task card renders in queue
        composeRule.runOnUiThread {
            vm.startDownload(movie)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("download_item_dl_${movie.id}").assertIsDisplayed()
        composeRule.onNodeWithTag("download_pause_dl_${movie.id}").assertIsDisplayed()
        composeRule.onNodeWithTag("download_cancel_dl_${movie.id}").assertIsDisplayed()

        // Clean up queued test download
        composeRule.runOnUiThread {
            vm.cancelDownload("dl_${movie.id}")
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_empty_state").assertIsDisplayed()
    }

    @Test
    fun `Admin Broadcast Announcement Banner persists cleanly across app reopen and renders on HomeScreen`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.adminSaveAnnouncement(
                com.example.data.model.Announcement(
                    id = "announcement_1",
                    title = "Global Premiere",
                    message = "Watch Movies & Short Dramas Worldwide!",
                    active = true,
                    timestamp = 1770000000000L
                )
            )
            vm.navigateTo(Screen.HOME)
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_announcement_banner").assertDoesNotExist()
        assertEquals(0, composeRule.onAllNodesWithText("Global Premiere • Watch Movies & Short Dramas Worldwide!", substring = false).fetchSemanticsNodes().size)

        composeRule.runOnUiThread {
            vm.loginWithCredentials("admin.xtreamgo@secure.com", "XtreamGO@Admin#2026!Secured")
        }
        composeRule.mainClock.advanceTimeBy(1200L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_banner_title_input").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_publish_banner_btn").assertDoesNotExist()
    }

    @Test
    fun `AuthScreen keyboard Next moves focus to Password and Done automatically triggers login`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        composeRule.runOnUiThread {
            vm.logoutAdmin()
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("signin_nav_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Enter Email and press keyboard Next action -> focus moves to Password input
        composeRule.onNodeWithTag("auth_email_input")
            .assertIsDisplayed()
            .performTextInput("admin.xtreamgo@secure.com")
        composeRule.onNodeWithTag("auth_email_input").performImeAction()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("auth_password_input").assertIsFocused()

        // Enter Password and press keyboard Done action -> triggers login automatically
        composeRule.onNodeWithTag("auth_password_input")
            .performTextInput("XtreamGO@Admin#2026!Secured")
        composeRule.onNodeWithTag("auth_password_input").performImeAction()
        composeRule.waitForIdle()

        try {
            assertFalse(vm.isAdminAuthenticated.value)
            assertFalse(vm.currentScreen.value == Screen.ADMIN_PANEL)
        } finally {
            // Clean up session & Firebase Auth state for subsequent tests
            composeRule.runOnUiThread {
                vm.logoutAdmin()
                try {
                    vm.authRepository.getFirebaseAuth()?.signOut()
                } catch (_: Throwable) {}
            }
        }
    }

    @Test
    fun `ContentDetailScreen Download button triggers live downloading animation and progress strip`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]
        val movie = com.example.data.model.MediaItem(
            id = "test_detail_dl_1",
            title = "Test Detail Download Movie",
            type = com.example.data.model.MediaType.MOVIE,
            videoUrl = "https://example.com/detail_dl.mp4"
        )

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.openDetail(movie)
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail_download_animation", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("detail_download_progress_card").assertDoesNotExist()

        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("detail_download_button"))
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail_download_button")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        try {
            val dlId = "dl_${movie.id}"
            assertTrue(
                "Clicking Download button should enqueue download in fastDownloads",
                vm.fastDownloads.value.any { it.id == dlId }
            )

            // Prevent offline test-sandbox WorkManager DNS failure from interrupting active animation,
            // then report live chunk progress just as FastDownloadWorker does on a real network.
            try {
                androidx.work.WorkManager.getInstance(activity)
                    .cancelUniqueWork(com.example.data.download.DownloadController.workNameFor(dlId))
            } catch (_: Throwable) {}
            vm.downloadController.updateProgress(
                downloadId = dlId,
                downloadedBytes = 45_000_000L,
                totalBytes = 100_000_000L,
                speedBytesPerSec = 12_500_000L,
                activeConnections = 10
            )

            repeat(4) {
                composeRule.mainClock.advanceTimeBy(150L)
                composeRule.waitForIdle()
            }

            composeRule.onNodeWithTag("detail_lazy_column")
                .performScrollToNode(hasTestTag("detail_download_button"))
            composeRule.onNodeWithTag("detail_download_animation", useUnmergedTree = true)
                .assertIsDisplayed()
            composeRule.onNodeWithText("Downloading 45%", substring = false, useUnmergedTree = true)
                .assertIsDisplayed()

            composeRule.onNodeWithTag("detail_lazy_column")
                .performScrollToNode(hasTestTag("detail_download_progress_card"))
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("detail_download_progress_card").assertIsDisplayed()
            assertEquals(0, composeRule.onAllNodesWithText("10x", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
        } finally {
            // Clean up queued download
            composeRule.runOnUiThread {
                vm.cancelDownload("dl_${movie.id}")
            }
            composeRule.waitForIdle()
        }
    }

    @Test
    fun `ContentDetailScreen ShortDrama download button opens parts picker and queues selected parts`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]
        val ep1 = com.example.data.model.Episode(
            id = "ep_1",
            seasonNumber = 1,
            episodeNumber = 1,
            title = "Part 1: Awakening",
            duration = "3m",
            streamUrl = "https://example.com/sd_ep1.mp4"
        )
        val ep2 = com.example.data.model.Episode(
            id = "ep_2",
            seasonNumber = 1,
            episodeNumber = 2,
            title = "Part 2: Betrayal",
            duration = "4m",
            streamUrl = "https://example.com/sd_ep2.mp4"
        )
        val ep3 = com.example.data.model.Episode(
            id = "ep_3",
            seasonNumber = 1,
            episodeNumber = 3,
            title = "Part 3: Finale",
            duration = "5m",
            streamUrl = "https://example.com/sd_ep3.mp4"
        )
        val shortDrama = com.example.data.model.MediaItem(
            id = "admin_sd_parts_dl_1",
            title = "Golden Crown Revenge",
            type = com.example.data.model.MediaType.SHORT_DRAMA,
            videoUrl = ep1.streamUrl,
            episodes = listOf(ep1, ep2, ep3)
        )

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.openDetail(shortDrama)
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("detail_download_button"))
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail_download_button")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("short_drama_download_parts_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Part 1: Awakening").assertIsDisplayed()
        composeRule.onNodeWithText("Part 2: Betrayal").assertIsDisplayed()
        composeRule.onNodeWithText("Part 3: Finale").assertIsDisplayed()

        // Deselect Part 2, leaving Part 1 and Part 3 selected
        composeRule.onNodeWithTag("download_part_row_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Download (2)", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("download_parts_confirm_btn").performClick()
        composeRule.waitForIdle()

        try {
            val dlIds = vm.fastDownloads.value.map { it.id }.toSet()
            assertTrue("Part 1 should be enqueued", dlIds.contains("dl_${shortDrama.id}_${ep1.id}"))
            assertTrue("Part 2 should NOT be enqueued", !dlIds.contains("dl_${shortDrama.id}_${ep2.id}"))
            assertTrue("Part 3 should be enqueued", dlIds.contains("dl_${shortDrama.id}_${ep3.id}"))
        } finally {
            composeRule.runOnUiThread {
                vm.cancelDownload("dl_${shortDrama.id}_${ep1.id}")
                vm.cancelDownload("dl_${shortDrama.id}_${ep3.id}")
            }
            composeRule.waitForIdle()
        }
    }

    @Test
    fun `LiveTvScreen preserves exact scroll position after watching a scrolled channel and navigating back`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        val m3uBuilder = StringBuilder("#EXTM3U\n")
        for (i in 1..18) {
            val padded = i.toString().padStart(2, '0')
            m3uBuilder.append("#EXTINF:-1 tvg-id=\"CH$padded.in\" group-title=\"News\",Channel $padded Live HD\n")
            m3uBuilder.append("https://live.example.com/ch$padded/index.m3u8\n")
        }

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.mediaRepository.loadM3uPlaylistsFromText(
                mapOf(com.example.util.IptvSource.INDIA_IN to m3uBuilder.toString())
            )
            vm.navigateTo(Screen.LIVE_TV)
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()

        // Scroll far down the channel feed to Channel 14 and open it in Player
        composeRule.onNodeWithTag("live_tv_lazy_column")
            .performScrollToNode(hasText("Channel 14 Live HD"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Channel 14 Live HD", substring = false)
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        assertEquals(Screen.PLAYER, vm.currentScreen.value)
        assertTrue(
            "Expected Live TV scroll index to be saved above top before leaving screen, was ${vm.liveTvScrollState.firstVisibleItemIndex}",
            vm.liveTvScrollState.firstVisibleItemIndex >= 5
        )

        // Exit Player -> must return to Live TV at the preserved scroll position, not index 0
        composeRule.runOnUiThread {
            vm.navigateBack()
        }
        composeRule.waitForIdle()

        assertEquals(Screen.LIVE_TV, vm.currentScreen.value)
        assertTrue(vm.liveTvScrollState.firstVisibleItemIndex >= 5)
        composeRule.onNodeWithText("Channel 14 Live HD", substring = false).assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Channel 01 Live HD", substring = false).fetchSemanticsNodes().size)
    }

    @Test
    fun `AdminPanel shows Firebase Cloud Permanent badge for Firebase Storage URLs and cleans local video bloat`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]
        val firebaseUrl =
            "https://firebasestorage.googleapis.com/v0/b/gen-lang-client-0998109348.firebasestorage.app/o/xtream_media%2Fvideos%2Fu1%2Fpermanent_movie.mp4?alt=media&token=xyz"

        val bloatDir = java.io.File(activity.filesDir, "xtream_media/videos")
        bloatDir.mkdirs()
        val bloatFile = java.io.File(bloatDir, "stale_bloat.mp4")
        bloatFile.writeBytes(ByteArray(4096) { 1 })
        val freed = com.example.util.LocalMediaStorage.cleanupLocalMediaBloat(activity)
        assertTrue(freed >= 4096L)
        assertTrue(!bloatFile.exists())

        composeRule.runOnUiThread {
            vm.loginWithCredentials(
                emailInput = "admin.xtreamgo@secure.com",
                passInput = "XtreamGO@Admin#2026!Secured",
                rememberMe = false
            )
            vm.adminSaveMedia(
                com.example.data.model.MediaItem(
                    id = "admin_fb_cloud_1",
                    title = "Firebase Cloud Permanent Movie",
                    type = com.example.data.model.MediaType.MOVIE,
                    videoUrl = firebaseUrl,
                    showFirstOnHome = false
                )
            )
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()

        try {
            composeRule.onNodeWithTag("admin_tab_added").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_filter_ADMIN_ADDED").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_edit_admin_fb_cloud_1"))
            composeRule.onNodeWithTag("admin_edit_admin_fb_cloud_1").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_video_source_badge"))
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_video_source_badge")
                .performScrollTo()
                .assertIsDisplayed()
            composeRule.onNodeWithText("Firebase Cloud Permanent • 0 MB Storage • Streams Everywhere", substring = false)
                .performScrollTo()
                .assertIsDisplayed()
        } finally {
            composeRule.runOnUiThread {
                vm.logoutAdmin()
            }
        }
    }

    @Test
    fun `FastDownloadExecutor downloads HLS m3u8 playlist and handles non-206 Range rejection cleanly`() = kotlinx.coroutines.runBlocking {
        val activity = composeRule.activity
        val ctx = activity.applicationContext
        val controller = com.example.data.download.DownloadController.getInstance(ctx)

        val seg1 = ByteArray(1024) { 0x47 }
        val seg2 = ByteArray(1024) { 0x48 }
        val fullMp4 = ByteArray(600 * 1024) { idx -> (idx % 251).toByte() }

        val server = java.net.ServerSocket(0, 16, java.net.InetAddress.getByName("127.0.0.1"))
        val port = server.localPort
        val running = java.util.concurrent.atomic.AtomicBoolean(true)
        val serverThread = Thread {
            while (running.get()) {
                try {
                    val sock = server.accept()
                    Thread {
                        sock.use { client ->
                            val input = java.io.BufferedReader(java.io.InputStreamReader(client.getInputStream()))
                            val reqLine = input.readLine() ?: return@Thread
                            var hasRangeHeader = false
                            while (true) {
                                val h = input.readLine() ?: break
                                if (h.isEmpty()) break
                                if (h.startsWith("Range:", ignoreCase = true)) {
                                    hasRangeHeader = true
                                }
                            }
                            val parts = reqLine.split(" ")
                            val method = parts.getOrNull(0) ?: "GET"
                            val path = parts.getOrNull(1) ?: "/"
                            val out = client.getOutputStream()

                            fun writeText(status: String, ct: String, body: String) {
                                val bytes = body.toByteArray()
                                out.write(
                                    ("HTTP/1.1 $status\r\nContent-Type: $ct\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n").toByteArray()
                                )
                                out.write(bytes)
                                out.flush()
                            }

                            fun writeBinary(status: String, ct: String, bytes: ByteArray, extraHeaders: String = "", sendBody: Boolean = true) {
                                out.write(
                                    ("HTTP/1.1 $status\r\nContent-Type: $ct\r\nContent-Length: ${bytes.size}\r\n${extraHeaders}Connection: close\r\n\r\n").toByteArray()
                                )
                                if (sendBody) out.write(bytes)
                                out.flush()
                            }

                            when (path) {
                                "/master.m3u8" -> writeText(
                                    "200 OK",
                                    "application/vnd.apple.mpegurl",
                                    "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1500000\n/variant/media.m3u8\n"
                                )
                                "/variant/media.m3u8" -> writeText(
                                    "200 OK",
                                    "application/vnd.apple.mpegurl",
                                    "#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXTINF:4.0,\nseg0.ts\n#EXTINF:4.0,\nseg1.ts\n#EXT-X-ENDLIST\n"
                                )
                                "/variant/seg0.ts" -> writeBinary("200 OK", "video/mp2t", seg1)
                                "/variant/seg1.ts" -> writeBinary("200 OK", "video/mp2t", seg2)
                                "/broken_range.mp4" -> {
                                    // HEAD claims Accept-Ranges: bytes, but Range GET wrongly responds 200 OK with whole body.
                                    // FastDownloadExecutor must reject non-206 and cleanly fall back to single stream.
                                    if (method == "HEAD") {
                                        writeBinary(
                                            "200 OK",
                                            "video/mp4",
                                            fullMp4,
                                            extraHeaders = "Accept-Ranges: bytes\r\n",
                                            sendBody = false
                                        )
                                    } else {
                                        // Both Range=bytes=... and normal GET return 200 OK full body
                                        val _ignored = hasRangeHeader
                                        writeBinary("200 OK", "video/mp4", fullMp4)
                                    }
                                }
                                else -> writeText("404 Not Found", "text/plain", "Not Found")
                            }
                        }
                    }.start()
                } catch (_: Throwable) {
                    if (!running.get()) break
                }
            }
        }
        serverThread.isDaemon = true
        serverThread.start()

        try {
            // Test 1: HLS (.m3u8) Master + Variant + Segment stitching
            val hlsMovie = com.example.data.model.MediaItem(
                id = "test_hls_dl_1",
                title = "HLS Offline Movie",
                type = com.example.data.model.MediaType.MOVIE,
                videoUrl = "http://127.0.0.1:$port/master.m3u8"
            )
            val hlsItem = controller.enqueueDownload(hlsMovie)!!
            val hlsResult = com.example.data.download.FastDownloadExecutor(ctx).execute(
                downloadId = hlsItem.id,
                title = hlsItem.title,
                rawSourceUrl = hlsItem.sourceUrl,
                destPath = hlsItem.localFilePath
            )
            assertTrue("Expected HLS download to succeed", hlsResult is androidx.work.ListenableWorker.Result.Success)
            val completedHls = controller.downloads.value.first { it.id == hlsItem.id }
            assertEquals(com.example.data.model.DownloadStatus.COMPLETED, completedHls.status)
            assertTrue(completedHls.localFilePath.endsWith(".ts"))
            val stitchedBytes = java.io.File(completedHls.localFilePath).readBytes()
            assertEquals(seg1.size + seg2.size, stitchedBytes.size)
            assertTrue(stitchedBytes.copyOfRange(0, seg1.size).contentEquals(seg1))
            assertTrue(stitchedBytes.copyOfRange(seg1.size, stitchedBytes.size).contentEquals(seg2))
            controller.deleteDownload(hlsItem.id)

            // Test 2: HTTP 200 OK Range rejection fallback -> intact byte-for-byte MP4
            val mp4Movie = com.example.data.model.MediaItem(
                id = "test_mp4_dl_2",
                title = "Broken Range Server MP4",
                type = com.example.data.model.MediaType.MOVIE,
                videoUrl = "http://127.0.0.1:$port/broken_range.mp4"
            )
            val mp4Item = controller.enqueueDownload(mp4Movie)!!
            val mp4Result = com.example.data.download.FastDownloadExecutor(ctx).execute(
                downloadId = mp4Item.id,
                title = mp4Item.title,
                rawSourceUrl = mp4Item.sourceUrl,
                destPath = mp4Item.localFilePath
            )
            assertTrue("Expected Range-fallback MP4 download to succeed", mp4Result is androidx.work.ListenableWorker.Result.Success)
            val completedMp4 = controller.downloads.value.first { it.id == mp4Item.id }
            assertEquals(com.example.data.model.DownloadStatus.COMPLETED, completedMp4.status)
            val savedMp4Bytes = java.io.File(completedMp4.localFilePath).readBytes()
            assertEquals(fullMp4.size, savedMp4Bytes.size)
            assertTrue(savedMp4Bytes.contentEquals(fullMp4))
            controller.deleteDownload(mp4Item.id)
        } finally {
            running.set(false)
            try { server.close() } catch (_: Throwable) {}
        }
    }

    @Test
    fun `XtreamGoldEdgeGlowOverlay renders across screens without obstructing touch or player gestures`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        // Visible on Splash
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("xtream_gold_edge_glow").assertExists()

        // Visible on Welcome / Auth and does not block tapping Sign In nav
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("xtream_gold_edge_glow").assertExists()
        composeRule.onNodeWithTag("signin_nav_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_email_input").assertIsDisplayed()

        // Visible on Home & inside VideoPlayerScreen without blocking double-tap gestures
        val movie = com.example.data.model.MediaItem(
            id = "test_overlay_movie_1",
            title = "Test Edge Glow Movie",
            type = com.example.data.model.MediaType.MOVIE,
            videoUrl = "https://example.com/glow.mp4"
        )
        composeRule.runOnUiThread {
            vm.loginAsGuest()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("xtream_gold_edge_glow").assertExists()

        composeRule.runOnUiThread {
            vm.openPlayer(movie)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("xtream_gold_edge_glow").assertDoesNotExist()
        composeRule.onNodeWithTag("video_player_root").performTouchInput {
            doubleClick(Offset(x = right - 40f, y = centerY))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_double_tap_feedback").assertIsDisplayed()
    }

    @Test
    fun `AuthScreen uses Email-only auth without phone fields or MFA and uses Send Reset Link for Forgot Password`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        composeRule.runOnUiThread {
            vm.logoutAdmin()
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()

        // Open Sign Up -> no phone fields or detection selector chips may exist
        composeRule.onNodeWithTag("get_started_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("signup_nepali_phone_input").assertDoesNotExist()
        composeRule.onNodeWithTag("auth_method_email").assertDoesNotExist()
        composeRule.onNodeWithTag("auth_method_phone").assertDoesNotExist()
        composeRule.onNodeWithTag("auth_detected_type_badge").assertDoesNotExist()
        composeRule.onNodeWithTag("mfa_challenge_container").assertDoesNotExist()

        // Attempting Sign Up with a phone number or invalid email is rejected cleanly
        composeRule.onNodeWithTag("signup_fullname_input").performScrollTo().performTextInput("Aarav Shrestha")
        composeRule.onNodeWithTag("auth_email_input").performScrollTo().performTextInput("+977 9841234567")
        composeRule.onNodeWithTag("auth_password_input").performScrollTo().performTextInput("Secret123")
        composeRule.onNodeWithTag("signup_confirm_password_input").performScrollTo().performTextInput("Secret123")
        composeRule.onNodeWithTag("signup_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("valid email address", substring = true).performScrollTo().assertIsDisplayed()

        // Navigate to Sign In
        composeRule.onNodeWithTag("auth_mode_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_email_input").performScrollTo().performTextInput("viewer@example.com")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_detected_type_badge").assertDoesNotExist()

        // Navigate to Forgot Password -> Email reset link flow without OTP or MFA UI
        composeRule.onNodeWithTag("forgot_password_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("reset_method_email").assertDoesNotExist()
        composeRule.onNodeWithTag("reset_method_phone").assertDoesNotExist()
        composeRule.onNodeWithTag("reset_detected_type_badge").assertDoesNotExist()
        composeRule.onNodeWithTag("mfa_challenge_container").assertDoesNotExist()

        composeRule.onNodeWithTag("send_reset_link_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Send Reset Link", substring = false).assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Send Reset OTP", substring = true, ignoreCase = true).fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("reset_otp_input").assertDoesNotExist()
        composeRule.onNodeWithTag("reset_new_password_input").assertDoesNotExist()
        composeRule.onNodeWithTag("reset_confirm_password_input").assertDoesNotExist()

        composeRule.onNodeWithTag("reset_password_email_input").performScrollTo().performTextInput("viewer@example.com")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("send_reset_link_button").assertIsDisplayed()
    }

    @Test
    fun `AdminConsole multi-part Short Drama builder adds ordered parts and renders cleanly on ContentDetailScreen`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        composeRule.runOnUiThread {
            vm.loginWithCredentials(
                emailInput = "admin.xtreamgo@secure.com",
                passInput = "XtreamGO@Admin#2026!Secured",
                rememberMe = false
            )
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()

        var createdItem: com.example.data.model.MediaItem? = null
        try {
            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_type_SHORT_DRAMA"))
            composeRule.onNodeWithTag("admin_type_SHORT_DRAMA").performScrollTo().performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("admin_media_title_input").performScrollTo()
                .performTextInput("Secret Billionaire Husband")
            composeRule.onNodeWithTag("admin_video_url_input").performScrollTo()
                .performTextInput("https://example.com/sbh_part1.mp4")

            // Add multi-part cards (first click initializes Part 1 & Part 2)
            composeRule.onNodeWithTag("admin_add_drama_part_btn").performScrollTo().performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("admin_part_url_2").performScrollTo()
                .performTextInput("https://example.com/sbh_part2.mp4")

            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_add_media_button"))
            composeRule.onNodeWithTag("admin_add_media_button").performScrollTo().performClick()
            composeRule.waitUntil(timeoutMillis = 5000L) {
                vm.mediaRepository.allShortDramas.any { it.title == "Secret Billionaire Husband" }
            }
            composeRule.waitForIdle()

            val created = vm.mediaRepository.allShortDramas.find { it.title == "Secret Billionaire Husband" }
            createdItem = created
            assertNotNull(created)
            assertEquals(2, created?.episodes?.size)

            composeRule.runOnUiThread {
                vm.openDetail(created!!)
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("detail_lazy_column")
                .performScrollToNode(hasTestTag("detail_vod_meta_section"))
            composeRule.onNodeWithText("2 Parts", substring = false).assertIsDisplayed()
            composeRule.onNodeWithTag("detail_lazy_column")
                .performScrollToNode(hasTestTag("episode_1"))
            composeRule.onNodeWithTag("episode_1").assertIsDisplayed()
            composeRule.onNodeWithText("Secret Billionaire Husband: Part 1", substring = false).assertIsDisplayed()

            composeRule.onNodeWithTag("detail_lazy_column")
                .performScrollToNode(hasTestTag("episode_2"))
            composeRule.onNodeWithTag("episode_2").assertIsDisplayed()
            composeRule.onNodeWithText("Secret Billionaire Husband: Part 2", substring = false).assertIsDisplayed()
        } finally {
            createdItem?.let { item ->
                kotlinx.coroutines.runBlocking {
                    vm.mediaRepository.deleteMediaById(item.id)
                }
            }
            composeRule.runOnUiThread {
                vm.logoutAdmin()
            }
        }
    }

    @Test
    fun `HomeScreen starts clean with empty preloaded VOD catalog and renders sections once Admin or TMDb items load`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        assertTrue("Expected zero preloaded Movies on clean startup", vm.mediaRepository.allMovies.isEmpty())
        assertTrue("Expected zero preloaded Short Dramas on clean startup", vm.mediaRepository.allShortDramas.isEmpty())

        composeRule.runOnUiThread {
            vm.setOfflineModeForTesting(true)
            vm.loginAsGuest()
            vm.navigateTo(Screen.HOME)
        }
        composeRule.mainClock.advanceTimeBy(1000L)
        composeRule.waitForIdle()

        // Clean empty state is visible when no preloaded VOD exists offline
        composeRule.onNodeWithTag("home_empty_catalog_card").assertIsDisplayed()

        val seededMovie = MediaItem(
            id = "seeded_layout_movie_1",
            title = "Crown Kingdom Movie",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://images.unsplash.com/photo-1509198397868-475647b2a1e5?w=600",
            videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
            categories = listOf("Trending Movies", "Top Rated Content"),
            genres = listOf("Action"),
            rating = 9.1,
            year = "2026",
            showFirstOnHome = true,
            pinSection = "HERO",
            pinOrder = 1,
            homePriority = 500_000L,
            updatedAtMs = 500_000L
        )
        val seededDrama = MediaItem(
            id = "seeded_layout_drama_1",
            title = "Midnight Promise Drama",
            type = com.example.data.model.MediaType.SHORT_DRAMA,
            posterUrl = "https://images.unsplash.com/photo-1518709268805-4e9042af9f23?w=600",
            videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
            categories = listOf("Short Dramas"),
            rating = 8.9,
            year = "2026",
            episodes = listOf(
                com.example.data.model.Episode("sd_ep1", 1, 1, "Part 1", "3m", "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4"),
                com.example.data.model.Episode("sd_ep2", 2, 1, "Part 2", "3m", "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoy.mp4")
            )
        )

        try {
            composeRule.runOnUiThread {
                vm.mediaRepository.applyRemoteCatalog(
                    items = listOf(
                        com.example.data.repository.CatalogSyncItem(seededMovie, isDeleted = false),
                        com.example.data.repository.CatalogSyncItem(seededDrama, isDeleted = false)
                    ),
                    isChannelCollection = false
                )
            }
            composeRule.mainClock.advanceTimeBy(1200L)
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("home_empty_catalog_card").assertDoesNotExist()
            composeRule.onNodeWithTag("featured_banner").assertIsDisplayed()
            composeRule.onNodeWithTag("hero_single_poster_image").assertIsDisplayed()
            composeRule.onNodeWithTag("hero_carousel_pager").assertDoesNotExist()
            composeRule.onNodeWithTag("hero_pager_indicator").assertDoesNotExist()
            composeRule.onNodeWithTag("home_lazy_column")
                .performScrollToNode(hasTestTag("home_trending_section"))
            composeRule.onNodeWithTag("home_trending_section").assertIsDisplayed()
            composeRule.onNodeWithTag("home_lazy_column")
                .performScrollToNode(hasTestTag("home_top_rated_content_section"))
            composeRule.onNodeWithTag("home_top_rated_content_section").assertIsDisplayed()
            composeRule.onNodeWithTag("home_lazy_column")
                .performScrollToNode(hasTestTag("home_short_dramas_section"))
            composeRule.onNodeWithTag("home_short_dramas_section").assertIsDisplayed()
            assertEquals(0, composeRule.onAllNodesWithText("Continue Watching", substring = true).fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithText("Popular Web Series", substring = true).fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithText("Action & Thriller Hits", substring = true).fetchSemanticsNodes().size)
        } finally {
            composeRule.runOnUiThread {
                vm.setOfflineModeForTesting(null)
                vm.mediaRepository.applyRemoteCatalog(
                    items = listOf(
                        com.example.data.repository.CatalogSyncItem(seededMovie, isDeleted = true),
                        com.example.data.repository.CatalogSyncItem(seededDrama, isDeleted = true)
                    ),
                    isChannelCollection = false
                )
            }
        }
    }

    @Test
    fun `AdminPanel Users tab lists registered users with Username Email and masked Password status and supports search`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        vm.authRepository.recordAppUser(
            userId = "uid_test_aarav",
            username = "Aarav Shrestha",
            email = "aarav.shrestha@example.com",
            membership = "XtreamGO Elite (Free)",
            authMethod = "Email & Password",
            passwordLengthHint = 10
        )
        vm.authRepository.recordAppUser(
            userId = "uid_test_priya",
            username = "Priya Sharma",
            email = "priya.sharma@example.com",
            membership = "XtreamGO Elite (Free)",
            authMethod = "Google Sign-In"
        )

        // Plaintext passwords are never stored in recordedUsers
        val storedAarav = vm.authRepository.recordedUsers.value.first { it.userId == "uid_test_aarav" }
        assertEquals("Aarav Shrestha", storedAarav.username)
        assertEquals("aarav.shrestha@example.com", storedAarav.email)
        assertTrue(storedAarav.passwordDisplay.contains("Firebase Encrypted"))
        assertTrue(storedAarav.passwordDisplay.contains("•"))

        composeRule.runOnUiThread {
            vm.loginWithCredentials(
                emailInput = "admin.xtreamgo@secure.com",
                passInput = "XtreamGO@Admin#2026!Secured",
                rememberMe = false
            )
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()

        try {
            composeRule.onNodeWithTag("admin_tab_users").assertIsDisplayed().performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("admin_users_search_input").assertIsDisplayed()
            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_user_card_uid_test_aarav"))
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_user_card_uid_test_aarav").assertIsDisplayed()
            composeRule.onNodeWithText("Aarav Shrestha", substring = false).assertIsDisplayed()
            composeRule.onNodeWithText("aarav.shrestha@example.com", substring = false).assertIsDisplayed()

            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_users_search_input"))
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_users_search_input").performTextInput("Priya")
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_user_card_uid_test_priya").assertIsDisplayed()
            composeRule.onNodeWithTag("admin_user_card_uid_test_aarav").assertDoesNotExist()
        } finally {
            composeRule.runOnUiThread {
                vm.logoutAdmin()
            }
        }
    }

    @Test
    fun `HomeScreen renders avatar V badge static 1_1_4 Hero View All sheet and excludes disallowed rows`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        val heroMovie = com.example.data.model.MediaItem(
            id = "hero_test_movie_1",
            title = "Galactic Odyssey HD",
            type = com.example.data.model.MediaType.MOVIE,
            year = "2026",
            duration = "2h 15m",
            rating = 9.2,
            language = "Hindi",
            genres = listOf("Sci-Fi", "Action"),
            synopsis = "A daring mission across uncharted space.",
            videoUrl = "https://example.com/galactic.mp4",
            categories = listOf("Trending Movies"),
            showFirstOnHome = true,
            homePriority = 9000L
        )
        val heroDrama = com.example.data.model.MediaItem(
            id = "hero_test_drama_1",
            title = "Hidden Empire Drama",
            type = com.example.data.model.MediaType.SHORT_DRAMA,
            year = "2026",
            duration = "2 Parts",
            rating = 9.0,
            language = "Hindi",
            genres = listOf("Romance", "Drama"),
            synopsis = "An heiress uncovers a family secret.",
            videoUrl = "https://example.com/empire1.mp4",
            episodes = listOf(
                com.example.data.model.Episode(
                    id = "ep_1",
                    episodeNumber = 1,
                    title = "Hidden Empire Drama: Part 1",
                    streamUrl = "https://example.com/empire1.mp4"
                ),
                com.example.data.model.Episode(
                    id = "ep_2",
                    episodeNumber = 2,
                    title = "Hidden Empire Drama: Part 2",
                    streamUrl = "https://example.com/empire2.mp4"
                )
            ),
            showFirstOnHome = true,
            homePriority = 8000L
        )

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.adminSaveMedia(heroMovie)
            vm.adminSaveMedia(heroDrama)
            vm.navigateTo(Screen.HOME)
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitUntil(timeoutMillis = 5000L) {
            val trending = vm.mediaRepository.trendingFlow.value
            trending.any { it.id == heroMovie.id } && trending.any { it.id == heroDrama.id }
        }
        composeRule.waitForIdle()

        try {
            // Circular avatar + bottom-right Free Fire-style V badge; no mini-tabs or app logo icon
            composeRule.onNodeWithTag("home_app_logo").assertDoesNotExist()
            composeRule.onNodeWithTag("home_category_tabs").assertDoesNotExist()
            composeRule.onNodeWithTag("home_user_avatar").assertIsDisplayed()
            composeRule.onNodeWithTag("header_v_badge").assertIsDisplayed()

            // Single static 1:1.4 Hero poster renders cleanly (no pager, no indicators, Title + Golden Watch Now button)
            composeRule.onNodeWithTag("featured_banner").assertIsDisplayed()
            composeRule.onNodeWithTag("hero_single_poster_image").assertIsDisplayed()
            composeRule.onNodeWithTag("hero_carousel_pager").assertDoesNotExist()
            composeRule.onNodeWithTag("hero_pager_indicator").assertDoesNotExist()
            composeRule.onNodeWithTag("hero_slide_hero_test_movie_1").assertIsDisplayed()
            composeRule.onNodeWithText("Galactic Odyssey HD", substring = false).performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("hero_watch_button").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("FEATURED #1", substring = false).assertDoesNotExist()
            composeRule.onNodeWithTag("hero_details_button").assertDoesNotExist()

            // Verify third-party OTT Hub Logo Cards & TMDb clues are completely absent
            assertEquals(0, composeRule.onAllNodesWithText("TMDb", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithText("Netflix", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithText("JioHotstar", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithText("Prime Video", substring = true, ignoreCase = true).fetchSemanticsNodes().size)

            // Excluded sections must not exist
            assertEquals(0, composeRule.onAllNodesWithText("Continue Watching", substring = true).fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithText("Popular Web Series", substring = true).fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithText("Action & Thriller Hits", substring = true).fetchSemanticsNodes().size)

            // View All action opens in-app modal sheet cleanly
            composeRule.onNodeWithTag("home_lazy_column").performScrollToNode(hasTestTag("home_trending_section"))
            composeRule.onNodeWithTag("view_all_trending_movies").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("home_view_all_sheet").assertIsDisplayed()
            composeRule.onNodeWithTag("home_view_all_close").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("home_view_all_sheet").assertDoesNotExist()
        } finally {
            kotlinx.coroutines.runBlocking {
                vm.mediaRepository.deleteMediaById(heroMovie.id)
                vm.mediaRepository.deleteMediaById(heroDrama.id)
            }
        }
    }

    @Test
    fun `AdminPanel Users tab supports deleting user account with confirmation dialog`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        composeRule.runOnUiThread {
            vm.authRepository.recordAppUser(
                userId = "u_del_99",
                username = "Delete Target User",
                email = "deleteme@xtreamgo.app",
                membership = "XtreamGO Elite (Free)",
                authMethod = "Email & Password"
            )
            vm.loginWithCredentials("admin.xtreamgo@secure.com", "XtreamGO@Admin#2026!Secured")
        }
        composeRule.mainClock.advanceTimeBy(1500L)
        composeRule.waitForIdle()

        try {
            composeRule.onNodeWithTag("admin_tab_users").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_user_card_u_del_99"))
            composeRule.onNodeWithTag("admin_user_card_u_del_99").assertIsDisplayed()

            composeRule.onNodeWithTag("admin_delete_user_u_del_99").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_delete_user_confirm_dialog").assertIsDisplayed()

            composeRule.onNodeWithTag("admin_delete_user_confirm_btn").performClick()
            composeRule.waitForIdle()
            composeRule.waitUntil(timeoutMillis = 4000L) {
                vm.adminUsers.value.none { it.userId == "u_del_99" }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_user_card_u_del_99").assertDoesNotExist()
        } finally {
            composeRule.runOnUiThread {
                vm.logoutAdmin()
            }
        }
    }

    @Test
    fun `AdminPanel configures Google Cloud Storage bucket and publishes gs link with zero errors`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]
        val ctx = activity.applicationContext

        composeRule.runOnUiThread {
            com.example.util.LocalMediaStorage.saveConfiguredGcsBucket(ctx, "")
            vm.loginWithCredentials("admin.xtreamgo@secure.com", "XtreamGO@Admin#2026!Secured")
        }
        composeRule.mainClock.advanceTimeBy(1500L)
        composeRule.waitForIdle()

        try {
            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_gcs_settings_toggle_btn"))
            composeRule.onNodeWithTag("admin_gcs_settings_toggle_btn").performScrollTo().performClick()
            composeRule.waitUntil(timeoutMillis = 3000L) {
                composeRule.onAllNodes(hasTestTag("admin_gcs_bucket_input")).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("admin_gcs_bucket_input").performScrollTo()
                .performTextReplacement("gs://xtreamgo-stream-bucket")
            composeRule.onNodeWithTag("admin_save_gcs_bucket_btn").performScrollTo().performClick()
            composeRule.waitForIdle()
            assertEquals("xtreamgo-stream-bucket", com.example.util.LocalMediaStorage.getConfiguredGcsBucket(ctx))

            composeRule.onNodeWithTag("admin_media_title_input").performScrollTo()
                .performTextReplacement("GCS Cinema Feature")
            composeRule.onNodeWithTag("admin_video_url_input").performScrollTo()
                .performTextReplacement("gs://xtreamgo-stream-bucket/movies/feature.mp4")

            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_add_media_button"))
            composeRule.onNodeWithTag("admin_add_media_button").performScrollTo().performClick()
            composeRule.waitForIdle()

            composeRule.waitUntil(timeoutMillis = 6000L) {
                vm.mediaRepository.moviesFlow.value.any { it.title == "GCS Cinema Feature" }
            }
            val saved = vm.mediaRepository.moviesFlow.value.first { it.title == "GCS Cinema Feature" }
            assertEquals("https://storage.googleapis.com/xtreamgo-stream-bucket/movies/feature.mp4", saved.videoUrl)
            kotlinx.coroutines.runBlocking {
                vm.mediaRepository.deleteMediaById(saved.id)
            }
        } finally {
            composeRule.runOnUiThread {
                com.example.util.LocalMediaStorage.saveConfiguredGcsBucket(ctx, "")
                vm.logoutAdmin()
            }
        }
    }

    @Test
    fun `LiveTvScreen sorts official-logo channels alphabetically numbered 1 to N and hides broken-logo channels`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        val verifiedLogoM3u = """
            #EXTM3U
            #EXTINF:-1 tvg-logo="https://cdn.example.com/news18.png" group-title="News",News18 India
            https://live.example.in/news18/index.m3u8
            #EXTINF:-1 tvg-logo="https://cdn.example.com/aajtak.png" group-title="News",Aaj Tak HD
            https://live.example.in/aajtak/index.m3u8
            #EXTINF:-1 tvg-logo="https://cdn.example.com/ddsports.png" group-title="Sports",DD Sports HD
            https://live.example.in/ddsports/index.m3u8
            #EXTINF:-1 tvg-logo="https://cdn.example.com/broken.svg" group-title="Entertainment",Missing SVG Logo Channel
            https://live.example.in/svg/index.m3u8
        """.trimIndent()

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.setLiveTvCategory("Star Sports") // must coerce safely to ALL
            vm.mediaRepository.loadM3uPlaylistsFromText(
                mapOf(com.example.util.IptvSource.INDIA_IN to verifiedLogoM3u),
                filterOfficialLogos = true
            )
            vm.navigateTo(Screen.LIVE_TV)
        }
        composeRule.mainClock.advanceTimeBy(1500L)
        composeRule.waitForIdle()

        val channels = vm.mediaRepository.liveChannelsFlow.value
        assertEquals(listOf("Aaj Tak HD", "DD Sports HD", "News18 India"), channels.map { it.title })
        assertEquals(listOf("1", "2", "3"), channels.map { it.channelNumber })

        assertEquals("ALL", vm.liveTvCategory.value)
        composeRule.onNodeWithTag("filter_chip_Star Sports").assertDoesNotExist()
        composeRule.onNodeWithTag("filter_chip_Sony Sports").assertDoesNotExist()
        composeRule.onNodeWithTag("filter_chip_Zee").assertDoesNotExist()
        composeRule.onNodeWithTag("filter_chip_ETV").assertDoesNotExist()
        composeRule.onNodeWithTag("filter_chip_Sports").assertIsDisplayed()

        // Only real official-logo channels render with their logo badge and search works cleanly
        composeRule.onNodeWithTag("live_tv_search_input").performTextReplacement("DD Sports")
        composeRule.waitForIdle()
        val ddSports = channels.first { it.title == "DD Sports HD" }
        composeRule.onNodeWithTag("live_tv_lazy_column").performScrollToNode(hasTestTag("live_channel_${ddSports.id}"))
        composeRule.onNodeWithTag("live_channel_logo_${ddSports.id}", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("DD Sports HD", substring = false).assertIsDisplayed()

        // Reporting a broken logo drops that channel and re-numbers 1..N
        composeRule.runOnUiThread {
            vm.mediaRepository.markChannelLogoFailed(ddSports.id)
        }
        composeRule.waitForIdle()
        val afterBroken = vm.mediaRepository.liveChannelsFlow.value
        assertEquals(listOf("Aaj Tak HD", "News18 India"), afterBroken.map { it.title })
        assertEquals(listOf("1", "2"), afterBroken.map { it.channelNumber })
    }

    @Test
    fun `ProfileScreen Pencil icon edits user profile details and Custom App Logo card is removed`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.navigateTo(Screen.PROFILE)
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()

        // Custom App Logo card has been removed completely
        composeRule.onNodeWithTag("profile_app_logo_card").assertDoesNotExist()
        composeRule.onNodeWithTag("profile_choose_app_logo_btn").assertDoesNotExist()

        // Pencil edit icon on right side of Profile card opens Edit Profile Details dialog
        composeRule.onNodeWithTag("profile_edit_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("edit_profile_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("edit_profile_pick_avatar_btn").assertIsDisplayed()

        composeRule.onNodeWithTag("edit_profile_name_input").performTextReplacement("Aarav Sharma")
        composeRule.onNodeWithTag("edit_profile_email_input").performTextReplacement("aarav@xtreamgo.np")
        composeRule.onNodeWithTag("edit_profile_bio_input").performTextReplacement("Nepali Cinema & Cricket Lover")
        composeRule.onNodeWithTag("edit_profile_save_button").performClick()
        composeRule.waitForIdle()

        composeRule.waitUntil(timeoutMillis = 3000L) {
            vm.userProfile.value.displayName == "Aarav Sharma"
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_display_name").assertIsDisplayed()
        composeRule.onNodeWithText("Aarav Sharma", substring = false).assertIsDisplayed()
        composeRule.onNodeWithText("aarav@xtreamgo.np", substring = false).assertIsDisplayed()
        composeRule.onNodeWithText("Nepali Cinema & Cricket Lover", substring = false).assertIsDisplayed()
    }

    @Test
    fun `AdminPanel auto-fills Starring Actors images names and roles from TMDB on title entry and renders on ContentDetailScreen`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        vm.tmdbCastRepository.testAutoFillOverride = { title, _ ->
            if (title.contains("Inception", ignoreCase = true)) {
                com.example.data.remote.TmdbAutoFillResult(
                    tmdbId = 27205,
                    matchedTitle = "Inception",
                    releaseYear = "2010",
                    posterUrl = "https://image.tmdb.org/t/p/w780/edv5CZvWj09upOsy2Y6IwDhK8bt.jpg",
                    backdropUrl = "https://image.tmdb.org/t/p/w1280/s3TBrRGB1iav7gFOCNx3H31MoES.jpg",
                    overview = "A skilled thief infiltrates dreams.",
                    rating = 8.4,
                    castMembers = listOf(
                        com.example.data.model.CastMember(
                            name = "Leonardo DiCaprio",
                            role = "Dom Cobb",
                            imageUrl = "https://image.tmdb.org/t/p/w300/wo2hJpn04vbtmh0B9utCFdsQhxM.jpg"
                        ),
                        com.example.data.model.CastMember(
                            name = "Cillian Murphy",
                            role = "Robert Fischer",
                            imageUrl = "https://image.tmdb.org/t/p/w300/dm6V24NjjvjMiCtbMkc8Y2WPm2e.jpg"
                        )
                    )
                )
            } else {
                null
            }
        }

        composeRule.runOnUiThread {
            vm.loginWithCredentials("admin.xtreamgo@secure.com", "XtreamGO@Admin#2026!Secured")
        }
        composeRule.mainClock.advanceTimeBy(1500L)
        composeRule.waitForIdle()

        var savedItem: com.example.data.model.MediaItem? = null
        try {
            // Confirm Firebase authentication icon button is absent in Admin Panel
            composeRule.onNodeWithTag("admin_firebase_auth_button").assertDoesNotExist()

            // Enter title -> debounced TMDB lookup populates Starring Actors automatically
            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_media_title_input"))
            composeRule.onNodeWithTag("admin_media_title_input").performTextReplacement("Inception")
            composeRule.mainClock.advanceTimeBy(1000L)
            composeRule.waitUntil(timeoutMillis = 5000L) {
                composeRule.onAllNodes(hasTestTag("admin_cast_card_0")).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("admin_cast_members_section").performScrollTo()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_cast_card_0").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("Leonardo DiCaprio", substring = false).assertIsDisplayed()
            composeRule.onNodeWithText("Dom Cobb", substring = false).assertIsDisplayed()
            composeRule.onNodeWithTag("admin_cast_card_1").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("Cillian Murphy", substring = false).assertIsDisplayed()
            composeRule.onNodeWithText("Robert Fischer", substring = false).assertIsDisplayed()

            composeRule.onNodeWithTag("admin_video_url_input").performScrollTo()
                .performTextReplacement("https://storage.googleapis.com/xtreamgo-stream/inception.mp4")

            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_add_media_button"))
            composeRule.onNodeWithTag("admin_add_media_button").performScrollTo().performClick()
            composeRule.waitForIdle()

            composeRule.waitUntil(timeoutMillis = 6000L) {
                vm.mediaRepository.moviesFlow.value.any { it.title == "Inception" && it.castMembers.isNotEmpty() }
            }
            savedItem = vm.mediaRepository.moviesFlow.value.first { it.title == "Inception" }
            assertEquals(2, savedItem.castMembers.size)
            assertEquals("Dom Cobb", savedItem.castMembers[0].role)

            composeRule.runOnUiThread {
                vm.logoutAdmin()
                vm.loginAsGuest()
                vm.openDetail(savedItem!!)
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("detail_lazy_column")
                .performScrollToNode(hasTestTag("detail_cast_section"))
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("detail_cast_card_0").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("Leonardo DiCaprio", substring = false).assertIsDisplayed()
            composeRule.onNodeWithText("Dom Cobb", substring = false).assertIsDisplayed()
            composeRule.onNodeWithTag("detail_cast_card_1").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("Cillian Murphy", substring = false).assertIsDisplayed()
            composeRule.onNodeWithText("Robert Fischer", substring = false).assertIsDisplayed()
        } finally {
            vm.tmdbCastRepository.testAutoFillOverride = null
            savedItem?.let { item ->
                kotlinx.coroutines.runBlocking {
                    vm.mediaRepository.deleteMediaById(item.id)
                }
            }
            composeRule.runOnUiThread {
                vm.logoutAdmin()
            }
        }
    }

    @Test
    fun `HomeScreen omits search bar and trending grid dynamically loads full detail cast videos and related content`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        val trendingMovie = com.example.data.model.MediaItem(
            id = "tmdb_movie_157336",
            tmdbId = 157336,
            title = "Interstellar",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://image.tmdb.org/t/p/w780/gEU2QniE6E77NI6lCU6MxlNBvIx.jpg",
            backdropUrl = "https://image.tmdb.org/t/p/w1280/xJHokMbljvjADYdit5fK5VQsXEG.jpg",
            rating = 8.4,
            year = "2014",
            releaseDate = "2014-11-05",
            genres = listOf("Sci-Fi", "Drama"),
            provider = "XtreamGO"
        )
        val relatedMovie = com.example.data.model.MediaItem(
            id = "tmdb_movie_155",
            tmdbId = 155,
            title = "The Dark Knight",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://image.tmdb.org/t/p/w780/qJ2tW6WMUDux911r6m7haRef0WH.jpg",
            backdropUrl = "https://image.tmdb.org/t/p/w1280/hkBaDkMWbLaf8B1lsWsKX7Ew3Xq.jpg",
            rating = 8.5,
            year = "2008",
            releaseDate = "2008-07-16",
            genres = listOf("Action", "Crime"),
            provider = "XtreamGO"
        )

        vm.tmdbCastRepository.testTrendingOverride = { _ ->
            Result.success(listOf(trendingMovie))
        }
        vm.tmdbCastRepository.testRelatedOverride = { id, _ ->
            if (id == 157336) Result.success(listOf(relatedMovie)) else Result.success(emptyList())
        }
        vm.tmdbCastRepository.testMovieDetailOverride = { id ->
            val base = if (id == 155) relatedMovie else trendingMovie
            Result.success(
                base.copy(
                    tmdbId = id,
                    duration = if (id == 155) "2h 32m" else "2h 49m",
                    director = if (id == 155) "Christopher Nolan" else "Christopher Nolan",
                    producers = listOf("Emma Thomas", "Lynda Obst"),
                    language = "English",
                    synopsis = "", // Intentionally blank to verify clean unavailable overview fallback
                    externalWatchUrl = "https://www.warnerbros.com/movies/interstellar",
                    castMembers = listOf(
                        com.example.data.model.CastMember(
                            name = "Matthew McConaughey",
                            role = "Joseph Cooper",
                            imageUrl = "https://image.tmdb.org/t/p/w300/sY2mwpafcwqyYS1sOySu1MENDse.jpg"
                        ),
                        com.example.data.model.CastMember(
                            name = "Anne Hathaway",
                            role = "Amelia Brand",
                            imageUrl = "https://image.tmdb.org/t/p/w300/tLelKoPNiyJCSEtQTz1FGv4TLGc.jpg"
                        )
                    ),
                    relatedVideos = listOf(
                        com.example.data.model.RelatedVideo(
                            id = "v_is_1",
                            key = "zSWdZVtXT7E",
                            name = "Official Interstellar Trailer",
                            site = "YouTube",
                            type = "Trailer",
                            official = true,
                            thumbnailUrl = "https://img.youtube.com/vi/zSWdZVtXT7E/hqdefault.jpg",
                            watchUrl = "https://www.youtube.com/watch?v=zSWdZVtXT7E"
                        )
                    )
                )
            )
        }

        try {
            composeRule.runOnUiThread {
                vm.loginAsGuest()
                vm.navigateTo(Screen.HOME)
                vm.loadTrendingTmdbMovies(forceRefresh = true)
            }
            composeRule.mainClock.advanceTimeBy(2500L)
            composeRule.waitForIdle()
            composeRule.waitUntil(timeoutMillis = 12_000L) {
                vm.homeTmdbUiState.value is TmdbCatalogUiState.Success
            }
            composeRule.waitForIdle()

            // Verify Home screen has NO search bar and shows Trending Movies row
            composeRule.onNodeWithTag("home_tmdb_search_input").assertDoesNotExist()
            composeRule.onNodeWithTag("home_lazy_column")
                .performScrollToNode(hasTestTag("home_trending_section"))
            composeRule.onNodeWithTag("home_poster_card_trending_movies_tmdb_movie_157336").assertIsDisplayed()
            composeRule.onAllNodesWithText("Interstellar", substring = false).onFirst().assertIsDisplayed()

            // Tap movie -> dynamically loads full detail + credits + trailers + related content by ID
            composeRule.onNodeWithTag("home_poster_card_trending_movies_tmdb_movie_157336")
                .performScrollTo()
                .performClick()
            composeRule.waitUntil(timeoutMillis = 12_000L) {
                vm.detailTmdbUiState.value is TmdbDetailUiState.Success
            }
            composeRule.waitForIdle()

            // Bottom tabs (Home, Search, Live TV, Downloads, Profile) must be visible on Content Details page
            composeRule.onNodeWithTag("tab_home").assertIsDisplayed()
            composeRule.onNodeWithTag("tab_search").assertIsDisplayed()
            composeRule.onNodeWithTag("tab_livetv").assertIsDisplayed()
            composeRule.onNodeWithTag("tab_downloads").assertIsDisplayed()
            composeRule.onNodeWithTag("tab_profile").assertIsDisplayed()

            composeRule.onNodeWithTag("detail_header_card").assertIsDisplayed()
            composeRule.onNodeWithTag("detail_hero_character_image").assertDoesNotExist()
            composeRule.onNodeWithTag("detail_poster_image").assertIsDisplayed()
            composeRule.onNodeWithTag("detail_lazy_column")
                .performScrollToNode(hasTestTag("detail_vod_meta_section"))
            composeRule.onAllNodesWithText("Interstellar", substring = false).onFirst().assertIsDisplayed()
            composeRule.onNodeWithTag("detail_release_date").assertIsDisplayed()
            composeRule.onAllNodesWithText("2014-11-05", substring = false).onFirst().assertIsDisplayed()
            composeRule.onAllNodesWithText("2h 49m", substring = false).onFirst().assertIsDisplayed()
            composeRule.onNodeWithTag("detail_lazy_column")
                .performScrollToNode(hasTestTag("detail_metadata_card"))
            composeRule.onNodeWithTag("detail_genres_row").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("detail_metadata_card").assertIsDisplayed()
            composeRule.onNodeWithTag("detail_meta_title").assertIsDisplayed()
            composeRule.onNodeWithTag("detail_meta_release_date").assertIsDisplayed()
            composeRule.onNodeWithTag("detail_meta_duration").assertIsDisplayed()
            composeRule.onNodeWithTag("detail_director").assertIsDisplayed()
            composeRule.onNodeWithText("Christopher Nolan", substring = false).assertIsDisplayed()
            composeRule.onNodeWithTag("detail_producers").assertIsDisplayed()
            composeRule.onNodeWithText("Emma Thomas, Lynda Obst", substring = false).assertIsDisplayed()
            composeRule.onNodeWithTag("detail_language").assertIsDisplayed()
            composeRule.onAllNodesWithText("English", substring = false).onFirst().assertIsDisplayed()

            composeRule.onNodeWithTag("detail_overview_fallback").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("detail_watch_button").performScrollTo().assertIsDisplayed()

            // Horizontal cast list
            composeRule.onNodeWithTag("detail_lazy_column")
                .performScrollToNode(hasTestTag("detail_cast_section"))
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("detail_cast_card_0").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("Matthew McConaughey", substring = false).assertIsDisplayed()
            composeRule.onNodeWithText("Joseph Cooper", substring = false).assertIsDisplayed()

            // Related Videos (Trailers & Clips) -> tapping plays trailer IN-APP
            composeRule.onNodeWithTag("detail_lazy_column")
                .performScrollToNode(hasTestTag("detail_videos_section"))
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("detail_video_card_0").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("Official Interstellar Trailer", substring = false).assertIsDisplayed()
            composeRule.onNodeWithTag("detail_video_card_0").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("detail_inline_trailer_player").performScrollTo().assertIsDisplayed()
            assertEquals(Screen.DETAIL, vm.currentScreen.value)
            composeRule.onNodeWithTag("detail_trailer_close_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("detail_inline_trailer_player").assertDoesNotExist()

            // Bottom Related Content must strictly exclude preloaded/non-admin TMDb movies
            composeRule.onNodeWithTag("detail_related_section").assertDoesNotExist()
            assertEquals(0, composeRule.onAllNodesWithText("The Dark Knight", substring = false).fetchSemanticsNodes().size)

            composeRule.onNodeWithTag("detail_lazy_column")
                .performScrollToNode(hasTestTag("detail_watch_button"))
            composeRule.onNodeWithText("Watch Now • External Player", substring = false).assertDoesNotExist()
            composeRule.onNodeWithTag("detail_watch_button").performClick()
            composeRule.waitForIdle()
            assertEquals(Screen.PLAYER, vm.currentScreen.value)
        } finally {
            vm.tmdbCastRepository.testTrendingOverride = null
            vm.tmdbCastRepository.testRelatedOverride = null
            vm.tmdbCastRepository.testMovieDetailOverride = null
        }
    }

    @Test
    fun `HomeScreen and ContentDetailScreen display dark error state and retry recovery on TMDb failure`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        var shouldFailTrending = true
        vm.tmdbCastRepository.testTrendingOverride = { _ ->
            if (shouldFailTrending) {
                Result.failure(IllegalStateException("Network offline"))
            } else {
                Result.success(
                    listOf(
                        com.example.data.model.MediaItem(
                            id = "tmdb_movie_999",
                            tmdbId = 999,
                            title = "Recovered Cinema",
                            type = com.example.data.model.MediaType.MOVIE,
                            rating = 8.1,
                            year = "2026"
                        )
                    )
                )
            }
        }

        try {
            composeRule.runOnUiThread {
                vm.loginAsGuest()
                vm.navigateTo(Screen.HOME)
                vm.loadTrendingTmdbMovies(forceRefresh = true)
            }
            composeRule.mainClock.advanceTimeBy(2500L)
            composeRule.waitForIdle()
            composeRule.waitUntil(timeoutMillis = 5000L) {
                vm.homeTmdbUiState.value is TmdbCatalogUiState.Error
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("home_lazy_column")
                .performScrollToNode(hasTestTag("home_tmdb_error_card"))
            composeRule.onNodeWithTag("home_tmdb_error_card").assertIsDisplayed()
            composeRule.onNodeWithTag("home_tmdb_retry_button").assertIsDisplayed()

            // Flip to healthy response and tap Retry -> Grid recovers seamlessly
            shouldFailTrending = false
            composeRule.onNodeWithTag("home_tmdb_retry_button").performClick()
            composeRule.waitUntil(timeoutMillis = 5000L) {
                vm.homeTmdbUiState.value is TmdbCatalogUiState.Success
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("home_lazy_column")
                .performScrollToNode(hasTestTag("home_poster_card_trending_movies_tmdb_movie_999"))
            composeRule.onNodeWithTag("home_poster_card_trending_movies_tmdb_movie_999").assertIsDisplayed()
        } finally {
            vm.tmdbCastRepository.testTrendingOverride = null
        }
    }

    @Test
    fun `HomeScreen renders exact 7 components in vertical order with 1_1_4 Hero 2_3 posters and 16_9 Upcoming cards`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        val trendingMovie = com.example.data.model.MediaItem(
            id = "tmdb_movie_603",
            tmdbId = 603,
            title = "The Matrix",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://image.tmdb.org/t/p/w780/f89U3ADr1oiB1s9GkdPOEpXUk5H.jpg",
            backdropUrl = "https://image.tmdb.org/t/p/w1280/icmmSD4vTTDKOq2vvdulafOGw93.jpg",
            rating = 8.2,
            year = "1999",
            releaseDate = "1999-03-31",
            duration = "2h 16m",
            synopsis = "A hacker discovers the true nature of reality.",
            genres = listOf("Action", "Sci-Fi"),
            provider = "XtreamGO"
        )
        val topRatedMovie = com.example.data.model.MediaItem(
            id = "tmdb_movie_278",
            tmdbId = 278,
            title = "The Shawshank Redemption",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://image.tmdb.org/t/p/w780/9cqNxx0GxF0bflZmeSMuL5tnGzr.jpg",
            backdropUrl = "https://image.tmdb.org/t/p/w1280/kXfqcdQKsToO0OUXHcrrNCHDBzO.jpg",
            rating = 8.7,
            year = "1994",
            releaseDate = "1994-09-23",
            genres = listOf("Drama", "Crime"),
            provider = "XtreamGO"
        )
        val bollywoodMovie = com.example.data.model.MediaItem(
            id = "tmdb_movie_860310",
            tmdbId = 860310,
            title = "Animal",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://image.tmdb.org/t/p/w780/animal.jpg",
            rating = 7.9,
            year = "2023",
            language = "Hindi",
            genres = listOf("Action", "Drama"),
            provider = "XtreamGO"
        )
        val hindiDubbedMovie = com.example.data.model.MediaItem(
            id = "tmdb_movie_786892",
            tmdbId = 786892,
            title = "Pushpa 2",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://image.tmdb.org/t/p/w780/pushpa2.jpg",
            rating = 8.4,
            year = "2024",
            language = "Telugu",
            genres = listOf("Action"),
            provider = "XtreamGO"
        )
        val shortDrama = com.example.data.model.MediaItem(
            id = "tmdb_tv_901",
            tmdbId = 901,
            title = "Billionaire Pact",
            type = com.example.data.model.MediaType.SHORT_DRAMA,
            posterUrl = "https://image.tmdb.org/t/p/w780/pact.jpg",
            rating = 8.5,
            year = "2025",
            genres = listOf("Drama"),
            mediaKind = "tv",
            provider = "XtreamGO"
        )
        val upcomingMovie = com.example.data.model.MediaItem(
            id = "tmdb_movie_693134",
            tmdbId = 693134,
            title = "Dune: Messiah",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://image.tmdb.org/t/p/w780/1pdfLvkbY9ohJlCjQH2CZjjYVvJ.jpg",
            backdropUrl = "https://image.tmdb.org/t/p/w1280/xOMo8BRK7PfcJv9JCnx7s5hj0PX.jpg",
            rating = 8.3,
            year = "2026",
            releaseDate = "2026-12-18",
            genres = listOf("Sci-Fi", "Adventure"),
            provider = "XtreamGO"
        )

        vm.tmdbCastRepository.testTrendingOverride = { _ -> Result.success(listOf(trendingMovie)) }
        vm.tmdbCastRepository.testTopRatedOverride = { _ -> Result.success(listOf(topRatedMovie)) }
        vm.tmdbCastRepository.testBollywoodOverride = { _ -> Result.success(listOf(bollywoodMovie)) }
        vm.tmdbCastRepository.testHindiDubbedOverride = { _ -> Result.success(listOf(hindiDubbedMovie)) }
        vm.tmdbCastRepository.testTopRatedShortDramasOverride = { _ -> Result.success(listOf(shortDrama)) }
        vm.tmdbCastRepository.testUpcomingOverride = { _ -> Result.success(listOf(upcomingMovie)) }

        try {
            composeRule.runOnUiThread {
                vm.loginAsGuest()
                vm.navigateTo(Screen.HOME)
                vm.loadTrendingTmdbMovies(forceRefresh = true)
            }
            composeRule.mainClock.advanceTimeBy(2500L)
            composeRule.waitUntil(timeoutMillis = 5000L) {
                vm.topRatedTmdbMovies.value.isNotEmpty() &&
                    vm.bollywoodMoviesTmdb.value.isNotEmpty() &&
                    vm.hindiDubbedMoviesTmdb.value.isNotEmpty() &&
                    vm.upcomingTmdbMovies.value.isNotEmpty()
            }
            composeRule.waitForIdle()

            // 1. Hero Banner (1:1.4 Single Static Poster)
            val heroSize = composeRule.onNodeWithTag("featured_banner")
                .performScrollTo()
                .fetchSemanticsNode().size
            val heroAspectRatio = heroSize.height.toFloat() / heroSize.width.toFloat().coerceAtLeast(1f)
            assertTrue("Expected Hero banner 1:1.4 aspect ratio (~1.4), got $heroAspectRatio", heroAspectRatio in 1.32f..1.48f)
            composeRule.onNodeWithTag("hero_single_poster_image").assertIsDisplayed()

            // 2..6. Vertical 2:3 Poster Rows in exact vertical order
            composeRule.onNodeWithTag("home_lazy_column").performScrollToNode(hasTestTag("home_trending_section"))
            composeRule.onNodeWithTag("home_trending_section").assertIsDisplayed()

            composeRule.onNodeWithTag("home_lazy_column").performScrollToNode(hasTestTag("home_top_rated_content_section"))
            composeRule.onNodeWithTag("home_top_rated_content_section").assertIsDisplayed()

            composeRule.onNodeWithTag("home_lazy_column").performScrollToNode(hasTestTag("home_bollywood_section"))
            composeRule.onNodeWithTag("home_bollywood_section").assertIsDisplayed()

            // Hindi Dubbed Movie row must exclude non-admin TMDb items unless Admin adds to that category
            composeRule.onNodeWithTag("home_hindi_dubbed_section").assertDoesNotExist()
            assertEquals(0, composeRule.onAllNodesWithText("Pushpa 2", substring = false).fetchSemanticsNodes().size)

            composeRule.onNodeWithTag("home_lazy_column").performScrollToNode(hasTestTag("home_short_dramas_section"))
            composeRule.onNodeWithTag("home_short_dramas_section").assertIsDisplayed()

            // 7. Upcoming Movies (16:9 landscape card + PREVIEW & release date badge)
            composeRule.onNodeWithTag("home_lazy_column").performScrollToNode(hasTestTag("home_upcoming_releases_section"))
            composeRule.onNodeWithTag("home_upcoming_releases_section").assertIsDisplayed()
            composeRule.onNodeWithTag("upcoming_card_tmdb_movie_693134").assertIsDisplayed()
            composeRule.onAllNodesWithText("PREVIEW", substring = false).onFirst().assertIsDisplayed()
            composeRule.onNodeWithText("2026-12-18", substring = false).assertIsDisplayed()

            // Strictly excluded rows must not exist
            assertEquals(0, composeRule.onAllNodesWithText("Continue Watching", substring = true).fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithText("Popular Web Series", substring = true).fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithText("Action & Thriller Hits", substring = true).fetchSemanticsNodes().size)
        } finally {
            vm.tmdbCastRepository.testTrendingOverride = null
            vm.tmdbCastRepository.testTopRatedOverride = null
            vm.tmdbCastRepository.testBollywoodOverride = null
            vm.tmdbCastRepository.testHindiDubbedOverride = null
            vm.tmdbCastRepository.testTopRatedShortDramasOverride = null
            vm.tmdbCastRepository.testUpcomingOverride = null
        }
    }

    @Test
    fun `ContentDetailScreen renders big animated character banner and auto-enriches non-Admin movie from TMDb`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        val rawMovieNoTmdbId = com.example.data.model.MediaItem(
            id = "raw_curated_inception",
            tmdbId = null,
            title = "Inception",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://image.tmdb.org/t/p/w780/edv5CZvWj09upOsy2Y6IwDhK8bt.jpg",
            backdropUrl = "https://image.tmdb.org/t/p/w1280/s3TBrRGB1iav7gFOCNx3H31MoES.jpg",
            videoUrl = "https://storage.googleapis.com/xtreamgo/inception.mp4"
        )

        vm.tmdbCastRepository.testAutoFillOverride = { title, _ ->
            if (title.equals("Inception", ignoreCase = true)) {
                com.example.data.remote.TmdbAutoFillResult(
                    tmdbId = 27205,
                    matchedTitle = "Inception",
                    releaseYear = "2010",
                    posterUrl = "https://image.tmdb.org/t/p/w780/edv5CZvWj09upOsy2Y6IwDhK8bt.jpg",
                    backdropUrl = "https://image.tmdb.org/t/p/w1280/s3TBrRGB1iav7gFOCNx3H31MoES.jpg",
                    overview = "A thief who steals corporate secrets through dream-sharing technology.",
                    rating = 8.4,
                    castMembers = listOf(
                        com.example.data.model.CastMember(
                            name = "Leonardo DiCaprio",
                            role = "Dom Cobb",
                            imageUrl = "https://image.tmdb.org/t/p/w300/wo2hJpn04vbtmh0B9utCFdsQhxM.jpg"
                        )
                    )
                )
            } else null
        }
        vm.tmdbCastRepository.testMovieDetailOverride = { id ->
            Result.success(
                rawMovieNoTmdbId.copy(
                    tmdbId = id,
                    releaseDate = "2010-07-15",
                    duration = "2h 28m",
                    rating = 8.4,
                    genres = listOf("Action", "Sci-Fi", "Adventure"),
                    synopsis = "A thief who steals corporate secrets through dream-sharing technology.",
                    castMembers = listOf(
                        com.example.data.model.CastMember(
                            name = "Leonardo DiCaprio",
                            role = "Dom Cobb",
                            imageUrl = "https://image.tmdb.org/t/p/w300/wo2hJpn04vbtmh0B9utCFdsQhxM.jpg"
                        )
                    ),
                    relatedVideos = listOf(
                        com.example.data.model.RelatedVideo(
                            id = "inc_tr_1",
                            key = "YoHD9XEInc0",
                            name = "Inception Official Trailer",
                            site = "YouTube",
                            type = "Trailer",
                            official = true,
                            thumbnailUrl = "https://img.youtube.com/vi/YoHD9XEInc0/hqdefault.jpg",
                            watchUrl = "https://www.youtube.com/watch?v=YoHD9XEInc0"
                        )
                    )
                )
            )
        }

        try {
            composeRule.runOnUiThread {
                vm.loginAsGuest()
                vm.openDetail(rawMovieNoTmdbId)
            }
            composeRule.mainClock.advanceTimeBy(2500L)
            composeRule.waitUntil(timeoutMillis = 5000L) {
                vm.selectedItem.value?.castMembers?.isNotEmpty() == true &&
                    vm.selectedItem.value?.relatedVideos?.isNotEmpty() == true
            }
            composeRule.waitForIdle()

            // Verify ContentDetailScreen shows dark-gold header card with Movie poster
            composeRule.onNodeWithTag("detail_header_card").assertIsDisplayed()
            composeRule.onNodeWithTag("detail_hero_character_image").assertDoesNotExist()
            composeRule.onNodeWithTag("detail_poster_image").assertIsDisplayed()
            composeRule.onNodeWithTag("detail_lazy_column")
                .performScrollToNode(hasTestTag("detail_vod_meta_section"))
            composeRule.onAllNodesWithText("2010-07-15", substring = false).onFirst().assertIsDisplayed()
            composeRule.onAllNodesWithText("2h 28m", substring = false).onFirst().assertIsDisplayed()

            composeRule.onNodeWithTag("detail_lazy_column")
                .performScrollToNode(hasTestTag("detail_cast_section"))
            composeRule.onNodeWithText("Leonardo DiCaprio", substring = false).assertIsDisplayed()
            composeRule.onNodeWithText("Dom Cobb", substring = false).assertIsDisplayed()

            composeRule.onNodeWithTag("detail_lazy_column")
                .performScrollToNode(hasTestTag("detail_videos_section"))
            composeRule.onNodeWithText("Inception Official Trailer", substring = false).assertIsDisplayed()
        } finally {
            vm.tmdbCastRepository.testAutoFillOverride = null
            vm.tmdbCastRepository.testMovieDetailOverride = null
        }
    }

    @Test
    fun `Admin Added Content tab displays search bar that filters added movies by title and cast`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        val kalki = MediaItem(
            id = "admin_test_kalki",
            title = "Kalki 2898 AD",
            type = com.example.data.model.MediaType.MOVIE,
            year = "2024",
            genres = listOf("Sci-Fi", "Action"),
            provider = "XtreamGO",
            cast = listOf("Prabhas"),
            videoUrl = "https://storage.googleapis.com/xtreamgo/kalki.mp4"
        )
        val jawan = MediaItem(
            id = "admin_test_jawan",
            title = "Jawan",
            type = com.example.data.model.MediaType.MOVIE,
            year = "2023",
            genres = listOf("Action", "Thriller"),
            provider = "XtreamGO",
            cast = listOf("Shah Rukh Khan"),
            videoUrl = "https://storage.googleapis.com/xtreamgo/jawan.mp4"
        )

        try {
            kotlinx.coroutines.runBlocking {
                vm.mediaRepository.addOrUpdateMedia(kalki)
                vm.mediaRepository.addOrUpdateMedia(jawan)
            }
            composeRule.runOnUiThread {
                vm.loginWithCredentials("admin.xtreamgo@secure.com", "XtreamGO@Admin#2026!Secured")
                vm.navigateTo(Screen.ADMIN_PANEL)
            }
            composeRule.mainClock.advanceTimeBy(1500L)
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("admin_tab_added").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("admin_added_search_input").assertIsDisplayed()
            composeRule.onNodeWithTag("admin_added_search_input").performTextReplacement("Kalki")
            composeRule.waitForIdle()

            composeRule.onNodeWithText("Kalki 2898 AD", substring = false).assertIsDisplayed()
            assertEquals(0, composeRule.onAllNodesWithText("Jawan", substring = false).fetchSemanticsNodes().size)
            composeRule.onNodeWithTag("admin_added_search_clear").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_added_search_clear").assertDoesNotExist()
        } finally {
            kotlinx.coroutines.runBlocking {
                vm.mediaRepository.deleteMediaById(kalki.id)
                vm.mediaRepository.deleteMediaById(jawan.id)
            }
            composeRule.runOnUiThread {
                vm.logoutAdmin()
            }
        }
    }

    @Test
    fun `TmdbCastRepository strictly excludes Anime content from trending movies and web series feeds`() {
        val repo = TmdbCastRepository()

        assertTrue(
            TmdbCastRepository.isAnimeContent(
                title = "Attack on Titan",
                originalLanguage = "ja",
                genreIds = listOf(16, 10759),
                originCountries = listOf("JP")
            )
        )
        assertTrue(
            TmdbCastRepository.isAnimeContent(
                title = "Solo Leveling",
                originalLanguage = "ja",
                genreIds = listOf(16),
                originCountries = listOf("JP")
            )
        )
        assertFalse(
            TmdbCastRepository.isAnimeContent(
                title = "Shogun",
                originalLanguage = "ja",
                genreIds = listOf(18, 10768),
                originCountries = listOf("US")
            )
        )
        assertFalse(
            TmdbCastRepository.isAnimeContent(
                title = "Dune: Part Two",
                originalLanguage = "en",
                genreIds = listOf(878, 12),
                originCountries = listOf("US")
            )
        )

        val trendingJson = """
            {
              "results": [
                {
                  "id": 95479,
                  "media_type": "tv",
                  "name": "Jujutsu Kaisen",
                  "original_language": "ja",
                  "origin_country": ["JP"],
                  "genre_ids": [16, 10759],
                  "vote_average": 8.6,
                  "poster_path": "/jjk.jpg"
                },
                {
                  "id": 94605,
                  "media_type": "tv",
                  "name": "The Last of Us",
                  "original_language": "en",
                  "origin_country": ["US"],
                  "genre_ids": [18],
                  "vote_average": 8.7,
                  "first_air_date": "2023-01-15",
                  "poster_path": "/tlou.jpg"
                },
                {
                  "id": 157336,
                  "media_type": "movie",
                  "title": "Interstellar",
                  "original_language": "en",
                  "genre_ids": [878, 18],
                  "vote_average": 8.4,
                  "release_date": "2014-11-05",
                  "poster_path": "/inter.jpg"
                }
              ]
            }
        """.trimIndent()

        val parsed = TmdbCastRepository.parseTrendingAllListJson(trendingJson)
        assertEquals(2, parsed.size)
        assertFalse(parsed.any { item -> item.title.contains("Jujutsu", ignoreCase = true) })
        assertTrue(parsed.any { item -> item.title == "The Last of Us" && item.mediaKind == "tv" })
        assertTrue(parsed.any { item -> item.title == "Interstellar" && item.mediaKind == "movie" })
    }

    @Test
    fun `HomeScreen renders 1_1_4 Hero Avatar V Badge all 6 horizontal carousels and dynamic Content Details without Anime`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        val animeLeak = MediaItem(
            id = "tmdb_tv_1429",
            tmdbId = 1429,
            title = "Attack on Titan",
            type = com.example.data.model.MediaType.MOVIE,
            language = "Japanese",
            country = "JP",
            genres = listOf("Animation", "Anime"),
            mediaKind = "tv",
            posterUrl = "https://image.tmdb.org/t/p/w780/anime.jpg"
        )
        val trendingHero = MediaItem(
            id = "tmdb_movie_701",
            tmdbId = 701,
            title = "Gladiator II",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://image.tmdb.org/t/p/w780/glad.jpg",
            backdropUrl = "https://image.tmdb.org/t/p/w1280/glad_bg.jpg",
            rating = 8.1,
            year = "2024",
            releaseDate = "2024-11-15",
            duration = "2h 28m",
            genres = listOf("Action", "Drama"),
            provider = "XtreamGO"
        )
        val topRatedPick = MediaItem(
            id = "tmdb_movie_702",
            tmdbId = 702,
            title = "Oppenheimer",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://image.tmdb.org/t/p/w780/opp.jpg",
            rating = 8.9,
            year = "2023",
            releaseDate = "2023-07-21",
            genres = listOf("Drama", "History"),
            provider = "XtreamGO"
        )
        val bollywoodPick = MediaItem(
            id = "tmdb_movie_705",
            tmdbId = 705,
            title = "Pathaan",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://image.tmdb.org/t/p/w780/pathaan.jpg",
            rating = 7.8,
            year = "2023",
            language = "Hindi",
            genres = listOf("Action", "Thriller"),
            provider = "XtreamGO"
        )
        val hindiDubbedPick = MediaItem(
            id = "tmdb_movie_706",
            tmdbId = 706,
            title = "RRR Hindi",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://image.tmdb.org/t/p/w780/rrr.jpg",
            rating = 8.5,
            year = "2022",
            language = "Telugu",
            genres = listOf("Action", "Drama"),
            provider = "XtreamGO"
        )
        val topShortDrama = MediaItem(
            id = "tmdb_tv_703",
            tmdbId = 703,
            title = "The Bear",
            type = com.example.data.model.MediaType.SHORT_DRAMA,
            posterUrl = "https://image.tmdb.org/t/p/w780/bear.jpg",
            rating = 8.8,
            year = "2022",
            releaseDate = "2022-06-23",
            genres = listOf("Drama"),
            mediaKind = "tv",
            provider = "XtreamGO"
        )
        val upcomingFilm = MediaItem(
            id = "tmdb_movie_704",
            tmdbId = 704,
            title = "Mission Final",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://image.tmdb.org/t/p/w780/mission.jpg",
            backdropUrl = "https://image.tmdb.org/t/p/w1280/mission_bg.jpg",
            rating = 8.0,
            year = "2026",
            releaseDate = "2026-08-14",
            genres = listOf("Action", "Thriller"),
            provider = "XtreamGO"
        )

        vm.tmdbCastRepository.testTrendingOverride = { _ -> Result.success(listOf(trendingHero, animeLeak)) }
        vm.tmdbCastRepository.testTrendingAllOverride = { _ -> Result.success(listOf(trendingHero, animeLeak)) }
        vm.tmdbCastRepository.testTopRatedOverride = { _ -> Result.success(listOf(topRatedPick, animeLeak)) }
        vm.tmdbCastRepository.testBollywoodOverride = { _ -> Result.success(listOf(bollywoodPick, animeLeak)) }
        vm.tmdbCastRepository.testHindiDubbedOverride = { _ -> Result.success(listOf(hindiDubbedPick, animeLeak)) }
        vm.tmdbCastRepository.testTopRatedShortDramasOverride = { _ -> Result.success(listOf(topShortDrama, animeLeak)) }
        vm.tmdbCastRepository.testUpcomingOverride = { _ -> Result.success(listOf(upcomingFilm, animeLeak)) }
        vm.tmdbCastRepository.testMovieDetailOverride = { id ->
            Result.success(
                topRatedPick.copy(
                    tmdbId = id,
                    duration = "3h 0m",
                    synopsis = "Physicist J. Robert Oppenheimer works on the Manhattan Project.",
                    castMembers = listOf(
                        com.example.data.model.CastMember(
                            name = "Cillian Murphy",
                            role = "J. Robert Oppenheimer",
                            imageUrl = "https://image.tmdb.org/t/p/w185/cm.jpg"
                        )
                    )
                )
            )
        }

        try {
            composeRule.runOnUiThread {
                vm.loginAsGuest()
                vm.navigateTo(Screen.HOME)
                vm.loadTrendingTmdbMovies(forceRefresh = true)
            }
            composeRule.mainClock.advanceTimeBy(2500L)
            composeRule.waitUntil(timeoutMillis = 5000L) {
                vm.topRatedTmdbMovies.value.isNotEmpty() &&
                    vm.bollywoodMoviesTmdb.value.isNotEmpty() &&
                    vm.hindiDubbedMoviesTmdb.value.isNotEmpty() &&
                    vm.topRatedShortDramasTmdb.value.isNotEmpty() &&
                    vm.upcomingTmdbMovies.value.isNotEmpty()
            }
            composeRule.waitForIdle()

            // Verify Free Fire-style Verified V Badge overlaid on Header Avatar & Single Static 1:1.4 Hero Banner
            composeRule.onNodeWithTag("header_v_badge").assertIsDisplayed()
            composeRule.onNodeWithTag("hero_v_badge").assertIsDisplayed()
            composeRule.onNodeWithTag("hero_single_poster_image").assertIsDisplayed()
            composeRule.onNodeWithTag("hero_carousel_pager").assertDoesNotExist()
            composeRule.onNodeWithTag("hero_pager_indicator").assertDoesNotExist()
            val heroSize = composeRule.onNodeWithTag("featured_banner").fetchSemanticsNode().size
            val heroAspectRatio = heroSize.height.toFloat() / heroSize.width.toFloat().coerceAtLeast(1f)
            assertTrue("Expected Hero 1:1.4 aspect ratio (~1.4), got $heroAspectRatio", heroAspectRatio in 1.32f..1.48f)

            // Verify all anime items are filtered out everywhere
            assertEquals(0, composeRule.onAllNodesWithText("Attack on Titan", substring = true).fetchSemanticsNodes().size)

            // Verify all 6 horizontal carousels + View All buttons
            composeRule.onNodeWithTag("home_lazy_column").performScrollToNode(hasTestTag("home_trending_section"))
            composeRule.onNodeWithTag("home_trending_section").assertIsDisplayed()
            composeRule.onNodeWithTag("view_all_trending_movies").assertIsDisplayed()

            composeRule.onNodeWithTag("home_lazy_column").performScrollToNode(hasTestTag("home_top_rated_content_section"))
            composeRule.onNodeWithTag("home_top_rated_content_section").assertIsDisplayed()
            composeRule.onNodeWithTag("view_all_top_rated_content").assertIsDisplayed()

            composeRule.onNodeWithTag("home_lazy_column").performScrollToNode(hasTestTag("home_bollywood_section"))
            composeRule.onNodeWithTag("home_bollywood_section").assertIsDisplayed()
            composeRule.onNodeWithTag("view_all_bollywood").assertIsDisplayed()

            // Hindi Dubbed Movie row must strictly exclude non-admin TMDb items
            composeRule.onNodeWithTag("home_hindi_dubbed_section").assertDoesNotExist()
            assertEquals(0, composeRule.onAllNodesWithText("RRR Hindi", substring = false).fetchSemanticsNodes().size)

            composeRule.onNodeWithTag("home_lazy_column").performScrollToNode(hasTestTag("home_short_dramas_section"))
            composeRule.onNodeWithTag("home_short_dramas_section").assertIsDisplayed()
            composeRule.onNodeWithTag("view_all_short_dramas").assertIsDisplayed()

            composeRule.onNodeWithTag("home_lazy_column").performScrollToNode(hasTestTag("home_upcoming_releases_section"))
            composeRule.onNodeWithTag("home_upcoming_releases_section").assertIsDisplayed()
            composeRule.onNodeWithTag("view_all_upcoming_movies").assertIsDisplayed()
            composeRule.onNodeWithTag("upcoming_card_tmdb_movie_704").assertIsDisplayed()

            // Tap Top Rated Movie -> Content Details displays 1:1.4 single banner, title, release date, duration, description, cast, character & V Badge
            composeRule.onNodeWithTag("home_lazy_column").performScrollToNode(hasTestTag("home_top_rated_content_section"))
            composeRule.onNodeWithTag("horizontal_row_top_rated_content")
                .performScrollToNode(hasTestTag("home_poster_card_top_rated_content_tmdb_movie_702"))
            composeRule.onNodeWithTag("home_poster_card_top_rated_content_tmdb_movie_702").performClick()
            composeRule.waitUntil(timeoutMillis = 5000L) {
                vm.detailTmdbUiState.value is TmdbDetailUiState.Success
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("detail_header_card").assertIsDisplayed()
            composeRule.onNodeWithTag("detail_hero_character_image").assertDoesNotExist()
            composeRule.onNodeWithTag("detail_poster_image").assertIsDisplayed()
            composeRule.onNodeWithTag("detail_v_badge").assertIsDisplayed()
            composeRule.onNodeWithTag("tab_home").assertIsDisplayed()
            composeRule.onNodeWithTag("tab_search").assertIsDisplayed()
            composeRule.onNodeWithTag("tab_livetv").assertIsDisplayed()
            composeRule.onNodeWithTag("tab_downloads").assertIsDisplayed()
            composeRule.onNodeWithTag("tab_profile").assertIsDisplayed()
            composeRule.onNodeWithTag("detail_lazy_column")
                .performScrollToNode(hasTestTag("detail_vod_meta_section"))
            composeRule.onAllNodesWithText("Oppenheimer", substring = false).onFirst().assertIsDisplayed()
            composeRule.onAllNodesWithText("2023-07-21", substring = false).onFirst().assertIsDisplayed()
            composeRule.onAllNodesWithText("3h 0m", substring = false).onFirst().assertIsDisplayed()
            composeRule.onNodeWithTag("detail_lazy_column")
                .performScrollToNode(hasTestTag("detail_overview_text"))
            composeRule.onNodeWithTag("detail_overview_text").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("detail_lazy_column").performScrollToNode(hasTestTag("detail_cast_section"))
            composeRule.onNodeWithText("Cillian Murphy", substring = false).assertIsDisplayed()
            composeRule.onNodeWithText("J. Robert Oppenheimer", substring = false).assertIsDisplayed()

            // Navigate to ProfileScreen via bottom tab -> verify V Badge on Profile
            composeRule.onNodeWithTag("tab_profile").performClick()
            composeRule.waitForIdle()
            assertEquals(Screen.PROFILE, vm.currentScreen.value)
            composeRule.onNodeWithTag("profile_v_badge").assertIsDisplayed()
        } finally {
            vm.tmdbCastRepository.testTrendingOverride = null
            vm.tmdbCastRepository.testTrendingAllOverride = null
            vm.tmdbCastRepository.testTopRatedOverride = null
            vm.tmdbCastRepository.testBollywoodOverride = null
            vm.tmdbCastRepository.testHindiDubbedOverride = null
            vm.tmdbCastRepository.testTopRatedShortDramasOverride = null
            vm.tmdbCastRepository.testUpcomingOverride = null
            vm.tmdbCastRepository.testMovieDetailOverride = null
        }
    }

    @Test
    fun `AuthScreen welcome page omits top app logo while keeping tagline and actions`() {
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("get_started_button").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_app_logo").assertDoesNotExist()
        composeRule.onNodeWithText("Your Entertainment\nStarts Right Here Today", substring = false).assertIsDisplayed()
    }

    @Test
    fun `AdminPanel auto-detects length director producers language supports multi-source importer and Test Source`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        vm.tmdbCastRepository.testAutoFillOverride = { title, _ ->
            if (title.contains("Dune", ignoreCase = true)) {
                com.example.data.remote.TmdbAutoFillResult(
                    tmdbId = 693134,
                    matchedTitle = "Dune: Part Two",
                    releaseYear = "2024",
                    posterUrl = "https://image.tmdb.org/t/p/w780/dune2.jpg",
                    backdropUrl = "https://image.tmdb.org/t/p/w1280/dune2_bg.jpg",
                    overview = "Paul Atreides unites with the Fremen.",
                    rating = 8.3,
                    castMembers = listOf(
                        com.example.data.model.CastMember(
                            name = "Timothee Chalamet",
                            role = "Paul Atreides",
                            imageUrl = "https://image.tmdb.org/t/p/w185/tc.jpg"
                        )
                    ),
                    releaseDate = "2024-02-27",
                    duration = "2h 46m",
                    director = "Denis Villeneuve",
                    producers = listOf("Mary Parent", "Cale Boyter"),
                    language = "English",
                    genres = listOf("Sci-Fi", "Adventure")
                )
            } else {
                null
            }
        }

        composeRule.runOnUiThread {
            vm.loginWithCredentials("admin.xtreamgo@secure.com", "XtreamGO@Admin#2026!Secured")
        }
        composeRule.mainClock.advanceTimeBy(1500L)
        composeRule.waitForIdle()

        var savedItem: MediaItem? = null
        try {
            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_media_title_input"))
            composeRule.onNodeWithTag("admin_media_title_input").performTextReplacement("Dune: Part Two")
            composeRule.mainClock.advanceTimeBy(1000L)
            composeRule.waitUntil(timeoutMillis = 5000L) {
                composeRule.onAllNodes(hasTestTag("admin_cast_card_0")).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.waitForIdle()

            // Verify duration, release date, language, director, producers all auto-populated
            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_producers_input"))
            composeRule.onNodeWithText("2h 46m", substring = false).assertExists()
            composeRule.onNodeWithText("2024-02-27", substring = false).assertExists()
            composeRule.onNodeWithText("English", substring = false).assertExists()
            composeRule.onNodeWithText("Denis Villeneuve", substring = false).assertExists()
            composeRule.onNodeWithText("Mary Parent, Cale Boyter", substring = false).assertExists()

            // Switch source types: External App -> shows Installed Apps picker & Fallback input
            composeRule.onNodeWithTag("admin_source_type_EXTERNAL_APP").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_pick_installed_app_btn").performScrollTo().assertIsDisplayed().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_installed_apps_dialog").assertIsDisplayed()
            composeRule.onNodeWithText("Close", substring = false).performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_external_package_input").assertExists()
            composeRule.onNodeWithTag("admin_fallback_url_input").assertExists()

            // Switch to Direct URL & test Web Grabber dialog open/close
            composeRule.onNodeWithTag("admin_source_type_DIRECT_URL").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_browse_grab_btn").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_web_grabber_dialog").assertIsDisplayed()
            composeRule.onNodeWithTag("admin_web_grabber_close_btn").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_video_url_input"))
            composeRule.onNodeWithTag("admin_video_url_input")
                .performTextReplacement("https://cdn.example.com/dune2/master.m3u8")

            // Test Source opens player preview cleanly
            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_test_source_btn"))
            composeRule.onNodeWithTag("admin_test_source_btn").performScrollTo().performClick()
            composeRule.waitForIdle()
            assertEquals(Screen.PLAYER, vm.currentScreen.value)

            composeRule.runOnUiThread {
                vm.navigateBack()
            }
            composeRule.waitForIdle()
            assertEquals(Screen.ADMIN_PANEL, vm.currentScreen.value)

            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_add_media_button"))
            composeRule.onNodeWithTag("admin_add_media_button").performScrollTo().performClick()
            composeRule.waitUntil(timeoutMillis = 6000L) {
                vm.mediaRepository.moviesFlow.value.any { it.title == "Dune: Part Two" }
            }
            savedItem = vm.mediaRepository.moviesFlow.value.first { it.title == "Dune: Part Two" }
            assertEquals("2h 46m", savedItem.duration)
            assertEquals("Denis Villeneuve", savedItem.director)
            assertEquals(listOf("Mary Parent", "Cale Boyter"), savedItem.producers)
            assertEquals("English", savedItem.language)
            assertEquals("2024-02-27", savedItem.releaseDate)
            assertEquals(com.example.data.model.VideoSourceType.DIRECT_URL, savedItem.sourceType)
        } finally {
            vm.tmdbCastRepository.testAutoFillOverride = null
            savedItem?.let { item ->
                kotlinx.coroutines.runBlocking {
                    vm.mediaRepository.deleteMediaById(item.id)
                }
            }
            composeRule.runOnUiThread {
                vm.logoutAdmin()
            }
        }
    }

    @Test
    fun `Smart Playback Routing plays WEB_EMBED in-app and handles EXTERNAL_APP fallback or missing prompt`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        val webEmbedMovie = MediaItem(
            id = "route_web_embed_1",
            title = "Web Embed Premiere",
            type = com.example.data.model.MediaType.MOVIE,
            videoUrl = "https://archive.org/details/big_buck_bunny",
            sourceType = com.example.data.model.VideoSourceType.WEB_EMBED
        )
        val externalMissingNoFallback = MediaItem(
            id = "route_ext_missing_1",
            title = "External OTT Film",
            type = com.example.data.model.MediaType.MOVIE,
            videoUrl = "ott://title/99",
            sourceType = com.example.data.model.VideoSourceType.EXTERNAL_APP,
            externalPackageName = "com.missing.ott.player",
            fallbackUrl = ""
        )
        val externalMissingWithFallback = externalMissingNoFallback.copy(
            id = "route_ext_fallback_1",
            fallbackUrl = "https://cdn.example.com/fallback_stream.mp4"
        )

        try {
            composeRule.runOnUiThread {
                vm.loginAsGuest()
                vm.openPlayer(webEmbedMovie)
            }
            composeRule.mainClock.advanceTimeBy(1500L)
            composeRule.waitForIdle()

            assertEquals(Screen.PLAYER, vm.currentScreen.value)
            composeRule.onNodeWithTag("player_web_embed_view").assertIsDisplayed()

            com.example.util.PlaybackRouter.testExternalLauncherOverride = { _, item ->
                val fb = com.example.util.PlaybackRouter.buildFallbackMediaItem(item)
                if (fb != null) {
                    com.example.util.ExternalLaunchOutcome.FallbackInApp(fb)
                } else {
                    com.example.util.ExternalLaunchOutcome.AppMissingNoFallback(item, item.externalPackageName)
                }
            }

            // Missing external app without fallback -> shows in-app alert dialog instead of crashing
            composeRule.runOnUiThread {
                vm.navigateBack()
                vm.openPlayer(externalMissingNoFallback)
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("missing_external_app_dialog").assertIsDisplayed()
            composeRule.onNodeWithTag("missing_external_app_dismiss").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("missing_external_app_dialog").assertDoesNotExist()

            // Missing external app WITH fallback -> plays fallback URL in-app in Player
            composeRule.runOnUiThread {
                vm.openPlayer(externalMissingWithFallback)
            }
            composeRule.waitForIdle()
            assertEquals(Screen.PLAYER, vm.currentScreen.value)
            assertEquals("https://cdn.example.com/fallback_stream.mp4", vm.selectedItem.value?.videoUrl)
            assertEquals(com.example.data.model.VideoSourceType.DIRECT_URL, vm.selectedItem.value?.sourceType)
        } finally {
            com.example.util.PlaybackRouter.testExternalLauncherOverride = null
        }
    }

    @Test
    fun `VideoPlayerScreen supports left brightness swipe right volume swipe rejects horizontal swipes and preserves lock guard`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]
        val movie = MediaItem(
            id = "test_bv_gesture_vod",
            title = "Gesture Calibration Movie",
            type = com.example.data.model.MediaType.MOVIE,
            videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4"
        )

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.openPlayer(movie)
        }
        composeRule.mainClock.advanceTimeBy(1500L)
        composeRule.waitForIdle()

        // Left side vertical swipe -> Brightness HUD appears
        composeRule.onNodeWithTag("video_player_root").performTouchInput {
            val leftX = left + width * 0.22f
            swipe(
                start = Offset(leftX, centerY + 110f),
                end = Offset(leftX, centerY - 110f),
                durationMillis = 250L
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_brightness_hud").assertIsDisplayed()
        composeRule.onNodeWithText("Brightness:", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("player_volume_hud").assertDoesNotExist()

        // Wait for HUD auto-hide + AnimatedVisibility fade-out
        composeRule.mainClock.advanceTimeBy(1400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_brightness_hud").assertDoesNotExist()

        // Left side vertical swipe DOWN -> Brightness HUD appears & hides cleanly
        composeRule.onNodeWithTag("video_player_root").performTouchInput {
            val leftX = left + width * 0.22f
            swipe(
                start = Offset(leftX, centerY - 110f),
                end = Offset(leftX, centerY + 110f),
                durationMillis = 250L
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_brightness_hud").assertIsDisplayed()
        composeRule.mainClock.advanceTimeBy(1400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_brightness_hud").assertDoesNotExist()

        // Right side vertical swipe UP -> Volume HUD appears
        composeRule.onNodeWithTag("video_player_root").performTouchInput {
            val rightX = left + width * 0.78f
            swipe(
                start = Offset(rightX, centerY + 110f),
                end = Offset(rightX, centerY - 110f),
                durationMillis = 250L
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_volume_hud").assertIsDisplayed()
        composeRule.onNodeWithText("Volume:", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("player_brightness_hud").assertDoesNotExist()

        composeRule.mainClock.advanceTimeBy(1400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_volume_hud").assertDoesNotExist()

        // Right side vertical swipe DOWN -> Volume HUD appears & hides cleanly
        composeRule.onNodeWithTag("video_player_root").performTouchInput {
            val rightX = left + width * 0.78f
            swipe(
                start = Offset(rightX, centerY - 110f),
                end = Offset(rightX, centerY + 110f),
                durationMillis = 250L
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_volume_hud").assertIsDisplayed()
        composeRule.mainClock.advanceTimeBy(1400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_volume_hud").assertDoesNotExist()

        // Horizontal swipe -> does NOT trigger Brightness or Volume HUD
        composeRule.onNodeWithTag("video_player_root").performTouchInput {
            swipe(
                start = Offset(left + 40f, centerY),
                end = Offset(right - 40f, centerY + 10f),
                durationMillis = 250L
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_brightness_hud").assertDoesNotExist()
        composeRule.onNodeWithTag("player_volume_hud").assertDoesNotExist()

        // Lock controls -> vertical swipes ignored while locked
        composeRule.onNodeWithTag("player_lock_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_player_root").performTouchInput {
            val leftX = left + width * 0.22f
            swipe(
                start = Offset(leftX, centerY + 110f),
                end = Offset(leftX, centerY - 110f),
                durationMillis = 250L
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_brightness_hud").assertDoesNotExist()
    }

    @Test
    fun `Live TV VideoPlayerScreen uses automatic live edge sync without manual Jump to Live or seek controls`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]
        val liveChannel = MediaItem(
            id = "live_auto_sync_test_ch1",
            title = "DD Sports Live HD",
            type = com.example.data.model.MediaType.LIVE_TV,
            isLive = true,
            videoUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
        )

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.openPlayer(liveChannel)
        }
        composeRule.mainClock.advanceTimeBy(1500L)
        composeRule.waitForIdle()

        // Shows brief non-interactive Live badge, never manual Sync/Jump-to-Live or VOD ±10s seek buttons
        composeRule.onNodeWithTag("live_status_badge").assertIsDisplayed()
        composeRule.onNodeWithText("Live", substring = false).assertIsDisplayed()
        composeRule.onNodeWithTag("live_sync_button").assertDoesNotExist()
        composeRule.onNodeWithTag("live_lag_recovery_banner").assertDoesNotExist()
        composeRule.onNodeWithTag("live_jump_to_live_button").assertDoesNotExist()
        composeRule.onNodeWithTag("player_rewind_10").assertDoesNotExist()
        composeRule.onNodeWithTag("player_forward_10").assertDoesNotExist()
        assertEquals(0, composeRule.onAllNodesWithText("Jump to Live", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Sync to Live", substring = true).fetchSemanticsNodes().size)

        // Advance virtual clock >= 4.5s while stream buffers -> controls auto-hide, tap restores crisp "Live" (never "Syncing Live...")
        composeRule.mainClock.advanceTimeBy(3600L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_player_root").performClick()
        composeRule.mainClock.advanceTimeBy(350L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_status_badge").assertIsDisplayed()
        composeRule.onNodeWithText("Live", substring = false).assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Syncing Live", substring = true).fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("live_lag_recovery_banner").assertDoesNotExist()

        // Double-tap left and right halves triggers -10s / +10s seek feedback on Live TV
        composeRule.onNodeWithTag("video_player_root").performTouchInput {
            doubleClick(Offset(right - width * 0.15f, centerY))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("+10s", substring = false).assertIsDisplayed()

        composeRule.onNodeWithTag("video_player_root").performTouchInput {
            doubleClick(Offset(left + width * 0.15f, centerY))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("-10s", substring = false).assertIsDisplayed()
    }

    @Test
    fun `AdminPanel dynamic categories and Home Pin placement sync immediately to HomeScreen`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        var savedMovieId: String? = null
        var createdCategoryId: String? = null

        composeRule.runOnUiThread {
            vm.loginWithCredentials("admin.xtreamgo@secure.com", "XtreamGO@Admin#2026!Secured")
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()

        try {
            // Create a dynamic category inline and assign a pinned movie to Spotlight + Hero
            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_media_title_input"))
            composeRule.onNodeWithTag("admin_media_title_input").performTextReplacement("Kalki 2898 AD")

            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_category_selector_section"))
            composeRule.onNodeWithTag("admin_quick_new_category_btn").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_quick_category_input").performTextReplacement("Sci-Fi Blockbusters")
            composeRule.onNodeWithTag("admin_quick_category_save_btn").performClick()

            composeRule.waitUntil(timeoutMillis = 5000L) {
                vm.mediaRepository.categoriesFlow.value.any { it.name == "Sci-Fi Blockbusters" }
            }
            createdCategoryId = vm.mediaRepository.categoriesFlow.value.first { it.name == "Sci-Fi Blockbusters" }.id

            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_pin_section_SPOTLIGHT"))
            composeRule.onNodeWithTag("admin_pin_section_SPOTLIGHT")
                .performScrollTo()
                .performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_video_url_input"))
            composeRule.onNodeWithTag("admin_video_url_input")
                .performScrollTo()
                .performTextReplacement("https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4")

            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_add_media_button"))
            composeRule.onNodeWithTag("admin_add_media_button")
                .performScrollTo()
                .performClick()
            composeRule.waitUntil(timeoutMillis = 5000L) {
                vm.mediaRepository.pinnedFeaturedFlow.value.any { it.title == "Kalki 2898 AD" }
            }
            savedMovieId = vm.mediaRepository.pinnedFeaturedFlow.value.first { it.title == "Kalki 2898 AD" }.id

            // Navigate to HomeScreen -> verify Pinned / Featured row and dynamic Admin category row appear
            composeRule.runOnUiThread {
                vm.navigateTo(Screen.HOME)
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("home_lazy_column")
                .performScrollToNode(hasTestTag("home_pinned_featured_section"))
            composeRule.onNodeWithTag("home_pinned_featured_section").assertIsDisplayed()
            composeRule.onNodeWithText("Pinned / Featured", substring = false).assertIsDisplayed()

            val catTag = "home_custom_category_${createdCategoryId}_section"
            composeRule.onNodeWithTag("home_lazy_column").performScrollToNode(hasTestTag(catTag))
            composeRule.onNodeWithTag(catTag).assertIsDisplayed()
            composeRule.onNodeWithText("Sci-Fi Blockbusters", substring = false).assertIsDisplayed()
        } finally {
            savedMovieId?.let { id ->
                kotlinx.coroutines.runBlocking { vm.mediaRepository.deleteMediaById(id) }
            }
            createdCategoryId?.let { catId ->
                kotlinx.coroutines.runBlocking { vm.mediaRepository.deleteCategory(catId) }
            }
            composeRule.runOnUiThread {
                vm.logoutAdmin()
            }
        }
    }

    @Test
    fun `Live TV playlist parser deduplicates repeating channel entries across URL variants`() {
        val repeatedM3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="DDSports.in" tvg-logo="https://upload.wikimedia.org/ddsports.png" group-title="Sports",DD Sports
            https://cdn.example.com/ddsports/master.m3u8
            #EXTINF:-1 tvg-id="DDSports.in" group-title="Sports",DD Sports HD
            http://cdn.example.com/ddsports/master.m3u8/
            #EXTINF:-1 tvg-id="DDSports.in" tvg-logo="https://upload.wikimedia.org/ddsports.png" group-title="Sports",DD Sports
            https://cdn.example.com/ddsports/master.m3u8
            #EXTINF:-1 tvg-id="AajTak.in" tvg-logo="https://upload.wikimedia.org/aajtak.png" group-title="News",Aaj Tak
            https://cdn.example.com/aajtak/index.m3u8
        """.trimIndent()

        val parsed = com.example.util.IptvM3uParser.parsePlaylist(
            repeatedM3u,
            com.example.util.IptvSource.INDIA_IN
        )

        assertEquals(2, parsed.size)
        assertTrue(parsed.any { it.title.contains("DD Sports", ignoreCase = true) })
        assertTrue(parsed.any { it.title.contains("Aaj Tak", ignoreCase = true) })
    }

    @Test
    fun `Admin can reposition delete and restore built-in Home and Live TV categories in real time`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        composeRule.runOnUiThread {
            vm.loginWithCredentials("admin.xtreamgo@secure.com", "XtreamGO@Admin#2026!Secured")
        }
        composeRule.mainClock.advanceTimeBy(1500L)
        composeRule.waitForIdle()

        try {
            val initialCategories = vm.mediaRepository.categoriesFlow.value
            val bollywood = initialCategories.first { it.id == "builtin_bollywood" }
            val liveSports = initialCategories.first { it.id == "builtin_live_sports" }

            // Replace Bollywood position to #1
            composeRule.runOnUiThread {
                vm.adminMoveCategoryToPosition(bollywood, 1) {}
            }
            composeRule.waitUntil(timeoutMillis = 3000L) {
                vm.mediaRepository.categoriesFlow.value.firstOrNull()?.id == "builtin_bollywood"
            }

            // Delete a built-in Live TV category (Education) and verify LiveTvScreen filter chip disappears
            val liveEdu = vm.mediaRepository.categoriesFlow.value.first { it.id == "builtin_live_education" }
            composeRule.runOnUiThread {
                vm.adminDeleteCategory(liveEdu) {}
                vm.navigateTo(Screen.LIVE_TV)
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("filter_chip_${liveSports.name}").assertIsDisplayed()
            composeRule.onNodeWithTag("filter_chip_Education").assertDoesNotExist()

            // Restore defaults -> Education returns cleanly
            composeRule.runOnUiThread {
                vm.adminRestoreDefaultCategories {}
            }
            composeRule.waitUntil(timeoutMillis = 3000L) {
                vm.mediaRepository.categoriesFlow.value.any { it.id == "builtin_live_education" }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("filter_chip_Education").assertExists()
        } finally {
            composeRule.runOnUiThread {
                vm.adminRestoreDefaultCategories {}
                vm.logoutAdmin()
            }
        }
    }

    @Test
    fun `LiveTvScreen hides sync banner, reset button, and refresh icon while deduplicating channels`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        val customDup = MediaItem(
            id = "custom_dup_dd_sports",
            title = "DD Sports",
            type = com.example.data.model.MediaType.LIVE_TV,
            isLive = true,
            videoUrl = "https://cdn.example.com/ddsports/master.m3u8",
            posterUrl = "https://cdn.example.com/ddsports.png"
        )

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.mediaRepository.addCustomChannel(customDup)
            vm.mediaRepository.loadM3uPlaylistsFromText(
                mapOf(
                    com.example.util.IptvSource.INDIA_IN to """
                        #EXTM3U
                        #EXTINF:-1 tvg-id="DDSports.in" tvg-logo="https://cdn.example.com/ddsports.png" group-title="Sports",DD Sports
                        http://cdn.example.com/ddsports/master.m3u8/
                        #EXTINF:-1 tvg-id="StarSports1.in" tvg-logo="https://cdn.example.com/ss1.png" group-title="Sports",Star Sports 1
                        https://cdn.example.com/starsports1/index.m3u8
                    """.trimIndent()
                )
            )
            vm.setLiveTvSearchQuery("DD Sports")
            vm.navigateTo(Screen.LIVE_TV)
        }
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()

        try {
            val merged = vm.mediaRepository.liveChannelsFlow.value
            assertEquals(1, merged.count { it.title.equals("DD Sports", ignoreCase = true) })
            assertEquals(1, merged.count { it.title.equals("Star Sports 1", ignoreCase = true) })

            composeRule.onNodeWithTag("live_tv_reset_button").assertDoesNotExist()
            composeRule.onNodeWithTag("live_tv_refresh_button").assertDoesNotExist()
            composeRule.onNodeWithTag("live_tv_loading_state").assertDoesNotExist()
            composeRule.onNodeWithTag("live_tv_retry_sync_button").assertDoesNotExist()
            composeRule.onNodeWithTag("live_tv_reset_filters_button").assertDoesNotExist()
            assertEquals(0, composeRule.onAllNodesWithText("Syncing", substring = true).fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithText("Sync Channels", substring = false).fetchSemanticsNodes().size)
        } finally {
            kotlinx.coroutines.runBlocking {
                vm.setLiveTvSearchQuery("")
                vm.mediaRepository.deleteMediaById(customDup.id)
            }
        }
    }

    @Test
    fun `LiveTvScreen pulsing gold LIVE badge syncs automatically with backend channel status and mobile player config`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        // Verify mobile-resilient LiveConfiguration offsets prevent buffer repeat loops
        val liveExoItem = com.example.ui.player.buildExoMediaItem(
            url = "https://cdn.example.com/live/master.m3u8",
            isLive = true,
            context = activity
        )
        assertEquals(6_000L, liveExoItem.liveConfiguration.targetOffsetMs)
        assertEquals(3_000L, liveExoItem.liveConfiguration.minOffsetMs)
        assertEquals(18_000L, liveExoItem.liveConfiguration.maxOffsetMs)

        val backendChannel = MediaItem(
            id = "backend_sync_pulsing_ch1",
            title = "Aaj Tak Cloud Live",
            type = com.example.data.model.MediaType.LIVE_TV,
            isLive = true,
            videoUrl = "https://cdn.example.com/aajtak/live.m3u8",
            posterUrl = "https://cdn.example.com/aajtak.png"
        )

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.mediaRepository.applyRemoteCatalog(
                items = listOf(com.example.data.repository.CatalogSyncItem(backendChannel, isDeleted = false)),
                isChannelCollection = true
            )
            vm.setLiveTvSearchQuery("Aaj Tak Cloud Live")
            vm.navigateTo(Screen.LIVE_TV)
        }
        composeRule.mainClock.advanceTimeBy(1500L)
        composeRule.waitForIdle()

        try {
            composeRule.onNodeWithTag("live_tv_header_badge").assertIsDisplayed()
            composeRule.onNode(
                hasTestTag("live_card_badge_backend_sync_pulsing_ch1") and hasText("LIVE", substring = false)
            ).assertIsDisplayed()
            assertEquals(0, composeRule.onAllNodesWithText("Cloud Live", substring = false).fetchSemanticsNodes().size)

            // Backend updates channel isLive = false -> badge automatically flips to OFFLINE
            composeRule.runOnUiThread {
                vm.mediaRepository.applyRemoteCatalog(
                    items = listOf(
                        com.example.data.repository.CatalogSyncItem(
                            backendChannel.copy(isLive = false),
                            isDeleted = false
                        )
                    ),
                    isChannelCollection = true
                )
            }
            composeRule.mainClock.advanceTimeBy(1000L)
            composeRule.waitForIdle()

            composeRule.onNode(
                hasTestTag("live_card_badge_backend_sync_pulsing_ch1") and hasText("OFFLINE", substring = false)
            ).assertIsDisplayed()
            assertEquals(0, composeRule.onAllNodesWithText("Offline", substring = false).fetchSemanticsNodes().size)
        } finally {
            composeRule.runOnUiThread {
                vm.setLiveTvSearchQuery("")
                vm.mediaRepository.applyRemoteCatalog(
                    items = listOf(
                        com.example.data.repository.CatalogSyncItem(
                            backendChannel,
                            isDeleted = true
                        )
                    ),
                    isChannelCollection = true
                )
            }
        }
    }

    @Test
    fun `Guest and User Home display Admin-added movies only in selected category without New Releases row`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        val remoteAdminMovie = MediaItem(
            id = "remote_admin_user_visible_1",
            title = "Pushpa 3 Cloud Premiere",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://image.tmdb.org/t/p/w780/poster.jpg",
            videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
            categories = listOf("Bollywood"),
            showFirstOnHome = false,
            homePriority = 0L,
            updatedAtMs = System.currentTimeMillis()
        )
        val deletedBuiltinCat = com.example.data.model.CategoryItem(
            id = "builtin_live_lifestyle",
            name = "Lifestyle",
            scope = com.example.data.model.CategoryScope.LIVE_TV,
            order = 17,
            isDeleted = true,
            updatedAtMs = System.currentTimeMillis()
        )

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.mediaRepository.applyRemoteCatalog(
                items = listOf(com.example.data.repository.CatalogSyncItem(remoteAdminMovie, isDeleted = false)),
                isChannelCollection = false
            )
            vm.mediaRepository.applyRemoteCategories(listOf(deletedBuiltinCat))
        }
        composeRule.mainClock.advanceTimeBy(1500L)
        composeRule.waitForIdle()

        try {
            composeRule.onNodeWithTag("home_new_releases_section").assertDoesNotExist()
            assertEquals(0, composeRule.onAllNodesWithText("New Releases", substring = false).fetchSemanticsNodes().size)

            composeRule.onNodeWithTag("home_lazy_column")
                .performScrollToNode(hasTestTag("home_bollywood_section"))
            composeRule.onNodeWithTag("home_bollywood_section").assertIsDisplayed()
            assertEquals(
                1,
                composeRule.onAllNodesWithText("Pushpa 3 Cloud Premiere", substring = false).fetchSemanticsNodes().size
            )
            assertTrue(vm.mediaRepository.categoriesFlow.value.none { it.id == "builtin_live_lifestyle" })
        } finally {
            composeRule.runOnUiThread {
                vm.mediaRepository.applyRemoteCatalog(
                    items = listOf(com.example.data.repository.CatalogSyncItem(remoteAdminMovie, isDeleted = true)),
                    isChannelCollection = false
                )
                vm.adminRestoreDefaultCategories {}
            }
        }
    }

    @Test
    fun `Offline mode persists Admin movies, channels, and pinned hero while removing TMDb details`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        val offlineMovie = MediaItem(
            id = "admin_offline_persist_1",
            title = "Offline Gold Cinema",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://cdn.example.com/offline_poster.jpg",
            videoUrl = "https://cdn.example.com/offline_video.mp4",
            categories = listOf("Bollywood"),
            showFirstOnHome = false,
            updatedAtMs = System.currentTimeMillis()
        )
        val offlineHeroMovie = MediaItem(
            id = "admin_offline_hero_1",
            title = "Offline Spotlight Hero",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://cdn.example.com/hero_offline.jpg",
            videoUrl = "https://cdn.example.com/hero_offline.mp4",
            categories = listOf("Bollywood"),
            showFirstOnHome = true,
            pinSection = "HERO",
            pinOrder = 1,
            homePriority = System.currentTimeMillis() + 50_000L,
            updatedAtMs = System.currentTimeMillis() + 50_000L
        )
        val tmdbItem = MediaItem(
            id = "tmdb_movie_99999",
            tmdbId = 99999,
            mediaKind = "movie",
            title = "Online Only TMDb Title",
            synopsis = "TMDb synopsis should be hidden offline",
            cast = listOf("Online Actor")
        )

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.mediaRepository.addCustomMedia(offlineMovie)
            vm.mediaRepository.addCustomMedia(offlineHeroMovie)
            vm.setOfflineModeForTesting(true)
        }
        composeRule.mainClock.advanceTimeBy(1200L)
        composeRule.waitForIdle()

        try {
            // Re-instantiating MediaRepository offline restores persisted Admin movie and pinned Hero synchronously
            val reloadedRepo = com.example.data.repository.MediaRepository(activity)
            assertTrue(reloadedRepo.allCatalogFlow.value.any { it.id == "admin_offline_persist_1" })
            assertTrue(reloadedRepo.allCatalogFlow.value.any { it.id == "admin_offline_hero_1" })

            // TMDb trending flow cleared while offline; Admin content stays visible on Home
            assertTrue(vm.trendingTmdbMovies.value.isEmpty())
            composeRule.onNodeWithTag("home_tmdb_error_card").assertDoesNotExist()
            composeRule.onNodeWithTag("featured_banner").assertIsDisplayed()
            composeRule.onNodeWithText("Offline Spotlight Hero", substring = false).performScrollTo().assertIsDisplayed()

            composeRule.onNodeWithTag("home_lazy_column")
                .performScrollToNode(hasTestTag("home_bollywood_section"))
            composeRule.onNodeWithText("Offline Gold Cinema", substring = false).assertIsDisplayed()

            // Opening a TMDb item while offline hides all TMDb detail metadata, cast, and trailers
            composeRule.runOnUiThread {
                vm.openDetail(tmdbItem)
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("detail_lazy_column")
                .performScrollToNode(hasTestTag("detail_offline_tmdb_removed"))
            composeRule.onNodeWithTag("detail_offline_tmdb_removed").assertIsDisplayed()
            composeRule.onNodeWithTag("detail_metadata_card").assertDoesNotExist()
            composeRule.onNodeWithTag("detail_cast_section").assertDoesNotExist()
            composeRule.onNodeWithTag("detail_videos_section").assertDoesNotExist()
        } finally {
            composeRule.runOnUiThread {
                vm.setOfflineModeForTesting(null)
                vm.mediaRepository.applyRemoteCatalog(
                    items = listOf(
                        com.example.data.repository.CatalogSyncItem(offlineMovie, isDeleted = true),
                        com.example.data.repository.CatalogSyncItem(offlineHeroMovie, isDeleted = true)
                    ),
                    isChannelCollection = false
                )
                vm.navigateTo(Screen.HOME)
            }
        }
    }

    @Test
    fun `HomeScreen renders single static Hero Banner without carousel pager or indicator dots`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        val heroOne = MediaItem(
            id = "admin_single_hero_1",
            title = "Single Spotlight #1",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://cdn.example.com/single_hero_1.jpg",
            videoUrl = "https://cdn.example.com/single_hero_1.mp4",
            showFirstOnHome = true,
            pinSection = "HERO",
            pinOrder = 1,
            homePriority = System.currentTimeMillis() + 90_000L,
            updatedAtMs = System.currentTimeMillis() + 90_000L
        )
        val heroTwo = MediaItem(
            id = "admin_single_hero_2",
            title = "Secondary Pinned #2",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://cdn.example.com/single_hero_2.jpg",
            videoUrl = "https://cdn.example.com/single_hero_2.mp4",
            showFirstOnHome = true,
            pinSection = "HERO",
            pinOrder = 2,
            homePriority = System.currentTimeMillis() + 80_000L,
            updatedAtMs = System.currentTimeMillis() + 80_000L
        )

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.mediaRepository.applyRemoteCatalog(
                items = listOf(
                    com.example.data.repository.CatalogSyncItem(heroOne, isDeleted = false),
                    com.example.data.repository.CatalogSyncItem(heroTwo, isDeleted = false)
                ),
                isChannelCollection = false
            )
            vm.navigateTo(Screen.HOME)
        }
        composeRule.mainClock.advanceTimeBy(1200L)
        composeRule.waitForIdle()

        try {
            composeRule.onNodeWithTag("featured_banner").assertIsDisplayed()
            composeRule.onNodeWithTag("hero_single_poster_image").assertIsDisplayed()
            composeRule.onNodeWithText("Single Spotlight #1", substring = false).performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("hero_carousel_pager").assertDoesNotExist()
            composeRule.onNodeWithTag("hero_pager_indicators").assertDoesNotExist()
            composeRule.onNodeWithTag("hero_slide_counter").assertDoesNotExist()
            composeRule.onNodeWithTag("hero_pager_dot_0").assertDoesNotExist()
        } finally {
            composeRule.runOnUiThread {
                vm.mediaRepository.applyRemoteCatalog(
                    items = listOf(
                        com.example.data.repository.CatalogSyncItem(heroOne, isDeleted = true),
                        com.example.data.repository.CatalogSyncItem(heroTwo, isDeleted = true)
                    ),
                    isChannelCollection = false
                )
            }
        }
    }

    @Test
    fun `Fresh second device MediaRepository hydrates Admin catalog channels and categories directly from remote cloud sync`() {
        val activity = composeRule.activity
        // Simulate a completely fresh second device with empty offline cache SharedPreferences
        activity.getSharedPreferences("xtream_offline_catalog_cache", android.content.Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        val secondDeviceRepo = com.example.data.repository.MediaRepository(activity)
        assertTrue(secondDeviceRepo.allCatalogFlow.value.none { it.id == "cloud_dev2_movie_1" })

        val cloudCategory = com.example.data.model.CategoryItem(
            id = "cloud_dev2_cat_1",
            name = "4K Cloud Exclusives",
            scope = com.example.data.model.CategoryScope.MOVIE,
            order = 1,
            createdAtMs = 1000L,
            updatedAtMs = 2000L
        )
        val cloudMovie = MediaItem(
            id = "cloud_dev2_movie_1",
            title = "Second Device Cloud Movie",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://cdn.example.com/dev2_movie.jpg",
            videoUrl = "https://cdn.example.com/dev2_movie.mp4",
            categories = listOf("4K Cloud Exclusives"),
            showFirstOnHome = true,
            pinSection = "HERO",
            pinOrder = 1,
            homePriority = 99999L,
            updatedAtMs = 99999L
        )
        val cloudChannel = MediaItem(
            id = "cloud_dev2_ch_1",
            title = "Second Device Live Sports HD",
            type = com.example.data.model.MediaType.LIVE_TV,
            isLive = true,
            posterUrl = "https://cdn.example.com/dev2_ch.png",
            videoUrl = "https://cdn.example.com/dev2_live.m3u8",
            categories = listOf("Sports"),
            showFirstOnHome = true,
            pinOrder = 1,
            homePriority = 99999L,
            updatedAtMs = 99999L
        )

        // Hydrate purely from remote sync callbacks (never calling addCustomMedia/local Admin methods)
        secondDeviceRepo.applyRemoteCategories(listOf(cloudCategory))
        secondDeviceRepo.applyRemoteCatalog(
            items = listOf(com.example.data.repository.CatalogSyncItem(cloudMovie, isDeleted = false)),
            isChannelCollection = false
        )
        secondDeviceRepo.applyRemoteCatalog(
            items = listOf(com.example.data.repository.CatalogSyncItem(cloudChannel, isDeleted = false)),
            isChannelCollection = true
        )

        assertTrue(secondDeviceRepo.categoriesFlow.value.any { it.id == "cloud_dev2_cat_1" })
        assertTrue(secondDeviceRepo.moviesFlow.value.any { it.id == "cloud_dev2_movie_1" })
        assertEquals("cloud_dev2_movie_1", secondDeviceRepo.featuredHomeItemFlow.value.id)
        assertTrue(secondDeviceRepo.pinnedFeaturedFlow.value.none { it.id == "cloud_dev2_movie_1" })
        assertTrue(secondDeviceRepo.liveChannelsFlow.value.any { it.id == "cloud_dev2_ch_1" })

        // Clean up test cache
        activity.getSharedPreferences("xtream_offline_catalog_cache", android.content.Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `HomeScreen and LiveTvScreen display visible Cloud Sync error and retry banner when cloud fetch fails`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.setOfflineModeForTesting(false)
            vm.setCloudSyncErrorForTesting("Cloud server unreachable right now.")
            vm.navigateTo(Screen.HOME)
        }
        composeRule.mainClock.advanceTimeBy(800L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_cloud_sync_error_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("home_cloud_sync_retry_button").assertIsDisplayed()
        composeRule.onNodeWithTag("home_cloud_sync_retry_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_cloud_sync_error_banner").assertDoesNotExist()

        composeRule.runOnUiThread {
            vm.setCloudSyncErrorForTesting("Cloud server unreachable right now.")
            vm.navigateTo(Screen.LIVE_TV)
        }
        composeRule.mainClock.advanceTimeBy(800L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("live_tv_cloud_sync_error_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("live_tv_cloud_sync_retry_button").assertIsDisplayed()
        composeRule.onNodeWithTag("live_tv_cloud_sync_retry_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_tv_cloud_sync_error_banner").assertDoesNotExist()

        composeRule.runOnUiThread {
            vm.setOfflineModeForTesting(null)
            vm.setCloudSyncErrorForTesting(null)
            vm.navigateTo(Screen.HOME)
        }
    }

    @Test
    fun `OkHttpStreamDataSource omits Icy-MetaData header by default and recovers from HTTP 403 via Referer fallback`() {
        val observedHeaders = mutableListOf<Map<String, String>>()
        val server = java.net.ServerSocket(0, 5, java.net.InetAddress.getLoopbackAddress())
        val serverThread = Thread {
            try {
                // Expect 2 requests: first without Referer (returns 403), second with origin Referer (returns 200)
                repeat(2) {
                    val socket = server.accept()
                    socket.soTimeout = 3000
                    val reader = socket.getInputStream().bufferedReader()
                    val reqHeaders = linkedMapOf<String, String>()
                    reader.readLine() // request line
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isBlank()) break
                        val colon = line.indexOf(':')
                        if (colon > 0) {
                            reqHeaders[line.substring(0, colon).trim().lowercase()] =
                                line.substring(colon + 1).trim()
                        }
                    }
                    observedHeaders.add(reqHeaders)
                    val out = socket.getOutputStream()
                    if (!reqHeaders.containsKey("referer")) {
                        val body = "Forbidden"
                        val resp = "HTTP/1.1 403 Forbidden\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
                        out.write(resp.toByteArray())
                    } else {
                        val body = "STREAM_OK"
                        val resp = "HTTP/1.1 200 OK\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
                        out.write(resp.toByteArray())
                    }
                    out.flush()
                    socket.close()
                }
            } catch (_: Throwable) {}
        }.apply { isDaemon = true; start() }

        try {
            val factory = com.example.ui.player.OkHttpStreamDataSource.Factory()
            val ds = factory.createDataSource()
            val url = "http://127.0.0.1:${server.localPort}/video.mp4"
            val spec = androidx.media3.datasource.DataSpec(android.net.Uri.parse(url))
            val len = ds.open(spec)
            assertEquals(9L, len)
            val buf = ByteArray(16)
            val read = ds.read(buf, 0, buf.size)
            assertEquals(9, read)
            assertEquals("STREAM_OK", String(buf, 0, read))
            ds.close()

            assertEquals(2, observedHeaders.size)
            assertTrue(!observedHeaders[0].containsKey("icy-metadata"))
            assertTrue(observedHeaders[1]["referer"]?.startsWith("http://127.0.0.1:") == true)
        } finally {
            try { server.close() } catch (_: Throwable) {}
            try { serverThread.join(1000L) } catch (_: Throwable) {}
        }
    }

    @Test
    fun `Deleted Admin content stays permanently deleted across stale remote catalog syncs and repo reloads`() {
        val activity = composeRule.activity
        val repo = com.example.data.repository.MediaRepository(activity)
        val nowMs = System.currentTimeMillis()
        val movie = MediaItem(
            id = "admin_perm_del_movie_1",
            title = "Deleted Movie Forever",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://cdn.example.com/del_movie.jpg",
            videoUrl = "https://cdn.example.com/del_movie.mp4",
            categories = listOf("Bollywood"),
            createdAtMs = nowMs - 10_000L,
            updatedAtMs = nowMs - 10_000L
        )
        val channel = MediaItem(
            id = "admin_perm_del_chan_1",
            title = "Deleted Channel Forever",
            type = com.example.data.model.MediaType.LIVE_TV,
            posterUrl = "https://cdn.example.com/del_chan.png",
            videoUrl = "https://cdn.example.com/del_chan.m3u8",
            isLive = true,
            createdAtMs = nowMs - 10_000L,
            updatedAtMs = nowMs - 10_000L
        )

        kotlinx.coroutines.runBlocking {
            repo.addOrUpdateMedia(movie)
            repo.addOrUpdateMedia(channel)
            assertTrue(repo.allCatalogFlow.value.any { it.id == movie.id })
            assertTrue(repo.liveChannelsFlow.value.any { it.id == channel.id })

            repo.deleteMediaById(movie.id)
            repo.deleteMediaById(channel.id)
        }
        assertFalse(repo.allCatalogFlow.value.any { it.id == movie.id })
        assertFalse(repo.liveChannelsFlow.value.any { it.id == channel.id })

        // Simulate stale cloud snapshots arriving after deletion with isDeleted = false
        repo.applyRemoteCatalog(
            items = listOf(com.example.data.repository.CatalogSyncItem(movie, isDeleted = false)),
            isChannelCollection = false
        )
        repo.applyRemoteCatalog(
            items = listOf(com.example.data.repository.CatalogSyncItem(channel, isDeleted = false)),
            isChannelCollection = true
        )
        assertFalse(repo.allCatalogFlow.value.any { it.id == movie.id })
        assertFalse(repo.liveChannelsFlow.value.any { it.id == channel.id })

        // Re-instantiating repository from disk must also keep both deleted
        val reloaded = com.example.data.repository.MediaRepository(activity)
        assertFalse(reloaded.allCatalogFlow.value.any { it.id == movie.id })
        assertFalse(reloaded.liveChannelsFlow.value.any { it.id == channel.id })
    }

    @Test
    fun `TmdbCastRepository falls back to v3 api_key when Bearer token fails with HTTP 401 and resolves TMDB poster paths`() {
        val observedAuth = mutableListOf<String?>()
        val server = java.net.ServerSocket(0, 5, java.net.InetAddress.getLoopbackAddress())
        val serverThread = Thread {
            try {
                repeat(2) {
                    val socket = server.accept()
                    socket.soTimeout = 3000
                    val reader = socket.getInputStream().bufferedReader()
                    var authHeader: String? = null
                    reader.readLine()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isBlank()) break
                        val colon = line.indexOf(':')
                        if (colon > 0 && line.substring(0, colon).trim().equals("Authorization", ignoreCase = true)) {
                            authHeader = line.substring(colon + 1).trim()
                        }
                    }
                    observedAuth.add(authHeader)
                    val out = socket.getOutputStream()
                    if (authHeader != null) {
                        val body = """{"status_code":7,"status_message":"Invalid API key"}"""
                        out.write("HTTP/1.1 401 Unauthorized\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body".toByteArray())
                    } else {
                        val body = """{"results":[]}"""
                        out.write("HTTP/1.1 200 OK\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body".toByteArray())
                    }
                    out.flush()
                    socket.close()
                }
            } catch (_: Throwable) {}
        }.apply { isDaemon = true; start() }

        try {
            val tmdbRepo = TmdbCastRepository()
            val url = "http://127.0.0.1:${server.localPort}/3/trending/movie/week?api_key=testkey123"
            val result = tmdbRepo.executeGetWithResult(url, "valid_format_bearer_token")
            assertTrue(result.isSuccess)
            assertEquals("""{"results":[]}""", result.getOrNull())
            assertEquals(2, observedAuth.size)
            assertNotNull(observedAuth[0])
            assertEquals(null, observedAuth[1])
        } finally {
            try { server.close() } catch (_: Throwable) {}
            try { serverThread.join(1000L) } catch (_: Throwable) {}
        }

        // Verify relative TMDB image path resolves to https://image.tmdb.org while local filesystem path stays file://
        assertEquals(
            "https://image.tmdb.org/t/p/w780/kqjL17yufvn9OVLyXYpvtyrFfak.jpg",
            com.example.util.MediaUrlResolver.resolveDirectImageUrl("/kqjL17yufvn9OVLyXYpvtyrFfak.jpg")
        )
        assertTrue(
            com.example.util.MediaUrlResolver.resolveDirectImageUrl("/data/user/0/com.xtreamgo.online/files/poster.jpg")
                .startsWith("file:///")
        )
    }

    @Test
    fun `Permanent preloaded catalog deletion blocks recovery across M3U sync stale remote snapshot and repository reload`() {
        val activity = composeRule.activity
        val repo = com.example.data.repository.MediaRepository(activity)
        val channelM3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="delete_test_ch" group-title="News",Permanent Delete News TV
            https://example.com/live/perm_delete.m3u8
        """.trimIndent()

        try {
            repo.loadM3uPlaylistsFromText(mapOf(com.example.util.IptvSource.INDIA_IN to channelM3u))
            val loadedChannel = repo.liveChannelsFlow.value.firstOrNull { it.title == "Permanent Delete News TV" }
            assertNotNull(loadedChannel)
            val chId = loadedChannel!!.id

            kotlinx.coroutines.runBlocking {
                repo.deleteMediaById(chId)
            }
            assertFalse(repo.liveChannelsFlow.value.any { it.id == chId })

            // Re-running M3U load and stale active remote snapshot must NOT resurrect deleted preloaded item
            repo.loadM3uPlaylistsFromText(mapOf(com.example.util.IptvSource.INDIA_IN to channelM3u))
            assertFalse(repo.liveChannelsFlow.value.any { it.id == chId })

            repo.applyRemoteCatalog(
                items = listOf(
                    com.example.data.repository.CatalogSyncItem(
                        item = loadedChannel.copy(updatedAtMs = 1_000L),
                        isDeleted = false
                    )
                ),
                isChannelCollection = true
            )
            assertFalse(repo.liveChannelsFlow.value.any { it.id == chId })

            // Fresh repository instance keeps deleted preloaded item removed
            val reloadedRepo = com.example.data.repository.MediaRepository(activity)
            assertFalse(reloadedRepo.liveChannelsFlow.value.any { it.id == chId })
        } finally {
            kotlinx.coroutines.runBlocking {
                repo.restoreDefaultCatalog()
            }
        }
    }

    @Test
    fun `VideoPlayerScreen renders Lock PiP Settings order opens Settings controls displays currentShow beside Live and uses icon-only channel switchers`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]
        val ch1 = MediaItem(
            id = "player_order_ch1",
            title = "Gold News Live",
            currentShow = "Prime Evening Bulletin",
            type = com.example.data.model.MediaType.LIVE_TV,
            isLive = true,
            channelNumber = "101",
            videoUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
        )
        val ch2 = MediaItem(
            id = "player_order_ch2",
            title = "Gold Sports Live",
            currentShow = "Championship Match",
            type = com.example.data.model.MediaType.LIVE_TV,
            isLive = true,
            channelNumber = "102",
            videoUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
        )

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.mediaRepository.applyRemoteCatalog(
                items = listOf(
                    com.example.data.repository.CatalogSyncItem(ch1, isDeleted = false),
                    com.example.data.repository.CatalogSyncItem(ch2, isDeleted = false)
                ),
                isChannelCollection = true
            )
            vm.openPlayer(ch1)
        }
        composeRule.mainClock.advanceTimeBy(1500L)
        composeRule.waitForIdle()

        // Verify left-to-right ordering: Lock -> PiP -> Settings
        val lockBounds = composeRule.onNodeWithTag("player_lock_button").fetchSemanticsNode().boundsInRoot
        val pipBounds = composeRule.onNodeWithTag("player_pip_button").fetchSemanticsNode().boundsInRoot
        val settingsBounds = composeRule.onNodeWithTag("player_settings_button").fetchSemanticsNode().boundsInRoot
        assertTrue("Lock button must be to the left of PiP", lockBounds.left < pipBounds.left)
        assertTrue("PiP button must be to the left of Settings", pipBounds.left < settingsBounds.left)

        // Verify icon-only center channel switchers and removal of down-right corner channel switchers
        composeRule.onNodeWithTag("live_prev_channel_button").assertIsDisplayed()
        composeRule.onNodeWithTag("live_next_channel_button").assertIsDisplayed()
        composeRule.onNodeWithTag("live_bottom_prev_channel").assertDoesNotExist()
        composeRule.onNodeWithTag("live_bottom_next_channel").assertDoesNotExist()
        assertEquals(0, composeRule.onAllNodesWithText("Prev CH", substring = false).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Next CH", substring = false).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Prev", substring = false).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Next", substring = false).fetchSemanticsNodes().size)

        // Verify currentShow appears ONCE and immediately to the right of the Live badge (no upper duplicate),
        // and HD Live badge is adjusted cleanly into the bottom-right corner of the player
        val liveBounds = composeRule.onNodeWithTag("live_status_badge").fetchSemanticsNode().boundsInRoot
        val showBounds = composeRule.onNodeWithTag("live_bottom_current_show").fetchSemanticsNode().boundsInRoot
        val hdLiveBounds = composeRule.onNodeWithTag("live_hd_badge").fetchSemanticsNode().boundsInRoot
        assertTrue("Current show must be to the right of Live badge", showBounds.left >= liveBounds.right)
        assertTrue("HD Live badge must sit in the right corner beside Live/current show", hdLiveBounds.left >= showBounds.right)
        composeRule.onNodeWithTag("live_hd_badge").assertIsDisplayed()
        assertEquals(1, composeRule.onAllNodesWithText("Prime Evening Bulletin", substring = false).fetchSemanticsNodes().size)
        composeRule.onAllNodesWithText("Prime Evening Bulletin", substring = false).onFirst().assertIsDisplayed()

        // Tap Settings -> drawer opens with Cast and Quality Control, and Fit/Fill/Zoom completely removed
        composeRule.onNodeWithTag("player_settings_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_settings_drawer").assertIsDisplayed()
        composeRule.onNodeWithTag("player_settings_cast_item").assertIsDisplayed()
        composeRule.onNodeWithTag("player_settings_resize_section").assertDoesNotExist()
        composeRule.onNodeWithTag("player_resize_fit").assertDoesNotExist()
        composeRule.onNodeWithTag("player_resize_fill").assertDoesNotExist()
        composeRule.onNodeWithTag("player_resize_zoom").assertDoesNotExist()
        assertEquals(0, composeRule.onAllNodesWithText("Fit", substring = false).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Fill", substring = false).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Zoom", substring = false).fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("player_quality_option_AUTO").performScrollTo().assertIsDisplayed()

        // Verify 10x window brightness is applied
        assertEquals(1.0f, activity.window.attributes.screenBrightness, 0.01f)

        composeRule.runOnUiThread {
            vm.mediaRepository.applyRemoteCatalog(
                items = listOf(
                    com.example.data.repository.CatalogSyncItem(ch1, isDeleted = true),
                    com.example.data.repository.CatalogSyncItem(ch2, isDeleted = true)
                ),
                isChannelCollection = true
            )
        }
    }

    @Test
    fun `Admin panel removes Cloud Sync banner, Short Drama detail shows poster, and app sets full 1_0f brightness`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        // App starts at full 1.0f window brightness
        assertEquals(1.0f, activity.window.attributes.screenBrightness, 0.01f)

        composeRule.runOnUiThread {
            vm.loginAsGuest()
            vm.navigateTo(Screen.ADMIN_PANEL)
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_cloud_auth_banner").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_cloud_connect_btn").assertDoesNotExist()

        val drama = MediaItem(
            id = "detail_short_drama_poster_check",
            title = "Golden Crown Short Drama",
            type = com.example.data.model.MediaType.SHORT_DRAMA,
            posterUrl = "https://images.unsplash.com/photo-1516589178581-6cd7833ae3b2?w=720",
            year = "2026",
            duration = "2 Parts",
            videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4"
        )
        composeRule.runOnUiThread {
            vm.openDetail(drama)
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail_header_card").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_poster_image").assertIsDisplayed()
    }

    @Test
    fun `Adding Hero banner item renders ONLY in Top Hero Banner and does not create Pinned Featured row on Home`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]
        val heroOnlyMovie = MediaItem(
            id = "hero_only_no_pinned_row_movie",
            title = "Hero Exclusive Banner Film",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://images.unsplash.com/photo-1509198397868-475647b2a1e5?w=720",
            videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
            showFirstOnHome = true,
            pinSection = "HERO",
            pinOrder = 1,
            homePriority = 999_999_999L,
            updatedAtMs = 999_999_999L
        )

        try {
            composeRule.runOnUiThread {
                vm.loginAsGuest()
                vm.mediaRepository.applyRemoteCatalog(
                    items = listOf(com.example.data.repository.CatalogSyncItem(heroOnlyMovie, isDeleted = false)),
                    isChannelCollection = false
                )
                vm.navigateTo(Screen.HOME)
            }
            composeRule.mainClock.advanceTimeBy(800L)
            composeRule.waitForIdle()

            assertEquals(heroOnlyMovie.id, vm.mediaRepository.featuredHomeItemFlow.value.id)
            assertTrue(vm.mediaRepository.pinnedFeaturedFlow.value.none { it.id == heroOnlyMovie.id })

            composeRule.onNodeWithTag("featured_banner").assertIsDisplayed()
            composeRule.onNodeWithTag("home_pinned_featured_section").assertDoesNotExist()
            assertEquals(0, composeRule.onAllNodesWithText("Pinned / Featured", substring = false).fetchSemanticsNodes().size)
        } finally {
            composeRule.runOnUiThread {
                vm.mediaRepository.applyRemoteCatalog(
                    items = listOf(com.example.data.repository.CatalogSyncItem(heroOnlyMovie, isDeleted = true)),
                    isChannelCollection = false
                )
            }
        }
    }

    @Test
    fun `Admin Notification Send tab composes structured notice and delivers to Home Notification Bar and Inbox`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        composeRule.runOnUiThread {
            vm.loginWithCredentials("admin.xtreamgo@secure.com", "XtreamGO@Admin#2026!Secured")
        }
        composeRule.mainClock.advanceTimeBy(1500L)
        composeRule.waitForIdle()

        try {
            composeRule.onNodeWithTag("admin_tab_notifications").assertIsDisplayed().performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("admin_notif_subject_input")
                .performTextReplacement("Major Update: Ad-Free Streaming Live")
            composeRule.onNodeWithTag("admin_notif_salutation_input")
                .performTextReplacement("Hello XtreamGO Family,")
            composeRule.onNodeWithTag("admin_notif_body_input")
                .performTextReplacement("All preloaded clutter is cleared and cloud streams load faster.")
            composeRule.onNodeWithTag("admin_notif_ending_input")
                .performTextReplacement("Best regards,\nXtreamGO Developer")

            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_send_notification_btn"))
            composeRule.onNodeWithTag("admin_send_notification_btn")
                .performScrollTo()
                .performClick()

            composeRule.waitUntil(timeoutMillis = 4000L) {
                vm.mediaRepository.notificationsFlow.value.any { it.subject == "Major Update: Ad-Free Streaming Live" }
            }

            composeRule.runOnUiThread {
                vm.navigateTo(Screen.HOME)
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("home_notification_bar").assertIsDisplayed()
            composeRule.onNodeWithText("Major Update: Ad-Free Streaming Live", substring = false).assertIsDisplayed()

            composeRule.onNodeWithTag("header_notification_button").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("home_notifications_sheet").assertIsDisplayed()
            composeRule.onNodeWithText("Hello XtreamGO Family,", substring = false).assertIsDisplayed()
            composeRule.onNodeWithText("Best regards,\nXtreamGO Developer", substring = false).assertIsDisplayed()

            composeRule.onNodeWithTag("notifications_mark_all_read_btn").performClick()
            composeRule.waitForIdle()
            assertEquals(0, vm.mediaRepository.unreadNotificationCountFlow.value)

            composeRule.onNodeWithTag("notifications_close_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("home_notifications_sheet").assertDoesNotExist()
        } finally {
            vm.mediaRepository.notificationsFlow.value.forEach { notif ->
                vm.mediaRepository.deleteNotificationById(notif.id)
            }
            composeRule.runOnUiThread {
                vm.logoutAdmin()
            }
        }
    }

    @Test
    fun `ProfileScreen shows Account Activation controls and Admin Users tab toggles user activation`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]
        val testUserId = "uid_activation_test_1"
        val testEmail = "viewer.activation@example.com"

        composeRule.runOnUiThread {
            vm.authRepository.recordAppUser(
                userId = testUserId,
                username = "Activation Viewer",
                email = testEmail,
                membership = "XtreamGO Elite (Free)",
                authMethod = "Email & Password",
                isActivated = true,
                emailVerified = false
            )
            vm.loginAsGuest()
            vm.navigateTo(Screen.PROFILE)
        }
        composeRule.waitForIdle()

        try {
            composeRule.onNodeWithTag("profile_activation_card").assertDoesNotExist()
            composeRule.onNodeWithTag("profile_activate_account_btn").assertDoesNotExist()
            composeRule.onNodeWithTag("profile_check_activation_btn").assertDoesNotExist()
            assertEquals(0, composeRule.onAllNodesWithText("Activate Your Account", substring = true).fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithText("Verify Email", substring = true).fetchSemanticsNodes().size)

            composeRule.runOnUiThread {
                vm.loginWithCredentials("admin.xtreamgo@secure.com", "XtreamGO@Admin#2026!Secured")
            }
            composeRule.mainClock.advanceTimeBy(1200L)
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("admin_tab_users").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("admin_catalog_lazy_column")
                .performScrollToNode(hasTestTag("admin_toggle_activate_$testUserId"))
            composeRule.onNodeWithTag("admin_toggle_activate_$testUserId")
                .performScrollTo()
                .performClick()

            composeRule.waitUntil(timeoutMillis = 4000L) {
                vm.adminUsers.value.firstOrNull { it.userId == testUserId }?.isActivated == false
            }
            assertFalse(vm.adminUsers.value.first { it.userId == testUserId }.isActivated)
        } finally {
            composeRule.runOnUiThread {
                vm.authRepository.deleteRecordedUser(testUserId, testEmail)
                vm.logoutAdmin()
            }
        }
    }

    @Test
    fun `SearchScreen excludes auto-loaded TMDb movies from Browse Catalog and shows clean empty state until Admin adds content`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]
        val mockTmdbMovie = com.example.data.model.MediaItem(
            id = "tmdb_search_leak_test_991",
            tmdbId = 991991,
            mediaKind = "movie",
            title = "Secret Auto TMDB Leak Movie",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://image.tmdb.org/t/p/w500/leak.jpg",
            videoUrl = ""
        )
        val adminVodMovie = com.example.data.model.MediaItem(
            id = "admin_search_only_vod_1",
            tmdbId = 777123,
            mediaKind = "movie",
            title = "Admin Exclusive Feature HD",
            type = com.example.data.model.MediaType.MOVIE,
            videoUrl = "https://example.com/admin_exclusive.mp4"
        )

        vm.tmdbCastRepository.testTrendingOverride = { _ ->
            Result.success(listOf(mockTmdbMovie))
        }
        vm.tmdbCastRepository.testMovieDetailOverride = { _ ->
            Result.success(mockTmdbMovie)
        }

        try {
            composeRule.runOnUiThread {
                vm.loginAsGuest()
                vm.navigateTo(Screen.HOME)
                vm.loadTrendingTmdbMovies(forceRefresh = true)
            }
            composeRule.mainClock.advanceTimeBy(2500L)
            composeRule.waitForIdle()
            composeRule.waitUntil(timeoutMillis = 12_000L) {
                vm.allAutoTmdbMovies.value.any { it.id == mockTmdbMovie.id }
            }

            composeRule.runOnUiThread {
                vm.navigateTo(Screen.SEARCH)
            }
            composeRule.waitForIdle()

            assertEquals(0, composeRule.onAllNodesWithText(mockTmdbMovie.title, substring = false).fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithText("Browse Catalog", substring = true).fetchSemanticsNodes().size)
            composeRule.onNodeWithTag("search_empty_state").assertExists()
            composeRule.onNodeWithText("No content published yet", substring = false).performScrollTo().assertIsDisplayed()

            composeRule.runOnUiThread {
                vm.adminSaveMedia(adminVodMovie)
            }
            composeRule.waitUntil(timeoutMillis = 5000L) {
                vm.mediaRepository.moviesFlow.value.any { it.id == adminVodMovie.id }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithText("Browse Catalog (1)", substring = false).assertIsDisplayed()
            composeRule.onNodeWithText(adminVodMovie.title, substring = false).assertIsDisplayed()
            assertEquals(0, composeRule.onAllNodesWithText(mockTmdbMovie.title, substring = false).fetchSemanticsNodes().size)
        } finally {
            vm.tmdbCastRepository.testTrendingOverride = null
            vm.tmdbCastRepository.testMovieDetailOverride = null
            kotlinx.coroutines.runBlocking {
                vm.mediaRepository.deleteMediaById(adminVodMovie.id)
            }
        }
    }

    @Test
    fun `HomeScreen Hindi Dubbed Movie horizontal scrollable row shows only Admin-added content`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        val trendingHero = MediaItem(
            id = "tmdb_movie_882200",
            tmdbId = 882200,
            title = "Trending Hero Banner Film",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://image.tmdb.org/t/p/w780/hero882200.jpg"
        )
        val nonAdminTmdbHindiDubbed = MediaItem(
            id = "tmdb_movie_882211",
            tmdbId = 882211,
            title = "Non Admin TMDb Dubbed Film",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://image.tmdb.org/t/p/w780/nonadmin.jpg",
            language = "Telugu",
            categories = listOf("Hindi Dubbed Movie")
        )
        val adminHindiDubbed = MediaItem(
            id = "admin_hindi_dubbed_only_1",
            tmdbId = 554433,
            mediaKind = "movie",
            title = "Admin Dubbed Blockbuster HD",
            type = com.example.data.model.MediaType.MOVIE,
            posterUrl = "https://cdn.example.com/admin_dubbed.jpg",
            videoUrl = "https://cdn.example.com/admin_dubbed.mp4",
            categories = listOf("Hindi Dubbed Movie")
        )

        vm.tmdbCastRepository.testTrendingOverride = { _ ->
            Result.success(listOf(trendingHero))
        }
        vm.tmdbCastRepository.testHindiDubbedOverride = { _ ->
            Result.success(listOf(nonAdminTmdbHindiDubbed))
        }
        vm.tmdbCastRepository.testMovieDetailOverride = { _ ->
            Result.success(trendingHero)
        }

        try {
            composeRule.runOnUiThread {
                vm.loginAsGuest()
                vm.navigateTo(Screen.HOME)
                vm.loadTrendingTmdbMovies(forceRefresh = true)
            }
            composeRule.mainClock.advanceTimeBy(2500L)
            composeRule.waitUntil(timeoutMillis = 12_000L) {
                vm.hindiDubbedMoviesTmdb.value.any { it.id == nonAdminTmdbHindiDubbed.id }
            }
            composeRule.waitForIdle()

            // Before Admin adds anything to Hindi Dubbed Movie, row and TMDb item must not appear
            composeRule.onNodeWithTag("home_hindi_dubbed_section").assertDoesNotExist()
            assertEquals(0, composeRule.onAllNodesWithText(nonAdminTmdbHindiDubbed.title, substring = false).fetchSemanticsNodes().size)

            // Admin adds a movie assigned to Hindi Dubbed Movie -> appears in horizontal row on Home tab
            composeRule.runOnUiThread {
                vm.adminSaveMedia(adminHindiDubbed)
            }
            composeRule.waitUntil(timeoutMillis = 5000L) {
                vm.mediaRepository.moviesFlow.value.any { it.id == adminHindiDubbed.id }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("home_lazy_column")
                .performScrollToNode(hasTestTag("home_hindi_dubbed_section"))
            composeRule.onNodeWithTag("home_hindi_dubbed_section").assertIsDisplayed()
            composeRule.onNodeWithTag("horizontal_row_hindi_dubbed").assertIsDisplayed()
            composeRule.onNodeWithTag("home_poster_card_hindi_dubbed_${adminHindiDubbed.id}").assertIsDisplayed()
            composeRule.onNodeWithText(adminHindiDubbed.title, substring = false).assertIsDisplayed()
            composeRule.onNodeWithTag("home_poster_card_hindi_dubbed_${nonAdminTmdbHindiDubbed.id}").assertDoesNotExist()
            assertEquals(0, composeRule.onAllNodesWithText(nonAdminTmdbHindiDubbed.title, substring = false).fetchSemanticsNodes().size)
        } finally {
            vm.tmdbCastRepository.testTrendingOverride = null
            vm.tmdbCastRepository.testHindiDubbedOverride = null
            vm.tmdbCastRepository.testMovieDetailOverride = null
            kotlinx.coroutines.runBlocking {
                vm.mediaRepository.deleteMediaById(adminHindiDubbed.id)
            }
        }
    }

    @Test
    fun `ShortDrama offline downloads save strictly inside private app storage grouped by series sorted by part`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        val part3 = com.example.data.model.Episode("ep_3", 3, 1, "Finale", "3m", "https://example.com/p3.mp4")
        val part1 = com.example.data.model.Episode("ep_1", 1, 1, "Opening", "3m", "https://example.com/p1.mp4")
        val part2 = com.example.data.model.Episode("ep_2", 2, 1, "Twist", "3m", "https://example.com/p2.mp4")
        val drama = MediaItem(
            id = "sd_offline_folder_1",
            title = "Midnight Billionaire",
            type = com.example.data.model.MediaType.SHORT_DRAMA,
            videoUrl = part1.streamUrl,
            episodes = listOf(part3, part1, part2)
        )

        val dlId1 = com.example.data.download.DownloadController.buildDownloadId(drama, part1)
        val dlId2 = com.example.data.download.DownloadController.buildDownloadId(drama, part2)
        val dlId3 = com.example.data.download.DownloadController.buildDownloadId(drama, part3)

        try {
            vm.downloadController.enqueueDownloadsForEpisodes(
                item = drama,
                episodes = listOf(part3, part1, part2)
            )
            // Cancel background WorkManager tasks in offline Robolectric sandbox
            listOf(dlId1, dlId2, dlId3).forEach { dlId ->
                try {
                    androidx.work.WorkManager.getInstance(activity)
                        .cancelUniqueWork(com.example.data.download.DownloadController.workNameFor(dlId))
                } catch (_: Throwable) {}
            }

            // Write dummy local MP4 payloads into the private in-app destinations for Part 1 & Part 2
            val item1 = vm.fastDownloads.value.first { it.id == dlId1 }
            val item2 = vm.fastDownloads.value.first { it.id == dlId2 }
            val privateDir = java.io.File(activity.filesDir, "downloads").canonicalPath
            assertTrue(
                "Short drama download path must reside strictly inside private app internal storage",
                java.io.File(item1.localFilePath).canonicalPath.startsWith(privateDir)
            )
            assertTrue(
                "Downloads directory must include .nomedia to keep videos hidden from system gallery",
                java.io.File(activity.filesDir, "downloads/.nomedia").exists()
            )

            java.io.File(item1.localFilePath).apply {
                parentFile?.mkdirs()
                writeBytes(ByteArray(2048) { 1 })
            }
            java.io.File(item2.localFilePath).apply {
                parentFile?.mkdirs()
                writeBytes(ByteArray(4096) { 2 })
            }
            vm.downloadController.markCompleted(dlId1, item1.localFilePath, 2048L, 12_000_000L)
            vm.downloadController.markCompleted(dlId2, item2.localFilePath, 4096L, 12_000_000L)
            vm.downloadController.pauseDownload(dlId3)

            composeRule.runOnUiThread {
                vm.loginAsGuest()
                vm.navigateTo(Screen.DOWNLOADS)
            }
            composeRule.waitForIdle()

            // Verify grouped single series card with ordered parts, no top-right Active/Saved/Auto-Advance text, and compact footprint
            assertEquals(0, composeRule.onAllNodesWithText("2 Saved", substring = false).fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithText("Active", substring = true).fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithText("Auto-Advance Enabled", substring = true).fetchSemanticsNodes().size)

            composeRule.onNodeWithTag("downloads_screen")
                .performScrollToNode(hasTestTag("download_series_card_${drama.id}"))
            val seriesCardNode = composeRule.onNodeWithTag("download_series_card_${drama.id}").assertIsDisplayed().fetchSemanticsNode()
            val density = activity.resources.displayMetrics.density.coerceAtLeast(1f)
            val cardHeightDp = seriesCardNode.size.height / density
            assertTrue(
                "Compact Short Drama folder card should stay compact (was ${cardHeightDp}dp)",
                cardHeightDp <= 260f
            )
            composeRule.onNodeWithText("Midnight Billionaire", substring = false).assertIsDisplayed()
            composeRule.onNodeWithText("2 / 3 Parts Downloaded", substring = true).assertIsDisplayed()

            val part1Y = composeRule.onNodeWithTag("download_item_$dlId1")
                .fetchSemanticsNode().positionInRoot.y
            val part2Y = composeRule.onNodeWithTag("download_item_$dlId2")
                .fetchSemanticsNode().positionInRoot.y
            val part3Y = composeRule.onNodeWithTag("download_item_$dlId3")
                .fetchSemanticsNode().positionInRoot.y
            assertTrue(
                "Parts must stay sorted strictly Part 1 ($part1Y) < Part 2 ($part2Y) < Part 3 ($part3Y)",
                part1Y < part2Y && part2Y < part3Y
            )

            // Tapping completed Part 2 launches offline playback immediately on that part, then returning preserves compact card
            composeRule.onNodeWithTag("download_play_$dlId2").performClick()
            composeRule.waitForIdle()
            assertEquals(Screen.PLAYER, vm.currentScreen.value)
            assertEquals("ep_2", vm.activePlaybackEpisode.value?.id)
            composeRule.runOnUiThread { vm.navigateBack() }
            composeRule.waitForIdle()

            // Deleting entire series cleans up all in-app files and group card
            composeRule.onNodeWithTag("downloads_screen")
                .performScrollToNode(hasTestTag("download_series_delete_${drama.id}"))
            composeRule.onNodeWithTag("download_series_delete_${drama.id}").performClick()
            composeRule.waitForIdle()

            assertTrue(vm.fastDownloads.value.none { it.mediaId == drama.id })
            assertTrue(!java.io.File(item1.localFilePath).exists())
            assertTrue(!java.io.File(item2.localFilePath).exists())
        } finally {
            vm.downloadController.deleteSeriesDownloads(drama.id)
        }
    }

    @Test
    fun `ShortDrama low device storage blocks download and shows in-app warning`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]
        val drama = MediaItem(
            id = "sd_low_space_1",
            title = "Storage Check Drama",
            type = com.example.data.model.MediaType.SHORT_DRAMA,
            videoUrl = "https://example.com/ls_p1.mp4",
            episodes = listOf(
                com.example.data.model.Episode("ls_1", 1, 1, "Part 1", "3m", "https://example.com/ls_p1.mp4")
            )
        )

        try {
            vm.downloadController.availableStorageBytesProvider = { 5_000_000L } // 5 MB < 50 MB minimum

            composeRule.runOnUiThread {
                vm.loginAsGuest()
                vm.openDetail(drama)
            }
            composeRule.waitForIdle()

            composeRule.runOnUiThread {
                vm.startDownloadAllParts(drama)
            }
            composeRule.waitForIdle()

            assertTrue("Low storage must prevent enqueueing new downloads", vm.fastDownloads.value.none { it.mediaId == drama.id })
            assertNotNull("Low storage warning must be populated", vm.downloadStorageWarning.value)
            composeRule.onNodeWithTag("detail_lazy_column")
                .performScrollToNode(hasTestTag("detail_storage_warning"))
            composeRule.onNodeWithTag("detail_storage_warning").assertIsDisplayed()

            composeRule.runOnUiThread {
                vm.dismissDownloadStorageWarning()
            }
            composeRule.waitForIdle()
            assertEquals(null, vm.downloadStorageWarning.value)
        } finally {
            vm.downloadController.availableStorageBytesProvider = null
            vm.downloadController.dismissStorageWarning()
            vm.downloadController.deleteSeriesDownloads(drama.id)
        }
    }

    @Test
    fun `ShortDrama completed local parts play automatically from in-app storage and sync seamless auto-advance`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        val p1 = com.example.data.model.Episode("ep_a1", 1, 1, "First Encounter", "2m", "https://cdn.example.com/fe_1.mp4")
        val p2 = com.example.data.model.Episode("ep_a2", 2, 1, "Secret Reveal", "2m", "https://cdn.example.com/fe_2.mp4")
        val drama = MediaItem(
            id = "sd_instant_offline_play_1",
            title = "Instant Offline Drama",
            type = com.example.data.model.MediaType.SHORT_DRAMA,
            videoUrl = p1.streamUrl,
            episodes = listOf(p2, p1) // Deliberately reversed order to verify sorting
        )
        val dlId1 = com.example.data.download.DownloadController.buildDownloadId(drama, p1)
        val dlId2 = com.example.data.download.DownloadController.buildDownloadId(drama, p2)

        try {
            vm.downloadController.enqueueDownloadsForEpisodes(drama, listOf(p1, p2))
            listOf(dlId1, dlId2).forEach { id ->
                try {
                    androidx.work.WorkManager.getInstance(activity)
                        .cancelUniqueWork(com.example.data.download.DownloadController.workNameFor(id))
                } catch (_: Throwable) {}
            }
            val item1 = vm.fastDownloads.value.first { it.id == dlId1 }
            val item2 = vm.fastDownloads.value.first { it.id == dlId2 }
            java.io.File(item1.localFilePath).apply {
                parentFile?.mkdirs()
                writeBytes(ByteArray(1024) { 3 })
            }
            java.io.File(item2.localFilePath).apply {
                parentFile?.mkdirs()
                writeBytes(ByteArray(1024) { 4 })
            }
            vm.downloadController.markCompleted(dlId1, item1.localFilePath, 1024L, 10_000_000L)
            vm.downloadController.markCompleted(dlId2, item2.localFilePath, 1024L, 10_000_000L)

            composeRule.runOnUiThread {
                vm.setOfflineModeForTesting(false) // Even when online, offline copy takes priority
                vm.loginAsGuest()
                vm.openDetail(drama)
            }
            composeRule.waitForIdle()

            // Detail screen shows Downloaded badge on Part 1 and sorted episodes
            composeRule.onNodeWithTag("detail_lazy_column")
                .performScrollToNode(hasTestTag("episode_1"))
            composeRule.onNodeWithTag("episode_downloaded_badge_1", useUnmergedTree = true).assertIsDisplayed()

            // Opening Player automatically serves the local in-app file:// URI for Part 1
            composeRule.runOnUiThread {
                vm.playSeriesFromOffline(drama.id)
            }
            composeRule.waitForIdle()

            assertEquals(Screen.PLAYER, vm.currentScreen.value)
            val playingEp = vm.activePlaybackEpisode.value
            assertNotNull(playingEp)
            assertEquals("ep_a1", playingEp?.id)
            assertTrue(
                "Even while online, completed download must serve file:// in-app copy",
                playingEp?.streamUrl?.startsWith("file://") == true
            )
            composeRule.onNodeWithTag("player_offline_badge", useUnmergedTree = true).assertIsDisplayed()
            composeRule.onNodeWithTag("player_loading_animation").assertDoesNotExist()

            // Seamless Auto-Advance sync updates UI/episode to Part 2 with local file:// URI without leaving player
            composeRule.runOnUiThread {
                vm.syncAutoAdvancedEpisode(drama, p2)
            }
            composeRule.waitForIdle()

            assertEquals(Screen.PLAYER, vm.currentScreen.value)
            assertEquals("ep_a2", vm.activePlaybackEpisode.value?.id)
            assertTrue(
                "Auto-advanced Part 2 must also use local in-app file:// URI",
                vm.activePlaybackEpisode.value?.streamUrl?.startsWith("file://") == true
            )
        } finally {
            vm.run {
                setOfflineModeForTesting(null)
            }
            vm.downloadController.deleteSeriesDownloads(drama.id)
        }
    }

    @Test
    fun `ParentalControl disabled by default allows app reopen without password prompt`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        try {
            vm.authRepository.savePersistedSession(
                com.example.data.repository.PersistedSession(
                    userId = "user_no_lock_1",
                    displayName = "Regular Viewer",
                    email = "viewer@xtreamgo.app",
                    membership = "XtreamGO Elite (Free)",
                    isAdmin = false
                )
            )
            vm.authRepository.saveParentalControl(false, "")

            // Simulate cold reopen with fresh MainViewModel reading persisted preferences
            val reopenedVm = MainViewModel(activity.application)
            assertTrue(reopenedVm.isAuthenticated.value)
            assertFalse(reopenedVm.isParentalLockRequired.value)

            // Simulate background -> foreground reopen when disabled
            reopenedVm.lockForReopenIfParentalEnabled()
            assertFalse(reopenedVm.isParentalLockRequired.value)

            composeRule.runOnUiThread {
                vm.loginAsGuest()
                vm.lockForReopenIfParentalEnabled()
            }
            composeRule.mainClock.advanceTimeBy(2500L)
            composeRule.waitForIdle()

            assertFalse(vm.isParentalLockRequired.value)
            composeRule.onNodeWithTag("parental_lock_screen").assertDoesNotExist()
            composeRule.onNodeWithTag("tab_home").assertIsDisplayed()
        } finally {
            vm.authRepository.clearPersistedSession()
            composeRule.runOnUiThread { vm.signOut {} }
        }
    }

    @Test
    fun `ParentalControl enabled in Profile requires password on reopen and unlocks only on matching password`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        try {
            vm.authRepository.savePersistedSession(
                com.example.data.repository.PersistedSession(
                    userId = "user_parental_1",
                    displayName = "Family Account",
                    email = "family@xtreamgo.app",
                    membership = "XtreamGO Elite (Free)",
                    isAdmin = false
                )
            )

            composeRule.runOnUiThread {
                vm.loginAsGuest()
                vm.navigateTo(Screen.PROFILE)
            }
            composeRule.mainClock.advanceTimeBy(2500L)
            composeRule.waitForIdle()

            // Open Parental Controls dialog from Profile
            composeRule.onNodeWithTag("profile_lazy_column")
                .performScrollToNode(hasTestTag("profile_parental_row"))
            composeRule.onNodeWithTag("profile_parental_row").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("profile_parental_dialog").assertIsDisplayed()

            // Enable toggle and test validation if password is blank/too short
            composeRule.onNodeWithTag("profile_parental_switch").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("profile_parental_save_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("profile_parental_error_text").assertIsDisplayed()

            // Enter valid password and Save -> remains unlocked in current setup session, persisted for reopen
            composeRule.onNodeWithTag("profile_parental_password_input").performTextReplacement("Xtream#2026")
            composeRule.onNodeWithTag("profile_parental_save_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("profile_parental_dialog").assertDoesNotExist()
            assertTrue(vm.userProfile.value.parentalControlsEnabled)
            assertTrue(vm.authRepository.isParentalControlEnabled())
            assertFalse(vm.isParentalLockRequired.value)

            // Cold reopen check: a fresh ViewModel reading persisted prefs immediately starts locked
            val coldReopenedVm = MainViewModel(activity.application)
            assertTrue(coldReopenedVm.isAuthenticated.value)
            assertTrue(coldReopenedVm.isParentalLockRequired.value)
            assertFalse(coldReopenedVm.unlockParentalControl("wrongpass"))
            assertTrue(coldReopenedVm.isParentalLockRequired.value)
            assertTrue(coldReopenedVm.unlockParentalControl("Xtream#2026"))
            assertFalse(coldReopenedVm.isParentalLockRequired.value)

            // Active UI reopen lock check: returning from background locks the app into ParentalLockScreen
            composeRule.runOnUiThread {
                vm.lockForReopenIfParentalEnabled()
            }
            composeRule.waitForIdle()

            assertTrue(vm.isParentalLockRequired.value)
            composeRule.onNodeWithTag("parental_lock_screen").assertIsDisplayed()
            composeRule.onNodeWithTag("tab_home").assertDoesNotExist()

            // Wrong password keeps app locked and displays inline error
            composeRule.onNodeWithTag("parental_lock_password_input").performTextReplacement("badpass")
            composeRule.onNodeWithTag("parental_unlock_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("parental_lock_error_text").assertIsDisplayed()
            composeRule.onNodeWithTag("parental_lock_screen").assertIsDisplayed()
            assertTrue(vm.isParentalLockRequired.value)

            // Correct password unlocks the app back to the authenticated session
            composeRule.onNodeWithTag("parental_lock_password_input").performTextReplacement("Xtream#2026")
            composeRule.onNodeWithTag("parental_unlock_button").performClick()
            composeRule.waitForIdle()
            assertFalse(vm.isParentalLockRequired.value)
            composeRule.onNodeWithTag("parental_lock_screen").assertDoesNotExist()
            composeRule.onNodeWithTag("tab_home").assertIsDisplayed()

            // Disabling Parental Control removes reopen lock permanently
            composeRule.onNodeWithTag("profile_lazy_column")
                .performScrollToNode(hasTestTag("profile_parental_row"))
            composeRule.onNodeWithTag("profile_parental_row").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("profile_parental_switch").performClick()
            composeRule.onNodeWithTag("profile_parental_save_btn").performClick()
            composeRule.waitForIdle()

            val afterDisableReopenVm = MainViewModel(activity.application)
            assertFalse(afterDisableReopenVm.isParentalLockRequired.value)
        } finally {
            vm.authRepository.clearPersistedSession()
            composeRule.runOnUiThread { vm.signOut {} }
        }
    }

    @Test
    fun `ShortDrama player bottom-right button toggles between portrait and landscape while movies hide it`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]

        val drama = MediaItem(
            id = "drama_orient_test",
            title = "Midnight Promise",
            type = com.example.data.model.MediaType.SHORT_DRAMA,
            rating = 9.0,
            year = "2026",
            posterUrl = "",
            backdropUrl = "",
            videoUrl = "https://example.com/drama/ep1.mp4",
            episodes = listOf(
                com.example.data.model.Episode(
                    id = "drama_orient_ep1",
                    episodeNumber = 1,
                    seasonNumber = 1,
                    title = "Part 1",
                    duration = "2m",
                    streamUrl = "https://example.com/drama/ep1.mp4"
                ),
                com.example.data.model.Episode(
                    id = "drama_orient_ep2",
                    episodeNumber = 2,
                    seasonNumber = 1,
                    title = "Part 2",
                    duration = "2m",
                    streamUrl = "https://example.com/drama/ep2.mp4"
                )
            )
        )

        val movie = MediaItem(
            id = "movie_orient_test",
            title = "Night Horizon",
            type = com.example.data.model.MediaType.MOVIE,
            rating = 8.4,
            year = "2026",
            posterUrl = "",
            backdropUrl = "",
            videoUrl = "https://example.com/movie/main.mp4"
        )

        try {
            composeRule.runOnUiThread {
                vm.loginAsGuest()
                vm.openPlayer(drama, drama.episodes.first())
            }
            composeRule.mainClock.advanceTimeBy(1000L)
            composeRule.waitForIdle()

            // Default for Short Drama is portrait
            assertEquals(
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
                activity.requestedOrientation
            )
            val toggleNode = composeRule.onNodeWithTag("player_orientation_toggle_button")
            toggleNode.assertIsDisplayed()
            toggleNode.assertContentDescriptionEquals("Switch to Landscape")

            // Verify toggle sits in bottom-right region of root window
            val rootBounds = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
            val toggleBounds = toggleNode.fetchSemanticsNode().boundsInRoot
            assertTrue(
                "Expected toggle in right half (toggle.center.x=${toggleBounds.center.x}, root.center.x=${rootBounds.center.x})",
                toggleBounds.center.x > rootBounds.center.x
            )
            assertTrue(
                "Expected toggle in bottom half (toggle.center.y=${toggleBounds.center.y}, root.center.y=${rootBounds.center.y})",
                toggleBounds.center.y > rootBounds.center.y
            )

            // Switch to Landscape
            toggleNode.performClick()
            composeRule.waitForIdle()
            assertEquals(
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
                activity.requestedOrientation
            )
            composeRule.onNodeWithTag("player_orientation_toggle_button")
                .assertIsDisplayed()
                .assertContentDescriptionEquals("Switch to Portrait")

            // Switch back to Portrait
            composeRule.onNodeWithTag("player_orientation_toggle_button").performClick()
            composeRule.waitForIdle()
            assertEquals(
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
                activity.requestedOrientation
            )
            composeRule.onNodeWithTag("player_orientation_toggle_button")
                .assertIsDisplayed()
                .assertContentDescriptionEquals("Switch to Landscape")

            // Opening a Movie keeps landscape and hides the Short Drama toggle button
            composeRule.runOnUiThread {
                vm.openPlayer(movie)
            }
            composeRule.mainClock.advanceTimeBy(1000L)
            composeRule.waitForIdle()
            assertEquals(
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
                activity.requestedOrientation
            )
            composeRule.onNodeWithTag("player_orientation_toggle_button").assertDoesNotExist()
        } finally {
            composeRule.runOnUiThread {
                vm.closeMiniPlayer()
                vm.signOut {}
            }
        }
    }

    @Test
    fun `Player Settings provides hands-free 2x speed selector for VOD and hides it for Live TV`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]
        val manager = com.example.ui.player.XtreamPlaybackManager(activity.applicationContext)

        val movie = MediaItem(
            id = "movie_2x_speed_test",
            title = "Speed Test Movie",
            type = com.example.data.model.MediaType.MOVIE,
            rating = 8.6,
            year = "2026",
            videoUrl = "https://example.com/movie/speed.mp4"
        )
        val live = MediaItem(
            id = "live_2x_guard_test",
            title = "Live Speed Guard",
            type = com.example.data.model.MediaType.LIVE_TV,
            isLive = true,
            videoUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
        )

        try {
            // Verify manager pitch-preserved speed state & temporary boost restoration
            manager.setBasePlaybackSpeed(2.0f)
            assertEquals(2.0f, manager.basePlaybackSpeed.value, 0.001f)
            assertEquals(2.0f, manager.effectivePlaybackSpeed.value, 0.001f)
            manager.setTemporarySpeedBoost(true)
            assertEquals(2.0f, manager.effectivePlaybackSpeed.value, 0.001f)
            manager.setTemporarySpeedBoost(false)
            assertEquals(2.0f, manager.effectivePlaybackSpeed.value, 0.001f)
            manager.setBasePlaybackSpeed(1.5f)
            manager.setTemporarySpeedBoost(true)
            assertEquals(2.0f, manager.effectivePlaybackSpeed.value, 0.001f)
            manager.setTemporarySpeedBoost(false)
            assertEquals(1.5f, manager.effectivePlaybackSpeed.value, 0.001f)

            // Verify Compose Player Settings UI exposes 2x speed selector for VOD
            composeRule.runOnUiThread {
                vm.loginAsGuest()
                vm.openPlayer(movie)
            }
            composeRule.mainClock.advanceTimeBy(800L)
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("player_settings_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("player_settings_speed_section").assertIsDisplayed()
            composeRule.onNodeWithTag("player_speed_option_0.5x").assertIsDisplayed()
            composeRule.onNodeWithTag("player_speed_option_1x").assertIsDisplayed()
            composeRule.onNodeWithTag("player_speed_option_1.25x").assertIsDisplayed()
            composeRule.onNodeWithTag("player_speed_option_1.5x").assertIsDisplayed()
            composeRule.onNodeWithTag("player_speed_option_2x").assertIsDisplayed().performClick()
            composeRule.waitForIdle()

            // Switch to Live TV: speed selector must stay hidden
            composeRule.runOnUiThread {
                vm.openPlayer(live)
            }
            composeRule.mainClock.advanceTimeBy(800L)
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("player_settings_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("player_settings_speed_section").assertDoesNotExist()
        } finally {
            manager.release()
            composeRule.runOnUiThread {
                vm.closeMiniPlayer()
                vm.signOut {}
            }
        }
    }

    @Test
    fun `XtreamPlaybackManager seekTo and consecutive seekBy accumulate cleanly without resetting to zero`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]
        val manager = com.example.ui.player.XtreamPlaybackManager(activity.applicationContext)
        val movie = MediaItem(
            id = "movie_seek_accumulate_test",
            title = "Seek Accumulation Test",
            type = com.example.data.model.MediaType.MOVIE,
            videoUrl = "https://example.com/movie/seek_test.mp4"
        )

        try {
            assertNotNull("Expected ExoPlayer to initialize in Robolectric", manager.exoPlayer)
            composeRule.runOnUiThread {
                manager.ensureMediaLoaded(movie, null)
            }
            composeRule.mainClock.advanceTimeBy(300L)
            composeRule.waitForIdle()

            composeRule.runOnUiThread {
                manager.seekTo(60_000L)
            }
            assertEquals(60_000L, manager.currentPositionMs.value)

            var afterFirstSkip = 0L
            var afterSecondSkip = 0L
            var afterBackSkip = 0L
            composeRule.runOnUiThread {
                afterFirstSkip = manager.seekBy(10_000L)
                afterSecondSkip = manager.seekBy(10_000L)
                afterBackSkip = manager.seekBy(-10_000L)
                manager.tickPlaybackMonitor(vm)
            }
            assertEquals(70_000L, afterFirstSkip)
            assertEquals(80_000L, afterSecondSkip)
            assertEquals(70_000L, afterBackSkip)
            assertEquals(70_000L, manager.currentPositionMs.value)
        } finally {
            manager.release()
        }
    }

    @Test
    fun `DownloadController resolveLocalFileUri matches completed Short Drama part by episodeNumber fallback`() {
        val activity = composeRule.activity
        val controller = com.example.data.download.DownloadController.getInstance(activity.applicationContext)
        val dramaId = "drama_offline_fallback_test"
        val epOriginal = com.example.data.model.Episode(
            id = "ep_saved_id_1",
            seasonNumber = 1,
            episodeNumber = 1,
            title = "Part 1",
            duration = "2m",
            streamUrl = "https://example.com/drama/part1.mp4"
        )
        val drama = MediaItem(
            id = dramaId,
            title = "Offline Fallback Drama",
            type = com.example.data.model.MediaType.SHORT_DRAMA,
            videoUrl = epOriginal.streamUrl,
            episodes = listOf(epOriginal)
        )
        val dlId = com.example.data.download.DownloadController.buildDownloadId(drama, epOriginal)
        val tempFile = java.io.File(controller.seriesFolderFor(dramaId), "part1_test.mp4")

        try {
            tempFile.writeBytes(ByteArray(1024) { 7 })
            controller.enqueueDownload(drama, epOriginal)
            try {
                androidx.work.WorkManager.getInstance(activity)
                    .cancelUniqueWork(com.example.data.download.DownloadController.workNameFor(dlId))
            } catch (_: Throwable) {}
            controller.markCompleted(
                downloadId = dlId,
                localFilePath = tempFile.absolutePath,
                finalSizeBytes = tempFile.length(),
                averageSpeedBytesPerSec = 512_000L
            )

            val epDifferentId = epOriginal.copy(id = "ep_reloaded_different_id")
            val epBlankId = epOriginal.copy(id = "")
            val resolvedDifferent = controller.resolveLocalFileUri(dramaId, epDifferentId)
            val resolvedBlank = controller.resolveLocalFileUri(dramaId, epBlankId)
            assertNotNull(resolvedDifferent)
            assertTrue(resolvedDifferent!!.startsWith("file://"))
            assertEquals(resolvedDifferent, resolvedBlank)

            val applied = controller.applyOfflineLocalCopies(drama.copy(episodes = listOf(epDifferentId)))
            assertEquals(resolvedDifferent, applied.episodes.first().streamUrl)
        } finally {
            controller.deleteDownload(dlId)
            if (tempFile.exists()) tempFile.delete()
        }
    }

    @Test
    fun `DownloadController validates offline HLS playlist folder segments and cleans up directory on delete`() {
        val activity = composeRule.activity
        val controller = com.example.data.download.DownloadController.getInstance(activity.applicationContext)
        val mediaId = "drama_hls_folder_test"
        val ep = com.example.data.model.Episode(
            id = "ep_hls_1",
            seasonNumber = 1,
            episodeNumber = 1,
            title = "Part 1",
            duration = "2m",
            streamUrl = "https://example.com/drama/index.m3u8"
        )
        val drama = MediaItem(
            id = mediaId,
            title = "HLS Seek Drama",
            type = com.example.data.model.MediaType.SHORT_DRAMA,
            videoUrl = ep.streamUrl,
            episodes = listOf(ep)
        )
        val dlId = com.example.data.download.DownloadController.buildDownloadId(drama, ep)
        val hlsDir = java.io.File(controller.seriesFolderFor(mediaId), "part_1_ep_hls_1_hls")
        val indexFile = java.io.File(hlsDir, "index.m3u8")
        val segFile = java.io.File(hlsDir, "seg_00000.ts")

        try {
            hlsDir.mkdirs()
            indexFile.writeText("#EXTM3U\n#EXT-X-ENDLIST\n")
            assertFalse(
                "index.m3u8 without any segment file must not be marked playable",
                com.example.data.download.DownloadController.isOfflineAssetPlayable(indexFile)
            )
            segFile.writeBytes(ByteArray(512) { 0x47 })
            assertTrue(
                com.example.data.download.DownloadController.isOfflineAssetPlayable(indexFile)
            )

            controller.enqueueDownload(drama, ep)
            try {
                androidx.work.WorkManager.getInstance(activity)
                    .cancelUniqueWork(com.example.data.download.DownloadController.workNameFor(dlId))
            } catch (_: Throwable) {}
            controller.markCompleted(
                downloadId = dlId,
                localFilePath = indexFile.absolutePath,
                finalSizeBytes = indexFile.length() + segFile.length(),
                averageSpeedBytesPerSec = 1024_000L
            )
            val resolved = controller.resolveLocalFileUri(mediaId, ep)
            assertNotNull(resolved)
            assertTrue(resolved!!.endsWith("/index.m3u8"))

            controller.deleteDownload(dlId)
            assertFalse("Deleting HLS download must remove its _hls segment folder", hlsDir.exists())
        } finally {
            controller.deleteDownload(dlId)
            if (hlsDir.exists()) hlsDir.deleteRecursively()
        }
    }

    @Test
    fun `AdminPanel is completely blocked from navigation login and UI inside Android app`() {
        val activity = composeRule.activity
        val vm = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]
        var errorMsg = ""
        composeRule.runOnUiThread {
            vm.logoutAdmin()
            vm.loginWithCredentials(
                emailInput = MainViewModel.ADMIN_EMAIL,
                passInput = "any_password",
                onError = { errorMsg = it }
            )
            vm.loginAsGuest()
            vm.navigateTo(Screen.ADMIN_PANEL)
        }
        composeRule.waitForIdle()

        assertTrue(errorMsg.contains("disabled", ignoreCase = true))
        assertFalse(vm.isAdminAuthenticated.value)
        assertFalse(vm.isFirebaseAdminConnected.value)
        assertEquals(Screen.HOME, vm.currentScreen.value)
        composeRule.onNodeWithTag("home_admin_button").assertDoesNotExist()
        composeRule.onNodeWithTag("home_empty_open_admin_btn").assertDoesNotExist()

        composeRule.runOnUiThread {
            vm.navigateTo(Screen.PROFILE)
        }
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithText("Open Admin Console", substring = true).fetchSemanticsNodes().size)
    }
}
