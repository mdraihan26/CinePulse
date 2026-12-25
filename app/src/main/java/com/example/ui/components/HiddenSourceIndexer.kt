package com.example.ui.components

import android.annotation.SuppressLint
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.SourceSyncEngine
import com.example.data.UrlSecurity
import kotlinx.coroutines.delay
import java.io.ByteArrayInputStream

private const val SILENT_HARVEST_JS = """
(function() {
  try {
    var results = [];
    var seen = {};
    var cardSelectors = [
      '.listupd article', '.bsx', '.bs', '.film-poster', '.anime-card',
      '.series-card', '.episode-card', '.TPost', '.TPostMv', 'article',
      '.movie-item', '.ml-item', '.flw-item', '.post', '.item', '.thumb',
      '.figure', '.poster', 'a[href*="/series/"]:has(img)',
      'a[href*="/epi/"]:has(img)', 'a[href*="/anime/"]:has(img)',
      'a[href*="/watch/"]:has(img)',
      'a[href]:has(img)'
    ];
    function bestPoster(el, anchor) {
      var img = el.querySelector('img') || (anchor ? anchor.querySelector('img') : null);
      if (img) {
        var attrs = ['data-lazy-src', 'data-src', 'data-original', 'data-ll-src', 'data-cfsrc', 'data-echo', 'data-bg', 'src'];
        for (var a = 0; a < attrs.length; a++) {
          var v = (img.getAttribute(attrs[a]) || '').trim();
          if (v && !v.startsWith('data:') && !/avatar|favicon|\.svg(\?|$)/i.test(v)) return v;
        }
        var ss = (img.getAttribute('data-srcset') || img.getAttribute('srcset') || '').trim();
        if (ss) {
          var parts = ss.split(',');
          for (var p = parts.length - 1; p >= 0; p--) {
            var u = parts[p].trim().split(/\s+/)[0];
            if (u && !u.startsWith('data:') && !/\.svg(\?|$)/i.test(u)) return u;
          }
        }
      }
      var styled = el.getAttribute('data-bg') || el.getAttribute('style') || '';
      var m = styled.match(/url\(['"]?(https?:\/\/[^'")]+)['"]?\)/i);
      if (m && m[1]) return m[1];
      var subBg = el.querySelector('[style*="background-image"], [data-bg]');
      if (subBg) {
        var sb = subBg.getAttribute('data-bg') || subBg.getAttribute('style') || '';
        var sm = sb.match(/url\(['"]?(https?:\/\/[^'")]+)['"]?\)/i);
        if (sm && sm[1]) return sm[1];
      }
      return '';
    }
    function bestTitle(el, anchor) {
      var tNode = el.querySelector('.tt, .ttt, .entry-title, .film-name, .anime-title, .title, h2, h3, h4, figcaption, .name');
      var img = el.querySelector('img') || (anchor ? anchor.querySelector('img') : null);
      var cands = [
        tNode ? (tNode.innerText || tNode.textContent) : '',
        anchor ? anchor.getAttribute('title') : '',
        anchor ? anchor.getAttribute('data-title') : '',
        img ? img.getAttribute('alt') : '',
        img ? img.getAttribute('title') : '',
        anchor ? (anchor.innerText || anchor.textContent) : ''
      ];
      for (var c = 0; c < cands.length; c++) {
        var t = (cands[c] || '').replace(/\s+/g, ' ').trim();
        if (t.length >= 3 && !/^(hd|sub|dub|ep\s*\d+|new|watch|download|play)$/i.test(t)) {
          return t.slice(0, 140);
        }
      }
      return '';
    }
    for (var s = 0; s < cardSelectors.length && results.length < 48; s++) {
      var nodes = document.querySelectorAll(cardSelectors[s]);
      for (var i = 0; i < nodes.length && results.length < 48; i++) {
        var node = nodes[i];
        var a = node.tagName === 'A' ? node : (node.querySelector('a[href]:has(img)') || node.querySelector('a.tip[href]') || node.querySelector('h2 a[href], h3 a[href], a[href]'));
        if (!a) continue;
        var href = (a.href || '').split('#')[0];
        if (!href || !href.startsWith('http') || seen[href]) continue;
        var poster = bestPoster(node, a);
        var title = bestTitle(node, a);
        if (title.length < 3) continue;
        if (!poster && cardSelectors[s] === 'a[href]:has(img)') continue;
        seen[href] = true;
        results.push({title: title, url: href, poster: poster});
      }
    }
    if (window.CinePulseSilentBridge) {
      window.CinePulseSilentBridge.onDone(window.location.href, JSON.stringify(results));
    }
  } catch (e) {
    if (window.CinePulseSilentBridge) {
      window.CinePulseSilentBridge.onDone('', '[]');
    }
  }
})();
"""

private class SilentHarvestBridge(
    private val onResult: (pageUrl: String, json: String) -> Unit,
) {
    @JavascriptInterface
    fun onDone(pageUrl: String, json: String) {
        if (json.length > 100_000) {
            onResult("", "[]")
            return
        }
        if (pageUrl.isNotBlank() && !UrlSecurity.isSafeHttpUrl(pageUrl)) {
            onResult("", "[]")
            return
        }
        onResult(pageUrl, json)
    }
}

private fun safeDestroyWebView(view: WebView?) {
    if (view == null) return
    try {
        view.stopLoading()
        view.onPause()
        view.loadUrl("about:blank")
        view.removeJavascriptInterface("CinePulseSilentBridge")
        (view.parent as? ViewGroup)?.removeView(view)
        view.clearHistory()
        view.removeAllViews()
        view.destroy()
    } catch (_: Throwable) {
        // Guard against already-terminated renderer processes
    }
}

/**
 * Invisible 1dp WebView that quietly indexes JS-rendered movie/anime catalogs in the background
 * using software rendering and full renderer-crash recovery so it never crashes the host app
 * on software-rendered devices/emulators.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HiddenSourceIndexer(
    sourceId: String,
    targetUrl: String,
    onHarvested: (sourceId: String, pageUrl: String, json: String) -> Unit,
    onFinished: () -> Unit,
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var finished by remember(sourceId, targetUrl) { mutableStateOf(false) }

    fun finishOnce() {
        if (!finished) {
            finished = true
            onFinished()
        }
    }

    LaunchedEffect(sourceId, targetUrl) {
        // Hard timeout so background indexing never hangs
        delay(8_500L)
        finishOnce()
    }

    DisposableEffect(sourceId, targetUrl) {
        onDispose {
            safeDestroyWebView(webViewRef)
            webViewRef = null
        }
    }

    if (finished) return

    AndroidView(
        modifier = Modifier
            .size(1.dp)
            .alpha(0f),
        factory = { ctx ->
            try {
                WebView(ctx).apply {
                    // Use software layer on invisible indexer so headless/emulator GPUs don't crash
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
                        loadsImagesAutomatically = false
                        blockNetworkImage = true
                        mediaPlaybackRequiresUserGesture = true
                        javaScriptCanOpenWindowsAutomatically = false
                        userAgentString = SourceSyncEngine.MOBILE_USER_AGENT
                    }
                    CookieManager.getInstance().setAcceptCookie(true)
                    addJavascriptInterface(
                        SilentHarvestBridge { pageUrl, json ->
                            post {
                                if (!finished && json != "[]" && pageUrl.isNotBlank()) {
                                    onHarvested(sourceId, pageUrl, json)
                                }
                                finishOnce()
                            }
                        },
                        "CinePulseSilentBridge",
                    )
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): WebResourceResponse? {
                            val u = request?.url?.toString() ?: return null
                            if (UrlSecurity.isAdOrPopupUrl(u) || UrlSecurity.isBlockableHeavyAssetInSniffer(u)) {
                                return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                            }
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val u = request?.url?.toString() ?: return true
                            return !UrlSecurity.isSameSite(u, targetUrl)
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            if (!finished) {
                                view?.postDelayed({
                                    if (!finished) {
                                        try {
                                            view.evaluateJavascript(SILENT_HARVEST_JS, null)
                                        } catch (_: Throwable) {
                                            finishOnce()
                                        }
                                    }
                                }, 1500L)
                            }
                        }

                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: RenderProcessGoneDetail?,
                        ): Boolean {
                            // Never let a Chromium renderer crash kill the host app
                            safeDestroyWebView(view)
                            if (webViewRef === view) webViewRef = null
                            finishOnce()
                            return true
                        }
                    }
                    webViewRef = this
                    val safe = UrlSecurity.normalizeAndValidateHttpUrl(targetUrl)
                    if (safe != null) loadUrl(safe) else finishOnce()
                }
            } catch (_: Throwable) {
                finishOnce()
                View(ctx)
            }
        },
    )
}
