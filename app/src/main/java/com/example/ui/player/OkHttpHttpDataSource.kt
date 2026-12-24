package com.example.ui.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import com.example.util.XtreamNetworkClient
import okhttp3.ConnectionPool
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Dispatcher
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * Custom Media3 [HttpDataSource] powered by [OkHttpClient] with an in-memory [CookieJar],
 * HTTP/2 & TLS 1.3 support, cross-protocol redirects, and full Range/206 handling so
 * HLS, DASH, MP4, Google Drive, Vimeo, Firebase Storage, and global web streams play reliably.
 */
@OptIn(UnstableApi::class)
class OkHttpStreamDataSource private constructor(
    private val client: OkHttpClient,
    private val userAgent: String,
    private val defaultRequestProperties: HttpDataSource.RequestProperties?
) : BaseDataSource(/* isNetwork= */ true), HttpDataSource {

    private val requestProperties = HttpDataSource.RequestProperties()

    private var dataSpec: DataSpec? = null
    private var response: Response? = null
    private var responseByteStream: InputStream? = null
    private var opened = false
    private var bytesToRead: Long = 0L
    private var bytesRead: Long = 0L

    override fun setRequestProperty(name: String, value: String) {
        requestProperties.set(name, value)
    }

    override fun clearRequestProperty(name: String) {
        requestProperties.remove(name)
    }

    override fun clearAllRequestProperties() {
        requestProperties.clear()
    }

    override fun getResponseCode(): Int {
        val resp = response
        return if (resp == null || resp.code <= 0) -1 else resp.code
    }

    override fun getResponseHeaders(): Map<String, List<String>> {
        return response?.headers?.toMultimap() ?: emptyMap()
    }

    override fun getUri(): Uri? {
        val finalUrl = response?.request?.url?.toString()
        return if (finalUrl != null) Uri.parse(finalUrl) else dataSpec?.uri
    }

    private val noCookieClient: OkHttpClient by lazy {
        client.newBuilder()
            .cookieJar(CookieJar.NO_COOKIES)
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    @Throws(HttpDataSource.HttpDataSourceException::class)
    override fun open(dataSpec: DataSpec): Long {
        this.dataSpec = dataSpec
        this.bytesRead = 0L
        this.bytesToRead = 0L
        transferInitializing(dataSpec)

        val hadRefererHeader = hasConfiguredHeader("Referer")
        val initialRequest = buildRequest(dataSpec)
        var resp: Response = executeCall(initialRequest, dataSpec)

        if (resp.code == 403 || resp.code == 401) {
            val recovered = tryRecoverFromForbidden(dataSpec, hadRefererHeader, resp)
            if (recovered != null) {
                resp = recovered
            }
        }

        this.response = resp
        val responseBody: ResponseBody = resp.body ?: run {
            closeConnectionQuietly()
            throw HttpDataSource.HttpDataSourceException(
                "Empty HTTP response body",
                dataSpec,
                PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                HttpDataSource.HttpDataSourceException.TYPE_OPEN
            )
        }

        val responseCode = resp.code
        if (!resp.isSuccessful) {
            val headers = resp.headers.toMultimap()
            val errBody = try {
                responseBody.bytes()
            } catch (_: Throwable) {
                ByteArray(0)
            }
            closeConnectionQuietly()
            val cause = if (responseCode == 416) {
                androidx.media3.datasource.DataSourceException(
                    PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE
                )
            } else {
                null
            }
            throw HttpDataSource.InvalidResponseCodeException(
                responseCode,
                resp.message,
                cause,
                headers,
                dataSpec,
                errBody
            )
        }

        // Verify byte offset honored by server/proxy so range seeks never decode byte 0 as target offset.
        val bytesToSkip = when {
            responseCode == 206 && dataSpec.position > 0L -> {
                val rangeStart = Factory.parseContentRangeStart(resp.header("Content-Range"))
                when {
                    rangeStart == null -> 0L
                    rangeStart == dataSpec.position -> 0L
                    rangeStart < dataSpec.position -> (dataSpec.position - rangeStart)
                    else -> {
                        closeConnectionQuietly()
                        throw HttpDataSource.HttpDataSourceException(
                            "Server returned Content-Range starting at $rangeStart after requested position ${dataSpec.position}",
                            androidx.media3.datasource.DataSourceException(
                                PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE
                            ),
                            dataSpec,
                            PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                            HttpDataSource.HttpDataSourceException.TYPE_OPEN
                        )
                    }
                }
            }
            responseCode == 200 && dataSpec.position != 0L -> {
                if (dataSpec.position > Factory.MAX_SAFE_HTTP_SKIP_BYTES) {
                    closeConnectionQuietly()
                    throw HttpDataSource.HttpDataSourceException(
                        "Server ignored Range header (HTTP 200) for seek offset ${dataSpec.position}",
                        androidx.media3.datasource.DataSourceException(
                            PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE
                        ),
                        dataSpec,
                        PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                        HttpDataSource.HttpDataSourceException.TYPE_OPEN
                    )
                }
                dataSpec.position
            }
            else -> 0L
        }

        if (bytesToSkip > Factory.MAX_SAFE_HTTP_SKIP_BYTES) {
            closeConnectionQuietly()
            throw HttpDataSource.HttpDataSourceException(
                "Server returned offset requiring excessive skip ($bytesToSkip bytes)",
                androidx.media3.datasource.DataSourceException(
                    PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE
                ),
                dataSpec,
                PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                HttpDataSource.HttpDataSourceException.TYPE_OPEN
            )
        }

        val contentLength = responseBody.contentLength()
        bytesToRead = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            dataSpec.length
        } else if (contentLength != -1L) {
            (contentLength - bytesToSkip).coerceAtLeast(0L)
        } else {
            C.LENGTH_UNSET.toLong()
        }

        responseByteStream = responseBody.byteStream()
        opened = true
        transferStarted(dataSpec)

        if (bytesToSkip > 0L) {
            try {
                skipFully(bytesToSkip, dataSpec)
            } catch (e: HttpDataSource.HttpDataSourceException) {
                close()
                throw e
            }
        }

        return bytesToRead
    }

    @Throws(HttpDataSource.HttpDataSourceException::class)
    private fun executeCall(
        request: Request,
        dataSpec: DataSpec,
        useNoCookies: Boolean = false
    ): Response {
        val activeClient = if (useNoCookies) noCookieClient else client
        return try {
            activeClient.newCall(request).execute()
        } catch (e: IOException) {
            throw HttpDataSource.HttpDataSourceException.createForIOException(
                e,
                dataSpec,
                HttpDataSource.HttpDataSourceException.TYPE_OPEN
            )
        }
    }

    private fun hasConfiguredHeader(headerName: String): Boolean {
        val defHas = defaultRequestProperties?.snapshot?.keys?.any { it.equals(headerName, ignoreCase = true) } == true
        val reqHas = requestProperties.snapshot.keys.any { it.equals(headerName, ignoreCase = true) }
        val specHas = dataSpec?.httpRequestHeaders?.keys?.any { it.equals(headerName, ignoreCase = true) } == true
        return defHas || reqHas || specHas
    }

    private fun tryRecoverFromForbidden(
        dataSpec: DataSpec,
        hadRefererHeader: Boolean,
        initialFailedResponse: Response
    ): Response? {
        if (dataSpec.httpBody != null || (dataSpec.httpMethod != DataSpec.HTTP_METHOD_GET && dataSpec.httpMethod != DataSpec.HTTP_METHOD_HEAD)) {
            return null
        }
        val url = initialFailedResponse.request.url
        val portSuffix = if (url.port > 0 && url.port != 80 && url.port != 443) ":${url.port}" else ""
        val originBase = "${url.scheme}://${url.host}$portSuffix"
        val originReferer = "$originBase/"

        val desktopChromeUa =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

        val profiles = if (!hadRefererHeader) {
            listOf(
                // Profile 1: Same-origin Referer + Origin + Desktop Chrome UA (bypass hotlink/mobile WAF 403)
                Triple(desktopChromeUa, originReferer, originBase),
                // Profile 2: Clean minimal headers without Referer/Origin/Cookies (for signed S3/GCS/CDN buckets)
                Triple("ExoPlayerLib/2.19.1 (Linux;Android 14)", "", "")
            )
        } else {
            listOf(
                // Profile 1: Strip mismatched Referer/Origin and cookies
                Triple(desktopChromeUa, "", ""),
                // Profile 2: Use stream host origin as Referer/Origin
                Triple(desktopChromeUa, originReferer, originBase)
            )
        }

        var latestResponse: Response = initialFailedResponse
        for ((ua, ref, orig) in profiles) {
            try {
                latestResponse.close()
            } catch (_: Throwable) {}
            val retryReq = buildRequest(
                dataSpec = dataSpec,
                overrideUserAgent = ua,
                overrideReferer = ref,
                overrideOrigin = orig,
                stripReferer = ref.isBlank()
            )
            val candidateResp = try {
                noCookieClient.newCall(retryReq).execute()
            } catch (_: Throwable) {
                return null
            }
            if (candidateResp.isSuccessful) {
                return candidateResp
            }
            latestResponse = candidateResp
            if (candidateResp.code != 403 && candidateResp.code != 401) {
                break
            }
        }
        return latestResponse
    }

    @Throws(HttpDataSource.HttpDataSourceException::class)
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val activeSpec = this.dataSpec ?: DataSpec(Uri.EMPTY)
        return try {
            readInternal(buffer, offset, length)
        } catch (e: IOException) {
            throw HttpDataSource.HttpDataSourceException.createForIOException(
                e,
                activeSpec,
                HttpDataSource.HttpDataSourceException.TYPE_READ
            )
        }
    }

    override fun close() {
        if (opened) {
            opened = false
            transferEnded()
        }
        closeConnectionQuietly()
        dataSpec = null
    }

    private fun buildRequest(
        dataSpec: DataSpec,
        overrideUserAgent: String? = null,
        overrideReferer: String? = null,
        overrideOrigin: String? = null,
        stripReferer: Boolean = false
    ): Request {
        val builder = Request.Builder().url(dataSpec.uri.toString())

        val headers = HashMap<String, String>()
        defaultRequestProperties?.snapshot?.let { headers.putAll(it) }
        headers.putAll(requestProperties.snapshot)
        dataSpec.httpRequestHeaders.forEach { (k, v) -> headers[k] = v }

        if (stripReferer) {
            headers.keys.filter {
                it.equals("Referer", ignoreCase = true) || it.equals("Origin", ignoreCase = true)
            }.forEach { headers.remove(it) }
        }

        headers.forEach { (key, value) ->
            builder.header(key, value)
        }

        val effectiveUa = overrideUserAgent ?: userAgent
        if (overrideUserAgent != null || (!headers.keys.any { it.equals("User-Agent", ignoreCase = true) } && effectiveUa.isNotBlank())) {
            builder.header("User-Agent", effectiveUa)
        }
        if (!overrideReferer.isNullOrBlank()) {
            builder.header("Referer", overrideReferer)
        }
        if (!overrideOrigin.isNullOrBlank()) {
            builder.header("Origin", overrideOrigin)
        }
        if (!headers.keys.any { it.equals("Accept", ignoreCase = true) }) {
            builder.header("Accept", "*/*")
        }
        if (!headers.keys.any { it.equals("Accept-Language", ignoreCase = true) }) {
            builder.header("Accept-Language", "en-US,en;q=0.9")
        }

        val position = dataSpec.position
        val length = dataSpec.length
        if (position != 0L || length != C.LENGTH_UNSET.toLong()) {
            val rangeEnd = if (length != C.LENGTH_UNSET.toLong()) (position + length - 1).toString() else ""
            builder.header("Range", "bytes=$position-$rangeEnd")
        }

        if (!dataSpec.isFlagSet(DataSpec.FLAG_ALLOW_GZIP)) {
            builder.header("Accept-Encoding", "identity")
        }

        val method = dataSpec.httpMethodString
        val bodyBytes = dataSpec.httpBody
        val requestBody = when {
            bodyBytes != null -> bodyBytes.toRequestBody("application/octet-stream".toMediaTypeOrNull())
            method == "POST" || method == "PUT" -> ByteArray(0).toRequestBody(null)
            else -> null
        }
        builder.method(method, requestBody)
        return builder.build()
    }

    @Throws(HttpDataSource.HttpDataSourceException::class)
    private fun skipFully(bytesToSkipInput: Long, dataSpec: DataSpec) {
        var remaining = bytesToSkipInput
        val stream = responseByteStream ?: return
        val skipBuffer = ByteArray(64 * 1024)
        while (remaining > 0L) {
            if (Thread.currentThread().isInterrupted) {
                throw HttpDataSource.HttpDataSourceException(
                    InterruptedIOException(),
                    dataSpec,
                    PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                    HttpDataSource.HttpDataSourceException.TYPE_OPEN
                )
            }
            val toRead = min(remaining, skipBuffer.size.toLong()).toInt()
            val read = try {
                stream.read(skipBuffer, 0, toRead)
            } catch (e: IOException) {
                throw HttpDataSource.HttpDataSourceException.createForIOException(
                    e,
                    dataSpec,
                    HttpDataSource.HttpDataSourceException.TYPE_OPEN
                )
            }
            if (read == -1) {
                throw HttpDataSource.HttpDataSourceException(
                    EOFException(),
                    dataSpec,
                    PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                    HttpDataSource.HttpDataSourceException.TYPE_OPEN
                )
            }
            remaining -= read
            bytesTransferred(read)
        }
    }

    @Throws(IOException::class)
    private fun readInternal(buffer: ByteArray, offset: Int, length: Int): Int {
        var toRead = length
        if (bytesToRead != C.LENGTH_UNSET.toLong()) {
            val bytesRemaining = bytesToRead - bytesRead
            if (bytesRemaining <= 0L) {
                return C.RESULT_END_OF_INPUT
            }
            toRead = min(toRead.toLong(), bytesRemaining).toInt()
        }
        val stream = responseByteStream ?: return C.RESULT_END_OF_INPUT
        val read = stream.read(buffer, offset, toRead)
        if (read == -1) {
            return C.RESULT_END_OF_INPUT
        }
        bytesRead += read
        bytesTransferred(read)
        return read
    }

    private fun closeConnectionQuietly() {
        try {
            responseByteStream?.close()
        } catch (_: Throwable) {}
        try {
            response?.close()
        } catch (_: Throwable) {}
        responseByteStream = null
        response = null
    }

    class Factory(
        private val client: OkHttpClient = createDefaultClient()
    ) : HttpDataSource.Factory {

        private val defaultRequestProperties = HttpDataSource.RequestProperties()
        private var userAgent: String = com.example.util.MediaUrlResolver.BROWSER_USER_AGENT

        fun setUserAgent(userAgent: String): Factory {
            this.userAgent = userAgent
            return this
        }

        override fun setDefaultRequestProperties(defaultRequestProperties: Map<String, String>): HttpDataSource.Factory {
            this.defaultRequestProperties.clearAndSet(defaultRequestProperties)
            return this
        }

        override fun createDataSource(): HttpDataSource {
            return OkHttpStreamDataSource(
                client = client,
                userAgent = userAgent,
                defaultRequestProperties = defaultRequestProperties
            )
        }

        companion object {
            internal const val MAX_SAFE_HTTP_SKIP_BYTES = 8L * 1024L * 1024L // 8 MB

            internal fun parseContentRangeStart(header: String?): Long? {
                if (header.isNullOrBlank()) return null
                val match = Regex("""bytes\s+(\d+)-\d+/(?:\d+|\*)""", RegexOption.IGNORE_CASE)
                    .find(header.trim()) ?: return null
                return match.groupValues[1].toLongOrNull()
            }

            fun createDefaultClient(): OkHttpClient {
                val cookieStore = ConcurrentHashMap<String, List<Cookie>>()
                val sessionCookieJar = object : CookieJar {
                    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                        if (cookies.isEmpty()) return
                        val key = url.topPrivateDomain() ?: url.host
                        val existing = cookieStore[key].orEmpty().associateBy { "${it.name}@${it.path}" }.toMutableMap()
                        cookies.forEach { cookie ->
                            existing["${cookie.name}@${cookie.path}"] = cookie
                        }
                        cookieStore[key] = existing.values.toList()
                    }

                    override fun loadForRequest(url: HttpUrl): List<Cookie> {
                        val key = url.topPrivateDomain() ?: url.host
                        val now = System.currentTimeMillis()
                        return cookieStore[key].orEmpty().filter { it.expiresAt >= now && it.matches(url) }
                    }
                }
                val dispatcher = Dispatcher().apply {
                    maxRequests = 96
                    maxRequestsPerHost = 24
                }
                return OkHttpClient.Builder()
                    .dispatcher(dispatcher)
                    .connectionPool(ConnectionPool(32, 5, TimeUnit.MINUTES))
                    .dns(XtreamNetworkClient.resilientDns)
                    .cookieJar(sessionCookieJar)
                    .connectTimeout(6, TimeUnit.SECONDS)
                    .readTimeout(12, TimeUnit.SECONDS)
                    .writeTimeout(10, TimeUnit.SECONDS)
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .retryOnConnectionFailure(true)
                    .build()
            }
        }
    }
}
