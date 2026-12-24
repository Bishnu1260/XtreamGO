package com.example.util

import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Shared OkHttp client for Coil image loading, TMDB requests, and catalog probes.
 * - Prioritizes IPv4 routes ahead of IPv6 to avoid mobile ISP IPv6 stalls on TMDB/CDN hosts.
 * - Falls back to DNS-over-HTTPS (dns.google / cloudflare-dns) when system DNS fails/blocks a host.
 * - Attaches a browser-compatible User-Agent when none is provided so strict CDNs do not 403.
 */
object XtreamNetworkClient {

    private val dohCache = ConcurrentHashMap<String, Pair<Long, List<InetAddress>>>()
    private val dohMissCache = ConcurrentHashMap<String, Long>()
    private const val DOH_TTL_MS = 10 * 60 * 1000L
    private const val DOH_MISS_TTL_MS = 30 * 1000L

    private fun isRobolectricRuntime(): Boolean =
        android.os.Build.FINGERPRINT.equals("robolectric", ignoreCase = true)

    private val bootstrapDnsClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    val resilientDns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val cleanHost = hostname.trim()
            if (cleanHost.equals("example.com", ignoreCase = true) ||
                cleanHost.endsWith(".example.com", ignoreCase = true)
            ) {
                throw UnknownHostException("Reserved test host $cleanHost")
            }

            val systemResults = try {
                Dns.SYSTEM.lookup(cleanHost)
            } catch (_: Throwable) {
                emptyList()
            }
            if (systemResults.isNotEmpty()) {
                val ipv4 = systemResults.filterIsInstance<Inet4Address>()
                val ipv6 = systemResults.filterIsInstance<Inet6Address>()
                val others = systemResults.filter { it !is Inet4Address && it !is Inet6Address }
                return ipv4 + others + ipv6
            }

            if (isRobolectricRuntime()) {
                throw UnknownHostException("Unable to resolve host $cleanHost")
            }

            val now = System.currentTimeMillis()
            val cached = dohCache[cleanHost]
            if (cached != null && (now - cached.first) < DOH_TTL_MS && cached.second.isNotEmpty()) {
                return cached.second
            }
            val missedAt = dohMissCache[cleanHost]
            if (missedAt != null && (now - missedAt) < DOH_MISS_TTL_MS) {
                throw UnknownHostException("Cached DNS miss for $cleanHost")
            }

            val resolved = resolveViaDoh(cleanHost)
            if (resolved.isNotEmpty()) {
                dohMissCache.remove(cleanHost)
                dohCache[cleanHost] = now to resolved
                return resolved
            }
            dohMissCache[cleanHost] = now
            throw UnknownHostException("Unable to resolve host $cleanHost")
        }
    }

    private fun resolveViaDoh(hostname: String): List<InetAddress> {
        val cleanHost = hostname.trim()
        if (cleanHost.isBlank()) return emptyList()
        val encoded = try {
            URLEncoder.encode(cleanHost, "UTF-8")
        } catch (_: Throwable) {
            return emptyList()
        }
        val endpoints = listOf(
            "https://dns.google/resolve?name=$encoded&type=A",
            "https://cloudflare-dns.com/dns-query?name=$encoded&type=A"
        )
        for (url in endpoints) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/dns-json")
                    .get()
                    .build()
                bootstrapDnsClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) continue
                    val body = resp.body?.string().orEmpty()
                    if (body.isBlank()) continue
                    val json = JSONObject(body)
                    val answers = json.optJSONArray("Answer") ?: continue
                    val addrs = ArrayList<InetAddress>(answers.length())
                    for (i in 0 until answers.length()) {
                        val ans = answers.optJSONObject(i) ?: continue
                        if (ans.optInt("type", -1) != 1) continue
                        val ip = ans.optString("data").trim()
                        if (ip.isNotBlank()) {
                            try {
                                addrs.add(InetAddress.getByName(ip))
                            } catch (_: Throwable) {}
                        }
                    }
                    if (addrs.isNotEmpty()) return addrs
                }
            } catch (_: Throwable) {
                // Try next DoH resolver
            }
        }
        return emptyList()
    }

    private val defaultHeadersInterceptor = Interceptor { chain ->
        val original = chain.request()
        val builder = original.newBuilder()
        if (original.header("User-Agent").isNullOrBlank()) {
            builder.header("User-Agent", MediaUrlResolver.BROWSER_USER_AGENT)
        }
        if (original.header("Accept").isNullOrBlank()) {
            builder.header("Accept", "*/*")
        }
        chain.proceed(builder.build())
    }

    val sharedHttpClient: OkHttpClient by lazy {
        val dispatcher = Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 16
        }
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(24, 5, TimeUnit.MINUTES))
            .dns(resilientDns)
            .addInterceptor(defaultHeadersInterceptor)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }
}
