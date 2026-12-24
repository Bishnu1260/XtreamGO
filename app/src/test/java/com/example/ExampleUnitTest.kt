package com.example

import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.data.repository.MediaRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ExampleUnitTest {

    private lateinit var repository: MediaRepository

    @Before
    fun setUp() {
        repository = MediaRepository()
    }

    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun testAllMoviesLoaded() = kotlinx.coroutines.runBlocking {
        // Fresh app install starts with zero preloaded Movies & Short Dramas; Admin can add dynamically
        assertTrue("Expected zero preloaded movies on fresh start", repository.allMovies.isEmpty())
        assertTrue("Expected zero preloaded short dramas on fresh start", repository.allShortDramas.isEmpty())

        val adminMovie = MediaItem(
            id = "admin_unit_movie_1",
            title = "Admin Unit Premiere",
            type = MediaType.MOVIE,
            videoUrl = "https://example.com/admin_premiere.mp4",
            showFirstOnHome = true,
            homePriority = 50000L
        )
        repository.addOrUpdateMedia(adminMovie)
        assertEquals(1, repository.allMovies.size)
        assertEquals("Admin Unit Premiere", repository.allMovies.first().title)
    }

    @Test
    fun testDefaultLiveChannelsRemovedInitially() {
        assertTrue(repository.defaultLiveChannels.isEmpty())
        assertTrue(repository.getLiveChannels().isEmpty())
    }

    @Test
    fun testLiveChannelsContainIndiaAndNepal() {
        val indiaM3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="DDNational.in" tvg-logo="https://example.com/dd.png" group-title="General",DD National (720p)
            https://live.example.in/ddnational/index.m3u8
        """.trimIndent()
        val nepalM3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="NTV.np" tvg-logo="https://example.com/ntv.png" group-title="News",NTV Plus Nepal (1080p)
            https://live.example.np/ntvplus/index.m3u8
        """.trimIndent()

        repository.loadM3uPlaylistsFromText(
            mapOf(
                com.example.util.IptvSource.INDIA_IN to indiaM3u,
                com.example.util.IptvSource.NEPAL_NP to nepalM3u
            )
        )

        val liveChannels = repository.getLiveChannels()
        assertEquals(2, liveChannels.size)
        assertTrue(liveChannels.any { it.country == "IN" && it.title.contains("DD National") })
        assertTrue(liveChannels.any { it.country == "NP" && it.title.contains("NTV Plus Nepal") })
        liveChannels.forEach { ch ->
            assertTrue("Channel synopsis missing for ${ch.title}", ch.synopsis.isNotBlank())
            assertTrue("Stream source missing for ${ch.title}", ch.streamSource.isNotBlank())
        }
    }

    @Test
    fun testFindItemById() = kotlinx.coroutines.runBlocking {
        assertEquals(null, repository.findItemById("mov_1"))
        val sample = MediaItem(
            id = "admin_find_1",
            title = "Admin Findable Movie",
            type = MediaType.MOVIE,
            videoUrl = "https://example.com/findable.mp4"
        )
        repository.addOrUpdateMedia(sample)
        val item = repository.findItemById("admin_find_1")
        assertNotNull(item)
        assertEquals("Admin Findable Movie", item?.title)
    }

    @Test
    fun testAddAndRemoveCustomChannel() {
        val custom = MediaItem(
            id = "test_custom_ch",
            title = "Test Channel",
            type = MediaType.LIVE_TV,
            country = "NP"
        )
        repository.addCustomChannel(custom)
        val found = repository.getLiveChannels().find { it.id == "test_custom_ch" }
        assertNotNull(found)

        repository.removeCustomChannel("test_custom_ch")
        val removed = repository.getLiveChannels().find { it.id == "test_custom_ch" }
        assertEquals(null, removed)
    }

    @Test
    fun testWatchlistItemConversion() {
        val media = MediaItem(
            id = "chan_dd_sports",
            title = "DD Sports",
            type = MediaType.LIVE_TV,
            rating = 9.4,
            year = "Live",
            genres = listOf("Sports"),
            synopsis = "Premium live sports broadcast",
            isLive = true,
            videoUrl = "https://example.com/live.m3u8",
            channelNumber = "101"
        )
        val watchlistItem = com.example.data.local.WatchlistItem.fromMediaItem(media)
        assertEquals("chan_dd_sports", watchlistItem.id)
        assertEquals("DD Sports", watchlistItem.title)
        assertEquals(true, watchlistItem.isLive)

        val convertedBack = watchlistItem.toMediaItem()
        assertEquals(media.id, convertedBack.id)
        assertEquals(media.title, convertedBack.title)
        assertEquals(media.isLive, convertedBack.isLive)
    }

    @Test
    fun testComprehensiveLiveChannelsCount() {
        val hinM3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="AajTak.in" tvg-logo="https://example.com/aajtak.png" group-title="News",Aaj Tak (720p)
            #EXTVLCOPT:http-user-agent=CustomUA/1.0
            #EXTVLCOPT:http-referrer=https://news.example.in/
            https://live.example.in/aajtak/master.m3u8
            #EXTINF:-1 tvg-id="SvgFilter.in" tvg-logo="https://example.com/logo.svg" group-title="Movies",B4U Movies India
            https://live.example.in/b4u/index.m3u8|User-Agent=PipeUA/2.0&Referer=https://movies.example.in/
        """.trimIndent()
        val nepM3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="Kantipur.np" tvg-logo="https://example.com/kantipur.png" group-title="News",Kantipur TV HD [Not 24/7]
            https://live.example.np/kantipur/index.m3u8
            #EXTINF:-1 tvg-id="AP1.np" group-title="Entertainment",AP1 HD Nepal [Geo-blocked]
            https://live.example.np/ap1/index.m3u8
        """.trimIndent()
        val indiaM3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="AajTak.in" tvg-logo="https://example.com/aajtak.png" group-title="News",Aaj Tak
            https://live.example.in/aajtak/master.m3u8
        """.trimIndent()
        val nepalM3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="Kantipur.np" tvg-logo="https://example.com/kantipur.png" group-title="News",Kantipur TV HD
            https://live.example.np/kantipur/index.m3u8
        """.trimIndent()

        repository.loadM3uPlaylistsFromText(
            mapOf(
                com.example.util.IptvSource.INDIA_IN to indiaM3u,
                com.example.util.IptvSource.NEPAL_NP to nepalM3u,
                com.example.util.IptvSource.HINDI_LANG to hinM3u,
                com.example.util.IptvSource.NEPALI_LANG to nepM3u
            )
        )

        val channels = repository.getLiveChannels()
        assertEquals(4, channels.size)

        val aajTak = channels.find { it.title.contains("Aaj Tak") }
        assertNotNull(aajTak)
        assertEquals("IN", aajTak?.country)
        assertEquals("Hindi", aajTak?.language)
        assertEquals("CustomUA/1.0", aajTak?.userAgent)
        assertEquals("https://news.example.in/", aajTak?.referrer)
        assertTrue(aajTak?.streamSource?.contains("countries/in.m3u") == true)
        assertTrue(aajTak?.streamSource?.contains("languages/hin.m3u") == true)
        assertTrue(aajTak?.synopsis?.contains("India") == true)
        assertTrue(aajTak?.synopsis?.contains("Hindi") == true)

        val b4u = channels.find { it.title.contains("B4U Movies") }
        assertNotNull(b4u)
        assertTrue(b4u?.posterUrl?.endsWith(".svg") == false) // SVG logo safely ignored for Coil stability
        assertTrue(b4u?.posterUrl?.startsWith("https://images.unsplash.com/") == true)
        assertEquals("PipeUA/2.0", b4u?.userAgent)
        assertEquals("https://movies.example.in/", b4u?.referrer)

        val kantipur = channels.find { it.title.contains("Kantipur") }
        assertNotNull(kantipur)
        assertEquals("NP", kantipur?.country)
        assertEquals("Nepali", kantipur?.language)
        assertTrue(kantipur?.synopsis?.contains("Nepali") == true)
    }

    @Test
    fun testAdminPinShowFirstOnHomeControlsFeaturedBanner() = kotlinx.coroutines.runBlocking {
        val uploadedDrama = MediaItem(
            id = "admin_drama_top_1",
            title = "Admin Top Short Drama",
            type = MediaType.SHORT_DRAMA,
            videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
            showFirstOnHome = true,
            homePriority = 999999L
        )
        repository.addOrUpdateMedia(uploadedDrama)

        val featured = repository.featuredHomeItemFlow.value
        assertEquals("admin_drama_top_1", featured.id)
        assertTrue(featured.showFirstOnHome)
        assertTrue(featured.episodes.isNotEmpty())
        assertEquals(uploadedDrama.videoUrl, featured.episodes.first().streamUrl)
        assertEquals("admin_drama_top_1", repository.shortDramasFlow.value.first().id)

        // Toggling pin off on admin item unpins it cleanly
        repository.toggleShowFirstOnHome(featured)
        assertTrue(repository.findItemById("admin_drama_top_1")?.showFirstOnHome == false)
    }

    @Test
    fun testAdminDeleteAnyContentAndRestoreDefaults() = kotlinx.coroutines.runBlocking {
        val item = MediaItem(
            id = "admin_del_item_1",
            title = "Admin Deletable Movie",
            type = MediaType.MOVIE,
            videoUrl = "https://example.com/del.mp4"
        )
        repository.addOrUpdateMedia(item)
        assertNotNull(repository.findItemById("admin_del_item_1"))

        // Admin deletes movie
        repository.deleteMediaById("admin_del_item_1")
        assertEquals(null, repository.findItemById("admin_del_item_1"))
        assertTrue(repository.moviesFlow.value.none { it.id == "admin_del_item_1" })

        // Admin restores hidden catalog -> clears deleted IDs cleanly without injecting preloaded VOD
        repository.restoreDefaultCatalog()
        assertTrue(repository.deletedIds.value.isEmpty())
    }

    @Test
    fun testGoogleDriveUrlResolution() {
        val shareUrl = "https://drive.google.com/file/d/1MRlsoDTVzTLwAlTjIjqAq2s8ThhYxBhT/view?usp=drivesdk"
        val candidates = com.example.util.MediaUrlResolver.resolveVideoStreamCandidates(shareUrl)
        assertEquals(2, candidates.size)
        assertEquals(
            "https://drive.usercontent.google.com/download?id=1MRlsoDTVzTLwAlTjIjqAq2s8ThhYxBhT&export=download&confirm=t",
            candidates[0]
        )
        assertEquals(
            "https://drive.google.com/uc?export=download&id=1MRlsoDTVzTLwAlTjIjqAq2s8ThhYxBhT&confirm=t",
            candidates[1]
        )
        assertEquals(
            "https://lh3.googleusercontent.com/d/1MRlsoDTVzTLwAlTjIjqAq2s8ThhYxBhT",
            com.example.util.MediaUrlResolver.resolveDirectImageUrl(shareUrl)
        )
    }

    @Test
    fun testAdminAddedVisibilityUpdateAndDelete() = kotlinx.coroutines.runBlocking {
        val addedMovie = MediaItem(
            id = "admin_movie_edit_1",
            title = "Initial Admin Movie",
            type = MediaType.MOVIE,
            videoUrl = "https://example.com/initial.mp4",
            showFirstOnHome = false
        )
        repository.addOrUpdateMedia(addedMovie)

        assertTrue(repository.adminAddedIdsFlow.value.contains("admin_movie_edit_1"))
        // Unpinned admin-added movie still sorts ahead of base unpinned movies
        assertTrue(repository.moviesFlow.value.any { it.id == "admin_movie_edit_1" })
        assertTrue(repository.allCatalogFlow.value.any { it.id == "admin_movie_edit_1" })

        val updatedMovie = addedMovie.copy(
            title = "Updated Admin Movie HD",
            videoUrl = "https://example.com/updated.m3u8"
        )
        repository.addOrUpdateMedia(updatedMovie)

        val fetched = repository.findItemById("admin_movie_edit_1")
        assertNotNull(fetched)
        assertEquals("Updated Admin Movie HD", fetched?.title)
        assertEquals("https://example.com/updated.m3u8", fetched?.videoUrl)

        repository.deleteMediaById("admin_movie_edit_1")
        assertEquals(null, repository.findItemById("admin_movie_edit_1"))
        assertTrue(!repository.adminAddedIdsFlow.value.contains("admin_movie_edit_1"))
    }

    @Test
    fun testLocalMediaStorageHelpersAndLocalUriResolver() {
        assertEquals("mp4", com.example.util.LocalMediaStorage.sanitizeExtension("MP4"))
        assertEquals("m3u8", com.example.util.LocalMediaStorage.sanitizeExtension(".m3u8".trimStart('.')))
        assertEquals(null, com.example.util.LocalMediaStorage.sanitizeExtension("a"))

        val rawPathNormalized = com.example.util.MediaUrlResolver.normalizeUriOrPath("/storage/emulated/0/Movies/demo.mp4")
        assertTrue(rawPathNormalized.startsWith("file://"))
        assertTrue(rawPathNormalized.endsWith("/storage/emulated/0/Movies/demo.mp4"))

        val contentUri = "content://com.android.providers.downloads.documents/document/42"
        assertEquals(listOf(contentUri), com.example.util.MediaUrlResolver.resolveVideoStreamCandidates(contentUri))
        assertEquals(contentUri, com.example.util.MediaUrlResolver.resolveDirectImageUrl(contentUri))

        val driveAppUrl = "https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQrStUvWxYz/view?usp=drivesdk"
        assertTrue(com.example.util.MediaUrlResolver.isGoogleDriveUrl(driveAppUrl))
        assertEquals("1AbCdEfGhIjKlMnOpQrStUvWxYz", com.example.util.MediaUrlResolver.extractGoogleDriveFileId(driveAppUrl))
        val resolvedDriveDirect = com.example.util.MediaUrlResolver.resolveDirectVideoUrl(driveAppUrl)
        assertEquals(
            "https://drive.usercontent.google.com/download?id=1AbCdEfGhIjKlMnOpQrStUvWxYz&export=download&confirm=t",
            resolvedDriveDirect
        )
        assertEquals("1AbCdEfGhIjKlMnOpQrStUvWxYz", com.example.util.MediaUrlResolver.extractGoogleDriveFileId(resolvedDriveDirect))
        assertTrue(
            com.example.util.MediaUrlResolver.resolveVideoStreamCandidates(driveAppUrl)
                .first().contains("drive.usercontent.google.com/download?id=1AbCdEfGhIjKlMnOpQrStUvWxYz")
        )
        assertTrue(com.example.util.MediaUrlResolver.isGoogleDriveFolderUrl("https://drive.google.com/drive/folders/1FolderXYZ"))
        assertEquals(null, com.example.util.MediaUrlResolver.extractGoogleDriveFileId("https://drive.google.com/drive/folders/1FolderXYZ"))
    }

    @Test
    fun testVimeoUrlExtractionAndNormalization() {
        val standard = com.example.util.MediaUrlResolver.extractVimeoVideoInfo("https://vimeo.com/76979871")
        assertNotNull(standard)
        assertEquals("76979871", standard?.videoId)
        assertEquals(null, standard?.unlistedHash)
        assertEquals("https://player.vimeo.com/video/76979871/config", com.example.util.MediaUrlResolver.buildVimeoConfigUrl(standard!!))

        val unlisted = com.example.util.MediaUrlResolver.extractVimeoVideoInfo("https://vimeo.com/76979871/abcdef1234")
        assertNotNull(unlisted)
        assertEquals("76979871", unlisted?.videoId)
        assertEquals("abcdef1234", unlisted?.unlistedHash)
        assertEquals("https://player.vimeo.com/video/76979871/config?h=abcdef1234", com.example.util.MediaUrlResolver.buildVimeoConfigUrl(unlisted!!))

        val channel = com.example.util.MediaUrlResolver.extractVimeoVideoInfo("https://vimeo.com/channels/staffpicks/76979871")
        assertEquals("76979871", channel?.videoId)

        val playerEmbed = com.example.util.MediaUrlResolver.extractVimeoVideoInfo("https://player.vimeo.com/video/76979871?h=hash99")
        assertEquals("76979871", playerEmbed?.videoId)
        assertEquals("hash99", playerEmbed?.unlistedHash)

        assertTrue(com.example.util.MediaUrlResolver.isVimeoUrl("vimeo.com/76979871"))
        assertEquals("https://vimeo.com/76979871", com.example.util.MediaUrlResolver.resolveDirectVideoUrl("vimeo.com/76979871"))
    }

    @Test
    fun testVimeoConfigJsonParsing() {
        val sampleJson = """
            {
              "request": {
                "files": {
                  "hls": {
                    "default_cdn": "fastly_skyfire",
                    "cdns": {
                      "akfire_interconnect_quic": {
                        "url": "https://vod-adaptive-ak.vimeocdn.com/hls/master.m3u8"
                      },
                      "fastly_skyfire": {
                        "url": "https://vod-adaptive-fs.vimeocdn.com/hls/master.m3u8"
                      }
                    }
                  },
                  "progressive": [
                    {"height": 360, "width": 640, "url": "https://vod-progressive.akamaized.net/360p.mp4"},
                    {"height": 1080, "width": 1920, "url": "https://vod-progressive.akamaized.net/1080p.mp4"},
                    {"height": 720, "width": 1280, "url": "https://vod-progressive.akamaized.net/720p.mp4"}
                  ]
                }
              }
            }
        """.trimIndent()

        val parsed = com.example.util.MediaUrlResolver.parseVimeoConfigJson(sampleJson)
        assertEquals(5, parsed.size)
        assertEquals("https://vod-adaptive-fs.vimeocdn.com/hls/master.m3u8", parsed[0])
        assertEquals("https://vod-adaptive-ak.vimeocdn.com/hls/master.m3u8", parsed[1])
        assertEquals("https://vod-progressive.akamaized.net/1080p.mp4", parsed[2])
        assertEquals("https://vod-progressive.akamaized.net/720p.mp4", parsed[3])
        assertEquals("https://vod-progressive.akamaized.net/360p.mp4", parsed[4])
    }

    @Test
    fun testTrendingReorderingAndMoveUpDown() = kotlinx.coroutines.runBlocking {
        val first = MediaItem(
            id = "admin_trend_first",
            title = "First Trending Movie",
            type = MediaType.MOVIE,
            videoUrl = "https://example.com/first.mp4",
            showFirstOnHome = true,
            homePriority = 2000L
        )
        val second = MediaItem(
            id = "admin_trend_second",
            title = "Second Trending Movie",
            type = MediaType.MOVIE,
            videoUrl = "https://example.com/second.mp4",
            showFirstOnHome = true,
            homePriority = 1000L
        )
        repository.addOrUpdateMedia(first)
        repository.addOrUpdateMedia(second)

        val initialTrending = repository.trendingFlow.value
        assertEquals("admin_trend_first", initialTrending[0].id)
        assertEquals("admin_trend_second", initialTrending[1].id)
        assertEquals("admin_trend_first", repository.featuredHomeItemFlow.value.id)

        // Move #2 up -> becomes #1 in Trending AND #1 Hero Featured
        repository.moveTrendingItem(initialTrending[1], moveUp = true)
        val afterUp = repository.trendingFlow.value
        assertEquals("admin_trend_second", afterUp[0].id)
        assertEquals("admin_trend_first", afterUp[1].id)
        assertEquals("admin_trend_second", repository.featuredHomeItemFlow.value.id)

        // Move #1 down -> returns to #2
        repository.moveTrendingItem(afterUp[0], moveUp = false)
        val afterDown = repository.trendingFlow.value
        assertEquals("admin_trend_first", afterDown[0].id)
        assertEquals("admin_trend_second", afterDown[1].id)
    }

    @Test
    fun testUpdatingSinglePartShortDramaSyncsPlaybackUrl() = kotlinx.coroutines.runBlocking {
        val original = MediaItem(
            id = "admin_drama_sync_1",
            title = "Admin Short Drama Sync",
            type = MediaType.SHORT_DRAMA,
            videoUrl = "https://example.com/part1_old.mp4",
            showFirstOnHome = false
        )
        repository.addOrUpdateMedia(original)
        val created = repository.findItemById("admin_drama_sync_1")
        assertNotNull(created)
        assertEquals("https://example.com/part1_old.mp4", created?.episodes?.firstOrNull()?.streamUrl)

        val updated = created!!.copy(videoUrl = "https://example.com/part1_new.m3u8")
        repository.addOrUpdateMedia(updated)
        val fetched = repository.findItemById("admin_drama_sync_1")
        assertEquals("https://example.com/part1_new.m3u8", fetched?.videoUrl)
        assertEquals("https://example.com/part1_new.m3u8", fetched?.episodes?.firstOrNull()?.streamUrl)
    }

    @Test
    fun testExpandedStreamingCatalogRestrictedToMoviesAndShortDramas() = kotlinx.coroutines.runBlocking {
        assertEquals(
            setOf(MediaType.MOVIE, MediaType.SHORT_DRAMA, MediaType.LIVE_TV),
            MediaType.entries.toSet()
        )
        // Fresh app has no preloaded VOD content
        assertEquals(0, repository.allMovies.size)
        assertEquals(0, repository.allShortDramas.size)

        repository.addOrUpdateMedia(
            MediaItem(
                id = "admin_cat_movie_1",
                title = "Admin Added Movie",
                type = MediaType.MOVIE,
                videoUrl = "https://example.com/movie.mp4"
            )
        )
        repository.addOrUpdateMedia(
            MediaItem(
                id = "admin_cat_drama_1",
                title = "Admin Added Short Drama",
                type = MediaType.SHORT_DRAMA,
                videoUrl = "https://example.com/drama.mp4",
                episodes = listOf(
                    com.example.data.model.Episode(
                        id = "ep1",
                        episodeNumber = 1,
                        title = "Part 1",
                        streamUrl = "https://example.com/drama_p1.mp4"
                    ),
                    com.example.data.model.Episode(
                        id = "ep2",
                        episodeNumber = 2,
                        title = "Part 2",
                        streamUrl = "https://example.com/drama_p2.mp4"
                    )
                )
            )
        )

        val allVod = repository.allMovies + repository.allShortDramas
        assertEquals(2, allVod.size)
        allVod.forEach { item ->
            assertTrue("Unexpected category for ${item.title}", item.type == MediaType.MOVIE || item.type == MediaType.SHORT_DRAMA)
            assertTrue("Missing stream URL for ${item.title}", item.videoUrl.startsWith("https://"))
            item.episodes.forEach { ep ->
                assertTrue("Missing part URL for ${item.title} - ${ep.title}", ep.streamUrl.startsWith("https://"))
            }
        }
    }

    @Test
    fun testDownloadControllerFormattingAndIdGeneration() {
        assertEquals("0.0 MB/s", com.example.data.download.DownloadController.formatSpeed(0L))
        assertEquals("512 KB/s", com.example.data.download.DownloadController.formatSpeed(512L * 1024L))
        assertEquals("12.50 MB/s", com.example.data.download.DownloadController.formatSpeed((12.5 * 1024 * 1024).toLong()))

        assertEquals("0 MB", com.example.data.download.DownloadController.formatBytes(0L))
        assertEquals("1.50 GB", com.example.data.download.DownloadController.formatBytes((1.5 * 1024 * 1024 * 1024).toLong()))
        assertEquals("42.0 MB", com.example.data.download.DownloadController.formatBytes(42L * 1024L * 1024L))

        val movie = MediaItem(id = "mov_1", title = "Cyberpunk", type = MediaType.MOVIE)
        assertEquals("dl_mov_1", com.example.data.download.DownloadController.buildDownloadId(movie))
        assertEquals("fast_dl_dl_mov_1", com.example.data.download.DownloadController.workNameFor("dl_mov_1"))
    }

    @Test
    fun testWorldSportsParsingNetworkOwnerShowingContentAndChannelRating() {
        val sportsM3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="ESPN.us" group-title="Sports",ESPN HD
            https://live.example.com/espn/index.m3u8
            #EXTINF:-1 tvg-id="SkySportsCricket.uk" group-title="Sports",Sky Sports Cricket HD
            https://live.example.com/skycricket/index.m3u8
            #EXTINF:-1 tvg-id="beINSports.qa" group-title="Sports",beIN Sports 1 HD
            https://live.example.com/bein1/index.m3u8
        """.trimIndent()
        val indiaM3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="AajTak.in" group-title="News",Aaj Tak HD
            https://live.example.in/aajtak/index.m3u8
        """.trimIndent()

        repository.loadM3uPlaylistsFromText(
            mapOf(
                com.example.util.IptvSource.WORLD_SPORTS to sportsM3u,
                com.example.util.IptvSource.INDIA_IN to indiaM3u
            )
        )

        val channels = repository.getLiveChannels()
        assertEquals(4, channels.size)

        val espn = channels.find { it.title.contains("ESPN") }
        assertNotNull(espn)
        assertTrue(espn!!.genres.any { it.equals("Sports", ignoreCase = true) })
        assertTrue(espn.networkOwner.contains("ESPN") || espn.networkOwner.contains("Disney"))
        assertTrue(espn.currentShow.isNotBlank())
        assertTrue(espn.rating in 7.0..9.9)

        val aajTak = channels.find { it.title.contains("Aaj Tak") }
        assertNotNull(aajTak)
        assertTrue(aajTak!!.networkOwner.contains("TV Today"))
        assertTrue(aajTak.currentShow.isNotBlank())

        // Interactive channel rating overlay persists cleanly onto channel rating
        repository.rateLiveChannel(espn.id, 5)
        val ratedEspn = repository.getLiveChannels().find { it.id == espn.id }
        assertEquals(10.0, ratedEspn?.rating ?: 0.0, 0.01)

        repository.rateLiveChannel(espn.id, 3)
        val reRatedEspn = repository.getLiveChannels().find { it.id == espn.id }
        assertEquals(6.0, reRatedEspn?.rating ?: 0.0, 0.01)
    }

    @Test
    fun testBareDomainUrlNormalization() {
        assertEquals(
            "https://cdn.example.com/streams/movie.mp4",
            com.example.util.MediaUrlResolver.normalizeUriOrPath("cdn.example.com/streams/movie.mp4\n")
        )
    }

    @Test
    fun testWorldwideWebsiteUrlExtractionAndDashSupport() {
        assertTrue(com.example.util.MediaUrlResolver.isLikelyWebPageUrl("https://worldcinema.example/watch/film-99"))
        assertTrue(com.example.util.MediaUrlResolver.isLikelyWebPageUrl("worldcinema.example/watch/film-99"))
        assertTrue(!com.example.util.MediaUrlResolver.isLikelyWebPageUrl("https://cdn.example.com/video.mp4"))
        assertTrue(!com.example.util.MediaUrlResolver.isLikelyWebPageUrl("https://cdn.example.com/master.m3u8"))
        assertTrue(!com.example.util.MediaUrlResolver.isLikelyWebPageUrl("https://cdn.example.com/manifest.mpd"))
        assertTrue(!com.example.util.MediaUrlResolver.isLikelyWebPageUrl("https://vimeo.com/76979871"))
        assertTrue(!com.example.util.MediaUrlResolver.isLikelyWebPageUrl("https://drive.google.com/file/d/1AbCdEf/view"))
        assertTrue(!com.example.util.MediaUrlResolver.isLikelyWebPageUrl("content://media/external/video/media/42"))

        assertTrue(com.example.util.MediaUrlResolver.isExplicitDashUrl("https://cdn.example.com/stream/manifest.mpd?token=abc"))
        assertEquals(
            listOf("https://raw.githubusercontent.com/user/repo/main/video.mp4", "https://github.com/user/repo/blob/main/video.mp4"),
            com.example.util.MediaUrlResolver.resolveVideoStreamCandidates("https://github.com/user/repo/blob/main/video.mp4")
        )
        assertTrue(
            com.example.util.MediaUrlResolver.resolveVideoStreamCandidates("https://onedrive.live.com/embed?resid=123")
                .first().contains("download=1")
        )

        val sampleHtml = """
            <html>
              <head>
                <meta property="og:image" content="https://worldcinema.example/posters/hero.jpg" />
                <meta property="og:video" content="https://cdn.worldcinema.example/hls/master.m3u8?exp=999" />
              </head>
              <body>
                <video poster="/thumbs/fallback.jpg">
                  <source src="/streams/movie_1080p.mp4" type="video/mp4" />
                </video>
                <script>
                  var config = {"contentUrl": "https:\/\/cdn.worldcinema.example\/dash\/manifest.mpd"};
                </script>
              </body>
            </html>
        """.trimIndent()

        val extracted = com.example.util.MediaUrlResolver.extractVideoUrlsFromHtml(
            sampleHtml,
            "https://worldcinema.example/watch/film-99"
        )
        assertTrue(extracted.contains("https://cdn.worldcinema.example/hls/master.m3u8?exp=999"))
        assertTrue(extracted.contains("https://worldcinema.example/streams/movie_1080p.mp4"))
        assertTrue(extracted.contains("https://cdn.worldcinema.example/dash/manifest.mpd"))
        assertEquals(
            "https://worldcinema.example/posters/hero.jpg",
            com.example.util.MediaUrlResolver.extractPosterUrlFromHtml(sampleHtml, "https://worldcinema.example/watch/film-99")
        )

        val archiveMeta = """
            {
              "files": [
                {"name": "poster_art.jpg"},
                {"name": "sample_movie.webm"},
                {"name": "sample movie 720p.mp4"}
              ]
            }
        """.trimIndent()
        val (archiveStreams, archiveThumb) = com.example.util.MediaUrlResolver.parseArchiveOrgMetadataJson(
            archiveMeta,
            "my_archive_movie"
        )
        assertEquals(
            "https://archive.org/download/my_archive_movie/sample%20movie%20720p.mp4",
            archiveStreams.first()
        )
        assertEquals(
            "https://archive.org/download/my_archive_movie/poster_art.jpg",
            archiveThumb
        )
    }

    @Test
    fun testAdminEditedHeroUnpinAndDetailsDoNotRevert() = kotlinx.coroutines.runBlocking {
        val initial = MediaItem(
            id = "admin_banner_item_1",
            title = "Initial Hero",
            type = MediaType.MOVIE,
            posterUrl = "https://example.com/old.jpg",
            videoUrl = "https://example.com/movie.mp4",
            showFirstOnHome = true,
            homePriority = 5000L
        )
        repository.addOrUpdateMedia(initial)
        assertEquals("admin_banner_item_1", repository.featuredHomeItemFlow.value.id)

        val edited = initial.copy(
            title = "Edited Banner Movie",
            posterUrl = "https://example.com/new.jpg",
            showFirstOnHome = false,
            homePriority = 0L
        )
        repository.addOrUpdateMedia(edited)
        val fetched = repository.findItemById("admin_banner_item_1")
        assertNotNull(fetched)
        assertEquals("Edited Banner Movie", fetched?.title)
        assertEquals("https://example.com/new.jpg", fetched?.posterUrl)
        assertEquals(false, fetched?.showFirstOnHome)
    }

    @Test
    fun testFirebaseStorageUrlBypassesWebScraperAndRecognizedAsPermanentCloud() {
        val firebaseVideoUrl =
            "https://firebasestorage.googleapis.com/v0/b/gen-lang-client-0998109348.firebasestorage.app/o/xtream_media%2Fvideos%2Fuid123%2Fvideo_999.mp4?alt=media&token=abc-123"
        assertTrue(com.example.util.LocalMediaStorage.isFirebaseStorageUrl(firebaseVideoUrl))
        assertTrue(!com.example.util.MediaUrlResolver.isLikelyWebPageUrl(firebaseVideoUrl))
        assertEquals(
            "Firebase Cloud Permanent • 0 MB App Storage",
            com.example.util.LocalMediaStorage.formatLocalFileInfo(firebaseVideoUrl)
        )
    }

    @Test
    fun testEmailOnlyValidationHlsDetectionAndResetCodeExtraction() {
        assertTrue(com.example.data.repository.AuthRepository.isValidEmailFormat("viewer@example.com"))
        assertTrue(com.example.data.repository.AuthRepository.isValidEmailFormat("  User.Name+1@xtreamgo.app  "))
        assertTrue(!com.example.data.repository.AuthRepository.isValidEmailFormat("+977 9841234567"))
        assertTrue(!com.example.data.repository.AuthRepository.isValidEmailFormat("9841234567"))
        assertTrue(!com.example.data.repository.AuthRepository.isValidEmailFormat("not-an-email"))

        // HLS path detection handles path segments containing .mp4 before /playlist.m3u8
        assertTrue(com.example.util.MediaUrlResolver.isExplicitHlsUrl("https://cdn.example.com/vod/mp4:movie.mp4/playlist.m3u8?token=abc"))
        assertTrue(!com.example.util.MediaUrlResolver.isExplicitHlsUrl("https://cdn.example.com/vod/movie.mp4?hd=1"))

        val rawCode = "AEdD82_SampleActionCode99"
        assertEquals(
            rawCode,
            com.example.data.repository.AuthRepository.extractEmailResetCode("  $rawCode  ")
        )
        val firebaseLink = "https://gen-lang-client-0998109348.firebaseapp.com/__/auth/action?mode=resetPassword&oobCode=AEdD82_SampleActionCode99&apiKey=AIzaTest"
        assertEquals(
            rawCode,
            com.example.data.repository.AuthRepository.extractEmailResetCode(firebaseLink)
        )
    }

    @Test
    fun testMultiPartShortDramaPersistenceAndOrdering() = kotlinx.coroutines.runBlocking {
        val secretBillionaire = MediaItem(
            id = "drama_secret_billionaire_1",
            title = "Secret Billionaire Husband",
            type = MediaType.SHORT_DRAMA,
            posterUrl = "https://example.com/sbh_poster.jpg",
            backdropUrl = "https://example.com/sbh_backdrop.jpg",
            videoUrl = "https://example.com/sbh_part1.mp4",
            duration = "3 Parts",
            episodes = listOf(
                com.example.data.model.Episode(
                    id = "sbh_ep1",
                    episodeNumber = 1,
                    seasonNumber = 1,
                    title = "Secret Billionaire Husband: Part 1",
                    duration = "3m",
                    streamUrl = "https://example.com/sbh_part1.mp4",
                    thumbnail = "https://example.com/sbh_poster.jpg"
                ),
                com.example.data.model.Episode(
                    id = "sbh_ep2",
                    episodeNumber = 2,
                    seasonNumber = 1,
                    title = "Secret Billionaire Husband: Part 2",
                    duration = "4m",
                    streamUrl = "https://example.com/sbh_part2.mp4",
                    thumbnail = "https://example.com/sbh_poster.jpg"
                ),
                com.example.data.model.Episode(
                    id = "sbh_ep3",
                    episodeNumber = 3,
                    seasonNumber = 1,
                    title = "Secret Billionaire Husband: Part 3",
                    duration = "5m",
                    streamUrl = "https://example.com/sbh_part3.mp4",
                    thumbnail = "https://example.com/sbh_poster.jpg"
                )
            )
        )

        val roundTripped = com.example.data.local.AdminCatalogEntity.fromMediaItem(secretBillionaire).toMediaItem()
        assertEquals(3, roundTripped.episodes.size)
        assertEquals("Secret Billionaire Husband: Part 1", roundTripped.episodes[0].title)
        assertEquals("https://example.com/sbh_part2.mp4", roundTripped.episodes[1].streamUrl)
        assertEquals("5m", roundTripped.episodes[2].duration)

        repository.addOrUpdateMedia(secretBillionaire)
        val stored = repository.findItemById("drama_secret_billionaire_1")
        assertNotNull(stored)
        assertEquals(3, stored?.episodes?.size)
        assertEquals(listOf(1, 2, 3), stored?.episodes?.map { it.episodeNumber })
        assertEquals("https://example.com/sbh_part3.mp4", stored?.episodes?.get(2)?.streamUrl)
    }

    @Test
    fun testLiveChannelsSortedAlphabeticallyAndNumberedSequentially() {
        val mixedM3u = """
            #EXTM3U
            #EXTINF:-1 tvg-logo="https://cdn.example.com/news24.png" group-title="News",News 24 India
            https://live.example.in/news24/index.m3u8
            #EXTINF:-1 tvg-logo="https://cdn.example.com/aajtak.png" group-title="News",Aaj Tak HD
            https://live.example.in/aajtak/index.m3u8
            #EXTINF:-1 tvg-logo="https://cdn.example.com/ddsports.png" group-title="Sports",DD Sports HD
            https://live.example.in/ddsports/index.m3u8
            #EXTINF:-1 tvg-logo="https://cdn.example.com/kantipur.png" group-title="News",Kantipur TV HD
            https://live.example.np/kantipur/index.m3u8
        """.trimIndent()

        repository.loadM3uPlaylistsFromText(
            mapOf(com.example.util.IptvSource.INDIA_IN to mixedM3u),
            filterOfficialLogos = true
        )

        val channels = repository.getLiveChannels()
        assertEquals(4, channels.size)
        assertEquals(
            listOf("Aaj Tak HD", "DD Sports HD", "Kantipur TV HD", "News 24 India"),
            channels.map { it.title }
        )
        assertEquals(listOf("1", "2", "3", "4"), channels.map { it.channelNumber })

        // Runtime broken-logo reporting excludes failed channel and re-numbers 1..N cleanly
        val failedId = channels[1].id
        repository.markChannelLogoFailed(failedId)
        val remaining = repository.getLiveChannels()
        assertEquals(3, remaining.size)
        assertEquals(
            listOf("Aaj Tak HD", "Kantipur TV HD", "News 24 India"),
            remaining.map { it.title }
        )
        assertEquals(listOf("1", "2", "3"), remaining.map { it.channelNumber })
    }

    @Test
    fun testOfficialLogoFilteringAndAdminEmailVerification() {
        val genericWithUnsplashFallback = MediaItem(
            id = "ch_no_logo",
            title = "Random Local Channel",
            type = MediaType.LIVE_TV,
            isLive = true,
            posterUrl = "https://images.unsplash.com/photo-1598899134739-24c46f58b8c0?w=1200&auto=format&fit=crop&q=80"
        )
        val genericWithSvgLogo = MediaItem(
            id = "ch_svg_logo",
            title = "Random SVG Channel",
            type = MediaType.LIVE_TV,
            isLive = true,
            posterUrl = "https://example.com/logo.svg"
        )
        val blankLogoChannel = MediaItem(
            id = "ch_blank_logo",
            title = "No Logo Channel",
            type = MediaType.LIVE_TV,
            isLive = true,
            posterUrl = ""
        )
        val channelWithRealPngLogo = MediaItem(
            id = "ch_real_logo",
            title = "News 18 India",
            type = MediaType.LIVE_TV,
            isLive = true,
            posterUrl = "https://cdn.example.com/logos/news18.png"
        )

        assertTrue(!com.example.util.IptvM3uParser.hasOfficialLogo(genericWithUnsplashFallback))
        assertTrue(!com.example.util.IptvM3uParser.hasOfficialLogo(genericWithSvgLogo))
        assertTrue(!com.example.util.IptvM3uParser.hasOfficialLogo(blankLogoChannel))
        assertTrue(com.example.util.IptvM3uParser.hasOfficialLogo(channelWithRealPngLogo))

        // Auto-sync filters out missing/Unsplash/SVG logo channels automatically
        val syncM3u = """
            #EXTM3U
            #EXTINF:-1 tvg-logo="https://cdn.example.com/logos/news18.png" group-title="News",News 18 India
            https://live.example.in/news18/index.m3u8
            #EXTINF:-1 tvg-logo="https://cdn.example.com/logos/broken.svg" group-title="Movies",SVG Channel
            https://live.example.in/svg/index.m3u8
            #EXTINF:-1 group-title="Entertainment",Missing Logo Channel
            https://live.example.in/nologo/index.m3u8
        """.trimIndent()
        repository.loadM3uPlaylistsFromText(
            mapOf(com.example.util.IptvSource.INDIA_IN to syncM3u),
            filterOfficialLogos = true
        )
        assertEquals(listOf("News 18 India"), repository.getLiveChannels().map { it.title })

        // Both admin credentials are recognized cleanly
        assertTrue(com.example.ui.MainViewModel.isAdminEmail("admin.xtreamgo@secure.com"))
        assertTrue(com.example.ui.MainViewModel.isAdminEmail("kingkanxa001@gmail.com"))
        assertTrue(com.example.ui.MainViewModel.isAdminEmail("  KINGKANXA001@GMAIL.COM "))
        assertTrue(!com.example.ui.MainViewModel.isAdminEmail("viewer@example.com"))
    }

    @Test
    fun testGoogleCloudStorageUrlNormalizationAndZeroMobileLoad() {
        val gsUri = "gs://xtreamgo-bucket/movies/full feature film.mp4"
        val normalizedGs = com.example.util.MediaUrlResolver.normalizeUriOrPath(gsUri)
        assertEquals(
            "https://storage.googleapis.com/xtreamgo-bucket/movies/full%20feature%20film.mp4",
            normalizedGs
        )

        val consoleUrl = "https://storage.cloud.google.com/xtreamgo-bucket/dramas/part1.mp4?authuser=0"
        val normalizedConsole = com.example.util.MediaUrlResolver.normalizeUriOrPath(consoleUrl)
        assertEquals(
            "https://storage.googleapis.com/xtreamgo-bucket/dramas/part1.mp4",
            normalizedConsole
        )

        assertTrue(com.example.util.MediaUrlResolver.isGoogleCloudStorageUrl(gsUri))
        assertTrue(com.example.util.MediaUrlResolver.isGoogleCloudStorageUrl(normalizedGs))
        assertTrue(com.example.util.LocalMediaStorage.isGoogleCloudStorageUrl(normalizedGs))
        assertTrue(!com.example.util.MediaUrlResolver.isLikelyWebPageUrl(normalizedGs))
        assertEquals(
            "Google Cloud Storage • 0 MB App Storage",
            com.example.util.LocalMediaStorage.formatLocalFileInfo(normalizedGs)
        )
        assertEquals(
            "xtreamgo-bucket",
            com.example.util.LocalMediaStorage.sanitizeGcsBucketName("  gs://xtreamgo-bucket/movies/ ")
        )
    }

    @Test
    fun testTmdbJsonParsingAndCastMembersPersistence() = kotlinx.coroutines.runBlocking {
        val multiSearchJson = """
            {
              "results": [
                {
                  "id": 999,
                  "media_type": "person",
                  "name": "Ignored Person"
                },
                {
                  "id": 27205,
                  "media_type": "movie",
                  "title": "Inception",
                  "release_date": "2010-07-15",
                  "poster_path": "/edv5CZvWj09upOsy2Y6IwDhK8bt.jpg",
                  "backdrop_path": "/s3TBrRGB1iav7gFOCNx3H31MoES.jpg",
                  "overview": "A thief who steals corporate secrets.",
                  "vote_average": 8.367
                }
              ]
            }
        """.trimIndent()

        val match = com.example.data.remote.TmdbCastRepository.parseSearchMatchJson(
            rawJson = multiSearchJson,
            defaultKind = "movie"
        )
        assertNotNull(match)
        assertEquals(27205, match?.tmdbId)
        assertEquals("movie", match?.resolvedMediaKind)
        assertEquals("Inception", match?.matchedTitle)
        assertEquals("2010", match?.releaseYear)
        assertEquals("https://image.tmdb.org/t/p/w780/edv5CZvWj09upOsy2Y6IwDhK8bt.jpg", match?.posterUrl)
        assertEquals(8.4, match?.rating ?: 0.0, 0.01)

        val creditsJson = """
            {
              "cast": [
                {
                  "name": "Tom Hardy",
                  "character": "Eames",
                  "profile_path": "/d81K0RH8UX7tZj49tZaQhZ9ewH.jpg",
                  "order": 3
                },
                {
                  "name": "Leonardo DiCaprio",
                  "character": "Dom Cobb",
                  "profile_path": "/wo2hJpn04vbtmh0B9utCFdsQhxM.jpg",
                  "order": 0
                },
                {
                  "name": "Joseph Gordon-Levitt",
                  "character": "Arthur (uncredited)",
                  "profile_path": null,
                  "order": 1
                }
              ]
            }
        """.trimIndent()

        val parsedCast = com.example.data.remote.TmdbCastRepository.parseCreditsJson(creditsJson)
        assertEquals(3, parsedCast.size)
        assertEquals("Leonardo DiCaprio", parsedCast[0].name)
        assertEquals("Dom Cobb", parsedCast[0].role)
        assertEquals("https://image.tmdb.org/t/p/w185/wo2hJpn04vbtmh0B9utCFdsQhxM.jpg", parsedCast[0].imageUrl)
        assertEquals("Arthur", parsedCast[1].role)
        assertEquals("", parsedCast[1].imageUrl)
        assertEquals("Tom Hardy", parsedCast[2].name)
        assertEquals("Eames", parsedCast[2].role)

        val itemWithCast = MediaItem(
            id = "admin_tmdb_movie_1",
            title = "Inception",
            type = MediaType.MOVIE,
            videoUrl = "https://storage.googleapis.com/xtreamgo-bucket/inception.mp4",
            cast = listOf("Leonardo DiCaprio", "Joseph Gordon-Levitt"),
            castMembers = parsedCast
        )
        val roundTripped = com.example.data.local.AdminCatalogEntity.fromMediaItem(itemWithCast).toMediaItem()
        assertEquals(3, roundTripped.castMembers.size)
        assertEquals("Leonardo DiCaprio", roundTripped.castMembers[0].name)
        assertEquals("Dom Cobb", roundTripped.castMembers[0].role)
        assertTrue(roundTripped.cast.contains("Tom Hardy"))

        repository.addOrUpdateMedia(itemWithCast)
        val saved = repository.findItemById("admin_tmdb_movie_1")
        assertNotNull(saved)
        assertEquals(3, saved?.castMembers?.size)
        assertEquals("Dom Cobb", saved?.castMembers?.first()?.role)
    }

    @Test
    fun testTmdbTrendingSearchDetailAndRelatedVideosJsonParsing() {
        val listJson = """
            {
              "results": [
                {
                  "id": 157336,
                  "title": "Interstellar",
                  "release_date": "2014-11-05",
                  "poster_path": "/gEU2QniE6E77NI6lCU6MxlNBvIx.jpg",
                  "backdrop_path": "/xJHokMbljvjADYdit5fK5VQsXEG.jpg",
                  "overview": "A team of explorers travel through a wormhole in space.",
                  "vote_average": 8.43,
                  "genre_ids": [12, 18, 878],
                  "original_language": "en"
                }
              ]
            }
        """.trimIndent()

        val listMovies = com.example.data.remote.TmdbCastRepository.parseMovieListJson(listJson)
        assertEquals(1, listMovies.size)
        val movie = listMovies.first()
        assertEquals(157336, movie.tmdbId)
        assertEquals("Interstellar", movie.title)
        assertEquals("2014-11-05", movie.releaseDate)
        assertEquals(listOf("Adventure", "Drama", "Sci-Fi"), movie.genres)
        assertEquals(8.4, movie.rating, 0.01)

        val detailJson = """
            {
              "id": 157336,
              "title": "Interstellar",
              "overview": "The adventures of a group of explorers who make use of a newly discovered wormhole.",
              "release_date": "2014-11-05",
              "runtime": 169,
              "vote_average": 8.43,
              "genres": [
                {"id": 12, "name": "Adventure"},
                {"id": 18, "name": "Drama"},
                {"id": 878, "name": "Sci-Fi"}
              ],
              "poster_path": "/gEU2QniE6E77NI6lCU6MxlNBvIx.jpg",
              "backdrop_path": "/xJHokMbljvjADYdit5fK5VQsXEG.jpg",
              "homepage": "https://www.interstellarmovie.net/",
              "original_language": "en"
            }
        """.trimIndent()

        val detailPayload = com.example.data.remote.TmdbCastRepository.parseMovieDetailsJson(detailJson)
        assertNotNull(detailPayload)
        assertEquals("2h 49m", detailPayload?.runtimeFormatted)
        assertEquals("2014-11-05", detailPayload?.releaseDate)
        assertEquals(listOf("Adventure", "Drama", "Sci-Fi"), detailPayload?.genres)
        assertEquals("https://www.interstellarmovie.net/", detailPayload?.homepageUrl)
        assertEquals("45m", com.example.data.remote.TmdbCastRepository.formatRuntimeMinutes(45))

        val videosJson = """
            {
              "results": [
                {
                  "id": "vid_clip_1",
                  "key": "abc123clip",
                  "name": "Docking Scene Clip",
                  "site": "YouTube",
                  "type": "Clip",
                  "official": true
                },
                {
                  "id": "vid_trailer_1",
                  "key": "zSWdZVtXT7E",
                  "name": "Interstellar Official Trailer",
                  "site": "YouTube",
                  "type": "Trailer",
                  "official": true
                }
              ]
            }
        """.trimIndent()

        val videos = com.example.data.remote.TmdbCastRepository.parseVideosJson(videosJson)
        assertEquals(2, videos.size)
        assertEquals("Trailer", videos[0].type)
        assertEquals("https://www.youtube.com/watch?v=zSWdZVtXT7E", videos[0].watchUrl)
        assertEquals("https://img.youtube.com/vi/zSWdZVtXT7E/hqdefault.jpg", videos[0].thumbnailUrl)
        assertEquals("Clip", videos[1].type)
    }

    @Test
    fun testTmdbImageUrlSizesGenreListAndTvSeasonParsing() {
        assertEquals(
            "https://image.tmdb.org/t/p/w185/abc.jpg",
            com.example.data.remote.TmdbCastRepository.buildImageUrl("/abc.jpg", "w185")
        )
        assertEquals(
            "https://image.tmdb.org/t/p/w342/abc.jpg",
            com.example.data.remote.TmdbCastRepository.buildImageUrl("abc.jpg", "w342")
        )
        assertEquals(
            "https://image.tmdb.org/t/p/w500/abc.jpg",
            com.example.data.remote.TmdbCastRepository.buildImageUrl("/abc.jpg", "w500")
        )
        assertEquals(
            "https://image.tmdb.org/t/p/w780/abc.jpg",
            com.example.data.remote.TmdbCastRepository.buildImageUrl("/abc.jpg", "w780")
        )
        assertEquals(
            "https://image.tmdb.org/t/p/w1280/abc.jpg",
            com.example.data.remote.TmdbCastRepository.buildImageUrl("/abc.jpg", "w1280")
        )
        assertEquals(
            "https://image.tmdb.org/t/p/original/abc.jpg",
            com.example.data.remote.TmdbCastRepository.buildImageUrl("/abc.jpg", "original")
        )
        assertEquals("", com.example.data.remote.TmdbCastRepository.buildImageUrl(null, "w780"))

        val genreJson = """
            {
              "genres": [
                {"id": 28, "name": "Action"},
                {"id": 16, "name": "Animation"},
                {"id": 18, "name": "Drama"}
              ]
            }
        """.trimIndent()
        val genreMap = com.example.data.remote.TmdbCastRepository.parseGenreListJson(genreJson)
        assertEquals("Action", genreMap[28])
        assertEquals("Drama", genreMap[18])
        assertTrue(!genreMap.containsKey(16))

        val seasonJson = """
            {
              "episodes": [
                {
                  "episode_number": 1,
                  "name": "Pilot Episode",
                  "runtime": 52,
                  "air_date": "2025-02-01",
                  "still_path": "/still1.jpg"
                }
              ]
            }
        """.trimIndent()
        val episodes = com.example.data.remote.TmdbCastRepository.parseTvSeasonEpisodesJson(
            rawJson = seasonJson,
            tvId = 404,
            seasonNumber = 1
        )
        assertEquals(1, episodes.size)
        assertEquals("Pilot Episode", episodes.first().title)
        assertEquals("52m • 2025-02-01", episodes.first().duration)
        assertEquals("https://image.tmdb.org/t/p/w780/still1.jpg", episodes.first().thumbnail)
    }

    @Test
    fun testCleanTextlessPosterExtractionAndFocalPointDefaults() {
        val movieDetailsWithImagesJson = """
            {
              "id": 27205,
              "title": "Inception",
              "overview": "A skilled thief infiltrates dreams.",
              "release_date": "2010-07-15",
              "runtime": 148,
              "vote_average": 8.4,
              "poster_path": "/en_text_poster.jpg",
              "backdrop_path": "/inception_bg.jpg",
              "images": {
                "posters": [
                  {"iso_639_1": "en", "file_path": "/en_text_poster.jpg", "vote_average": 5.5},
                  {"iso_639_1": null, "file_path": "/textless_hero_poster.jpg", "vote_average": 5.9}
                ]
              }
            }
        """.trimIndent()

        val payload = com.example.data.remote.TmdbCastRepository.parseMovieDetailsJson(movieDetailsWithImagesJson)
        assertNotNull(payload)
        assertEquals("https://image.tmdb.org/t/p/w780/en_text_poster.jpg", payload?.posterUrl)
        assertEquals("https://image.tmdb.org/t/p/w780/textless_hero_poster.jpg", payload?.cleanPosterUrl)

        val defaultFocal = com.example.util.PosterFocalPoint()
        assertEquals(0.50f, defaultFocal.focalX, 0.001f)
        assertEquals(0.18f, defaultFocal.focalY, 0.001f)
    }

    @Test
    fun testBollywoodAndHindiDubbedExcludeAnime() = kotlinx.coroutines.runBlocking {
        val tmdbRepo = com.example.data.remote.TmdbCastRepository()
        val animeItem = MediaItem(
            id = "tmdb_movie_anime_test",
            tmdbId = 99901,
            title = "Anime Film",
            type = MediaType.MOVIE,
            language = "Japanese",
            country = "JP",
            genres = listOf("Animation", "Anime")
        )
        val bollywoodItem = MediaItem(
            id = "tmdb_movie_bolly_test",
            tmdbId = 99902,
            title = "Jawan",
            type = MediaType.MOVIE,
            language = "Hindi",
            country = "IN",
            genres = listOf("Action", "Thriller")
        )
        val dubbedItem = MediaItem(
            id = "tmdb_movie_dub_test",
            tmdbId = 99903,
            title = "Kalki 2898 AD",
            type = MediaType.MOVIE,
            language = "Telugu",
            country = "IN",
            genres = listOf("Sci-Fi", "Action")
        )

        tmdbRepo.testBollywoodOverride = { Result.success(listOf(bollywoodItem, animeItem)) }
        tmdbRepo.testHindiDubbedOverride = { Result.success(listOf(dubbedItem, animeItem)) }

        val bolly = tmdbRepo.fetchBollywoodMovies(page = 1).getOrThrow()
        val dubbed = tmdbRepo.fetchHindiDubbedMovies(page = 1).getOrThrow()

        assertEquals(listOf("Jawan"), bolly.map { it.title })
        assertEquals(listOf("Kalki 2898 AD"), dubbed.map { it.title })
    }

    @Test
    fun testTmdbCrewDirectorAndProducersParsing() {
        val creditsJson = """
            {
              "cast": [
                {"name": "Leonardo DiCaprio", "character": "Dom Cobb", "order": 0}
              ],
              "crew": [
                {"name": "Christopher Nolan", "job": "Director"},
                {"name": "Emma Thomas", "job": "Producer"},
                {"name": "Christopher Nolan", "job": "Producer"},
                {"name": "Chris Brigham", "job": "Executive Producer"}
              ]
            }
        """.trimIndent()
        val crew = com.example.data.remote.TmdbCastRepository.parseCrewCreditsJson(creditsJson)
        assertEquals(listOf("Christopher Nolan"), crew.directors)
        assertEquals(listOf("Emma Thomas", "Christopher Nolan", "Chris Brigham"), crew.producers)

        val tvJson = """
            {
              "id": 94605,
              "name": "The Last of Us",
              "overview": "Post-apocalyptic drama.",
              "first_air_date": "2023-01-15",
              "original_language": "en",
              "created_by": [
                {"name": "Craig Mazin"},
                {"name": "Neil Druckmann"}
              ],
              "production_companies": [
                {"name": "HBO"},
                {"name": "Sony Pictures Television"}
              ]
            }
        """.trimIndent()
        val tvPayload = com.example.data.remote.TmdbCastRepository.parseTvDetailsJson(tvJson)
        assertNotNull(tvPayload)
        assertEquals(listOf("Craig Mazin", "Neil Druckmann"), tvPayload?.directors)
        assertEquals(listOf("HBO", "Sony Pictures Television"), tvPayload?.producers)
        assertEquals("English", tvPayload?.language)
    }

    @Test
    fun testZeroLocalStorageCacheLimitAndSourceRoutingHelpers() {
        assertEquals(150L * 1024L * 1024L, com.example.ui.player.ExoPlayerCacheProvider.MAX_STREAM_CACHE_BYTES)

        assertEquals(
            com.example.data.model.VideoSourceType.DIRECT_URL,
            com.example.data.model.VideoSourceType.fromName("DIRECT_URL")
        )
        assertEquals(
            com.example.data.model.VideoSourceType.WEB_EMBED,
            com.example.data.model.VideoSourceType.fromName("web_embed")
        )
        assertEquals(
            com.example.data.model.VideoSourceType.EXTERNAL_APP,
            com.example.data.model.VideoSourceType.fromName("EXTERNAL_APP")
        )
        assertEquals(
            com.example.data.model.VideoSourceType.DIRECT_URL,
            com.example.data.model.VideoSourceType.fromName("unknown")
        )

        assertTrue(com.example.util.PlaybackRouter.isAdOrTrackerHost("https://googleads.g.doubleclick.net/pagead/ads"))
        assertTrue(com.example.util.PlaybackRouter.isAdOrTrackerHost("https://cdn.popads.net/pop.js"))
        assertTrue(!com.example.util.PlaybackRouter.isAdOrTrackerHost("https://cdn.example.com/movies/master.m3u8"))

        assertTrue(com.example.util.PlaybackRouter.isExtractableStreamUrl("https://cdn.example.com/hls/master.m3u8?token=1"))
        assertTrue(com.example.util.PlaybackRouter.isExtractableStreamUrl("https://cdn.example.com/video/feature.mp4"))
        assertTrue(com.example.util.PlaybackRouter.isExtractableStreamUrl("https://cdn.example.com/stream?format=m3u8"))
        assertTrue(!com.example.util.PlaybackRouter.isExtractableStreamUrl("https://googleads.g.doubleclick.net/video.mp4"))
        assertTrue(!com.example.util.PlaybackRouter.isExtractableStreamUrl("https://cdn.example.com/vast.xml"))

        val extWithDirectFallback = MediaItem(
            id = "ext_1",
            title = "External Movie",
            type = MediaType.MOVIE,
            videoUrl = "customapp://watch/123",
            sourceType = com.example.data.model.VideoSourceType.EXTERNAL_APP,
            externalPackageName = "com.example.otherott",
            fallbackUrl = "https://cdn.example.com/fallback.m3u8"
        )
        val directFallback = com.example.util.PlaybackRouter.buildFallbackMediaItem(extWithDirectFallback)
        assertNotNull(directFallback)
        assertEquals(com.example.data.model.VideoSourceType.DIRECT_URL, directFallback?.sourceType)
        assertEquals("https://cdn.example.com/fallback.m3u8", directFallback?.videoUrl)

        val extWithWebFallback = extWithDirectFallback.copy(fallbackUrl = "https://cinema.example.com/watch/123")
        val webFallback = com.example.util.PlaybackRouter.buildFallbackMediaItem(extWithWebFallback)
        assertNotNull(webFallback)
        assertEquals(com.example.data.model.VideoSourceType.WEB_EMBED, webFallback?.sourceType)

        val fullItem = MediaItem(
            id = "admin_multi_source_1",
            title = "Multi Source Film",
            type = MediaType.MOVIE,
            year = "2024",
            releaseDate = "2024-03-01",
            duration = "2h 46m",
            director = "Denis Villeneuve",
            producers = listOf("Mary Parent", "Cale Boyter"),
            language = "English",
            videoUrl = "myott://play/55",
            sourceType = com.example.data.model.VideoSourceType.EXTERNAL_APP,
            externalPackageName = "com.myott.player",
            fallbackUrl = "https://cdn.example.com/film.mp4"
        )
        val roundTripped = com.example.data.local.AdminCatalogEntity.fromMediaItem(fullItem).toMediaItem()
        assertEquals("2024-03-01", roundTripped.releaseDate)
        assertEquals("2h 46m", roundTripped.duration)
        assertEquals("Denis Villeneuve", roundTripped.director)
        assertEquals(listOf("Mary Parent", "Cale Boyter"), roundTripped.producers)
        assertEquals("English", roundTripped.language)
        assertEquals(com.example.data.model.VideoSourceType.EXTERNAL_APP, roundTripped.sourceType)
        assertEquals("com.myott.player", roundTripped.externalPackageName)
        assertEquals("https://cdn.example.com/film.mp4", roundTripped.fallbackUrl)
    }

    @Test
    fun testPlayerGestureHelperAndLiveStreamSyncEvaluator() {
        // Side classification: left half = brightness, right half = volume
        assertEquals(
            com.example.ui.player.PlayerGestureSide.BRIGHTNESS,
            com.example.ui.player.PlayerGestureHelper.classifySide(120f, 1000f)
        )
        assertEquals(
            com.example.ui.player.PlayerGestureSide.VOLUME,
            com.example.ui.player.PlayerGestureHelper.classifySide(680f, 1000f)
        )

        // Vertical vs horizontal swipe conflict prevention
        assertTrue(
            com.example.ui.player.PlayerGestureHelper.isVerticalSwipeDominant(
                totalDx = 8f,
                totalDy = -48f,
                touchSlop = 12f
            )
        )
        assertTrue(
            !com.example.ui.player.PlayerGestureHelper.isVerticalSwipeDominant(
                totalDx = 40f,
                totalDy = -42f,
                touchSlop = 12f
            )
        )
        assertTrue(
            com.example.ui.player.PlayerGestureHelper.isHorizontalSwipeDominant(
                totalDx = 60f,
                totalDy = 14f,
                touchSlop = 12f
            )
        )

        // Smooth level adjustment & 0..1 clamping (0%..100%)
        val increased = com.example.ui.player.PlayerGestureHelper.adjustNormalizedLevel(
            currentLevel = 0.40f,
            deltaY = -130f,
            containerHeightPx = 1000f
        )
        assertEquals(0.60f, increased, 0.001f)
        assertEquals(60, com.example.ui.player.PlayerGestureHelper.toPercent(increased))
        assertEquals(
            1.0f,
            com.example.ui.player.PlayerGestureHelper.adjustNormalizedLevel(0.95f, -500f, 1000f),
            0.001f
        )
        assertEquals(
            0.0f,
            com.example.ui.player.PlayerGestureHelper.adjustNormalizedLevel(0.05f, 500f, 1000f),
            0.001f
        )

        // LiveStreamSyncEvaluator: normal at live edge (< 4s behind)
        val normalStatus = com.example.ui.player.LiveStreamSyncEvaluator.evaluate(
            isLiveMedia = true,
            isLiveWindow = true,
            liveOffsetMs = 2_500L,
            behindDefaultMs = 2_000L,
            isUserPaused = false,
            pausedDurationMs = 0L,
            isBuffering = false,
            bufferingDurationMs = 0L
        )
        assertTrue(!normalStatus.isBehindLive)
        assertTrue(!normalStatus.isStalled)
        assertTrue(!normalStatus.shouldAutoSyncToLive)
        assertEquals("Live", normalStatus.statusMessage)

        // Slightly behind live (>= 4s and < 5s) flags lag without showing Syncing Live... text
        val behindStatus = com.example.ui.player.LiveStreamSyncEvaluator.evaluate(
            isLiveMedia = true,
            isLiveWindow = true,
            liveOffsetMs = 4_500L,
            behindDefaultMs = 4_500L,
            isUserPaused = false,
            pausedDurationMs = 0L,
            isBuffering = false,
            bufferingDurationMs = 0L
        )
        assertTrue(behindStatus.isBehindLive)
        assertTrue(!behindStatus.shouldAutoSyncToLive)
        assertEquals("Live", behindStatus.statusMessage)

        // Severely behind live (>= 5s) triggers automatic sync to live edge without Syncing Live... text
        val severeBehind = com.example.ui.player.LiveStreamSyncEvaluator.evaluate(
            isLiveMedia = true,
            isLiveWindow = true,
            liveOffsetMs = 6_000L,
            behindDefaultMs = 6_000L,
            isUserPaused = false,
            pausedDurationMs = 0L,
            isBuffering = false,
            bufferingDurationMs = 0L
        )
        assertTrue(severeBehind.isBehindLive)
        assertTrue(severeBehind.shouldAutoSyncToLive)
        assertEquals("Live", severeBehind.statusMessage)

        // Paused live triggers behind-live indicator without auto-syncing while paused
        val pausedLive = com.example.ui.player.LiveStreamSyncEvaluator.evaluate(
            isLiveMedia = true,
            isLiveWindow = true,
            liveOffsetMs = 2_000L,
            behindDefaultMs = 2_000L,
            isUserPaused = true,
            pausedDurationMs = 2_500L,
            isBuffering = false,
            bufferingDurationMs = 0L
        )
        assertTrue(pausedLive.isBehindLive)
        assertTrue(!pausedLive.shouldAutoSyncToLive)

        // Buffering stall warning (>= 2s) and auto-sync (>= 2.5s) never show Syncing Live...
        val bufferWarn = com.example.ui.player.LiveStreamSyncEvaluator.evaluate(
            isLiveMedia = true,
            isLiveWindow = false,
            liveOffsetMs = androidx.media3.common.C.TIME_UNSET,
            behindDefaultMs = 0L,
            isUserPaused = false,
            pausedDurationMs = 0L,
            isBuffering = true,
            bufferingDurationMs = 2_100L
        )
        assertTrue(bufferWarn.isBehindLive)
        assertTrue(bufferWarn.isStalled)
        assertTrue(!bufferWarn.shouldAutoSyncToLive)
        assertEquals("Live", bufferWarn.statusMessage)

        val bufferAutoSync = com.example.ui.player.LiveStreamSyncEvaluator.evaluate(
            isLiveMedia = true,
            isLiveWindow = false,
            liveOffsetMs = androidx.media3.common.C.TIME_UNSET,
            behindDefaultMs = 0L,
            isUserPaused = false,
            pausedDurationMs = 0L,
            isBuffering = true,
            bufferingDurationMs = 2_600L
        )
        assertTrue(bufferAutoSync.isBehindLive)
        assertTrue(bufferAutoSync.isStalled)
        assertTrue(bufferAutoSync.shouldAutoSyncToLive)
        assertEquals("Live", bufferAutoSync.statusMessage)
    }

    @Test
    fun testLiveTvPlaybackCandidatesDoNotInjectRepeatingDemoFallbacks() {
        val liveOnlyPrimary = com.example.ui.player.buildPlaybackCandidates(
            primaryUrl = "https://cdn.example.com/aajtak/live.m3u8",
            isLive = true
        )
        assertEquals(listOf("https://cdn.example.com/aajtak/live.m3u8"), liveOnlyPrimary)

        val liveWithCustomFallback = com.example.ui.player.buildPlaybackCandidates(
            primaryUrl = "https://cdn.example.com/aajtak/live.m3u8",
            isLive = true,
            fallbackUrl = "https://backup.example.com/aajtak/index.m3u8"
        )
        assertEquals(
            listOf(
                "https://cdn.example.com/aajtak/live.m3u8",
                "https://backup.example.com/aajtak/index.m3u8"
            ),
            liveWithCustomFallback
        )

        val vodCandidates = com.example.ui.player.buildPlaybackCandidates(
            primaryUrl = "https://cdn.example.com/movie.mp4",
            isLive = false
        )
        assertTrue(vodCandidates.size > 1)
        assertEquals("https://cdn.example.com/movie.mp4", vodCandidates.first())
    }

    @Test
    fun testMediaRepositoryRemoteChannelStatusAndSyncTimestamp() {
        val repo = MediaRepository(appContext = null)
        val channelOnline = MediaItem(
            id = "cloud_ch_news24",
            title = "News 24 Cloud",
            type = MediaType.LIVE_TV,
            isLive = true,
            videoUrl = "https://cdn.example.com/news24/live.m3u8",
            posterUrl = "https://cdn.example.com/news24.png"
        )
        repo.applyRemoteCatalog(
            items = listOf(com.example.data.repository.CatalogSyncItem(item = channelOnline, isDeleted = false)),
            isChannelCollection = true
        )
        assertTrue(repo.remoteChannelIds.value.contains("cloud_ch_news24"))
        assertTrue(repo.lastBackendChannelSyncMs.value > 0L)
        assertEquals(true, repo.liveChannelsFlow.value.first { it.id == "cloud_ch_news24" }.isLive)

        val channelOffline = channelOnline.copy(isLive = false)
        repo.applyRemoteCatalog(
            items = listOf(com.example.data.repository.CatalogSyncItem(item = channelOffline, isDeleted = false)),
            isChannelCollection = true
        )
        assertEquals(false, repo.liveChannelsFlow.value.first { it.id == "cloud_ch_news24" }.isLive)
    }

    @Test
    fun testDefaultAnnouncementInactiveOnFreshInstall() {
        val repo = MediaRepository(appContext = null)
        assertEquals(false, repo.announcement.value.active)
        assertEquals("", repo.announcement.value.title)
        assertEquals("", repo.announcement.value.message)
    }

    @Test
    fun testNotificationsLifecycleAndReadCountTracking() {
        val repo = MediaRepository(appContext = null)
        assertTrue(repo.notificationsFlow.value.isEmpty())
        assertEquals(0, repo.unreadNotificationCountFlow.value)

        val notif = com.example.data.model.AppNotification(
            id = "notif_test_1",
            subject = "Weekend 4K Releases",
            salutation = "Dear XtreamGO Viewer,",
            mainBody = "New blockbusters are now live in HD & 4K.",
            endingLines = "Warm regards,\nXtreamGO Developer",
            timestampMs = 100_000L,
            active = true
        )
        repo.addOrUpdateNotification(notif)
        assertEquals(1, repo.notificationsFlow.value.size)
        assertEquals(1, repo.unreadNotificationCountFlow.value)
        assertEquals("Weekend 4K Releases", repo.notificationsFlow.value.first().subject)

        repo.markNotificationRead("notif_test_1")
        assertEquals(0, repo.unreadNotificationCountFlow.value)

        val notif2 = notif.copy(id = "notif_test_2", subject = "Maintenance Done", timestampMs = 200_000L)
        repo.addOrUpdateNotification(notif2)
        assertEquals(1, repo.unreadNotificationCountFlow.value)
        repo.markAllNotificationsRead()
        assertEquals(0, repo.unreadNotificationCountFlow.value)

        repo.deleteNotificationById("notif_test_1")
        assertEquals(1, repo.notificationsFlow.value.size)
        assertTrue(repo.notificationsFlow.value.none { it.id == "notif_test_1" })
    }

    @Test
    fun testAdFreeWebGrabberHostBlockingAndStreamFiltering() {
        assertTrue(com.example.util.PlaybackRouter.isAdOrTrackerHost("https://googleads.g.doubleclick.net/pagead/ads"))
        assertTrue(com.example.util.PlaybackRouter.isAdOrTrackerHost("https://cdn.popads.net/pop.js"))
        assertTrue(com.example.util.PlaybackRouter.isAdOrTrackerHost("https://ads.example.com/vast/preroll.xml"))
        assertTrue(!com.example.util.PlaybackRouter.isAdOrTrackerHost("https://cdn.example.com/movies/feature/master.m3u8"))
        assertTrue(!com.example.util.PlaybackRouter.isAdOrTrackerHost("https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4"))
    }

    @Test
    fun testArchiveOrgPrioritizesFastStartDerivativeMp4() {
        val archiveMeta = """
            {
              "files": [
                {"name": "movie_raw_original.mp4", "source": "original", "format": "MPEG4", "size": "3800000000"},
                {"name": "movie_stream.ia.mp4", "source": "derivative", "format": "h.264 IA", "size": "720000000"},
                {"name": "movie_512kb.mp4", "source": "derivative", "format": "512Kb MPEG4", "size": "280000000"},
                {"name": "poster.jpg", "source": "original"}
              ]
            }
        """.trimIndent()
        val (streams, thumb) = com.example.util.MediaUrlResolver.parseArchiveOrgMetadataJson(
            archiveMeta,
            "fast_archive_film"
        )
        assertEquals(
            "https://archive.org/download/fast_archive_film/movie_stream.ia.mp4",
            streams.first()
        )
        assertEquals(
            "https://archive.org/download/fast_archive_film/poster.jpg",
            thumb
        )
        assertTrue(streams.size >= 3)
    }

    @Test
    fun testContentRangeStartParsing() {
        assertEquals(
            1048576L,
            com.example.ui.player.OkHttpStreamDataSource.Factory.parseContentRangeStart("bytes 1048576-2097151/5000000")
        )
        assertEquals(
            0L,
            com.example.ui.player.OkHttpStreamDataSource.Factory.parseContentRangeStart("bytes 0-999/*")
        )
        assertEquals(
            null,
            com.example.ui.player.OkHttpStreamDataSource.Factory.parseContentRangeStart("bytes */5000000")
        )
        assertEquals(
            null,
            com.example.ui.player.OkHttpStreamDataSource.Factory.parseContentRangeStart(null)
        )
    }

    @Test
    fun testHlsLocalVodPlaylistBuilderPreservesDurationsAndDiscontinuities() {
        val m3u8 = com.example.data.download.HlsLocalPlaylistBuilder.buildVodPlaylist(
            targetDurationSec = 4,
            initFileName = "init.mp4",
            segments = listOf(
                com.example.data.download.HlsLocalPlaylistBuilder.LocalSegment("seg_00000.m4s", 4.0),
                com.example.data.download.HlsLocalPlaylistBuilder.LocalSegment("seg_00001.m4s", 5.2, discontinuityBefore = true),
                com.example.data.download.HlsLocalPlaylistBuilder.LocalSegment("seg_00002.m4s", 3.5)
            )
        )
        assertTrue(m3u8.contains("#EXT-X-PLAYLIST-TYPE:VOD"))
        assertTrue(m3u8.contains("#EXT-X-TARGETDURATION:6"))
        assertTrue(m3u8.contains("""#EXT-X-MAP:URI="init.mp4""""))
        assertTrue(m3u8.contains("#EXTINF:4.000,\nseg_00000.m4s"))
        assertTrue(m3u8.contains("#EXT-X-DISCONTINUITY\n#EXTINF:5.200,\nseg_00001.m4s"))
        assertTrue(m3u8.contains("#EXT-X-ENDLIST"))
        assertTrue(!m3u8.contains("#EXT-X-KEY"))
    }

    @Test
    fun testMp4AtomInspectorDetectsFastStartNonFastStartAndTruncatedFiles() {
        fun box(type: String, payloadSize: Int = 8): ByteArray {
            val total = 8 + payloadSize
            val out = ByteArray(total)
            out[0] = ((total ushr 24) and 0xFF).toByte()
            out[1] = ((total ushr 16) and 0xFF).toByte()
            out[2] = ((total ushr 8) and 0xFF).toByte()
            out[3] = (total and 0xFF).toByte()
            val t = type.toByteArray(Charsets.US_ASCII)
            System.arraycopy(t, 0, out, 4, 4)
            return out
        }

        val dir = java.nio.file.Files.createTempDirectory("mp4_atom_test").toFile()
        try {
            val fastStart = java.io.File(dir, "fast.mp4").apply {
                writeBytes(box("ftyp") + box("moov") + box("mdat", 32))
            }
            val fastRes = com.example.data.download.Mp4AtomInspector.inspect(fastStart)
            assertTrue(fastRes.isMp4Container && fastRes.hasMoov && fastRes.hasMdat && fastRes.isFastStart)

            val slowStart = java.io.File(dir, "slow.mp4").apply {
                writeBytes(box("ftyp") + box("mdat", 32) + box("moov"))
            }
            val slowRes = com.example.data.download.Mp4AtomInspector.inspect(slowStart)
            assertTrue(slowRes.isMp4Container && slowRes.hasMoov && slowRes.hasMdat)
            assertTrue(!slowRes.isFastStart)

            val truncated = java.io.File(dir, "truncated.mp4").apply {
                writeBytes(box("ftyp") + box("mdat", 32))
            }
            val truncRes = com.example.data.download.Mp4AtomInspector.inspect(truncated)
            assertTrue(truncRes.isMp4Container && !truncRes.hasMoov)

            val tsFile = java.io.File(dir, "sample.ts").apply {
                writeBytes(ByteArray(64) { if (it == 0) 0x47 else 0x00 })
            }
            val tsRes = com.example.data.download.Mp4AtomInspector.inspect(tsFile)
            assertTrue(!tsRes.isMp4Container)
        } finally {
            dir.deleteRecursively()
        }
    }
}
