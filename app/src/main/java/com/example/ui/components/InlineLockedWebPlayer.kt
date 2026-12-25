package com.example.ui.components

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Build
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.DeviceEnv
import com.example.data.ResolvedStream
import com.example.data.SourceSyncEngine
import com.example.data.UrlSecurity
import java.io.ByteArrayInputStream

private const val INLINE_STREAM_SNIFF_JS = """
(function() {
  try {
    var styleId = 'cp-clean-embed';
    if (!document.getElementById(styleId)) {
      var st = document.createElement('style');
      st.id = styleId;
      st.textContent = 'header, nav, footer, .site-header, .header, .navbar, .topbar, .marquee, .carousel, .owl-carousel, .slider, .banner, .telegram, .tg-btn, .ads, .ad-box, .popunder, .sidebar, #comments, .comments-area, .search-bar, .search-box, .movie-grid, .related, .recommended, .breadcrumb, .share-buttons { display:none !important; height:0 !important; visibility:hidden !important; } body, html { background:#000 !important; margin:0 !important; padding:0 !important; overflow:auto !important; }';
      (document.head || document.documentElement).appendChild(st);
    }
    var urls = [];
    var videos = document.querySelectorAll('video');
    for (var i = 0; i < videos.length; i++) {
      var v = videos[i];
      v.style.position = 'fixed';
      v.style.top = '0';
      v.style.left = '0';
      v.style.width = '100vw';
      v.style.height = '100vh';
      v.style.zIndex = '99999';
      v.style.background = '#000';
      var s = v.currentSrc || v.src || '';
      if (s && s.startsWith('http')) urls.push(s);
      var srcs = v.querySelectorAll('source[src]');
      for (var j = 0; j < srcs.length; j++) {
        if (srcs[j].src && srcs[j].src.startsWith('http')) urls.push(srcs[j].src);
      }
    }
    if (videos.length === 0) {
      var iframes = document.querySelectorAll('iframe');
      for (var k = 0; k < iframes.length; k++) {
        var f = iframes[k];
        var fs = f.src || f.getAttribute('data-src') || '';
        if (fs && /embed|player|stream|vid|play|watch|cloud|wish|moon|dood|hub|fsl/i.test(fs) && !/youtube|youtu\.be|facebook|twitter|recaptcha/i.test(fs)) {
          if (!f.src && fs.startsWith('http')) f.src = fs;
          f.style.position = 'fixed';
          f.style.top = '0';
          f.style.left = '0';
          f.style.width = '100vw';
          f.style.height = '100vh';
          f.style.zIndex = '99999';
          f.style.border = '0';
          break;
        }
      }
    }
    return JSON.stringify(urls.slice(0, 6));
  } catch (e) {
    return '[]';
  }
})();
"""

private fun safeReleaseInlineWebView(wv: WebView?) {
    if (wv == null) return
    try {
        wv.stopLoading()
        wv.onPause()
        wv.loadUrl("about:blank")
        (wv.parent as? ViewGroup)?.removeView(wv)
        wv.removeAllViews()
        wv.destroy()
    } catch (_: Throwable) {
        // Ignore already destroyed or terminated renderer
    }
}

/**
 * Domain-locked inline fallback player frame.
 * - Never reloads the same URL on recomposition (prevents ImageReader buffer exhaustion loops).
 * - Uses software compositing on emulators to avoid image_reader_gl_owner crashes.
 * - Extracts <video> stream URLs without forcing muted autoplay in Chromium.
 * - Strictly blocks external site redirects, popups, and ad domains.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InlineLockedWebPlayer(
    embedUrl: String,
    activePageUrl: String,
    adShieldEnabled: Boolean,
    activity: Activity?,
    modifier: Modifier = Modifier,
    onBlockedRedirect: () -> Unit,
    onStreamCaptured: (ResolvedStream) -> Unit,
    onRendererCrashed: () -> Unit,
    onShowCustomView: (View, WebChromeClient.CustomViewCallback?) -> Unit,
    onHideCustomView: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val lastRequestedUrl = remember { mutableStateOf<String?>(null) }
    val isDisposed = remember { mutableStateOf(false) }

    val currentAdShield by rememberUpdatedState(adShieldEnabled)
    val currentPageUrl by rememberUpdatedState(activePageUrl)
    val currentOnBlocked by rememberUpdatedState(onBlockedRedirect)
    val currentOnCaptured by rememberUpdatedState(onStreamCaptured)
    val currentOnCrashed by rememberUpdatedState(onRendererCrashed)
    val currentOnShowCustom by rememberUpdatedState(onShowCustomView)
    val currentOnHideCustom by rememberUpdatedState(onHideCustomView)

    DisposableEffect(lifecycleOwner) {
        isDisposed.value = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> try { webViewRef?.onPause() } catch (_: Throwable) {}
                Lifecycle.Event.ON_RESUME -> try { webViewRef?.onResume() } catch (_: Throwable) {}
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            isDisposed.value = true
            lifecycleOwner.lifecycle.removeObserver(observer)
            val wv = webViewRef
            webViewRef = null
            safeReleaseInlineWebView(wv)
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            try {
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    setBackgroundColor(android.graphics.Color.BLACK)
                    // Avoid GL ImageReader queue exhaustion on emulator/software-GL environments
                    if (DeviceEnv.isEmulator()) {
                        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                    } else {
                        setLayerType(View.LAYER_TYPE_NONE, null)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, true)
                    }
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        mediaPlaybackRequiresUserGesture = true
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        allowFileAccess = false
                        allowContentAccess = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        setSupportMultipleWindows(true)
                        javaScriptCanOpenWindowsAutomatically = false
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
                            val reqUrl = request?.url?.toString() ?: return null
                            if (currentAdShield && UrlSecurity.isAdOrPopupUrl(reqUrl)) {
                                post { if (!isDisposed.value) currentOnBlocked() }
                                return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                            }
                            if (UrlSecurity.isDirectVideoStreamUrl(reqUrl)) {
                                val badge = UrlSecurity.detectStreamBadge(reqUrl)
                                val origin = UrlSecurity.extractOrigin(lastRequestedUrl.value ?: embedUrl)
                                val stream = ResolvedStream(
                                    label = "Inline HD • $badge",
                                    serverName = "Auto Server ($badge)",
                                    url = reqUrl,
                                    formatBadge = badge,
                                    qualityScore = 80,
                                    referer = origin,
                                    isDirectMedia = true,
                                    isHealthy = true,
                                )
                                post { if (!isDisposed.value) currentOnCaptured(stream) }
                            }
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val reqUrl = request?.url?.toString() ?: return true
                            if (UrlSecurity.isDirectVideoStreamUrl(reqUrl)) {
                                val badge = UrlSecurity.detectStreamBadge(reqUrl)
                                val origin = UrlSecurity.extractOrigin(lastRequestedUrl.value ?: embedUrl)
                                currentOnCaptured(
                                    ResolvedStream(
                                        label = "Direct HD • $badge",
                                        serverName = "Direct Server ($badge)",
                                        url = reqUrl,
                                        formatBadge = badge,
                                        qualityScore = 85,
                                        referer = origin,
                                        isDirectMedia = true,
                                        isHealthy = true,
                                    ),
                                )
                                return true
                            }
                            if (!UrlSecurity.isSafeHttpUrl(reqUrl)) {
                                currentOnBlocked()
                                return true
                            }
                            if (UrlSecurity.isTrailerOrSocialEmbedUrl(reqUrl)) {
                                currentOnBlocked()
                                return true
                            }
                            if (currentAdShield && UrlSecurity.isAdOrPopupUrl(reqUrl)) {
                                currentOnBlocked()
                                return true
                            }
                            val sameSite = UrlSecurity.isSameSite(reqUrl, currentPageUrl)
                            val embedOk = UrlSecurity.isLikelyPlayerEmbedUrl(
                                reqUrl,
                                UrlSecurity.extractOrigin(currentPageUrl),
                            )
                            if (!sameSite && !embedOk &&
                                !reqUrl.contains("video", true) &&
                                !reqUrl.contains("cdn", true)
                            ) {
                                currentOnBlocked()
                                return true
                            }
                            return false
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            if (isDisposed.value) return
                            fun runSniff() {
                                if (isDisposed.value) return
                                try {
                                    view?.evaluateJavascript(INLINE_STREAM_SNIFF_JS) { rawJson ->
                                        if (isDisposed.value || rawJson.isNullOrBlank()) return@evaluateJavascript
                                        try {
                                            val unquoted = org.json.JSONTokener(rawJson).nextValue() as? String ?: return@evaluateJavascript
                                            val arr = org.json.JSONArray(unquoted)
                                            val origin = UrlSecurity.extractOrigin(url ?: embedUrl)
                                            for (i in 0 until arr.length()) {
                                                val candidate = UrlSecurity.normalizeAndValidateHttpUrl(arr.optString(i)) ?: continue
                                                if (UrlSecurity.isDirectVideoStreamUrl(candidate)) {
                                                    val badge = UrlSecurity.detectStreamBadge(candidate)
                                                    post {
                                                        if (!isDisposed.value) {
                                                            currentOnCaptured(
                                                                ResolvedStream(
                                                                    label = "Inline HD • $badge",
                                                                    serverName = "Auto Server ($badge)",
                                                                    url = candidate,
                                                                    formatBadge = badge,
                                                                    qualityScore = 82,
                                                                    referer = origin,
                                                                    isDirectMedia = true,
                                                                    isHealthy = true,
                                                                ),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        } catch (_: Throwable) {
                                            // Ignore non-JSON evaluation responses
                                        }
                                    }
                                } catch (_: Throwable) {
                                    // Ignore during teardown
                                }
                            }
                            runSniff()
                            view?.postDelayed({ runSniff() }, 1800L)
                        }

                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: RenderProcessGoneDetail?,
                        ): Boolean {
                            try {
                                (view?.parent as? ViewGroup)?.removeView(view)
                                view?.destroy()
                            } catch (_: Throwable) {
                                // Already terminated
                            }
                            if (webViewRef === view) webViewRef = null
                            if (!isDisposed.value) {
                                view?.post { currentOnCrashed() } ?: currentOnCrashed()
                            }
                            return true
                        }
                    }

                    webChromeClient = object : WebChromeClient() {
                        override fun onCreateWindow(
                            view: WebView?,
                            isDialog: Boolean,
                            isUserGesture: Boolean,
                            resultMsg: Message?,
                        ): Boolean {
                            currentOnBlocked()
                            return false
                        }

                        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                            if (view == null) return
                            currentOnShowCustom(view, callback)
                            activity?.let { act ->
                                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                val ctrl = WindowCompat.getInsetsController(act.window, act.window.decorView)
                                ctrl.systemBarsBehavior =
                                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                                ctrl.hide(WindowInsetsCompat.Type.systemBars())
                            }
                        }

                        override fun onHideCustomView() {
                            currentOnHideCustom()
                        }
                    }

                    webViewRef = this
                    if (UrlSecurity.isSafeHttpUrl(embedUrl) && !UrlSecurity.isTrailerOrSocialEmbedUrl(embedUrl)) {
                        val origin = UrlSecurity.extractOrigin(currentPageUrl)
                            .ifBlank { UrlSecurity.extractOrigin(embedUrl) }
                        val headers = if (origin.isNotBlank()) mapOf("Referer" to "$origin/") else emptyMap()
                        lastRequestedUrl.value = embedUrl
                        if (headers.isNotEmpty()) loadUrl(embedUrl, headers) else loadUrl(embedUrl)
                    }
                }
            } catch (_: Throwable) {
                currentOnCrashed()
                View(ctx)
            }
        },
        update = { view ->
            // ONLY load when the caller actually switches to a different embedUrl!
            // Never compare against view.url because redirects/recompositions trigger reload loops.
            if (!isDisposed.value &&
                view is WebView &&
                lastRequestedUrl.value != embedUrl &&
                UrlSecurity.isSafeHttpUrl(embedUrl) &&
                !UrlSecurity.isTrailerOrSocialEmbedUrl(embedUrl)
            ) {
                val origin = UrlSecurity.extractOrigin(currentPageUrl)
                    .ifBlank { UrlSecurity.extractOrigin(embedUrl) }
                val headers = if (origin.isNotBlank()) mapOf("Referer" to "$origin/") else emptyMap()
                lastRequestedUrl.value = embedUrl
                if (headers.isNotEmpty()) view.loadUrl(embedUrl, headers) else view.loadUrl(embedUrl)
            }
        },
    )
}
