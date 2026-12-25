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
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.DeviceEnv
import com.example.data.ResolvedEpisode
import com.example.data.ResolvedStream
import com.example.data.SourceSyncEngine
import com.example.data.UrlSecurity
import kotlinx.coroutines.delay
import org.json.JSONArray
import java.io.ByteArrayInputStream

private const val HOOK_NETWORK_JS = """
(function() {
  if (window.__cpHooked) return;
  window.__cpHooked = true;
  window.open = function() { return null; };
  window.alert = function() {};
  window.confirm = function() { return false; };
  window.prompt = function() { return null; };

  function isMedia(u) {
    if (!u || typeof u !== 'string') return false;
    return /\.(m3u8|mp4|mkv|webm|mpd)(\?|$|#)|master\.txt|format=hls|manifest\.m3u8|playlist\.m3u8|\/hls\//i.test(u)
      && !/\.jpg|\.jpeg|\.png|\.webp|\.gif|\.svg|\.css|\.js(\?|$)|doubleclick|googlesyndication|popads|vast|preroll|sprite|favicon/i.test(u);
  }
  function reportUrl(raw) {
    if (!raw || typeof raw !== 'string') return;
    var u = raw.replace(/\\\//g, '/');
    if (u.startsWith('//')) u = 'https:' + u;
    if (isMedia(u) && window.CinePulseStreamBridge) {
      try { window.CinePulseStreamBridge.onMediaFound(u, window.location.href); } catch (_) {}
    }
  }
  function scanPayload(text) {
    if (!text || typeof text !== 'string' || text.length > 200000) return;
    var unesc = text.replace(/\\\//g, '/');
    var re = /(https?:\/\/[^"'\s<>()]+?(?:\.m3u8|\.mp4|\.mkv|\.webm|\.mpd|master\.txt|playlist\.m3u8)(?:\?[^"'\s<>()]*)?)/ig;
    var m;
    while ((m = re.exec(unesc)) !== null) {
      reportUrl(m[1]);
    }
  }

  try {
    var origFetch = window.fetch;
    if (origFetch) {
      window.fetch = function() {
        var reqUrl = '';
        try {
          reqUrl = (typeof arguments[0] === 'string') ? arguments[0] : (arguments[0] && arguments[0].url) || '';
          reportUrl(reqUrl);
        } catch (_) {}
        return origFetch.apply(this, arguments).then(function(resp) {
          try {
            reportUrl(resp.url || reqUrl);
            var ct = (resp.headers && resp.headers.get('content-type')) || '';
            if (/json|text|mpegurl|plain/i.test(ct)) {
              resp.clone().text().then(scanPayload).catch(function() {});
            }
          } catch (_) {}
          return resp;
        });
      };
    }
  } catch (_) {}

  try {
    var origOpen = XMLHttpRequest.prototype.open;
    XMLHttpRequest.prototype.open = function(method, url) {
      try { reportUrl(url); } catch (_) {}
      this.addEventListener('load', function() {
        try {
          reportUrl(this.responseURL || '');
          if (!this.responseType || this.responseType === 'text') {
            scanPayload(this.responseText || '');
          }
        } catch (_) {}
      });
      return origOpen.apply(this, arguments);
    };
  } catch (_) {}
})();
"""

private const val HIDDEN_SNIFF_JS = """
(function() {
  try {
    var found = [];
    var seen = {};
    function pushUrl(u) {
      if (!u || typeof u !== 'string') return;
      if (u.startsWith('//')) u = 'https:' + u;
      if (!/^https?:\/\//i.test(u)) return;
      if (/\.jpg|\.jpeg|\.png|\.webp|\.gif|\.svg|\.css|\.js(\?|$)|doubleclick|googlesyndication|popads|vast|preroll|sprite|favicon|aliexpress/i.test(u)) return;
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

    // 4. Harvest live JS-rendered episodes (especially yomi.to anime watch pages & series lists)
    try {
      var loc = window.location.href || '';
      var eps = [];
      var epSeen = {};
      if (/yomi\./i.test(loc)) {
        var slugM = loc.match(/(https?:\/\/[^\/]+\/watch\/[^\/]+?)(?:\/(\d+))?\/?(?:\?.*)?$/i);
        var bodyText = (document.body && document.body.innerText) || '';
        var totalM = bodyText.match(/\bEP\s*\d+\s*\/\s*(\d{1,4})\b/i);
        var baseWatch = slugM ? slugM[1] : '';
        var totalEps = totalM ? Math.min(parseInt(totalM[1], 10) || 0, 500) : 0;
        var anchors = document.querySelectorAll('a[href*="/watch/"]');
        for (var a = 0; a < anchors.length && eps.length < 500; a++) {
          var href = (anchors[a].href || '').split('#')[0];
          if (baseWatch && href.indexOf(baseWatch + '/') === 0 && !epSeen[href]) {
            var numMatch = href.match(/\/(\d{1,4})\/?$/);
            if (numMatch) {
              epSeen[href] = true;
              eps.push({label: 'EP ' + numMatch[1], url: href, season: 'Season 1'});
            }
          }
        }
        if (baseWatch && totalEps > eps.length) {
          for (var n = 1; n <= totalEps; n++) {
            var uEp = baseWatch + '/' + n;
            if (!epSeen[uEp]) {
              epSeen[uEp] = true;
              eps.push({label: 'EP ' + n, url: uEp, season: 'Season 1'});
            }
          }
        }
      } else {
        var epNodes = document.querySelectorAll('.episodelist a[href], .eplister a[href], .episodes a[href], .season-episodes a[href]');
        for (var x = 0; x < epNodes.length && eps.length < 200; x++) {
          var eh = (epNodes[x].href || '').split('#')[0];
          var elab = (epNodes[x].innerText || epNodes[x].textContent || '').replace(/\s+/g, ' ').trim();
          if (eh && elab.length >= 1 && !epSeen[eh]) {
            epSeen[eh] = true;
            eps.push({label: elab.slice(0, 48), url: eh, season: 'Season 1'});
          }
        }
      }
      if (eps.length > 0 && window.CinePulseStreamBridge) {
        eps.sort(function(p, q) {
          var mp = (p.label.match(/\d+/) || [999999])[0];
          var mq = (q.label.match(/\d+/) || [999999])[0];
          return parseInt(mp, 10) - parseInt(mq, 10);
        });
        window.CinePulseStreamBridge.onEpisodesFound(JSON.stringify(eps));
      }
    } catch (_) {}

    if (found.length > 0) {
      if (window.CinePulseStreamBridge) {
        window.CinePulseStreamBridge.onMediaFound(found[0], window.location.href);
      }
      return;
    }

    // 5. Gently trigger real play buttons inside player frames (never external/telegram/ad links)
    var playSelectors = [
      '.vjs-big-play-button', '.plyr__control--overlaid', '.jw-display-icon-container',
      '.play-button', '.play-btn', '#play-btn', '#player-play',
      'button[aria-label*="play" i]', '.btn-play', '.start-play'
    ];
    for (var p = 0; p < playSelectors.length; p++) {
      var btn = document.querySelector(playSelectors[p]);
      if (btn) {
        var parentA = btn.closest('a[href]');
        if (parentA && /t\.me|telegram|whatsapp|facebook|twitter|ad|bet|pop|aliexpress/i.test(parentA.href || '')) continue;
        try { btn.click(); break; } catch (_) {}
      }
    }

    // 6. Find child player iframe (so sniffer can capture direct stream OR hand isolated iframe to clean player!)
    var iframes = document.querySelectorAll('iframe');
    for (var k = 0; k < iframes.length; k++) {
      var f = iframes[k];
      var src = f.src || f.getAttribute('data-src') || f.getAttribute('data-litespeed-src') || '';
      if (!src || src.startsWith('about:') || src.startsWith('data:')) continue;
      if (/youtube|youtu\.be|facebook|twitter|instagram|recaptcha|cloudflare|disqus|google|aliexpress|popads|adsterra/i.test(src)) continue;
      if (src.startsWith('//')) src = 'https:' + src;
      if (/^https?:\/\//i.test(src) && window.CinePulseStreamBridge) {
        window.CinePulseStreamBridge.onChildEmbed(src, window.location.href);
        break;
      }
    }
  } catch (err) {}
})();
"""

private class StreamSniffBridge(
    private val onFound: (streamUrl: String, pageUrl: String) -> Unit,
    private val onEmbed: (embedUrl: String, referer: String) -> Unit,
    private val onEpisodes: (json: String) -> Unit,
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

    @JavascriptInterface
    fun onEpisodesFound(json: String) {
        if (json.length > 150_000) return
        onEpisodes(json)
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
 * Full-viewport background WebView stream & episode extractor rendered strictly underneath
 * the opaque poster layer (never visible to the user, never throttled to 1px!).
 * 1) Hooks fetch/XHR and intercepts live .m3u8/.mp4/.mkv/.mpd streams + Cookies + Referer.
 * 2) Harvests real JS-rendered episodes for Anime (yomi.to) & Web Series (hdplay4u.net).
 * 3) Reports any isolated external video player iframe URL as a clean ad-blocked fallback
 *    when a provider uses blob: MSE instead of a bare stream URL.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HiddenStreamSniffer(
    candidateUrls: List<String>,
    initialReferer: String,
    adShieldEnabled: Boolean,
    onStreamCaptured: (ResolvedStream) -> Unit,
    onEmbedDiscovered: (embedUrl: String, referer: String) -> Unit = { _, _ -> },
    onEpisodesDiscovered: (List<ResolvedEpisode>) -> Unit = {},
    onExhausted: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
    var bestFallbackEmbed by remember(safeQueue) { mutableStateOf<Pair<String, String>?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val currentOnCaptured by rememberUpdatedState(onStreamCaptured)
    val currentOnEmbedDiscovered by rememberUpdatedState(onEmbedDiscovered)
    val currentOnEpisodesDiscovered by rememberUpdatedState(onEpisodesDiscovered)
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
            val fb = bestFallbackEmbed
            if (fb != null) {
                currentOnEmbedDiscovered(fb.first, fb.second)
            } else {
                currentOnExhausted()
            }
        }
    }

    LaunchedEffect(activeUrl, isFinished) {
        if (isFinished) return@LaunchedEffect
        delay(800L)
        repeat(8) {
            if (isFinished || hasCaptured) return@LaunchedEffect
            try {
                webViewRef?.evaluateJavascript(HOOK_NETWORK_JS, null)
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
        modifier = modifier.alpha(0.01f),
        factory = { ctx ->
            try {
                WebView(ctx).apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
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
                                    if (!isFinished && !hasCaptured) {
                                        // Save real external player iframe as clean ad-blocked fallback
                                        if (!UrlSecurity.isCatalogWebsiteHost(embedUrl) && bestFallbackEmbed == null) {
                                            bestFallbackEmbed = embedUrl to ref.ifBlank { activeUrl }
                                        }
                                        if (embedUrl !in visitedEmbeds && visitedEmbeds.size < 6) {
                                            visitedEmbeds = visitedEmbeds + embedUrl
                                            activeReferer = ref.ifBlank { activeUrl }
                                            activeUrl = embedUrl
                                        }
                                    }
                                }
                            },
                            onEpisodes = { json ->
                                post {
                                    try {
                                        val arr = JSONArray(json)
                                        val parsed = ArrayList<ResolvedEpisode>(arr.length())
                                        for (i in 0 until arr.length()) {
                                            val obj = arr.optJSONObject(i) ?: continue
                                            val u = UrlSecurity.normalizeAndValidateHttpUrl(obj.optString("url")) ?: continue
                                            val lbl = obj.optString("label").trim().take(48)
                                            if (lbl.isNotBlank()) {
                                                parsed.add(
                                                    ResolvedEpisode(
                                                        label = lbl,
                                                        pageUrl = u,
                                                        seasonLabel = obj.optString("season", "Season 1").ifBlank { "Season 1" },
                                                    ),
                                                )
                                            }
                                        }
                                        if (parsed.isNotEmpty()) {
                                            currentOnEpisodesDiscovered(parsed)
                                        }
                                    } catch (_: Throwable) {
                                        // Ignore malformed list
                                    }
                                }
                            },
                        ),
                        "CinePulseStreamBridge",
                    )

                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                            super.onPageStarted(view, url, favicon)
                            try {
                                view?.evaluateJavascript(HOOK_NETWORK_JS, null)
                            } catch (_: Throwable) {
                                // Ignore
                            }
                        }

                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): WebResourceResponse? {
                            val reqUrl = request?.url?.toString() ?: return null
                            if (currentAdShield && UrlSecurity.isAdOrPopupUrl(reqUrl)) {
                                return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                            }
                            // Only block heavy image files — keep CSS & JS intact so players hydrate properly!
                            val lowerPath = reqUrl.lowercase().substringBefore('?')
                            if (!UrlSecurity.isDirectVideoStreamUrl(reqUrl) &&
                                (lowerPath.endsWith(".png") || lowerPath.endsWith(".jpg") ||
                                    lowerPath.endsWith(".jpeg") || lowerPath.endsWith(".webp") ||
                                    lowerPath.endsWith(".gif") || lowerPath.endsWith(".avif") ||
                                    lowerPath.endsWith(".ico"))
                            ) {
                                return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                            }
                            if (UrlSecurity.isDirectVideoStreamUrl(reqUrl)) {
                                val refHeader = request.requestHeaders["Referer"]
                                    ?: request.requestHeaders["referer"]
                                    ?: activeUrl
                                post { captureStream(reqUrl, refHeader) }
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
                                view?.evaluateJavascript(HOOK_NETWORK_JS, null)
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
