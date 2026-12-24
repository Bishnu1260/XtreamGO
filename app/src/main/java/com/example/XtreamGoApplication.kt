package com.example

import android.app.Application
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.util.LocalMediaStorage
import com.example.util.XtreamNetworkClient
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import java.net.CookieHandler
import java.net.CookieManager
import java.net.CookiePolicy

class XtreamGoApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        initializeFirebase()
        try {
            if (CookieHandler.getDefault() == null) {
                CookieHandler.setDefault(CookieManager(null, CookiePolicy.ACCEPT_ALL))
            }
        } catch (_: Throwable) {}
    }

    override fun newImageLoader(): ImageLoader {
        val builder = ImageLoader.Builder(this)
            .okHttpClient { XtreamNetworkClient.sharedHttpClient }
            .crossfade(false)
            .respectCacheHeaders(false)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }

        try {
            val cacheDir = cacheDir?.resolve("xtream_image_cache")
            if (cacheDir != null) {
                builder.diskCache {
                    DiskCache.Builder()
                        .directory(cacheDir)
                        .maxSizeBytes(80L * 1024L * 1024L)
                        .build()
                }
            }
        } catch (t: Throwable) {
            Log.w("XtreamGoApplication", "Coil disk cache fallback: ${t.message}")
        }

        return builder.build()
    }

    private fun initializeFirebase() {
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                val app = FirebaseApp.initializeApp(this)
                if (app == null) {
                    val options = FirebaseOptions.Builder()
                        .setApplicationId("1:414243950868:android:fdbe12e0249d5384c83201")
                        .setApiKey("AIzaSyAlDfyUdWVvVpgtim6QQ_u7FudKMPieCJg")
                        .setProjectId("gen-lang-client-0998109348")
                        .setStorageBucket("gen-lang-client-0998109348.firebasestorage.app")
                        .setGcmSenderId("414243950868")
                        .build()
                    FirebaseApp.initializeApp(this, options)
                    Log.i("XtreamGoApplication", "Firebase initialized via explicit FirebaseOptions.")
                } else {
                    Log.i("XtreamGoApplication", "Firebase initialized via default configuration.")
                }
            }
        } catch (e: Throwable) {
            Log.e("XtreamGoApplication", "Default FirebaseApp.initializeApp failed, applying fallback", e)
            try {
                val options = FirebaseOptions.Builder()
                    .setApplicationId("1:414243950868:android:fdbe12e0249d5384c83201")
                    .setApiKey("AIzaSyAlDfyUdWVvVpgtim6QQ_u7FudKMPieCJg")
                    .setProjectId("gen-lang-client-0998109348")
                    .setStorageBucket("gen-lang-client-0998109348.firebasestorage.app")
                    .setGcmSenderId("414243950868")
                    .build()
                FirebaseApp.initializeApp(this, options)
                Log.i("XtreamGoApplication", "Firebase fallback initialization succeeded.")
            } catch (t: Throwable) {
                Log.e("XtreamGoApplication", "Fatal error initializing Firebase in Application", t)
            }
        }
    }
}
