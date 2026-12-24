package com.example.ui.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/**
 * Provides a strict 250 MB LRU disk cache for cloud streaming (HLS .m3u8 segments, MP4, DASH)
 * so normal playback and 2x streaming stay smooth without writing permanent video files.
 */
@OptIn(UnstableApi::class)
object ExoPlayerCacheProvider {

    const val MAX_STREAM_CACHE_BYTES: Long = 250L * 1024L * 1024L // 250 MB
    private const val CACHE_DIR_NAME = "xtream_stream_cache"

    @Volatile
    private var simpleCache: SimpleCache? = null

    @Volatile
    private var databaseProvider: StandaloneDatabaseProvider? = null

    @Synchronized
    fun getOrCreateCache(context: Context): SimpleCache? {
        simpleCache?.let { return it }
        return try {
            val appCtx = context.applicationContext
            val cacheDir = File(appCtx.cacheDir, CACHE_DIR_NAME)
            if (!cacheDir.exists()) {
                cacheDir.mkdirs()
            }
            val dbProvider = databaseProvider ?: StandaloneDatabaseProvider(appCtx).also {
                databaseProvider = it
            }
            val evictor = LeastRecentlyUsedCacheEvictor(MAX_STREAM_CACHE_BYTES)
            SimpleCache(cacheDir, evictor, dbProvider).also {
                simpleCache = it
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun buildCachedDataSourceFactory(
        context: Context,
        upstreamHttpFactory: DataSource.Factory
    ): DataSource.Factory {
        val defaultUpstream = DefaultDataSource.Factory(context, upstreamHttpFactory)
        val cache = getOrCreateCache(context) ?: return defaultUpstream
        return CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(defaultUpstream)
            .setCacheWriteDataSinkFactory(
                // Use default CacheDataSink limited cleanly by the 150MB LRU evictor
                androidx.media3.datasource.cache.CacheDataSink.Factory().setCache(cache)
            )
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun buildUncachedDataSourceFactory(
        context: Context,
        upstreamHttpFactory: DataSource.Factory
    ): DataSource.Factory {
        return DefaultDataSource.Factory(context, upstreamHttpFactory)
    }

    fun getCurrentCacheBytes(context: Context): Long {
        return try {
            val cacheDir = File(context.applicationContext.cacheDir, CACHE_DIR_NAME)
            if (!cacheDir.exists()) 0L
            else cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        } catch (_: Throwable) {
            0L
        }
    }

    @Synchronized
    fun clearLiveStreamCacheEntries(context: Context): Int {
        var removed = 0
        try {
            val cache = getOrCreateCache(context) ?: simpleCache
            cache?.keys?.toList()?.forEach { key ->
                val lower = key.lowercase()
                if (lower.contains(".m3u8") ||
                    lower.contains(".mpd") ||
                    lower.contains("/hls/") ||
                    lower.contains(".ts") ||
                    lower.contains(".m3u")
                ) {
                    try {
                        cache.removeResource(key)
                        removed++
                    } catch (_: Throwable) {}
                }
            }
        } catch (_: Throwable) {}
        return removed
    }

    @Synchronized
    fun clearCache(context: Context): Long {
        val before = getCurrentCacheBytes(context)
        try {
            val cacheDir = File(context.applicationContext.cacheDir, CACHE_DIR_NAME)
            simpleCache?.keys?.toList()?.forEach { key ->
                try {
                    simpleCache?.removeResource(key)
                } catch (_: Throwable) {}
            }
            if (simpleCache == null && cacheDir.exists()) {
                cacheDir.deleteRecursively()
            }
        } catch (_: Throwable) {}
        val after = getCurrentCacheBytes(context)
        return (before - after).coerceAtLeast(0L)
    }
}
