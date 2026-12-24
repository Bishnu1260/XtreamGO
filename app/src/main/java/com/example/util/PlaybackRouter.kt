package com.example.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.example.data.model.MediaItem
import com.example.data.model.VideoSourceType

data class InstalledAppEntry(
    val appName: String,
    val packageName: String
)

sealed interface ExternalLaunchOutcome {
    data object Launched : ExternalLaunchOutcome
    data class FallbackInApp(val fallbackMedia: MediaItem) : ExternalLaunchOutcome
    data class AppMissingNoFallback(val item: MediaItem, val targetPackage: String) : ExternalLaunchOutcome
}

object PlaybackRouter {

    @Volatile
    var testExternalLauncherOverride: ((Context, MediaItem) -> ExternalLaunchOutcome)? = null

    private val adHostSubstrings = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.",
        "googletagmanager.com",
        "google-analytics.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "exoclick.com",
        "adsterra.com",
        "adserver.",
        "taboola.com",
        "outbrain.com",
        "mgid.com",
        "adnxs.com",
        "pubmatic.com",
        "criteo.com",
        "revcontent.com",
        "juicyads.com",
        "trafficjunky.",
        "trafficstars.",
        "hilltopads.",
        "onclickalgo.",
        "onclickperformance.",
        "clickadu.",
        "galaksion.",
        "monetag.",
        "adcash.",
        "bidvertiser.",
        "realsrv.",
        "adtelligent.",
        "adsafeprotected.",
        "moatads.",
        "chartbeat.",
        "omtrdc.net",
        "demdex.net",
        "krxd.net",
        "rubiconproject.com",
        "openx.net",
        "casalemedia.com",
        "amazon-adsystem.com",
        "spotxchange.com",
        "springserve.com",
        "smartadserver.com",
        "yieldmo.com",
        "indexww.com",
        "lijit.com",
        "sharethrough.com",
        "triplelift.com",
        "33across.com",
        "teads.tv",
        "zedo.com",
        "undertone.com",
        "adform.net",
        "rlcdn.com",
        "bluekai.com",
        "addthis.com",
        "sharethis.com",
        "hotjar.com",
        "clarity.ms",
        "adcolony.com",
        "applovin.com",
        "vungle.com",
        "unityads.",
        "inmobi.com",
        "chartboost.com",
        "ironsrc.",
        "tapjoy.com",
        "scorecardresearch.com",
        "quantserve.com",
        "facebook.com/tr",
        "connect.facebook.net",
        "yandex.ru/metrika",
        "mc.yandex.ru"
    )

    private val adPathMarkers = listOf(
        "/pagead/",
        "/ads/",
        "/adserver",
        "/adservice",
        "/popunder",
        "/pop.js",
        "/ads.js",
        "/prebid",
        "ima3.js",
        "/vast/",
        "/vmap/",
        "preroll",
        "vast.xml",
        "vmap.xml",
        "/doubleclick/"
    )

    private val streamSniffRegex = Regex(
        """\.(?:m3u8|mp4|mpd|webm|mkv|mov)(?:$|[?#&])|[?&](?:format=m3u8|type=hls|format=mpd|type=dash|mime=video)""",
        RegexOption.IGNORE_CASE
    )

    fun isAdOrTrackerHost(rawUrl: String): Boolean {
        val lower = rawUrl.trim().lowercase()
        if (lower.isBlank()) return false
        val host = try {
            java.net.URI(lower).host.orEmpty()
        } catch (_: Throwable) {
            lower
        }
        return adHostSubstrings.any { marker ->
            host.contains(marker) || lower.contains(marker)
        } || adPathMarkers.any { pathMarker ->
            lower.contains(pathMarker)
        }
    }

    fun isExtractableStreamUrl(rawUrl: String): Boolean {
        val clean = rawUrl.trim()
        if (clean.isBlank()) return false
        val lower = clean.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        if (isAdOrTrackerHost(lower)) return false
        return streamSniffRegex.containsMatchIn(lower)
    }

    fun queryInstalledLauncherApps(context: Context): List<InstalledAppEntry> {
        return try {
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    mainIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(mainIntent, 0)
            }
            val ownPackage = context.packageName
            resolved.mapNotNull { info ->
                val pkg = info.activityInfo?.packageName?.trim().orEmpty()
                if (pkg.isBlank() || pkg == ownPackage) return@mapNotNull null
                val label = try {
                    info.loadLabel(pm).toString().trim()
                } catch (_: Throwable) {
                    pkg
                }.ifBlank { pkg }
                InstalledAppEntry(appName = label, packageName = pkg)
            }
                .distinctBy { it.packageName }
                .sortedBy { it.appName.lowercase() }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun isPackageInstalled(context: Context, packageName: String): Boolean {
        val cleanPkg = packageName.trim()
        if (cleanPkg.isBlank()) return false
        return try {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(cleanPkg, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(cleanPkg, 0)
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun buildFallbackMediaItem(item: MediaItem): MediaItem? {
        val cleanFallback = item.fallbackUrl.trim()
        if (cleanFallback.isBlank()) return null
        val normalizedFallback = MediaUrlResolver.normalizeUriOrPath(cleanFallback)
        val routedType = if (MediaUrlResolver.isExplicitMediaFileUrl(normalizedFallback) ||
            MediaUrlResolver.isGoogleCloudStorageUrl(normalizedFallback) ||
            MediaUrlResolver.isVimeoUrl(normalizedFallback) ||
            MediaUrlResolver.isGoogleDriveUrl(normalizedFallback)
        ) {
            VideoSourceType.DIRECT_URL
        } else {
            VideoSourceType.WEB_EMBED
        }
        return item.copy(
            videoUrl = normalizedFallback,
            sourceType = routedType
        )
    }

    fun launchExternalAppOrFallback(context: Context, item: MediaItem): ExternalLaunchOutcome {
        testExternalLauncherOverride?.let { override ->
            return override(context, item)
        }

        val targetPkg = item.externalPackageName.trim()
        val rawUri = item.videoUrl.trim()

        val intent: Intent? = try {
            when {
                rawUri.startsWith("intent://", ignoreCase = true) -> {
                    Intent.parseUri(rawUri, Intent.URI_INTENT_SCHEME).apply {
                        if (targetPkg.isNotBlank() && `package`.isNullOrBlank()) {
                            setPackage(targetPkg)
                        }
                    }
                }
                rawUri.isNotBlank() -> {
                    Intent(Intent.ACTION_VIEW, Uri.parse(rawUri)).apply {
                        if (targetPkg.isNotBlank()) {
                            setPackage(targetPkg)
                        }
                    }
                }
                targetPkg.isNotBlank() -> {
                    context.packageManager.getLaunchIntentForPackage(targetPkg)
                }
                else -> null
            }
        } catch (_: Throwable) {
            null
        }

        val effectivePkg = targetPkg.ifBlank { intent?.`package`.orEmpty() }
        val isTargetInstalled = if (effectivePkg.isNotBlank()) {
            isPackageInstalled(context, effectivePkg)
        } else {
            intent?.resolveActivity(context.packageManager) != null
        }

        if (intent != null && isTargetInstalled) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return ExternalLaunchOutcome.Launched
            } catch (_: Throwable) {
                // Fall through to fallback handling if OS rejected the intent
            }
        }

        val fallback = buildFallbackMediaItem(item)
        return if (fallback != null) {
            ExternalLaunchOutcome.FallbackInApp(fallback)
        } else {
            ExternalLaunchOutcome.AppMissingNoFallback(item = item, targetPackage = effectivePkg)
        }
    }
}
