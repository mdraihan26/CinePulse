package com.example.ui.components

import android.annotation.SuppressLint
import android.os.Build
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.DeviceEnv
import com.example.data.ResolvedStream
import com.example.data.SourceSyncEngine
import com.example.data.UrlSecurity
import kotlinx.coroutines.delay
import java.io.ByteArrayInputStream

private const val HIDDEN_SNIFF_JS = """
(function() {
  try {
    window.open = function() { return null; };
    window.alert = function() {};
    window.confirm = function() { return false; };
    window.prompt = function() { return null; };
    var found = [];
    var seen = {};
    function pushUrl(u) {
      if (!u || typeof u !== 'string') return;
      if (u.startsWith('//')) u = 'https:' + u;
      if (!/^https?:\/\//i.test(u)) return;
      if (/\.jpg|\.jpeg|\.png|\.webp|\.gif|\.svg|\.css|\.js(\?|$)|doubleclick|googlesyndication|popads|vast|preroll|sprite|favicon/i.test(u)) return;
      if (!seen[u]) {
        seen[u] = true;
        found.push(u);
      }
    }
    function isMedia(u) {
      return /\.(m3u8|mp4|mkv|webm|mpd)(\?|$|#)|master\.txt|format=hls|manifest\.m3u8|playlist\.m3u8|\/hls\//i.test(u);
    }

    // 1. Inspect <video> & <source> tags
    var videos = document.querySelectorAll('video');
    for (var i = 0; i < videos.length; i++) {
      var v = videos[i];
      if (v.currentSrc && isMedia(v.currentSrc)) pushUrl(v.currentSrc);
      if (v.src && isMedia(v.src)) pushUrl(v.src);
      var srcs = v.querySelectorAll('source[src]');
      for (var j = 0; j < srcs.length; j++) {
        if (srcs[j].src && isMedia(srcs[j].src)) pushUrl(srcs[j].src);
      }
    }

    // 2. Inspect Performance API entries (catches HLS/MP4 loaded via fetch/XHR)
    if (window.performance && window.performance.getEntriesByType) {
      var entries = window.performance.getEntriesByType('resource');
      for (var e = entries.length - 1; e >= 0; e--) {
        var name = entries[e].name || '';
        if (isMedia(name)) pushUrl(name);
      }
    }

    // 3. Scan inline scripts for plain or escaped direct stream links
    var scripts = document.querySelectorAll('script');
    var streamRe = /(https?:\\?\/\\?\/[^"'\s<>()]+?(?:\.m3u8|\.mp4|\.mkv|\.webm|\.mpd|master\.txt)(?:\?[^"'\s<>()]*)?)/ig;
    for (var s = 0; s < scripts.length; s++) {
      var txt = (scripts[s].textContent || '').replace(/\\\//g, '/');
      var m;
      while ((m = streamRe.exec(txt)) !== null) {
        if (isMedia(m[1])) pushUrl(m[1]);
      }
    }

    if (found.length > 0) {
      if (window.CinePulseStreamBridge) {
        window.CinePulseStreamBridge.onMediaFound(found[0], window.location.href);
      }
      return;
    }

    // 4. Gently trigger real play buttons inside player frames (never external/telegram/ad links)
    var playSelectors = [
      '.vjs-big-play-button', '.plyr__control--overlaid', '.jw-display-icon-container',
      '.play-button', '.play-btn', '#play-btn', '#player-play',
      'button[aria-label*="play" i]', '.fa-play', '.btn-play', '.start-play'
    ];
    for (var p = 0; p < playSelectors.length; p++) {
      var btn = document.querySelector(playSelectors[p]);
      if (btn) {
        var parentA = btn.closest('a[href]');
        if (parentA && /t\.me|telegram|whatsapp|facebook|twitter|ad|bet|pop/i.test(parentA.href || '')) continue;
        try { btn.click(); break; } catch (_) {}
      }
    }

    // 5. Find child player iframe (so sniffer can load it directly with Referer)
    var childFrames = [];
    var iframes = document.querySelectorAll('iframe');
    for (var k = 0; k < iframes.length; k++) {
      var f = iframes[k];
      var src = f.src || f.getAttribute('data-src') || f.getAttribute('data-litespeed-src') || '';
      if (!src || src.startsWith('about:') || src.startsWith('data:')) continue;
      if (/youtube|youtu\.be|facebook|twitter|instagram|recaptcha|cloudflare|disqus|google/i.test(src)) continue;
      if (/embed|player|stream|vid|play|cloud|wish|moon|dood|hub|fsl|zephyr|as-cdn|megaplay|kwik|trembed/i.test(src)) {
        childFrames.push(src);
      }
    }
    if (childFrames.length > 0 && window.CinePulseStreamBridge) {
      window.CinePulseStreamBridge.onChildEmbed(childFrames[0], window.location.href);
    }
  } catch (err) {}
})();
"""

private class StreamSniffBridge(
    private val onFound: (streamUrl: String, pageUrl: String) -> Unit,
    private val onEmbed: (embedUrl: String, referer: String) -> Unit,
) {
    @JavascriptInterface
    fun onMediaFound(streamUrl: String, pageUrl: String) {
        if (streamUrl.length > 2000) return
        if (!UrlSecurity.isSafeHttpUrl(streamUrl) || UrlSecurity.isAdOrPopupUrl(streamUrl)) return
        onFound(streamUrl, pageUrl)
    }

    @JavascriptInterface
    fun onChildEmbed(embedUrl: String, referer: String) {
        if (embedUrl.length > 2000) return
        if (!UrlSecurity.isSafeHttpUrl(embedUrl) || UrlSecurity.isAdOrPopupUrl(embedUrl)) return
        if (UrlSecurity.isTrailerOrSocialEmbedUrl(embedUrl)) return
        onEmbed(embedUrl, referer)
    }
}

private fun safeReleaseSnifferWebView(wv: WebView?) {
    if (wv == null) return
    try {
        wv.stopLoading()
        wv.onPause()
        wv.loadUrl("about:blank")
        wv.removeJavascriptInterface("CinePulseStreamBridge")
        (wv.parent as? ViewGroup)?.removeView(wv)
        wv.removeAllViews()
        wv.destroy()
    } catch (_: Throwable) {
        // Ignore already destroyed renderer
    }
}

/**
 * Completely invisible (1x1px, alpha 0) background WebView stream extractor.
 * Never renders any third-party website UI, logos, menus, or popups to the user!
 * Cycles through candidate embed/watch URLs, intercepts live .m3u8/.mp4/.mkv/.mpd network
 * requests + Cookies + Referer, and immediately hands the clean direct stream to Media3 ExoPlayer.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HiddenStreamSniffer(
    candidateUrls: List<String>,
    initialReferer: String,
    adShieldEnabled: Boolean,
    onStreamCaptured: (ResolvedStream) -> Unit,
    onExhausted: () -> Unit,
) {
    // Skip on headless emulators that lack GPU render nodes
    if (DeviceEnv.isEmulator() || candidateUrls.isEmpty()) {
        LaunchedEffect(candidateUrls) {
            onExhausted()
        }
        return
    }

    val safeQueue = remember(candidateUrls) {
        candidateUrls
            .mapNotNull { UrlSecurity.normalizeAndValidateHttpUrl(it) }
            .filter { !UrlSecurity.isAdOrPopupUrl(it) && !UrlSecurity.isTrailerOrSocialEmbedUrl(it) }
            .distinct()
            .take(4)
    }

    if (safeQueue.isEmpty()) {
        LaunchedEffect(Unit) { onExhausted() }
        return
    }

    var currentIndex by remember(safeQueue) { mutableIntStateOf(0) }
    var activeUrl by remember(safeQueue) { mutableStateOf(safeQueue.first()) }
    var activeReferer by remember(safeQueue) { mutableStateOf(initialReferer) }
    var lastLoadedUrl by remember(safeQueue) { mutableStateOf("") }
    var hasCaptured by remember(safeQueue) { mutableStateOf(false) }
    var isFinished by remember(safeQueue) { mutableStateOf(false) }
    var visitedEmbeds by remember(safeQueue) { mutableStateOf(setOf(safeQueue.first())) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val currentOnCaptured by rememberUpdatedState(onStreamCaptured)
    val currentOnExhausted by rememberUpdatedState(onExhausted)
    val currentAdShield by rememberUpdatedState(adShieldEnabled)

    fun captureStream(streamUrl: String, refUrl: String) {
        if (hasCaptured || isFinished) return
        val cleanStream = UrlSecurity.normalizeAndValidateHttpUrl(streamUrl) ?: return
        if (UrlSecurity.isAdOrPopupUrl(cleanStream) || !UrlSecurity.isDirectVideoStreamUrl(cleanStream)) return
        hasCaptured = true
        isFinished = true
        val origin = UrlSecurity.extractOrigin(refUrl).ifBlank { UrlSecurity.extractOrigin(activeUrl) }
        val cookies = try {
            val cm = CookieManager.getInstance()
            val streamCookies = cm.getCookie(cleanStream).orEmpty()
            val pageCookies = cm.getCookie(refUrl.ifBlank { activeUrl }).orEmpty()
            listOf(streamCookies, pageCookies).filter { it.isNotBlank() }.distinct().joinToString("; ")
        } catch (_: Throwable) {
            ""
        }
        val badge = UrlSecurity.detectStreamBadge(cleanStream)
        val resolved = ResolvedStream(
            label = "HD • $badge",
            serverName = "Auto",
            url = cleanStream,
            formatBadge = badge,
            qualityScore = 95,
            referer = origin,
            cookies = cookies,
            isDirectMedia = true,
            isHealthy = true,
        )
        safeReleaseSnifferWebView(webViewRef)
        webViewRef = null
        currentOnCaptured(resolved)
    }

    fun advanceOrFinish() {
        if (hasCaptured || isFinished) return
        val nextIdx = currentIndex + 1
        if (nextIdx < safeQueue.size) {
            currentIndex = nextIdx
            val nextUrl = safeQueue[nextIdx]
            visitedEmbeds = visitedEmbeds + nextUrl
            activeReferer = UrlSecurity.extractOrigin(nextUrl)
            activeUrl = nextUrl
        } else {
            isFinished = true
            safeReleaseSnifferWebView(webViewRef)
            webViewRef = null
            currentOnExhausted()
        }
    }

    // Fast per-candidate sniff loop: checks early at 750ms, polls up to 7 times (~8s max), stops instantly on capture
    LaunchedEffect(activeUrl, isFinished) {
        if (isFinished) return@LaunchedEffect
        delay(750L)
        repeat(7) {
            if (isFinished || hasCaptured) return@LaunchedEffect
            try {
                webViewRef?.evaluateJavascript(HIDDEN_SNIFF_JS, null)
            } catch (_: Throwable) {
                // Ignore transient eval issues
            }
            delay(1000L)
        }
        advanceOrFinish()
    }

    DisposableEffect(Unit) {
        onDispose {
            isFinished = true
            safeReleaseSnifferWebView(webViewRef)
            webViewRef = null
        }
    }

    if (isFinished) return

    AndroidView(
        modifier = Modifier
            .size(1.dp)
            .alpha(0f),
        factory = { ctx ->
            try {
                WebView(ctx).apply {
                    setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_WAIVED, true)
                    }
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        allowFileAccess = false
                        allowContentAccess = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        mediaPlaybackRequiresUserGesture = false
                        javaScriptCanOpenWindowsAutomatically = false
                        setSupportMultipleWindows(false)
                        loadsImagesAutomatically = false
                        blockNetworkImage = true
                        cacheMode = WebSettings.LOAD_DEFAULT
                        userAgentString = SourceSyncEngine.MOBILE_USER_AGENT
                    }
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                    addJavascriptInterface(
                        StreamSniffBridge(
                            onFound = { streamUrl, pageUrl ->
                                post { captureStream(streamUrl, pageUrl) }
                            },
                            onEmbed = { embedUrl, ref ->
                                post {
                                    if (!isFinished && !hasCaptured && embedUrl !in visitedEmbeds && visitedEmbeds.size < 8) {
                                        visitedEmbeds = visitedEmbeds + embedUrl
                                        activeReferer = ref.ifBlank { activeUrl }
                                        activeUrl = embedUrl
                                    }
                                }
                            },
                        ),
                        "CinePulseStreamBridge",
                    )

                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): WebResourceResponse? {
                            val reqUrl = request?.url?.toString() ?: return null
                            if ((currentAdShield && UrlSecurity.isAdOrPopupUrl(reqUrl)) ||
                                UrlSecurity.isBlockableHeavyAssetInSniffer(reqUrl)
                            ) {
                                return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                            }
                            if (UrlSecurity.isDirectVideoStreamUrl(reqUrl)) {
                                val refHeader = request.requestHeaders["Referer"]
                                    ?: request.requestHeaders["referer"]
                                    ?: activeUrl
                                post { captureStream(reqUrl, refHeader) }
                                // Abort downloading huge video bytes inside the hidden sniffer
                                return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                            }
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val reqUrl = request?.url?.toString() ?: return true
                            if (UrlSecurity.isDirectVideoStreamUrl(reqUrl)) {
                                post { captureStream(reqUrl, activeUrl) }
                                return true
                            }
                            if (!UrlSecurity.isSafeHttpUrl(reqUrl) ||
                                UrlSecurity.isAdOrPopupUrl(reqUrl) ||
                                UrlSecurity.isTrailerOrSocialEmbedUrl(reqUrl)
                            ) {
                                return true
                            }
                            return false
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            if (isFinished || hasCaptured) return
                            try {
                                view?.evaluateJavascript(HIDDEN_SNIFF_JS, null)
                            } catch (_: Throwable) {
                                // Ignore
                            }
                        }

                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: RenderProcessGoneDetail?,
                        ): Boolean {
                            safeReleaseSnifferWebView(view)
                            if (webViewRef === view) webViewRef = null
                            post { advanceOrFinish() }
                            return true
                        }
                    }

                    webChromeClient = object : WebChromeClient() {
                        override fun onCreateWindow(
                            view: WebView?,
                            isDialog: Boolean,
                            isUserGesture: Boolean,
                            resultMsg: Message?,
                        ): Boolean = false
                    }

                    webViewRef = this
                    lastLoadedUrl = activeUrl
                    val ref = activeReferer.ifBlank { UrlSecurity.extractOrigin(activeUrl) }
                    val headers = if (ref.isNotBlank()) mapOf("Referer" to "$ref/") else emptyMap()
                    if (headers.isNotEmpty()) loadUrl(activeUrl, headers) else loadUrl(activeUrl)
                }
            } catch (_: Throwable) {
                advanceOrFinish()
                View(ctx)
            }
        },
        update = { view ->
            if (!isFinished && !hasCaptured && view is WebView && lastLoadedUrl != activeUrl) {
                lastLoadedUrl = activeUrl
                val ref = activeReferer.ifBlank { UrlSecurity.extractOrigin(activeUrl) }
                val headers = if (ref.isNotBlank()) mapOf("Referer" to "$ref/") else emptyMap()
                if (headers.isNotEmpty()) view.loadUrl(activeUrl, headers) else view.loadUrl(activeUrl)
            }
        },
    )
}
