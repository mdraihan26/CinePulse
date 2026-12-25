package com.example.data

import android.net.Uri
import java.security.MessageDigest
import java.util.Locale

/**
 * Security & URL hygiene helpers for safely validating external streaming/source URLs,
 * preventing dangerous schemes (javascript:, file:, content:, data:, intent:),
 * and detecting direct playable video streams vs known ad/popup domains.
 */
object UrlSecurity {

    private val ALLOWED_SCHEMES = setOf("http", "https")

    private val AD_HOST_KEYWORDS = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "exoclick.com",
        "juicyads.com",
        "adsterra.com",
        "highperformanceformat.com",
        "effectivegatecpm.com",
        "profitabledisplaynetwork.com",
        "onclickalgo.com",
        "onclickmax.com",
        "monetag.com",
        "hilltopads.com",
        "adcash.com",
        "clickadu.com",
        "trafficjunky.net",
        "trafficfactory.biz",
        "a-ads.com",
        "taboola.com",
        "outbrain.com",
        "mgid.com",
        "revcontent.com",
        "pushwoosh.com",
        "onesignal.com",
        "al5sm.com",
        "ushit.net",
        "pemsrv.com",
        "syndication.realsrv.com",
        "1xbet",
        "betway",
        "melbet",
        "mostbet",
        "parimatch",
        "linebet",
        "4rabet",
        "bc.game",
        "stake.com",
        "tracking",
        "click.php",
        "popunder",
        "adservice",
        "popmyads",
        "admaven",
        "adnxs",
        "criteo",
        "pubmatic",
        "openx",
        "rubiconproject",
        "mc.yandex",
        "yandex.ru/metrika",
        "cloudflareinsights",
        "googletagmanager",
        "google-analytics",
        "histats",
        "statcounter",
        "notix",
        "galaksion",
        "evadav",
        "twinrdengine",
        "onclickperformance",
        "exosrv",
        "trafficstars",
        "realsrv",
        "smartadserver",
        "adroll",
        "bidswitch",
        "smartlink",
        "directlink",
        "shortener",
        "ouo.io",
        "shrinkme",
        "gplinks",
        "droplink",
        "terabox",
        "modijiurl",
        "acscdn",
        "dtscout",
        "syndication",
        "tsyndicate",
        "magsrv",
        "propush",
        "inpagepush",
        "richpush",
        "pushag",
        "pushwelcome",
        "adkeeper",
        "/banner",
        "banner_ad",
        "adbanner",
        "doublepimp",
        "adxpansion",
        "zeroredirect",
        "plugrush",
        "eroadvertising",
        "ero-advertising",
        "adspyglass",
        "adtrue",
        "vlitag",
        "bidgear",
        "yllix",
        "bidvertiser",
        "infolinks",
        "chitika",
        "media.net",
        "sharethis",
        "addthis",
        "clarity.ms",
        "hotjar",
        "sentry.io",
        "connect.facebook.net",
        "analytics.js",
        "gtag/js",
        "adsbygoogle",
        "pagead",
        "pop.js",
        "popunder.js",
        "antiadblock",
        "blockadblock",
        "aliexpress",
    )

    private val EXTERNAL_SOCIAL_OR_JUNK_HOSTS = listOf(
        "t.me",
        "telegram.me",
        "telegram.org",
        "whatsapp.com",
        "wa.me",
        "facebook.com",
        "instagram.com",
        "twitter.com",
        "x.com",
        "youtube.com",
        "youtu.be",
        "discord.gg",
        "discord.com",
        "pinterest.com",
        "reddit.com",
    )

    private val DIRECT_MEDIA_EXTENSIONS = listOf(
        ".m3u8",
        ".mp4",
        ".mkv",
        ".webm",
        ".mpd",
        ".mov",
    )

    fun normalizeAndValidateHttpUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        val withScheme = when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            !trimmed.contains("://") && trimmed.contains('.') && !trimmed.contains(' ') ->
                "https://$trimmed"
            else -> return null
        }
        return try {
            val uri = Uri.parse(withScheme)
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
            val host = uri.host?.lowercase(Locale.ROOT) ?: return null
            if (scheme !in ALLOWED_SCHEMES) return null
            if (host.isBlank() || !host.contains('.')) return null
            if (isDisallowedPrivateHost(host)) return null
            withScheme
        } catch (_: Exception) {
            null
        }
    }

    private fun isDisallowedPrivateHost(host: String): Boolean {
        val h = host.lowercase(Locale.ROOT)
        return h == "localhost" ||
            h == "127.0.0.1" ||
            h == "0.0.0.0" ||
            h == "169.254.169.254" ||
            h.startsWith("10.") ||
            h.startsWith("192.168.") ||
            h.matches(Regex("^172\\.(1[6-9]|2[0-9]|3[0-1])\\..*"))
    }

    fun isSafeHttpUrl(url: String?): Boolean = normalizeAndValidateHttpUrl(url) != null

    fun extractHost(url: String): String {
        return try {
            Uri.parse(url).host?.removePrefix("www.").orEmpty().ifBlank { url }
        } catch (_: Exception) {
            url
        }
    }

    fun extractOrigin(url: String): String {
        return try {
            val uri = Uri.parse(url)
            val scheme = uri.scheme ?: "https"
            val host = uri.host ?: return ""
            "$scheme://$host"
        } catch (_: Exception) {
            ""
        }
    }

    fun isAdOrPopupUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        return AD_HOST_KEYWORDS.any { keyword -> lower.contains(keyword) }
    }

    /**
     * Aborts non-essential static assets (CSS, fonts, images) inside invisible WebView
     * stream sniffers/indexers so JS executes and captures video streams dramatically faster.
     * Never blocks video manifests/segments, JS, API, or embed endpoints.
     */
    fun isBlockableHeavyAssetInSniffer(url: String): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        if (isDirectVideoStreamUrl(lower)) return false
        val pathOnly = lower.substringBefore('?').substringBefore('#')
        return pathOnly.endsWith(".css") ||
            pathOnly.endsWith(".woff") ||
            pathOnly.endsWith(".woff2") ||
            pathOnly.endsWith(".ttf") ||
            pathOnly.endsWith(".otf") ||
            pathOnly.endsWith(".eot") ||
            pathOnly.endsWith(".png") ||
            pathOnly.endsWith(".jpg") ||
            pathOnly.endsWith(".jpeg") ||
            pathOnly.endsWith(".webp") ||
            pathOnly.endsWith(".gif") ||
            pathOnly.endsWith(".svg") ||
            pathOnly.endsWith(".ico") ||
            pathOnly.endsWith(".avif") ||
            pathOnly.endsWith(".bmp")
    }

    fun isJunkCatalogLink(url: String): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        if (EXTERNAL_SOCIAL_OR_JUNK_HOSTS.any { lower.contains(it) }) return true
        val uri = try { Uri.parse(lower) } catch (_: Exception) { return true }
        val path = uri.path.orEmpty().trimEnd('/')
        if (path.isBlank()) return true
        if (lower.contains("?s=") || lower.contains("&s=")) return true
        val exactJunkSegments = setOf(
            "wp-login.php", "wp-admin", "wp-content", "wp-includes",
            "privacy", "privacy-policy", "dmca", "contact", "contact-us",
            "about", "about-us", "terms", "terms-of-service", "disclaimer",
            "how-to-download", "join-telegram", "feed", "comments",
            "login", "register", "signup", "account", "cart", "checkout",
        )
        val firstSegment = path.removePrefix("/").substringBefore('/')
        val segments = path.removePrefix("/").split('/')
        if (firstSegment in setOf(
                "category", "tag", "author", "genre", "page", "date", "search",
                "az-list", "filter", "ott", "platform", "platforms", "network",
                "networks", "provider", "providers", "studio", "studios", "channel",
                "channels", "streaming", "collection", "collections", "franchise",
            )
        ) {
            return true
        }
        if (segments.any {
                it in exactJunkSegments ||
                    it in setOf("ott", "platform", "platforms", "network", "provider", "studio", "channel")
            }
        ) {
            return true
        }
        if (path.startsWith("/page/") || path.endsWith("/feed")) return true
        return false
    }

    fun isDirectVideoStreamUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        if (isAdOrPopupUrl(lower)) return false
        val pathOnly = lower.substringBefore('?').substringBefore('#')
        if (DIRECT_MEDIA_EXTENSIONS.any { pathOnly.endsWith(it) }) {
            // Skip tiny UI sprite/ad clips by heuristic
            if (pathOnly.contains("preview") && pathOnly.contains("sprite")) return false
            if (lower.contains("vast") || lower.contains("preroll")) return false
            return true
        }
        // HLS / DASH playlist indicators in path or query params
        if (lower.contains(".m3u8") ||
            lower.contains("format=hls") ||
            lower.contains("master.txt") ||
            lower.contains("playlist.m3u8") ||
            lower.contains("/hls/") && !pathOnly.endsWith(".js") && !pathOnly.endsWith(".css") ||
            lower.contains("/manifest.mpd") ||
            lower.contains("mime=video")
        ) {
            return true
        }
        return false
    }

    fun detectStreamBadge(url: String): String {
        val lower = url.lowercase(Locale.ROOT)
        return when {
            lower.contains(".m3u8") || lower.contains("hls") || lower.contains("master.txt") -> "HLS"
            lower.contains(".mpd") -> "DASH"
            lower.contains(".mkv") -> "MKV"
            lower.contains(".webm") -> "WEBM"
            else -> "MP4"
        }
    }

    fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }.take(24)
    }

    fun buildSearchUrlForSource(sourceUrl: String, query: String): String {
        val cleanBase = sourceUrl.trim().substringBefore('?').trimEnd('/')
        val encoded = Uri.encode(query.trim())
        val origin = extractOrigin(cleanBase).ifBlank { cleanBase }
        return if (origin.contains("yomi.", ignoreCase = true)) {
            "$origin/browse?q=$encoded"
        } else {
            "$origin/?s=$encoded"
        }
    }

    private val STREAM_TEXT_REGEX = Regex(
        """(https?:\\?/\\?/[^"'\\s<>()]+?(?:\.m3u8|\.mp4|\.mkv|\.webm|\.mpd)(?:\?[^"'\\s<>()]*)?)""",
        RegexOption.IGNORE_CASE,
    )

    fun extractDirectStreamUrlsFromText(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val unescaped = text.replace("\\/", "/")
        val seen = LinkedHashSet<String>()
        STREAM_TEXT_REGEX.findAll(unescaped).forEach { match ->
            val candidate = normalizeAndValidateHttpUrl(match.groupValues[1]) ?: return@forEach
            if (!isAdOrPopupUrl(candidate) && isDirectVideoStreamUrl(candidate)) {
                seen.add(candidate)
            }
        }
        return seen.toList()
    }

    private val PLAYER_EMBED_HINTS = listOf(
        "embed", "player", "stream", "vid", "play", "hls", "jw", "m3u8",
        "filemoon", "streamtape", "dood", "voe", "mixdrop", "mp4upload", "vidsrc",
        "vidplay", "megacloud", "rapid-cloud", "ok.ru", "sibnet", "abyss", "luluvid",
        "streamwish", "strwish", "sfastwish", "vidhide", "embedwish", "wishfast", "awish",
        "hubcloud", "hubdrive", "hubcdn", "hdstream4u", "vcloud", "gdflix", "pixeldrain",
        "gofile", "fastdl", "filelions", "moonplayer", "doodstream", "upstream",
        "vtube", "guccihide", "gamerxyt", "workers.dev", "r2.dev", "fsl",
        "as-cdn", "zephyrflick", "short.icu", "rubystm", "smoothpre", "vidmoly",
        "uqload", "vidspeed", "embedrise", "cloudemb", "myvidplay", "playnixes",
        "streamhg", "hglink", "rpmplay", "vidnest", "vidlink", "embedsu", "2embed",
        "autoembed", "multiembed", "smashystream", "megaplay", "kwik", "trembed",
        "dooplay", "short.ink", "emturbovid", "vidguard", "listeamed", "alions",
    )

    private val CATALOG_WEBSITE_HOSTS = listOf(
        "hdplay4u.",
        "yomi.",
    )

    fun isCatalogWebsiteHost(url: String): Boolean {
        val host = extractHost(url).lowercase(Locale.ROOT)
        return CATALOG_WEBSITE_HOSTS.any { host.contains(it) }
    }

    fun isTrailerOrSocialEmbedUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        return lower.contains("youtube.com") ||
            lower.contains("youtube-nocookie.com") ||
            lower.contains("youtu.be") ||
            lower.contains("facebook.com") ||
            lower.contains("instagram.com") ||
            lower.contains("twitter.com") ||
            lower.contains("x.com/") ||
            lower.contains("tiktok.com") ||
            lower.contains("t.me/") ||
            lower.contains("telegram")
    }

    private val NON_PLAYER_EMBED_NOISE = listOf(
        "google.com/recaptcha", "challenges.cloudflare", "gstatic.com", "fonts.googleapis.com",
        "carousel", "slider", "marquee", "banner", "header", "navbar", "footer", "sidebar",
        "widget", "trending", "latest", "related", "comment", "disqus", "facebook.com",
        "instagram.com", "twitter.com", "translate", "analytics", "googletagmanager",
        "telegram", "t.me", "whatsapp", "discord", "share", "like", "subscribe", "adserver",
    )

    private val REAL_EMBED_PATH_HINTS = listOf(
        "/embed", "/player", "/stream", "/video", "/e/", "/v/", "/d/",
        "m3u8", "hls", "jwplayer", "videojs", "plyr", "trembed", "trid=",
    )

    /**
     * Returns true only when [url] points to a specific movie/episode/watch page
     * (never a bare homepage, search page, or OTT category browse page).
     */
    fun isRealMovieDetailUrl(url: String): Boolean {
        if (!isSafeHttpUrl(url) || isAdOrPopupUrl(url) || isTrailerOrSocialEmbedUrl(url)) return false
        if (isJunkCatalogLink(url)) return false
        val uri = try { Uri.parse(url.lowercase(Locale.ROOT)) } catch (_: Exception) { return false }
        val path = uri.path.orEmpty().trim('/')
        return path.length >= 4 && !path.equals("home", ignoreCase = true)
    }

    fun isLikelyPlayerEmbedUrl(url: String, pageOrigin: String): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        if (!isSafeHttpUrl(url) || isAdOrPopupUrl(lower)) return false
        if (isTrailerOrSocialEmbedUrl(lower)) return false
        if (NON_PLAYER_EMBED_NOISE.any { lower.contains(it) }) return false
        val uri = try { Uri.parse(lower) } catch (_: Exception) { return false }
        val path = uri.path.orEmpty().trimEnd('/')
        val host = uri.host.orEmpty()
        // Never treat a bare website homepage as a video player
        if (path.isBlank() && uri.query.isNullOrBlank()) return false
        // Reject OTT category/platform browse paths
        if (path.startsWith("/ott/") || path.startsWith("/platform/") || path.startsWith("/category/") || path.startsWith("/tag/")) {
            return false
        }
        val matchesPathHint = REAL_EMBED_PATH_HINTS.any { path.contains(it) || lower.contains("?$it") || lower.contains("&$it") }
        // Never accept a catalog website's normal movie/home page as an embed player unless it explicitly uses /embed or /player or trembed
        if (isCatalogWebsiteHost(url)) {
            return matchesPathHint
        }
        // Known external streaming/player hosts always pass
        val matchesKnownHost = PLAYER_EMBED_HINTS.any { host.contains(it) }
        if (matchesKnownHost) return true
        // For same-origin or unknown hosts, require an explicit video/embed/player path hint
        if (pageOrigin.isNotBlank() && extractOrigin(url).equals(pageOrigin, ignoreCase = true)) {
            return matchesPathHint
        }
        return matchesPathHint
    }

    fun isSameSite(targetUrl: String, siteUrl: String): Boolean {
        val targetHost = extractHost(targetUrl).lowercase(Locale.ROOT)
        val siteHost = extractHost(siteUrl).lowercase(Locale.ROOT)
        if (targetHost.isBlank() || siteHost.isBlank()) return false
        return targetHost == siteHost || targetHost.endsWith(".$siteHost") || siteHost.endsWith(".$targetHost")
    }
}
