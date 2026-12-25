package com.example.ui.components

import android.annotation.SuppressLint
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.ResolvedStream
import com.example.data.SourceSyncEngine
import com.example.data.UrlSecurity
import com.example.ui.theme.TextPrimary
import java.io.ByteArrayInputStream

private fun safeDisposeEmbedWebView(wv: WebView?) {
    if (wv == null) return
    try {
        wv.stopLoading()
        wv.onPause()
        wv.loadUrl("about:blank")
        (wv.parent as? ViewGroup)?.removeView(wv)
        wv.removeAllViews()
        wv.destroy()
    } catch (_: Throwable) {
        // Ignore already destroyed renderer
    }
}

private const val BLOCK_POPUP_JS = """
(function() {
  window.open = function() { return null; };
  window.alert = function() {};
  window.confirm = function() { return false; };
  window.prompt = function() { return null; };
  document.addEventListener('click', function(e) {
    var a = e.target && e.target.closest ? e.target.closest('a[href]') : null;
    if (a) {
      var href = a.getAttribute('href') || '';
      if (a.target === '_blank' || /pop|ad|bet|telegram|t\.me|aliexpress|click\.php/i.test(href)) {
        e.preventDefault();
        e.stopPropagation();
      }
    }
  }, true);
})();
"""

/**
 * Isolated, strictly ad-blocked & popup-blocked 16:9 embedded video player used ONLY
 * when a streaming provider serves a blob: MSE or encrypted iframe that ExoPlayer
 * cannot fetch as a standalone .m3u8/.mp4 file.
 * Never loads catalog homepages/menus; strictly displays the video player iframe only!
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CleanIsolatedEmbedPlayer(
    embedUrl: String,
    referer: String,
    adShieldEnabled: Boolean,
    onBack: () -> Unit,
    onDirectStreamSniffed: (ResolvedStream) -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeEmbed = remember(embedUrl) { UrlSecurity.normalizeAndValidateHttpUrl(embedUrl) }
    val safeReferer = remember(referer, safeEmbed) {
        UrlSecurity.extractOrigin(referer).ifBlank { safeEmbed?.let { UrlSecurity.extractOrigin(it) }.orEmpty() }
    }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val currentAdShield by rememberUpdatedState(adShieldEnabled)
    val currentOnDirect by rememberUpdatedState(onDirectStreamSniffed)

    DisposableEffect(Unit) {
        onDispose {
            safeDisposeEmbedWebView(webViewRef)
            webViewRef = null
        }
    }

    if (safeEmbed == null) return

    val embedOrigin = remember(safeEmbed) { UrlSecurity.extractOrigin(safeEmbed) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .testTag("clean_isolated_embed_player"),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                try {
                    WebView(ctx).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            allowFileAccess = false
                            allowContentAccess = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            mediaPlaybackRequiresUserGesture = false
                            javaScriptCanOpenWindowsAutomatically = false
                            setSupportMultipleWindows(false)
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            cacheMode = WebSettings.LOAD_DEFAULT
                            userAgentString = SourceSyncEngine.MOBILE_USER_AGENT
                        }
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): WebResourceResponse? {
                                val u = request?.url?.toString() ?: return null
                                if (currentAdShield && UrlSecurity.isAdOrPopupUrl(u)) {
                                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                                }
                                if (UrlSecurity.isDirectVideoStreamUrl(u)) {
                                    val refHdr = request.requestHeaders["Referer"]
                                        ?: request.requestHeaders["referer"]
                                        ?: safeEmbed
                                    val origin = UrlSecurity.extractOrigin(refHdr).ifBlank { embedOrigin }
                                    val cookies = try {
                                        val cm = CookieManager.getInstance()
                                        listOf(cm.getCookie(u).orEmpty(), cm.getCookie(refHdr).orEmpty())
                                            .filter { it.isNotBlank() }.distinct().joinToString("; ")
                                    } catch (_: Throwable) {
                                        ""
                                    }
                                    val badge = UrlSecurity.detectStreamBadge(u)
                                    post {
                                        currentOnDirect(
                                            ResolvedStream(
                                                label = "HD • $badge",
                                                serverName = "Auto",
                                                url = u,
                                                formatBadge = badge,
                                                qualityScore = 98,
                                                referer = origin,
                                                cookies = cookies,
                                                isDirectMedia = true,
                                                isHealthy = true,
                                            ),
                                        )
                                    }
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val u = request?.url?.toString() ?: return true
                                if (!UrlSecurity.isSafeHttpUrl(u) ||
                                    UrlSecurity.isAdOrPopupUrl(u) ||
                                    UrlSecurity.isTrailerOrSocialEmbedUrl(u)
                                ) {
                                    return true
                                }
                                // Keep navigation strictly locked to the embed player host!
                                return !UrlSecurity.isSameSite(u, safeEmbed)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                try {
                                    view?.evaluateJavascript(BLOCK_POPUP_JS, null)
                                } catch (_: Throwable) {
                                    // Ignore
                                }
                            }

                            override fun onRenderProcessGone(
                                view: WebView?,
                                detail: RenderProcessGoneDetail?,
                            ): Boolean {
                                safeDisposeEmbedWebView(view)
                                if (webViewRef === view) webViewRef = null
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
                        val escaped = safeEmbed.replace("\"", "&quot;")
                        val html = """
                            <!DOCTYPE html><html><head>
                            <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
                            <style>html,body,iframe{margin:0;padding:0;width:100%;height:100%;background:#000;border:0;overflow:hidden;}</style>
                            </head><body>
                            <iframe src="$escaped" allow="autoplay; fullscreen; encrypted-media; picture-in-picture" allowfullscreen referrerpolicy="no-referrer-when-downgrade"></iframe>
                            </body></html>
                        """.trimIndent()
                        val baseUrl = if (safeReferer.isNotBlank()) "$safeReferer/" else "$embedOrigin/"
                        loadDataWithBaseURL(baseUrl, html, "text/html", "UTF-8", null)
                    }
                } catch (_: Throwable) {
                    View(ctx)
                }
            },
        )

        // Minimal CinePulse floating Back & Reload overlay controls
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
                .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                .clickable(onClick = onBack)
                .testTag("embed_player_back_button"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = TextPrimary,
                modifier = Modifier.size(18.dp),
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
                .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                .clickable { webViewRef?.reload() }
                .testTag("embed_player_reload_button"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Refresh,
                contentDescription = "Reload player",
                tint = TextPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
