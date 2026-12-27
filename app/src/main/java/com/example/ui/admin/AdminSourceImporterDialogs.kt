package com.example.ui.admin

import android.annotation.SuppressLint
import android.net.http.SslError
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.VideoSourceType
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamBlack
import com.example.ui.theme.XtreamBorder
import com.example.ui.theme.XtreamGoldLight
import com.example.ui.theme.XtreamSurfaceCard
import com.example.ui.theme.XtreamTextMuted
import com.example.ui.theme.XtreamTextPrimary
import com.example.ui.theme.XtreamTextSecondary
import com.example.util.InstalledAppEntry
import com.example.util.MediaUrlResolver
import com.example.util.PlaybackRouter
import java.io.ByteArrayInputStream

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

private fun applyGrabberBrowserMode(view: WebView?, desktop: Boolean) {
    if (view == null) return
    try {
        view.settings.userAgentString = if (desktop) DESKTOP_USER_AGENT else MediaUrlResolver.BROWSER_USER_AGENT
        view.settings.useWideViewPort = true
        view.settings.loadWithOverviewMode = true
        view.settings.builtInZoomControls = desktop
        view.settings.displayZoomControls = false
        view.settings.textZoom = if (desktop) 85 else 100
    } catch (_: Throwable) {}
}

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun AdminWebGrabberDialog(
    initialUrl: String,
    onDismiss: () -> Unit,
    onSelectUrl: (url: String, detectedType: VideoSourceType) -> Unit
) {
    val startUrl = remember(initialUrl) {
        val norm = MediaUrlResolver.normalizeUriOrPath(initialUrl)
        if (norm.startsWith("http://", ignoreCase = true) || norm.startsWith("https://", ignoreCase = true)) {
            norm
        } else {
            "https://archive.org/details/movies"
        }
    }
    var addressInput by remember { mutableStateOf(startUrl) }
    var currentPageUrl by remember { mutableStateOf(startUrl) }
    var isLoading by remember { mutableStateOf(true) }
    var pageErrorMessage by remember { mutableStateOf<String?>(null) }
    var webViewInitError by remember { mutableStateOf<String?>(null) }
    var isDesktopMode by remember { mutableStateOf(false) }
    val latestIsDesktopMode by rememberUpdatedState(isDesktopMode)
    var blockedAdsCount by remember { mutableStateOf(0) }
    val detectedStreams = remember { mutableStateListOf<String>() }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun recordDetectedStream(candidate: String) {
        val clean = candidate.trim()
        if (PlaybackRouter.isExtractableStreamUrl(clean) && !detectedStreams.contains(clean)) {
            // Put adaptive HLS (.m3u8) and MP4 first
            if (clean.contains(".m3u8", ignoreCase = true)) {
                detectedStreams.add(0, clean)
            } else {
                detectedStreams.add(clean)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                val wv = webViewRef
                webViewRef = null
                if (wv != null) {
                    (wv.parent as? ViewGroup)?.removeView(wv)
                    wv.stopLoading()
                    wv.loadUrl("about:blank")
                    wv.destroy()
                }
            } catch (_: Throwable) {
                webViewRef = null
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp)
                .testTag("admin_web_grabber_dialog"),
            shape = RoundedCornerShape(16.dp),
            color = XtreamBlack,
            border = BorderStroke(1.dp, XtreamBorder)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header & Address Bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(XtreamSurfaceCard)
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Language,
                                contentDescription = null,
                                tint = XtreamAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = "Ad-Free Stream Grabber",
                                    color = XtreamGoldLight,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = if (blockedAdsCount > 0) "Shield Active • $blockedAdsCount ads/popups blocked" else "Popup & Ad Blocker Active",
                                    color = LiveGreen,
                                    fontSize = 10.sp
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    if (webViewRef?.canGoBack() == true) webViewRef?.goBack()
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { webViewRef?.reload() },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Reload", tint = XtreamAmber, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("admin_web_grabber_close_btn")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFFFF6961), modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = addressInput,
                            onValueChange = { addressInput = it },
                            singleLine = true,
                            label = { Text("Website URL", fontSize = 11.sp) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_web_grabber_url_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = XtreamAmber,
                                unfocusedBorderColor = XtreamBorder,
                                focusedTextColor = XtreamTextPrimary,
                                unfocusedTextColor = XtreamTextPrimary
                            )
                        )
                        Button(
                            onClick = {
                                val normalized = MediaUrlResolver.normalizeUriOrPath(addressInput)
                                if (normalized.startsWith("http://", ignoreCase = true) ||
                                    normalized.startsWith("https://", ignoreCase = true)
                                ) {
                                    currentPageUrl = normalized
                                    webViewRef?.loadUrl(normalized)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = XtreamAmber, contentColor = Color.Black),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("admin_web_grabber_go_btn")
                        ) {
                            Text("Go", fontWeight = FontWeight.Bold, color = Color.Black)
                        }
                    }

                    if (isLoading) {
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(3.dp),
                            color = XtreamAmber,
                            trackColor = Color(0xFF282319)
                        )
                    }

                    val activeErr = pageErrorMessage
                    if (!activeErr.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_web_grabber_error_banner"),
                            color = Color(0xFF2E1A18),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(0.8.dp, Color(0xFFFF6961).copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = activeErr,
                                    color = Color(0xFFFFB4AB),
                                    fontSize = 11.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                TextButton(
                                    onClick = {
                                        pageErrorMessage = null
                                        webViewRef?.reload()
                                    },
                                    modifier = Modifier.testTag("admin_web_grabber_retry_btn")
                                ) {
                                    Text("Retry", color = XtreamAmber, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                val target = currentPageUrl.ifBlank { addressInput }.trim()
                                if (target.isNotBlank()) {
                                    onSelectUrl(target, VideoSourceType.WEB_EMBED)
                                }
                            },
                            border = BorderStroke(1.dp, XtreamAmber),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("admin_grab_current_page_btn")
                        ) {
                            Text(
                                text = "Use Page as Web Embed",
                                color = XtreamAmber,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Surface(
                            onClick = {
                                val next = !isDesktopMode
                                isDesktopMode = next
                                pageErrorMessage = null
                                val wv = webViewRef
                                if (wv != null) {
                                    applyGrabberBrowserMode(wv, next)
                                    val target = MediaUrlResolver.normalizeUriOrPath(currentPageUrl.ifBlank { addressInput })
                                    if (target.startsWith("http://", ignoreCase = true) ||
                                        target.startsWith("https://", ignoreCase = true)
                                    ) {
                                        wv.loadUrl(target)
                                    } else {
                                        wv.reload()
                                    }
                                }
                            },
                            shape = RoundedCornerShape(24.dp),
                            color = if (isDesktopMode) XtreamAmber.copy(alpha = 0.2f) else Color(0xFF18181E),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isDesktopMode) XtreamAmber else XtreamBorder
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .semantics {
                                    contentDescription = if (isDesktopMode) {
                                        "Desktop mode enabled. Tap to switch to mobile mode"
                                    } else {
                                        "Mobile mode enabled. Tap to switch to desktop mode"
                                    }
                                }
                                .testTag("admin_web_grabber_desktop_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isDesktopMode) {
                                        Icons.Default.DesktopWindows
                                    } else {
                                        Icons.Default.PhoneAndroid
                                    },
                                    contentDescription = null,
                                    tint = if (isDesktopMode) XtreamAmber else XtreamTextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Desktop",
                                    color = if (isDesktopMode) XtreamGoldLight else XtreamTextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Detected Media Streams Tray
                if (detectedStreams.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF132419))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("admin_grabbed_streams_list")
                    ) {
                        Text(
                            text = "Detected Video Streams (${detectedStreams.size}) — Tap to Grab",
                            color = LiveGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 140.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(detectedStreams) { idx, streamUrl ->
                                Surface(
                                    onClick = { onSelectUrl(streamUrl, VideoSourceType.DIRECT_URL) },
                                    color = Color(0xFF1A2F22),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(0.8.dp, LiveGreen.copy(alpha = 0.55f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_grabbed_stream_item_$idx")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayCircle,
                                            contentDescription = null,
                                            tint = LiveGreen,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = streamUrl,
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "GRAB",
                                            color = LiveGreen,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Embedded Browser View
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val initError = webViewInitError
                    if (initError != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(XtreamBlack)
                                .padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Language,
                                contentDescription = null,
                                tint = XtreamAmber,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Embedded Browser Unavailable",
                                color = XtreamTextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = initError,
                                color = XtreamTextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    } else {
                        AndroidView(
                            factory = { ctx ->
                                try {
                                    WebView(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        settings.mediaPlaybackRequiresUserGesture = true
                                        settings.setSupportMultipleWindows(false)
                                        settings.javaScriptCanOpenWindowsAutomatically = false
                                        settings.allowFileAccess = false
                                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                        applyGrabberBrowserMode(this, latestIsDesktopMode)
                                        addJavascriptInterface(
                                            object {
                                                @JavascriptInterface
                                                fun onMediaFound(rawUrl: String?) {
                                                    val candidate = rawUrl?.trim().orEmpty()
                                                    if (candidate.isNotBlank()) {
                                                        post { recordDetectedStream(candidate) }
                                                    }
                                                }
                                            },
                                            "XtreamGrabber"
                                        )
                                        webChromeClient = object : WebChromeClient() {
                                            override fun onCreateWindow(
                                                view: WebView?,
                                                isDialog: Boolean,
                                                isUserGesture: Boolean,
                                                resultMsg: android.os.Message?
                                            ): Boolean {
                                                post { blockedAdsCount++ }
                                                return false
                                            }

                                            override fun onJsAlert(
                                                view: WebView?,
                                                url: String?,
                                                message: String?,
                                                result: android.webkit.JsResult?
                                            ): Boolean {
                                                result?.cancel()
                                                return true
                                            }

                                            override fun onJsConfirm(
                                                view: WebView?,
                                                url: String?,
                                                message: String?,
                                                result: android.webkit.JsResult?
                                            ): Boolean {
                                                result?.cancel()
                                                return true
                                            }
                                        }
                                        webViewClient = object : WebViewClient() {
                                            override fun shouldInterceptRequest(
                                                view: WebView?,
                                                request: WebResourceRequest?
                                            ): WebResourceResponse? {
                                                val reqUrl = request?.url?.toString().orEmpty()
                                                if (PlaybackRouter.isAdOrTrackerHost(reqUrl)) {
                                                    view?.post { blockedAdsCount++ }
                                                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                                                }
                                                if (PlaybackRouter.isExtractableStreamUrl(reqUrl)) {
                                                    view?.post { recordDetectedStream(reqUrl) }
                                                }
                                                return super.shouldInterceptRequest(view, request)
                                            }

                                            override fun onLoadResource(view: WebView?, url: String?) {
                                                super.onLoadResource(view, url)
                                                val resUrl = url.orEmpty()
                                                if (PlaybackRouter.isExtractableStreamUrl(resUrl)) {
                                                    view?.post { recordDetectedStream(resUrl) }
                                                }
                                            }

                                            override fun shouldOverrideUrlLoading(
                                                view: WebView?,
                                                request: WebResourceRequest?
                                            ): Boolean {
                                                val nextUrl = request?.url?.toString().orEmpty()
                                                if (PlaybackRouter.isAdOrTrackerHost(nextUrl)) {
                                                    view?.post { blockedAdsCount++ }
                                                    return true
                                                }
                                                return !nextUrl.startsWith("http://", ignoreCase = true) &&
                                                    !nextUrl.startsWith("https://", ignoreCase = true)
                                            }

                                            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                                isLoading = true
                                                pageErrorMessage = null
                                                if (!url.isNullOrBlank()) {
                                                    currentPageUrl = url
                                                    addressInput = url
                                                }
                                                try {
                                                    view?.evaluateJavascript(
                                                        """
                                                        (function(){
                                                          try {
                                                            window.open = function(){ return null; };
                                                            if (!window.__xtreamSniffed) {
                                                              window.__xtreamSniffed = true;
                                                              var origFetch = window.fetch;
                                                              if (origFetch) {
                                                                window.fetch = function() {
                                                                  try {
                                                                    var u = (typeof arguments[0] === 'string') ? arguments[0] : (arguments[0] && arguments[0].url);
                                                                    if (u) XtreamGrabber.onMediaFound(String(u));
                                                                  } catch(e){}
                                                                  return origFetch.apply(this, arguments);
                                                                };
                                                              }
                                                              var origXhrOpen = XMLHttpRequest.prototype.open;
                                                              XMLHttpRequest.prototype.open = function(method, url) {
                                                                try { if (url) XtreamGrabber.onMediaFound(String(url)); } catch(e){}
                                                                return origXhrOpen.apply(this, arguments);
                                                              };
                                                              var origPlay = HTMLMediaElement.prototype.play;
                                                              HTMLMediaElement.prototype.play = function() {
                                                                try {
                                                                  if (this.currentSrc) XtreamGrabber.onMediaFound(this.currentSrc);
                                                                  if (this.src) XtreamGrabber.onMediaFound(this.src);
                                                                } catch(e){}
                                                                return origPlay.apply(this, arguments);
                                                              };
                                                            }
                                                          } catch(e){}
                                                        })();
                                                        """.trimIndent(),
                                                        null
                                                    )
                                                } catch (_: Throwable) {}
                                            }

                                            override fun onPageFinished(view: WebView?, url: String?) {
                                                isLoading = false
                                                if (!url.isNullOrBlank()) {
                                                    currentPageUrl = url
                                                    addressInput = url
                                                }
                                                try {
                                                    val desktopViewportJs = if (latestIsDesktopMode) {
                                                        """
                                                        var vp = document.querySelector('meta[name="viewport"]');
                                                        if (vp) { vp.setAttribute('content', 'width=1280'); }
                                                        else if (document.head) {
                                                          vp = document.createElement('meta');
                                                          vp.name = 'viewport';
                                                          vp.content = 'width=1280';
                                                          document.head.appendChild(vp);
                                                        }
                                                        """.trimIndent()
                                                    } else {
                                                        ""
                                                    }
                                                    view?.evaluateJavascript(
                                                        """
                                                        (function(){
                                                          try {
                                                            window.open = function(){ return null; };
                                                            $desktopViewportJs
                                                            var style = document.getElementById('xtream-adblock-css') || document.createElement('style');
                                                            style.id = 'xtream-adblock-css';
                                                            style.innerHTML = '[id*="ad-"],[id*="ads-"],[class*="ad-banner"],[class*="popup"],[class*="popunder"],ins.adsbygoogle,iframe[src*="ads"],iframe[src*="doubleclick"]{display:none !important;visibility:hidden !important;pointer-events:none !important;}';
                                                            (document.head || document.documentElement).appendChild(style);
                                                            document.querySelectorAll('video, source, iframe').forEach(function(el){
                                                              if (el.src) XtreamGrabber.onMediaFound(el.src);
                                                              if (el.currentSrc) XtreamGrabber.onMediaFound(el.currentSrc);
                                                            });
                                                          } catch(e){}
                                                        })();
                                                        """.trimIndent(),
                                                        null
                                                    )
                                                } catch (_: Throwable) {}
                                            }

                                            override fun onReceivedError(
                                                view: WebView?,
                                                request: WebResourceRequest?,
                                                error: WebResourceError?
                                            ) {
                                                if (request?.isForMainFrame == true) {
                                                    isLoading = false
                                                    val desc = error?.description?.toString().orEmpty()
                                                    pageErrorMessage = if (desc.isNotBlank()) {
                                                        "Page load issue: $desc"
                                                    } else {
                                                        "Page could not be loaded cleanly. Check URL or tap Retry."
                                                    }
                                                }
                                            }

                                            override fun onReceivedHttpError(
                                                view: WebView?,
                                                request: WebResourceRequest?,
                                                errorResponse: WebResourceResponse?
                                            ) {
                                                if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 200) >= 400) {
                                                    isLoading = false
                                                    pageErrorMessage = "HTTP ${errorResponse?.statusCode} from website. You can still capture URL or Retry."
                                                }
                                            }

                                            override fun onReceivedSslError(
                                                view: WebView?,
                                                handler: SslErrorHandler?,
                                                error: SslError?
                                            ) {
                                                handler?.cancel()
                                                isLoading = false
                                                pageErrorMessage = "Blocked untrusted SSL certificate for security."
                                            }

                                            override fun onRenderProcessGone(
                                                view: WebView?,
                                                detail: RenderProcessGoneDetail?
                                            ): Boolean {
                                                isLoading = false
                                                pageErrorMessage = "Browser engine recovered from a page crash. Tap Go or Retry."
                                                return true
                                            }
                                        }
                                        loadUrl(startUrl)
                                        webViewRef = this
                                    }
                                } catch (t: Throwable) {
                                    isLoading = false
                                    webViewInitError = t.message?.takeIf { it.isNotBlank() }
                                        ?: "Android System WebView is unavailable or updating on this device. You can still paste a URL directly or use 'Use Page as Web Embed'."
                                    View(ctx)
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AdminInstalledAppsPickerDialog(
    onDismiss: () -> Unit,
    onAppSelected: (InstalledAppEntry) -> Unit
) {
    val context = LocalContext.current
    val apps = remember { PlaybackRouter.queryInstalledLauncherApps(context) }
    var search by remember { mutableStateOf("") }
    val filtered = remember(apps, search) {
        val q = search.trim()
        if (q.isBlank()) apps
        else apps.filter {
            it.appName.contains(q, ignoreCase = true) ||
                it.packageName.contains(q, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("admin_installed_apps_dialog"),
        containerColor = XtreamSurfaceCard,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Apps, contentDescription = null, tint = XtreamAmber, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Select Target App", fontWeight = FontWeight.Bold, color = XtreamTextPrimary)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Filter installed apps...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = XtreamAmber) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .testTag("admin_installed_apps_search")
                )
                if (filtered.isEmpty()) {
                    Text(
                        text = "No matching apps found. You can still type the package ID manually.",
                        color = XtreamTextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { it.packageName }) { app ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onAppSelected(app) }
                                    .testTag("admin_installed_app_${app.packageName}"),
                                color = Color(0xFF18181E),
                                border = BorderStroke(0.8.dp, XtreamBorder)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = app.appName,
                                        color = XtreamTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = app.packageName,
                                        color = XtreamTextMuted,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = XtreamTextSecondary)
            }
        }
    )
}
