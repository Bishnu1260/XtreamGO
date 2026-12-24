package com.example.util

import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import java.io.BufferedReader
import java.io.StringReader
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class IptvSource(
    val url: String,
    val cacheFileName: String,
    val shortLabel: String,
    val defaultCountry: String,
    val defaultLanguage: String
) {
    INDIA_IN(
        url = "https://iptv-org.github.io/iptv/countries/in.m3u",
        cacheFileName = "iptv_in.m3u",
        shortLabel = "countries/in.m3u",
        defaultCountry = "IN",
        defaultLanguage = "Hindi / Regional"
    ),
    NEPAL_NP(
        url = "https://iptv-org.github.io/iptv/countries/np.m3u",
        cacheFileName = "iptv_np.m3u",
        shortLabel = "countries/np.m3u",
        defaultCountry = "NP",
        defaultLanguage = "Nepali"
    ),
    HINDI_LANG(
        url = "https://iptv-org.github.io/iptv/languages/hin.m3u",
        cacheFileName = "iptv_hin.m3u",
        shortLabel = "languages/hin.m3u",
        defaultCountry = "",
        defaultLanguage = "Hindi"
    ),
    NEPALI_LANG(
        url = "https://iptv-org.github.io/iptv/languages/nep.m3u",
        cacheFileName = "iptv_nep.m3u",
        shortLabel = "languages/nep.m3u",
        defaultCountry = "",
        defaultLanguage = "Nepali"
    ),
    WORLD_SPORTS(
        url = "https://iptv-org.github.io/iptv/categories/sports.m3u",
        cacheFileName = "iptv_sports.m3u",
        shortLabel = "categories/sports.m3u",
        defaultCountry = "WORLD",
        defaultLanguage = "Global Sports"
    ),
    TELUGU_LANG(
        url = "https://iptv-org.github.io/iptv/languages/tel.m3u",
        cacheFileName = "iptv_tel.m3u",
        shortLabel = "languages/tel.m3u",
        defaultCountry = "IN",
        defaultLanguage = "Telugu"
    ),
    TAMIL_LANG(
        url = "https://iptv-org.github.io/iptv/languages/tam.m3u",
        cacheFileName = "iptv_tam.m3u",
        shortLabel = "languages/tam.m3u",
        defaultCountry = "IN",
        defaultLanguage = "Tamil"
    ),
    MARATHI_LANG(
        url = "https://iptv-org.github.io/iptv/languages/mar.m3u",
        cacheFileName = "iptv_mar.m3u",
        shortLabel = "languages/mar.m3u",
        defaultCountry = "IN",
        defaultLanguage = "Marathi"
    ),
    BENGALI_LANG(
        url = "https://iptv-org.github.io/iptv/languages/ben.m3u",
        cacheFileName = "iptv_ben.m3u",
        shortLabel = "languages/ben.m3u",
        defaultCountry = "IN",
        defaultLanguage = "Bengali"
    ),
    KANNADA_LANG(
        url = "https://iptv-org.github.io/iptv/languages/kan.m3u",
        cacheFileName = "iptv_kan.m3u",
        shortLabel = "languages/kan.m3u",
        defaultCountry = "IN",
        defaultLanguage = "Kannada"
    ),
    MALAYALAM_LANG(
        url = "https://iptv-org.github.io/iptv/languages/mal.m3u",
        cacheFileName = "iptv_mal.m3u",
        shortLabel = "languages/mal.m3u",
        defaultCountry = "IN",
        defaultLanguage = "Malayalam"
    ),
    PUNJABI_LANG(
        url = "https://iptv-org.github.io/iptv/languages/pan.m3u",
        cacheFileName = "iptv_pan.m3u",
        shortLabel = "languages/pan.m3u",
        defaultCountry = "IN",
        defaultLanguage = "Punjabi"
    ),
    GUJARATI_LANG(
        url = "https://iptv-org.github.io/iptv/languages/guj.m3u",
        cacheFileName = "iptv_guj.m3u",
        shortLabel = "languages/guj.m3u",
        defaultCountry = "IN",
        defaultLanguage = "Gujarati"
    ),
    ODIA_LANG(
        url = "https://iptv-org.github.io/iptv/languages/ori.m3u",
        cacheFileName = "iptv_ori.m3u",
        shortLabel = "languages/ori.m3u",
        defaultCountry = "IN",
        defaultLanguage = "Odia"
    )
}

/**
 * Pure Kotlin parser and merger for IPTV-Org M3U playlists:
 * - India (countries/in.m3u)
 * - Nepal (countries/np.m3u)
 * - Hindi, Nepali & Regional Indian language channels (hin/nep/tel/tam/mar/ben/kan/mal/pan/guj/ori.m3u)
 * - All-World Sports channels (categories/sports.m3u)
 */
object IptvM3uParser {

    private val attrRegex = Regex("""([a-zA-Z0-9_-]+)="([^"]*)"""")
    private val qualityTagRegex = Regex("""\s*\((1080p|720p|576p|480p|360p|240p|4K|HD|SD)\)""", RegexOption.IGNORE_CASE)
    private val bracketFlagRegex = Regex("""\s*\[(Geo-blocked|Not 24/7|[^]]+)\]""", RegexOption.IGNORE_CASE)

    private const val FALLBACK_NP_BACKDROP =
        "https://images.unsplash.com/photo-1544735716-392fe2489ffa?w=1200&auto=format&fit=crop&q=80"
    private const val FALLBACK_IN_BACKDROP =
        "https://images.unsplash.com/photo-1598899134739-24c46f58b8c0?w=1200&auto=format&fit=crop&q=80"
    private const val FALLBACK_SPORTS_BACKDROP =
        "https://images.unsplash.com/photo-1574629810360-7efbbe195018?w=1200&auto=format&fit=crop&q=80"

    private data class ParsedRawEntry(
        val title: String,
        val cleanTitle: String,
        val tvgId: String,
        val tvgLogo: String,
        val groupTitle: String,
        val tvgCountry: String,
        val tvgLanguage: String,
        val qualityLabel: String,
        val flags: List<String>,
        val streamUrl: String,
        val userAgent: String,
        val referrer: String,
        val source: IptvSource
    )

    private data class NetworkRule(
        val keywords: List<String>,
        val ownerName: String
    )

    private val networkRules = listOf(
        // India Television Networks
        NetworkRule(listOf("dd ", "doordarshan", "sansad", "lok sabha", "rajya sabha", "gyandarshan"), "Prasar Bharati (Doordarshan / India)"),
        NetworkRule(listOf("aaj tak", "india today", "good news today", "lallantop", "tez"), "TV Today Network (India Today Group)"),
        NetworkRule(listOf("news18", "cnn-news18", "cnbc awaaz", "cnbc tv18", "colors", "sports18", "mtv india", "nick india", "vh1 india"), "Network18 / Viacom18 (JioStar)"),
        NetworkRule(listOf("star sports", "star plus", "star bharat", "star gold", "asianet", "vijay tv", "star maa", "star jalsha", "star pravah"), "Disney Star / JioStar India"),
        NetworkRule(listOf("sony ten", "sony sports", "sony max", "sony sab", "sony set", "sony yay", "sony pix", "sony wah", "sony pal", "sony tv"), "Sony Pictures Networks India (Culver Max)"),
        NetworkRule(listOf("zee ", "zee24", "wion", "&tv", "&pictures", "&flix", "&xplor", "zing"), "Zee Entertainment Enterprises / Zee Media"),
        NetworkRule(listOf("abp "), "ABP Network"),
        NetworkRule(listOf("ndtv"), "NDTV Group (AMG Media)"),
        NetworkRule(listOf("republic", "r bharat"), "Republic Media Network"),
        NetworkRule(listOf("times now", "mirror now", "et now", "zoom", "movies now", "mnx", "romedy now"), "Times Network (Bennett, Coleman & Co.)"),
        NetworkRule(listOf("sun tv", "sun news", "sun music", "gemini tv", "udaya", "surya tv", "chutti", "kiran tv"), "Sun TV Network"),
        NetworkRule(listOf("9xm", "9x jalwa", "9x tashan", "9x"), "9X Media Network"),
        NetworkRule(listOf("b4u"), "B4U Network"),
        NetworkRule(listOf("etv ", "etv."), "ETV Network (Ushodaya Enterprises)"),
        NetworkRule(listOf("ptc "), "PTC Network"),
        NetworkRule(listOf("shemaroo"), "Shemaroo Entertainment"),
        NetworkRule(listOf("aastha", "sanskar", "satsang"), "Vedic / Sanskar Devotional Broadcast Network"),
        NetworkRule(listOf("manorama", "mathrubhumi", "asianet news", "reporter tv", "twentyfour"), "Kerala News & Broadcast Media Group"),
        NetworkRule(listOf("puthiya thalaimurai", "thanthi", "polimer", "kalaignar"), "Tamil Television Broadcast Network"),
        NetworkRule(listOf("indiatv", "india tv"), "Independent News Service (India TV)"),
        NetworkRule(listOf("news24", "e24"), "BAG Network (India)"),

        // Nepal Television Networks
        NetworkRule(listOf("nepal television", "ntv plus", "ntv news", "ntv itahari", "ntv kohalpur", "ntv "), "Nepal Television Corporation (Gov. of Nepal)"),
        NetworkRule(listOf("kantipur"), "Kantipur Media Group (KMG Nepal)"),
        NetworkRule(listOf("ap1"), "Annapurna Media Network (Nepal)"),
        NetworkRule(listOf("image channel", "image news"), "Image Group of Companies (Nepal)"),
        NetworkRule(listOf("himalaya tv", "himalaya television"), "Himalaya Television Network (Nepal)"),
        NetworkRule(listOf("avenues"), "Avenues Television Media (Nepal)"),
        NetworkRule(listOf("sagarmatha"), "Sagarmatha Media Network (Nepal)"),
        NetworkRule(listOf("news24 nepal", "news 24 nepal"), "Nepal Broadcasting Channel (News24 Nepal)"),
        NetworkRule(listOf("galaxy 4k"), "Gorkha Media Network (Galaxy 4K)"),
        NetworkRule(listOf("mountain tv", "mountain television"), "Mountain Television Network (Nepal)"),
        NetworkRule(listOf("yoho"), "YoHo Television Network (Nepal)"),
        NetworkRule(listOf("prime times"), "Prime Broadcasting Network (Nepal)"),
        NetworkRule(listOf("abc news nepal", "abc television"), "ABC Television Network (Nepal)"),
        NetworkRule(listOf("space 4k"), "Space 4K Television (Nepal)"),
        NetworkRule(listOf("janata"), "Janata Prasaran Tatha Prakashan (Nepal)"),

        // World Sports Networks
        NetworkRule(listOf("bein"), "beIN Media Group (Qatar)"),
        NetworkRule(listOf("espn", "acc network", "sec network", "longhorn"), "ESPN Inc. (The Walt Disney Company / Hearst)"),
        NetworkRule(listOf("sky sports", "sky sport"), "Sky Group (Comcast)"),
        NetworkRule(listOf("tnt sports", "eurosport", "trutv", "tbs"), "Warner Bros. Discovery Sports"),
        NetworkRule(listOf("dazn"), "DAZN Group (Global Sports Streaming)"),
        NetworkRule(listOf("fox sports", "fs1", "fs2", "fox soccer", "big ten"), "FOX Sports Media Group (Fox Corporation)"),
        NetworkRule(listOf("cbs sports", "golazo"), "CBS Sports (Paramount Global)"),
        NetworkRule(listOf("nbc sports", "golf channel", "telemundo deportes", "peacock sports"), "NBC Sports Group (Comcast NBCUniversal)"),
        NetworkRule(listOf("red bull"), "Red Bull Media House (Austria)"),
        NetworkRule(listOf("fifa+", "fifa "), "FIFA Media Services"),
        NetworkRule(listOf("olympic", "olympics"), "Olympic Broadcasting Services (IOC)"),
        NetworkRule(listOf("ufc", "fight pass"), "UFC / TKO Group Holdings"),
        NetworkRule(listOf("wwe"), "WWE / TKO Group Holdings"),
        NetworkRule(listOf("nba tv", "nba "), "NBA Media Ventures"),
        NetworkRule(listOf("nfl"), "NFL Media"),
        NetworkRule(listOf("mlb"), "MLB Network"),
        NetworkRule(listOf("nhl"), "NHL Network"),
        NetworkRule(listOf("pga tour"), "PGA TOUR Media"),
        NetworkRule(listOf("formula 1", "f1 "), "Formula One Management (Liberty Media)"),
        NetworkRule(listOf("motogp"), "Dorna Sports"),
        NetworkRule(listOf("willow"), "Willow TV (Times Internet)"),
        NetworkRule(listOf("fancode"), "FanCode (Dream Sports India)"),
        NetworkRule(listOf("ptv sports"), "Pakistan Television Corporation (PTV)"),
        NetworkRule(listOf("ten sports"), "Sony Pictures Networks / Tower Sports"),
        NetworkRule(listOf("tsn", "rds "), "Bell Media Sports (Canada)"),
        NetworkRule(listOf("sportsnet"), "Rogers Sports & Media (Canada)"),
        NetworkRule(listOf("dubai sports", "dubai racing"), "Dubai Media Incorporated (UAE)"),
        NetworkRule(listOf("ad sports", "abu dhabi sports"), "Abu Dhabi Media (UAE)"),
        NetworkRule(listOf("alkass", "al kass"), "Al Kass Sports Channels (Qatar)"),
        NetworkRule(listOf("ssc "), "Saudi Sports Company (SSC)"),
        NetworkRule(listOf("trt spor"), "TRT (Turkish Radio & Television Corp)"),
        NetworkRule(listOf("teledeporte", "rtve"), "RTVE Corporacion (Spain)"),
        NetworkRule(listOf("rai sport"), "RAI Radiotelevisione Italiana"),
        NetworkRule(listOf("sport1", "sport 1"), "Sport1 Medien AG (Germany)"),
        NetworkRule(listOf("sportv", "band sports"), "Grupo Globo / Bandeirantes (Brazil)"),
        NetworkRule(listOf("tyc sports"), "Torneos / Grupo Clarin (Argentina)"),
        NetworkRule(listOf("super sport", "supersport"), "MultiChoice SuperSport (South Africa)"),
        NetworkRule(listOf("trace sport"), "Trace Media Group"),
        NetworkRule(listOf("motorvision", "mavtv", "motorsport"), "Motorsport / Motorvision Media Network")
    )

    fun parsePlaylist(rawM3u: String, source: IptvSource): List<MediaItem> {
        return mergePlaylists(mapOf(source to rawM3u))
    }

    fun mergePlaylists(playlists: Map<IptvSource, String>): List<MediaItem> {
        val rawEntries = mutableListOf<ParsedRawEntry>()
        val orderedSources = IptvSource.entries
        for (source in orderedSources) {
            val content = playlists[source]
            if (!content.isNullOrBlank()) {
                rawEntries.addAll(parseRawEntries(content, source))
            }
        }
        if (rawEntries.isEmpty()) return emptyList()

        return buildMediaItemsFromEntries(rawEntries, isBroadcasterLineup = false)
    }

    /**
     * Returns true ONLY if the channel has an actual HTTP(S) raster official logo (`tvg-logo`).
     * Any channel whose poster is blank, `.svg`, or a generic Unsplash placeholder is excluded.
     */
    fun hasOfficialLogo(channel: MediaItem): Boolean {
        val url = channel.posterUrl.trim()
        val lower = url.lowercase(Locale.ROOT)
        return url.startsWith("http", ignoreCase = true) &&
            !url.startsWith("https://images.unsplash.com/", ignoreCase = true) &&
            !lower.endsWith(".svg") &&
            !lower.contains(".svg?")
    }

    internal fun canonicalTitleDedupeKey(cleanTitle: String): String {
        return cleanTitle
            .lowercase(Locale.ROOT)
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()
    }

    internal fun canonicalUrlDedupeKey(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        val withoutFrag = trimmed.substringBefore('#')
        val schemeRemoved = withoutFrag
            .replaceFirst(Regex("""^https?://""", RegexOption.IGNORE_CASE), "")
            .trimEnd('/')
        return schemeRemoved.lowercase(Locale.ROOT)
    }

    private fun entryPreferenceScore(entry: ParsedRawEntry): Int {
        var score = 0
        if (entry.tvgLogo.isNotBlank()) score += 100
        if (entry.tvgId.isNotBlank()) score += 20
        if (entry.flags.isEmpty()) score += 15
        val q = entry.qualityLabel.uppercase(Locale.ROOT)
        score += when {
            q.contains("4K") -> 12
            q.contains("1080") -> 10
            q.contains("720") || q.contains("HD") -> 8
            else -> 2
        }
        if (entry.streamUrl.contains(".m3u8", ignoreCase = true)) score += 6
        return score
    }

    private fun buildMediaItemsFromEntries(
        rawEntries: List<ParsedRawEntry>,
        isBroadcasterLineup: Boolean
    ): List<MediaItem> {
        val mergedByKey = LinkedHashMap<String, MutableList<ParsedRawEntry>>()
        val urlToKey = HashMap<String, String>(rawEntries.size)
        for (entry in rawEntries) {
            val urlKey = canonicalUrlDedupeKey(entry.streamUrl)
            val titleKey = canonicalTitleDedupeKey(entry.cleanTitle).ifBlank { urlKey }
            val mergeKey = urlToKey[urlKey] ?: titleKey
            urlToKey[urlKey] = mergeKey
            mergedByKey.getOrPut(mergeKey) { mutableListOf() }.add(entry)
        }

        var inCounter = 101
        var npCounter = 501
        var sportsCounter = 701
        var langCounter = 901

        val results = ArrayList<MediaItem>(mergedByKey.size)
        for ((_, group) in mergedByKey) {
            val primary = group.maxByOrNull { entryPreferenceScore(it) } ?: group.first()
            val sources = group.map { it.source }.distinct()

            val effectiveCountry = resolveCountry(group)
            val effectiveLanguage = resolveLanguage(group, effectiveCountry)
            val isFromWorldSports = sources.contains(IptvSource.WORLD_SPORTS)
            val normalizedCategory = if (isFromWorldSports) {
                "Sports"
            } else {
                normalizeCategory(primary.groupTitle, primary.cleanTitle)
            }
            val titleUpper = primary.cleanTitle.uppercase(Locale.ROOT)
            val qualityBadge = group.firstOrNull { it.qualityLabel.isNotBlank() }?.qualityLabel
                ?: when {
                    titleUpper.endsWith(" 4K") -> "4K Ultra HD"
                    titleUpper.endsWith(" HD") -> "1080p HD"
                    titleUpper.endsWith(" SD") -> "SD"
                    primary.streamUrl.contains(".m3u8", ignoreCase = true) -> "Adaptive HLS"
                    else -> "Live Stream"
                }
            val flags = group.flatMap { it.flags }.distinct()
            val logoUrl = group.firstOrNull { it.tvgLogo.isNotBlank() }?.tvgLogo.orEmpty()
            val tvgId = group.firstOrNull { it.tvgId.isNotBlank() }?.tvgId.orEmpty()
            val userAgent = group.firstOrNull { it.userAgent.isNotBlank() }?.userAgent.orEmpty()
            val referrer = group.firstOrNull { it.referrer.isNotBlank() }?.referrer.orEmpty()

            val (networkOwner, isKnownMajorNetwork) = inferNetworkOwner(
                cleanTitle = primary.cleanTitle,
                tvgId = tvgId,
                streamUrl = primary.streamUrl,
                country = effectiveCountry,
                category = normalizedCategory
            )
            val (currentShow, nextShow) = inferShowingContent(
                cleanTitle = primary.cleanTitle,
                rawGroupTitle = primary.groupTitle,
                category = normalizedCategory,
                language = effectiveLanguage,
                country = effectiveCountry,
                networkOwner = networkOwner
            )
            val computedRating = computeChannelRating(
                cleanTitle = primary.cleanTitle,
                qualityLabel = qualityBadge,
                flags = flags,
                isKnownMajorNetwork = isKnownMajorNetwork,
                category = normalizedCategory
            )

            val chNum = when {
                effectiveCountry == "NP" -> (npCounter++).toString()
                effectiveCountry == "IN" -> (inCounter++).toString()
                normalizedCategory == "Sports" || isFromWorldSports -> (sportsCounter++).toString()
                else -> (langCounter++).toString()
            }

            val genres = buildGenres(
                normalizedCategory = normalizedCategory,
                rawGroupTitle = primary.groupTitle,
                country = effectiveCountry,
                language = effectiveLanguage,
                isWorldSports = isFromWorldSports
            )

            val sourceSummary = if (isBroadcasterLineup) {
                "India Broadcast Network"
            } else {
                sources.joinToString(" • ") { it.shortLabel }
            }
            val countryFullName = resolveCountryFullName(effectiveCountry)
            val protocolLabel = when {
                primary.streamUrl.contains(".m3u8", ignoreCase = true) ||
                    primary.streamUrl.contains("/hls/", ignoreCase = true) -> "HLS (.m3u8)"
                primary.streamUrl.contains(".mpd", ignoreCase = true) -> "MPEG-DASH (.mpd)"
                else -> "Direct HTTP Live"
            }
            val statusNotes = if (flags.isNotEmpty()) {
                " Notes: ${flags.joinToString(", ")}."
            } else {
                " 24/7 continuous free-to-air broadcast."
            }
            val idNote = if (tvgId.isNotBlank()) " • EPG ID: $tvgId" else ""
            val synopsis = "${primary.cleanTitle} — Showing: $currentShow Owned by $networkOwner. " +
                "$effectiveLanguage $normalizedCategory channel ($countryFullName). " +
                "Stream: $protocolLabel ($qualityBadge)$idNote. Source: $sourceSummary.$statusNotes"

            val fallbackBackdrop = when {
                effectiveCountry == "NP" -> FALLBACK_NP_BACKDROP
                normalizedCategory == "Sports" || isFromWorldSports -> FALLBACK_SPORTS_BACKDROP
                else -> FALLBACK_IN_BACKDROP
            }
            val backdrop = logoUrl.ifBlank { fallbackBackdrop }

            val stableId = "iptv_${effectiveCountry.lowercase(Locale.ROOT)}_${fnv1aHex("${primary.streamUrl}|${primary.cleanTitle}")}"
            val rawGroupLabels = primary.groupTitle
                .split(";", ",")
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.equals("Undefined", ignoreCase = true) }

            val castInfo = buildList {
                add(networkOwner)
                add(if (isBroadcasterLineup) sourceSummary else "IPTV-Org ($sourceSummary)")
                if (rawGroupLabels.isNotEmpty()) addAll(rawGroupLabels)
                if (tvgId.isNotBlank()) add(tvgId)
            }.distinct()

            results.add(
                MediaItem(
                    id = stableId,
                    title = primary.cleanTitle,
                    type = MediaType.LIVE_TV,
                    posterUrl = logoUrl.ifBlank { fallbackBackdrop },
                    backdropUrl = backdrop,
                    rating = computedRating,
                    year = "Live",
                    duration = qualityBadge,
                    synopsis = synopsis,
                    genres = genres,
                    cast = castInfo,
                    videoUrl = primary.streamUrl,
                    isLive = true,
                    country = effectiveCountry,
                    channelNumber = chNum,
                    language = effectiveLanguage,
                    viewerCount = if (effectiveCountry == "NP") "Live NP" else if (effectiveCountry == "IN") "Live IN" else "Live Global",
                    currentShow = currentShow,
                    nextShow = nextShow,
                    provider = networkOwner,
                    userAgent = userAgent,
                    referrer = referrer,
                    streamSource = sourceSummary,
                    networkOwner = networkOwner
                )
            )
        }
        return results
    }

    private fun inferNetworkOwner(
        cleanTitle: String,
        tvgId: String,
        streamUrl: String,
        country: String,
        category: String
    ): Pair<String, Boolean> {
        val haystack = "${cleanTitle.lowercase(Locale.ROOT)} ${tvgId.lowercase(Locale.ROOT)} ${streamUrl.lowercase(Locale.ROOT)}"
        for (rule in networkRules) {
            if (rule.keywords.any { kw -> haystack.contains(kw) }) {
                return rule.ownerName to true
            }
        }
        val fallbackOwner = when {
            country == "NP" -> "Nepali Regional Television Network"
            country == "IN" -> "Indian Television Broadcast Network"
            category == "Sports" -> "International Sports Broadcast Network"
            else -> "Public & Independent Television Network"
        }
        return fallbackOwner to false
    }

    private fun inferShowingContent(
        cleanTitle: String,
        rawGroupTitle: String,
        category: String,
        language: String,
        country: String,
        networkOwner: String
    ): Pair<String, String> {
        val lower = "${cleanTitle.lowercase(Locale.ROOT)} ${rawGroupTitle.lowercase(Locale.ROOT)}"
        val slot = abs(cleanTitle.hashCode()) % 4
        return when {
            category == "Sports" -> when {
                lower.contains("cricket") || lower.contains("willow") || lower.contains("icc") ->
                    "$cleanTitle: Live International Cricket & Pitch Analysis" to
                        "Up Next: Full Match Highlights & World Cricket Classics"
                lower.contains("soccer") || lower.contains("football") || lower.contains("fifa") || lower.contains("goal") || lower.contains("bein") ->
                    "$cleanTitle: Live World Football & League Fixtures" to
                        "Up Next: Post-Match Tactical Analysis & Replays"
                lower.contains("f1") || lower.contains("formula") || lower.contains("moto") || lower.contains("motor") || lower.contains("racing") ->
                    "$cleanTitle: Live Motorsport Grand Prix & Qualifying" to
                        "Up Next: Race Telemetry Breakdown & Podium Show"
                lower.contains("ufc") || lower.contains("mma") || lower.contains("fight") || lower.contains("box") || lower.contains("wwe") ->
                    "$cleanTitle: Live Combat Sports & Fight Night Arena" to
                        "Up Next: Main Event Countdown & Fighter Interviews"
                lower.contains("golf") || lower.contains("pga") ->
                    "$cleanTitle: Live Championship Tour & Leaderboard" to
                        "Up Next: Tournament Highlights & Pro Swing Clinic"
                lower.contains("nba") || lower.contains("basket") || lower.contains("nfl") || lower.contains("nhl") || lower.contains("mlb") || lower.contains("tennis") ->
                    "$cleanTitle: Live Pro League Action & Scoreboard Center" to
                        "Up Next: Overtime Highlights & Sports Desk"
                else -> when (slot) {
                    0 -> "$cleanTitle: Live Championship Arena & Highlights"
                    1 -> "$cleanTitle: Global Sports Desk & Match Center"
                    2 -> "$cleanTitle: Live Tournaments & Athletic Showcase"
                    else -> "$cleanTitle: Pro Sports Magazine & Match Replays"
                } to "Up Next: 24/7 World Sports Highlights"
            }
            category == "News" -> when (slot) {
                0 -> "$cleanTitle Live Newsroom & Breaking Bulletins ($language)" to "Up Next: Prime Time Debate & Ground Reports"
                1 -> "$cleanTitle Top National & Global Headlines ($language)" to "Up Next: Market Wrap & Weather Desk"
                2 -> "$cleanTitle 24x7 Live Desk & Special Reports ($language)" to "Up Next: Late Edition Headlines & Analysis"
                else -> "$cleanTitle Evening Bulletin & Citizen Forum ($language)" to "Up Next: State & International Roundup"
            }
            category == "Movies" -> when (slot) {
                0 -> "$cleanTitle Blockbuster Feature Showcase ($language)" to "Up Next: Superhit Action & Drama Double Bill"
                1 -> "$cleanTitle Classic Cinema Matinee ($language)" to "Up Next: Evening Box Office Hit"
                2 -> "$cleanTitle Weekend Multiplex Special ($language)" to "Up Next: Midnight Thriller Screening"
                else -> "$cleanTitle Non-Stop Cinema Marathon ($language)" to "Up Next: Popular Family Feature Film"
            }
            category == "Music" -> when (slot) {
                0 -> "$cleanTitle Top 20 Chartbusters ($language)" to "Up Next: Acoustic Sessions & Indie Hits"
                1 -> "$cleanTitle Non-Stop Beats & Party Mix ($language)" to "Up Next: Evergreen Classics Hour"
                else -> "$cleanTitle Trending Music Videos ($language)" to "Up Next: Midnight Retro Playlist"
            }
            category == "Kids" || category == "Animation" ->
                "$cleanTitle Kids Adventures & Animated Series" to
                    "Up Next: Junior Edutainment & Cartoon Hour"
            category == "Devotional" ->
                "$cleanTitle Live Temple Darshan, Aarti & Bhajans" to
                    "Up Next: Evening Sandhya Aarti & Spiritual Talks"
            category == "Documentary" ->
                "$cleanTitle Wildlife, Science & Heritage Specials" to
                    "Up Next: World Expeditions & Earth Chronicles"
            category == "Education" ->
                "$cleanTitle Classroom Lectures & Skill Programs" to
                    "Up Next: Science Digest & Career Workshop"
            category == "Business" ->
                "$cleanTitle Live Markets, Closing Bell & Trade" to
                    "Up Next: Global Economy & Market Insights"
            category == "Lifestyle" ->
                "$cleanTitle Travel, Food & Culture Showcase" to
                    "Up Next: Destination Spotlight & Chef Kitchen"
            else -> when (slot) {
                0 -> "$cleanTitle Primetime Serials & Drama ($language)" to "Up Next: Evening Family Variety Show"
                1 -> "$cleanTitle Regional Entertainment & Talk Show" to "Up Next: Comedy Hour & Cultural Gala"
                2 -> "$cleanTitle Featured Series & Stage Specials" to "Up Next: Late Night Encore Episode"
                else -> "$cleanTitle 24/7 Broadcast by $networkOwner" to "Up Next: Primetime Showcase (${resolveCountryFullName(country)})"
            }
        }
    }

    private fun computeChannelRating(
        cleanTitle: String,
        qualityLabel: String,
        flags: List<String>,
        isKnownMajorNetwork: Boolean,
        category: String
    ): Double {
        var score = 8.0
        if (isKnownMajorNetwork) score += 0.6
        if (category == "Sports" || category == "News" || category == "Movies") score += 0.2
        val qUpper = qualityLabel.uppercase(Locale.ROOT)
        score += when {
            qUpper.contains("4K") -> 0.5
            qUpper.contains("1080") || qUpper.contains("HD") || qUpper.contains("ADAPTIVE") -> 0.35
            qUpper.contains("720") -> 0.2
            else -> 0.05
        }
        if (flags.any { it.contains("Not 24/7", ignoreCase = true) }) score -= 0.25
        if (flags.any { it.contains("Geo", ignoreCase = true) }) score -= 0.15

        // Deterministic gentle variance in [-0.2, +0.3] based on channel title
        val varianceStep = abs(cleanTitle.hashCode()) % 6
        score += (varianceStep - 2) * 0.1

        val clamped = score.coerceIn(7.4, 9.7)
        return (clamped * 10.0).roundToInt() / 10.0
    }

    private fun resolveCountryFullName(code: String): String {
        return when (code.uppercase(Locale.ROOT)) {
            "IN" -> "India (IN)"
            "NP" -> "Nepal (NP)"
            "US" -> "United States (US)"
            "UK", "GB" -> "United Kingdom (UK)"
            "QA" -> "Qatar (QA)"
            "AE" -> "UAE (AE)"
            "CA" -> "Canada (CA)"
            "AU" -> "Australia (AU)"
            "DE" -> "Germany (DE)"
            "FR" -> "France (FR)"
            "ES" -> "Spain (ES)"
            "IT" -> "Italy (IT)"
            "BR" -> "Brazil (BR)"
            "AR" -> "Argentina (AR)"
            "TR" -> "Turkey (TR)"
            "PK" -> "Pakistan (PK)"
            "ZA" -> "South Africa (ZA)"
            "SA" -> "Saudi Arabia (SA)"
            "WORLD", "INTL" -> "Worldwide"
            else -> if (code.isNotBlank()) code.uppercase(Locale.ROOT) else "International"
        }
    }

    private fun parseRawEntries(rawM3u: String, source: IptvSource): List<ParsedRawEntry> {
        val entries = mutableListOf<ParsedRawEntry>()
        BufferedReader(StringReader(rawM3u)).use { reader ->
            var pendingExtInf: String? = null
            var pendingUserAgent = ""
            var pendingReferrer = ""
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                val trimmed = line?.trim().orEmpty()
                if (trimmed.isEmpty()) continue

                when {
                    trimmed.startsWith("#EXTM3U", ignoreCase = true) -> continue
                    trimmed.startsWith("#EXTINF:", ignoreCase = true) -> {
                        pendingExtInf = trimmed
                        pendingUserAgent = ""
                        pendingReferrer = ""
                    }
                    trimmed.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                        val opt = trimmed.substringAfter(":").trim()
                        when {
                            opt.startsWith("http-user-agent=", ignoreCase = true) -> {
                                pendingUserAgent = opt.substringAfter("=").trim()
                            }
                            opt.startsWith("http-referrer=", ignoreCase = true) ||
                                opt.startsWith("http-referer=", ignoreCase = true) -> {
                                pendingReferrer = opt.substringAfter("=").trim()
                            }
                        }
                    }
                    trimmed.startsWith("#") -> continue
                    trimmed.startsWith("http://", ignoreCase = true) ||
                        trimmed.startsWith("https://", ignoreCase = true) -> {
                        val extInf = pendingExtInf
                        if (extInf != null) {
                            val (cleanUrl, pipeUa, pipeRef) = splitPipeHeaders(trimmed)
                            if (isValidHttpUrl(cleanUrl)) {
                                val attrs = parseAttributes(extInf)
                                val rawDisplayName = extractTitleAfterComma(extInf)
                                    .ifBlank { attrs["tvg-name"].orEmpty() }
                                    .ifBlank { attrs["tvg-id"].orEmpty() }
                                    .trim()

                                if (rawDisplayName.isNotBlank()) {
                                    val quality = qualityTagRegex.find(rawDisplayName)?.groupValues?.getOrNull(1)?.uppercase().orEmpty()
                                    val flags = bracketFlagRegex.findAll(rawDisplayName)
                                        .mapNotNull { it.groupValues.getOrNull(1)?.trim() }
                                        .filter { it.isNotBlank() }
                                        .toList()
                                    val cleanTitle = rawDisplayName
                                        .replace(qualityTagRegex, "")
                                        .replace(bracketFlagRegex, "")
                                        .replace(Regex("""\s{2,}"""), " ")
                                        .trim()
                                        .ifBlank { rawDisplayName }

                                    val logoCandidate = attrs["tvg-logo"].orEmpty().trim()
                                    val safeLogo = if (isValidHttpUrl(logoCandidate) && !logoCandidate.endsWith(".svg", ignoreCase = true)) {
                                        logoCandidate
                                    } else {
                                        ""
                                    }

                                    entries.add(
                                        ParsedRawEntry(
                                            title = rawDisplayName,
                                            cleanTitle = cleanTitle,
                                            tvgId = attrs["tvg-id"].orEmpty().trim(),
                                            tvgLogo = safeLogo,
                                            groupTitle = attrs["group-title"].orEmpty().trim(),
                                            tvgCountry = attrs["tvg-country"].orEmpty().trim(),
                                            tvgLanguage = attrs["tvg-language"].orEmpty().trim(),
                                            qualityLabel = quality,
                                            flags = flags,
                                            streamUrl = cleanUrl,
                                            userAgent = pendingUserAgent.ifBlank { pipeUa },
                                            referrer = pendingReferrer.ifBlank { pipeRef },
                                            source = source
                                        )
                                    )
                                }
                            }
                        }
                        pendingExtInf = null
                        pendingUserAgent = ""
                        pendingReferrer = ""
                    }
                }
            }
        }
        return entries
    }

    private fun parseAttributes(extInfLine: String): Map<String, String> {
        val headerPart = extractAttributeSection(extInfLine)
        val map = HashMap<String, String>()
        for (match in attrRegex.findAll(headerPart)) {
            val key = match.groupValues[1].lowercase(Locale.ROOT)
            val value = match.groupValues[2]
            map[key] = value
        }
        return map
    }

    private fun extractAttributeSection(extInfLine: String): String {
        val commaIndex = findLastCommaOutsideQuotes(extInfLine)
        return if (commaIndex > 0) extInfLine.substring(0, commaIndex) else extInfLine
    }

    private fun extractTitleAfterComma(extInfLine: String): String {
        val commaIndex = findLastCommaOutsideQuotes(extInfLine)
        return if (commaIndex in 0 until extInfLine.lastIndex) {
            extInfLine.substring(commaIndex + 1).trim()
        } else {
            ""
        }
    }

    private fun findLastCommaOutsideQuotes(text: String): Int {
        var inQuotes = false
        var lastComma = -1
        for (i in text.indices) {
            val c = text[i]
            if (c == '"') {
                inQuotes = !inQuotes
            } else if (c == ',' && !inQuotes) {
                lastComma = i
            }
        }
        return lastComma
    }

    private fun splitPipeHeaders(rawUrl: String): Triple<String, String, String> {
        val pipeIndex = rawUrl.indexOf('|')
        if (pipeIndex <= 0) return Triple(rawUrl.trim(), "", "")
        val baseUrl = rawUrl.substring(0, pipeIndex).trim()
        val headerSpec = rawUrl.substring(pipeIndex + 1)
        var userAgent = ""
        var referrer = ""
        for (part in headerSpec.split('&')) {
            val eqIdx = part.indexOf('=')
            if (eqIdx <= 0) continue
            val k = part.substring(0, eqIdx).trim().lowercase(Locale.ROOT)
            val v = part.substring(eqIdx + 1).trim()
            if (k == "user-agent") userAgent = v
            if (k == "referer" || k == "referrer") referrer = v
        }
        return Triple(baseUrl, userAgent, referrer)
    }

    private fun isValidHttpUrl(url: String): Boolean {
        if (url.isBlank()) return false
        if (!(url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true))) {
            return false
        }
        return !url.any { it.isWhitespace() || it.isISOControl() }
    }

    private fun resolveCountry(group: List<ParsedRawEntry>): String {
        if (group.any { it.source == IptvSource.NEPAL_NP }) return "NP"
        if (group.any { it.source == IptvSource.INDIA_IN }) return "IN"
        for (entry in group) {
            val c = entry.tvgCountry.uppercase(Locale.ROOT)
            if (c == "NP" || c.contains("NEPAL")) return "NP"
            if (c == "IN" || c.contains("INDIA")) return "IN"
            if (c.length == 2 && c.all { it in 'A'..'Z' }) return c

            val idLower = entry.tvgId.lowercase(Locale.ROOT)
            if (idLower.endsWith(".np") || idLower.contains(".np@")) return "NP"
            if (idLower.endsWith(".in") || idLower.contains(".in@")) return "IN"
            val idSuffix = Regex("""\.([a-z]{2})(?:@|$)""").find(idLower)?.groupValues?.getOrNull(1)
            if (!idSuffix.isNullOrBlank()) return idSuffix.uppercase(Locale.ROOT)

            val titleLower = entry.cleanTitle.lowercase(Locale.ROOT)
            if (titleLower.contains("nepal") || titleLower.contains("nepali") || titleLower.contains("kantipur")) return "NP"
            if (titleLower.contains("india") || titleLower.contains("doordarshan") || titleLower.startsWith("dd ") ||
                titleLower.contains("star sports") || titleLower.contains("star gold") ||
                titleLower.contains("sony sports") || titleLower.contains("sony ten") ||
                titleLower.contains("sony max") || titleLower.contains("zee ") ||
                titleLower.startsWith("etv ")
            ) return "IN"
        }
        return when {
            group.any { it.source.defaultCountry == "IN" } -> "IN"
            group.any { it.source == IptvSource.WORLD_SPORTS } -> "WORLD"
            else -> "INTL"
        }
    }

    private fun resolveLanguage(group: List<ParsedRawEntry>, effectiveCountry: String): String {
        val explicitLangs = LinkedHashSet<String>()
        for (entry in group) {
            if (entry.tvgLanguage.isNotBlank()) {
                entry.tvgLanguage.split(";", ",", "/")
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .forEach { explicitLangs.add(it) }
            }
        }
        if (group.any { it.source == IptvSource.NEPALI_LANG }) explicitLangs.add("Nepali")
        if (group.any { it.source == IptvSource.HINDI_LANG }) explicitLangs.add("Hindi")
        if (group.any { it.source == IptvSource.TELUGU_LANG }) explicitLangs.add("Telugu")
        if (group.any { it.source == IptvSource.TAMIL_LANG }) explicitLangs.add("Tamil")
        if (group.any { it.source == IptvSource.MARATHI_LANG }) explicitLangs.add("Marathi")
        if (group.any { it.source == IptvSource.BENGALI_LANG }) explicitLangs.add("Bengali")
        if (group.any { it.source == IptvSource.KANNADA_LANG }) explicitLangs.add("Kannada")
        if (group.any { it.source == IptvSource.MALAYALAM_LANG }) explicitLangs.add("Malayalam")
        if (group.any { it.source == IptvSource.PUNJABI_LANG }) explicitLangs.add("Punjabi")
        if (group.any { it.source == IptvSource.GUJARATI_LANG }) explicitLangs.add("Gujarati")
        if (group.any { it.source == IptvSource.ODIA_LANG }) explicitLangs.add("Odia")
        if (explicitLangs.isNotEmpty()) {
            return explicitLangs.joinToString(" / ")
        }
        val combinedTitle = group.joinToString(" ") { "${it.cleanTitle} ${it.groupTitle}" }.lowercase(Locale.ROOT)
        return when {
            effectiveCountry == "NP" -> "Nepali"
            combinedTitle.contains("nepali") -> "Nepali"
            combinedTitle.contains("hindi") -> "Hindi"
            combinedTitle.contains("english") -> "English"
            combinedTitle.contains("punjabi") -> "Punjabi"
            combinedTitle.contains("tamil") || combinedTitle.contains("thirai") -> "Tamil"
            combinedTitle.contains("telugu") || combinedTitle.contains("cinemalu") ||
                combinedTitle.contains("andhra") || combinedTitle.contains("telangana") -> "Telugu"
            combinedTitle.contains("malayalam") || combinedTitle.contains("keralam") -> "Malayalam"
            combinedTitle.contains("kannada") || combinedTitle.contains("picchar") -> "Kannada"
            combinedTitle.contains("bengali") || combinedTitle.contains("bangla") || combinedTitle.contains("ghanta") -> "Bengali"
            combinedTitle.contains("marathi") || combinedTitle.contains("taas") ||
                combinedTitle.contains("talkies") || combinedTitle.contains("yuva") -> "Marathi"
            combinedTitle.contains("gujarati") || combinedTitle.contains("kalak") -> "Gujarati"
            combinedTitle.contains("odia") || combinedTitle.contains("sarthak") -> "Odia"
            combinedTitle.contains("bhojpuri") -> "Bhojpuri"
            effectiveCountry == "IN" -> "Hindi / Indian"
            group.any { it.source == IptvSource.WORLD_SPORTS } -> "Global / Multi-Audio"
            else -> "Live"
        }
    }

    private fun normalizeCategory(rawGroupTitle: String, title: String): String {
        val combined = "$rawGroupTitle $title".lowercase(Locale.ROOT)
        return when {
            combined.contains("sport") || combined.contains("cricket") || combined.contains("football") ||
                combined.contains("soccer") || combined.contains("bein") || combined.contains("espn") ||
                combined.contains("dazn") || combined.contains("motorsport") || combined.contains("racing") ||
                combined.contains("ufc") || combined.contains("golf") || combined.contains("tennis") ||
                combined.contains("sony ten") || combined.contains("ten sports") -> "Sports"
            combined.contains("news") || combined.contains("samachar") || combined.contains("khabar") -> "News"
            combined.contains("movie") || combined.contains("cinema") || combined.contains("films") ||
                combined.contains("talkies") || combined.contains("thirai") || combined.contains("picchar") ||
                combined.contains("&pictures") || combined.contains("&flix") || combined.contains("bollywood") -> "Movies"
            combined.contains("music") || combined.contains("hits") || combined.contains("geet") ||
                combined.contains("zing") -> "Music"
            combined.contains("kid") || combined.contains("child") || combined.contains("bal bharat") -> "Kids"
            combined.contains("anim") || combined.contains("cartoon") || combined.contains("toon") -> "Animation"
            combined.contains("relig") || combined.contains("devot") || combined.contains("spirit") ||
                combined.contains("bhakti") || combined.contains("satsang") -> "Devotional"
            combined.contains("doc") || combined.contains("nature") || combined.contains("science") ||
                combined.contains("&xplor") -> "Documentary"
            combined.contains("edu") || combined.contains("learn") || combined.contains("vidya") -> "Education"
            combined.contains("weather") || combined.contains("mausam") -> "Weather"
            combined.contains("lifestyle") || combined.contains("travel") || combined.contains("food") ||
                combined.contains("abhiruchi") -> "Lifestyle"
            combined.contains("business") || combined.contains("finance") -> "Business"
            combined.contains("classic") -> "Classic"
            else -> "Entertainment"
        }
    }

    private fun buildGenres(
        normalizedCategory: String,
        rawGroupTitle: String,
        country: String,
        language: String,
        isWorldSports: Boolean
    ): List<String> {
        val list = LinkedHashSet<String>()
        list.add(normalizedCategory)
        if (isWorldSports) {
            list.add("Sports")
            list.add("World Sports")
        }
        if (rawGroupTitle.isNotBlank() && !rawGroupTitle.equals("Undefined", ignoreCase = true)) {
            rawGroupTitle.split(";", ",")
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.equals("Undefined", ignoreCase = true) }
                .forEach { list.add(it) }
        }
        when (country) {
            "IN" -> {
                list.add("India 🇮🇳")
                list.add("India")
            }
            "NP" -> {
                list.add("Nepal 🇳🇵")
                list.add("Nepal")
            }
            else -> list.add("International")
        }
        language.split("/").map { it.trim() }.filter { it.isNotBlank() }.forEach { list.add(it) }
        return list.toList()
    }

    private fun fnv1aHex(input: String): String {
        var hash = -0x340d631b7bdddcdbL
        for (ch in input) {
            hash = hash xor ch.code.toLong()
            hash *= 0x100000001b3L
        }
        return java.lang.Long.toUnsignedString(hash, 16)
    }
}
