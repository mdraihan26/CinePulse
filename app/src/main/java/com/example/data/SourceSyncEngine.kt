package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.util.Locale
import java.util.concurrent.TimeUnit

data class SyncOutcome(
    val sourceId: String,
    val status: String,
    val extractedItems: List<MediaItemEntity> = emptyList(),
    val message: String = "",
)

/**
 * Fetches live HTML pages from configured movie & anime sources and extracts
 * structured title cards (clean title, poster URL, page URL, language/quality/year/category tags).
 * Also provides [normalizeTitleKey] so duplicate titles across sources collapse into ONE card.
 */
object SourceSyncEngine {

    const val MOBILE_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    val sharedHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    /**
     * Dedicated ExoPlayer HTTP client with CookieManager-backed CookieJar so HLS
     * playlists, sub-manifests, and video segments seamlessly inherit session cookies.
     */
    val playerHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .cookieJar(object : okhttp3.CookieJar {
                override fun saveFromResponse(url: okhttp3.HttpUrl, cookies: List<okhttp3.Cookie>) {
                    try {
                        val cm = android.webkit.CookieManager.getInstance()
                        cookies.forEach { cookie ->
                            cm.setCookie(url.toString(), cookie.toString())
                        }
                    } catch (_: Throwable) {
                        // Ignore on headless environments
                    }
                }

                override fun loadForRequest(url: okhttp3.HttpUrl): List<okhttp3.Cookie> {
                    return try {
                        val raw = android.webkit.CookieManager.getInstance().getCookie(url.toString()).orEmpty()
                        if (raw.isBlank()) return emptyList()
                        raw.split(';').mapNotNull { part ->
                            okhttp3.Cookie.parse(url, part.trim())
                        }
                    } catch (_: Throwable) {
                        emptyList()
                    }
                }
            })
            .build()
    }

    fun buildMediaItem(streamUrl: String): androidx.media3.common.MediaItem {
        val lower = streamUrl.lowercase(Locale.ROOT)
        val builder = androidx.media3.common.MediaItem.Builder().setUri(streamUrl)
        when {
            lower.contains(".m3u8") ||
                lower.contains("format=hls") ||
                lower.contains("master.txt") ||
                lower.contains("playlist.m3u8") ||
                lower.contains("/hls/") ->
                builder.setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8)
            lower.contains(".mpd") || lower.contains("/manifest.mpd") ->
                builder.setMimeType(androidx.media3.common.MimeTypes.APPLICATION_MPD)
        }
        return builder.build()
    }

    suspend fun fetchSource(source: SourceSiteEntity): SyncOutcome = withContext(Dispatchers.IO) {
        val safeUrl = UrlSecurity.normalizeAndValidateHttpUrl(source.url)
            ?: return@withContext SyncOutcome(
                sourceId = source.id,
                status = SourceSiteEntity.SYNC_ERROR,
                message = "Invalid URL",
            )

        // Try configured URL with mobile UA first, then desktop UA, and finally root origin fallback
        // (essential for anime portals whose /home/ path may be JS-gated or redirect).
        val rootOrigin = UrlSecurity.extractOrigin(safeUrl).let { if (it.isNotBlank()) "$it/" else safeUrl }
        val candidates = buildList {
            add(safeUrl to MOBILE_USER_AGENT)
            add(safeUrl to DESKTOP_USER_AGENT)
            if (rootOrigin != safeUrl) {
                add(rootOrigin to MOBILE_USER_AGENT)
            }
            if (source.id == DefaultSources.PRIMARY_ANIME_SOURCE_ID || source.category.contains("Anime", true)) {
                val base = rootOrigin.trimEnd('/')
                add("$base/browse" to MOBILE_USER_AGENT)
                add("$base/home" to DESKTOP_USER_AGENT)
            }
        }

        var sawChallenge = false
        var lastStatus = SourceSiteEntity.SYNC_BROWSER_NEEDED
        var lastMsg = "Indexing catalog"

        for ((targetUrl, ua) in candidates) {
            try {
                val request = Request.Builder()
                    .url(targetUrl)
                    .header("User-Agent", ua)
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.9,bn;q=0.8,hi;q=0.8")
                    .header("Upgrade-Insecure-Requests", "1")
                    .header("Cache-Control", "no-cache")
                    .build()

                sharedHttpClient.newCall(request).execute().use { response ->
                    val code = response.code
                    val finalUrl = response.request.url.toString()
                    val body = response.body?.string().orEmpty()

                    if (code == 403 || code == 503 || code == 429 ||
                        body.contains("cf-browser-verification", ignoreCase = true) ||
                        body.contains("Just a moment...", ignoreCase = true) ||
                        body.contains("challenges.cloudflare.com", ignoreCase = true)
                    ) {
                        sawChallenge = true
                        lastStatus = SourceSiteEntity.SYNC_BROWSER_NEEDED
                        lastMsg = "Verification needed"
                        return@use
                    }

                    if (!response.isSuccessful || body.isBlank()) {
                        lastStatus = SourceSiteEntity.SYNC_ERROR
                        lastMsg = "HTTP $code"
                        return@use
                    }

                    val doc = Jsoup.parse(body, finalUrl)
                    val items = extractItemsFromDocument(doc, source, finalUrl)
                    if (items.isNotEmpty()) {
                        return@withContext SyncOutcome(
                            sourceId = source.id,
                            status = SourceSiteEntity.SYNC_OK,
                            extractedItems = items,
                            message = "Synced ${items.size} items",
                        )
                    }
                    lastStatus = SourceSiteEntity.SYNC_BROWSER_NEEDED
                    lastMsg = "Dynamic page"
                }
            } catch (e: Exception) {
                lastStatus = SourceSiteEntity.SYNC_BROWSER_NEEDED
                lastMsg = e.localizedMessage?.take(60) ?: "Network error"
            }
        }

        // Pure-OkHttp fallback: WordPress REST API & RSS feed (great for anime catalogs, zero WebView!)
        val feedItems = fetchWordPressOrFeedFallback(source, rootOrigin)
        if (feedItems.isNotEmpty()) {
            return@withContext SyncOutcome(
                sourceId = source.id,
                status = SourceSiteEntity.SYNC_OK,
                extractedItems = feedItems,
                message = "Synced ${feedItems.size} items",
            )
        }

        SyncOutcome(
            sourceId = source.id,
            status = if (sawChallenge) SourceSiteEntity.SYNC_BROWSER_NEEDED else lastStatus,
            message = lastMsg,
        )
    }

    private fun fetchWordPressOrFeedFallback(
        source: SourceSiteEntity,
        rootOrigin: String,
    ): List<MediaItemEntity> {
        val base = rootOrigin.trimEnd('/')
        if (base.isBlank()) return emptyList()
        val now = System.currentTimeMillis()
        val results = LinkedHashMap<String, MediaItemEntity>()

        // 1. Try WordPress REST API endpoints (movies / posts / tvshows)
        val jsonEndpoints = listOf(
            "$base/wp-json/wp/v2/posts?_embed&per_page=30",
            "$base/wp-json/wp/v2/movies?_embed&per_page=30",
            "$base/wp-json/wp/v2/tvshows?_embed&per_page=30",
        )

        for (endpoint in jsonEndpoints) {
            try {
                val req = Request.Builder()
                    .url(endpoint)
                    .header("User-Agent", DESKTOP_USER_AGENT)
                    .header("Accept", "application/json")
                    .build()
                sharedHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val body = resp.body?.string().orEmpty().trim()
                    if (!body.startsWith("[")) return@use
                    val arr = org.json.JSONArray(body)
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val link = UrlSecurity.normalizeAndValidateHttpUrl(obj.optString("link")) ?: continue
                        val rawTitle = obj.optJSONObject("title")?.optString("rendered").orEmpty()
                        val title = cleanTitle(Jsoup.parse(rawTitle).text())
                        if (title.length < 3 || isJunkTitle(title)) continue
                        val embedded = obj.optJSONObject("_embedded")
                        val featuredPoster = embedded
                            ?.optJSONArray("wp:featuredmedia")
                            ?.optJSONObject(0)
                            ?.optString("source_url")
                            ?.let { UrlSecurity.normalizeAndValidateHttpUrl(it) }
                            .orEmpty()
                        val contentHtml = obj.optJSONObject("content")?.optString("rendered").orEmpty()
                        val fallbackPoster = if (featuredPoster.isBlank() && contentHtml.isNotBlank()) {
                            Jsoup.parse(contentHtml, link).selectFirst("img")?.let { img ->
                                extractBestImageUrl(img.parent() ?: img, img, link)
                            }.orEmpty()
                        } else ""
                        val item = classifyItem(
                            source = source,
                            title = title,
                            pageUrl = link,
                            posterUrl = featuredPoster.ifBlank { fallbackPoster },
                            discoveredAt = now - results.size,
                        )
                        results.putIfAbsent(item.id, item)
                    }
                }
                if (results.isNotEmpty()) return results.values.toList()
            } catch (_: Exception) {
                // Try next endpoint
            }
        }

        // 2. Fallback: RSS /feed/ XML
        try {
            val req = Request.Builder()
                .url("$base/feed/")
                .header("User-Agent", DESKTOP_USER_AGENT)
                .header("Accept", "application/rss+xml,application/xml,text/xml;q=0.9,*/*;q=0.8")
                .build()
            sharedHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val xml = resp.body?.string().orEmpty()
                if (xml.isBlank()) return@use
                val doc = Jsoup.parse(xml, "$base/", org.jsoup.parser.Parser.xmlParser())
                doc.select("item").take(24).forEach { entry ->
                    val link = UrlSecurity.normalizeAndValidateHttpUrl(entry.selectFirst("link")?.text()) ?: return@forEach
                    val title = cleanTitle(entry.selectFirst("title")?.text().orEmpty())
                    if (title.length < 3 || isJunkTitle(title)) return@forEach
                    val descHtml = entry.selectFirst("content|encoded")?.text()
                        ?: entry.selectFirst("description")?.text()
                        .orEmpty()
                    val poster = entry.selectFirst("media|thumbnail, media|content, enclosure")?.attr("url")
                        ?.let { UrlSecurity.normalizeAndValidateHttpUrl(it) }
                        ?: if (descHtml.isNotBlank()) {
                            Jsoup.parse(descHtml, link).selectFirst("img")?.let { img ->
                                extractBestImageUrl(img.parent() ?: img, img, link)
                            }.orEmpty()
                        } else ""
                    val item = classifyItem(
                        source = source,
                        title = title,
                        pageUrl = link,
                        posterUrl = poster,
                        discoveredAt = now - results.size,
                    )
                    results.putIfAbsent(item.id, item)
                }
            }
        } catch (_: Exception) {
            // Silent fallback
        }

        return results.values.toList()
    }

    suspend fun searchSource(source: SourceSiteEntity, query: String): SyncOutcome = withContext(Dispatchers.IO) {
        val searchUrl = UrlSecurity.buildSearchUrlForSource(source.url, query)
        fetchSource(source.copy(url = searchUrl))
    }

    private fun extractItemsFromDocument(
        doc: Document,
        source: SourceSiteEntity,
        baseUrl: String,
    ): List<MediaItemEntity> {
        val results = LinkedHashMap<String, MediaItemEntity>()
        val now = System.currentTimeMillis()

        // Comprehensive card selectors covering WordPress movie & anime themes
        // (AnimeStream, Toroflix, DooPlay, PsyPlay, Zoro/Flw, MovieBox, etc.)
        val cardSelectors = listOf(
            ".listupd article",
            ".bsx",
            ".bs",
            ".film_list-wrap .flw-item",
            ".film-poster",
            ".anime-card",
            ".series-card",
            ".episode-card",
            ".TPost",
            ".TPostMv",
            "article",
            ".movie-item",
            ".ml-item",
            ".item",
            ".post",
            ".thumb",
            ".figure",
            ".poster",
            ".grid > div",
            ".cards .card",
            ".recent-posts li",
            "ul.recent li",
            "a[href*='/series/']:has(img)",
            "a[href*='/epi/']:has(img)",
            "a[href*='/anime/']:has(img)",
            "a[href*='/watch/']:has(img)",
        )

        for (selector in cardSelectors) {
            val elements = doc.select(selector)
            if (elements.size < 2) continue
            for (el in elements) {
                val item = parseCardElement(el, source, baseUrl, now - results.size) ?: continue
                val existing = results[item.id]
                if (existing == null) {
                    results[item.id] = item
                } else if (existing.posterUrl.isBlank() && item.posterUrl.isNotBlank()) {
                    results[item.id] = item
                }
                if (results.size >= 48) break
            }
            if (results.size >= 36) break
        }

        // Fallback: any anchor wrapping a real image
        if (results.size < 10) {
            val imgLinks = doc.select("a[href]:has(img)")
            for (anchor in imgLinks) {
                val item = parseAnchorWithImage(anchor, source, baseUrl, now - results.size) ?: continue
                val existing = results[item.id]
                if (existing == null || (existing.posterUrl.isBlank() && item.posterUrl.isNotBlank())) {
                    results[item.id] = item
                }
                if (results.size >= 48) break
            }
        }

        // Prioritize items that have both a clean title and a real poster image
        return results.values
            .sortedByDescending { if (it.posterUrl.isNotBlank()) 1 else 0 }
            .take(48)
    }

    private fun parseCardElement(
        el: Element,
        source: SourceSiteEntity,
        baseUrl: String,
        timestamp: Long,
    ): MediaItemEntity? {
        val anchor = el.selectFirst("a[href]:has(img)")
            ?: el.selectFirst("a.tip[href], h2 a[href], h3 a[href], a[href]")
            ?: return null
        val rawHref = anchor.attr("abs:href").ifBlank { anchor.attr("href") }.substringBefore('#')
        val resolvedUrl = resolveSafeUrl(rawHref, baseUrl) ?: return null
        if (UrlSecurity.isJunkCatalogLink(resolvedUrl) || UrlSecurity.isAdOrPopupUrl(resolvedUrl)) {
            return null
        }

        val img = el.selectFirst("img") ?: anchor.selectFirst("img")
        val posterUrl = extractBestImageUrl(el, img, baseUrl)

        val title = listOf(
            el.selectFirst(".tt, .ttt, .entry-title, .film-name, .anime-title, .title, h2, h3, h4, figcaption, .name")?.text(),
            anchor.attr("title"),
            anchor.attr("data-title"),
            img?.attr("alt"),
            img?.attr("title"),
            anchor.text(),
        ).mapNotNull { it?.let(::cleanTitle) }
            .firstOrNull { it.length >= 3 && !isJunkTitle(it) }
            ?: return null

        return classifyItem(
            source = source,
            title = title,
            pageUrl = resolvedUrl,
            posterUrl = posterUrl,
            discoveredAt = timestamp,
        )
    }

    private fun parseAnchorWithImage(
        anchor: Element,
        source: SourceSiteEntity,
        baseUrl: String,
        timestamp: Long,
    ): MediaItemEntity? {
        val rawHref = anchor.attr("abs:href").ifBlank { anchor.attr("href") }.substringBefore('#')
        val resolvedUrl = resolveSafeUrl(rawHref, baseUrl) ?: return null
        if (UrlSecurity.isJunkCatalogLink(resolvedUrl) || UrlSecurity.isAdOrPopupUrl(resolvedUrl)) {
            return null
        }

        val img = anchor.selectFirst("img") ?: return null
        val posterUrl = extractBestImageUrl(anchor, img, baseUrl)
        if (posterUrl.isBlank()) return null

        val title = listOf(
            anchor.attr("title"),
            anchor.attr("data-title"),
            img.attr("alt"),
            img.attr("title"),
            anchor.text(),
        ).mapNotNull { it?.let(::cleanTitle) }
            .firstOrNull { it.length >= 3 && !isJunkTitle(it) }
            ?: return null

        return classifyItem(
            source = source,
            title = title,
            pageUrl = resolvedUrl,
            posterUrl = posterUrl,
            discoveredAt = timestamp,
        )
    }

    private fun extractBestImageUrl(container: Element, img: Element?, baseUrl: String): String {
        val candidates = ArrayList<String>()

        if (img != null) {
            listOf(
                "data-lazy-src",
                "data-src",
                "data-original",
                "data-ll-src",
                "data-cfsrc",
                "data-echo",
                "data-bg",
                "src",
            ).forEach { attr ->
                val v = img.attr(attr).trim()
                if (v.isNotBlank()) candidates.add(v)
            }
            listOf("data-lazy-srcset", "data-srcset", "srcset").forEach { attr ->
                parseSrcSetUrls(img.attr(attr)).forEach { candidates.add(it) }
            }
        }

        // Check <picture><source srcset="...">
        container.select("picture source[srcset], picture source[data-srcset]").forEach { src ->
            parseSrcSetUrls(src.attr("data-srcset").ifBlank { src.attr("srcset") }).forEach { candidates.add(it) }
        }

        // Check inline CSS background-image: url(...)
        val bgStyleRegex = Regex("""url\(['"]?(https?://[^'")]+)['"]?\)""", RegexOption.IGNORE_CASE)
        listOf(container.attr("data-bg"), container.attr("style")).forEach { raw ->
            bgStyleRegex.find(raw)?.groupValues?.getOrNull(1)?.let { candidates.add(it) }
        }
        container.selectFirst("[data-bg], [style*='background-image']")?.let { bgEl ->
            val rawBg = bgEl.attr("data-bg").ifBlank { bgEl.attr("style") }
            bgStyleRegex.find(rawBg)?.groupValues?.getOrNull(1)?.let { candidates.add(it) }
            if (rawBg.startsWith("http", true) || rawBg.startsWith("//")) candidates.add(rawBg)
        }

        for (raw in candidates) {
            if (raw.isBlank() || raw.startsWith("data:", ignoreCase = true)) continue
            val lower = raw.lowercase(Locale.ROOT)
            val pathOnly = lower.substringBefore('?')
            if (pathOnly.endsWith(".svg") ||
                pathOnly.endsWith(".gif") ||
                lower.contains("favicon") ||
                lower.contains("/avatar") ||
                lower.contains("logo.") ||
                lower.contains("/logo") ||
                lower.contains("placeholder") ||
                lower.contains("blank.")
            ) {
                continue
            }
            val safe = resolveSafeUrl(raw, baseUrl)
            if (safe != null) return safe
        }
        return ""
    }

    private fun parseSrcSetUrls(srcSet: String): List<String> {
        if (srcSet.isBlank()) return emptyList()
        return srcSet.split(',')
            .mapNotNull { entry ->
                entry.trim().substringBefore(' ').trim().takeIf { it.isNotBlank() && !it.startsWith("data:", true) }
            }
            .reversed() // Prefer higher-resolution entries listed last
    }

    private fun resolveSafeUrl(raw: String, baseUrl: String): String? {
        if (raw.isBlank()) return null
        val candidate = try {
            when {
                raw.startsWith("http://", true) || raw.startsWith("https://", true) -> raw
                raw.startsWith("//") -> "https:$raw"
                else -> java.net.URI(baseUrl).resolve(raw).toString()
            }
        } catch (_: Exception) {
            return null
        }
        return UrlSecurity.normalizeAndValidateHttpUrl(candidate)
    }

    private val PLATFORM_LOGO_TITLES = setOf(
        "netflix", "prime", "prime video", "primevideo", "amazon prime", "amazon prime video",
        "jiohotstar", "jio hotstar", "hotstar", "disney+", "disney", "disney-", "disney plus",
        "disney+ hotstar", "disney plus hotstar", "sonyliv", "sony liv", "sony", "zee5", "zee",
        "hoichoi", "chorki", "bongo", "bongobd", "jiocinema", "jio cinema", "jio",
        "mx player", "altbalaji", "ullu", "voot", "aha", "sunnxt", "sun nxt",
        "apple tv", "apple tv+", "apple", "hbo", "hbo max", "hbomax", "max",
        "hulu", "paramount", "paramount+", "peacock", "crunchyroll", "bilibili",
        "viki", "rakuten", "rakuten viki", "viki rakuten", "funimation", "hidive",
        "iqiyi", "wetv", "youku", "kocowa", "starz", "showtime", "tubi", "pluto",
        "pluto tv", "colors", "star plus", "starplus", "dangal", "shemaroo", "eros now",
        "erosnow", "lionsgate", "lionsgate play", "mubi", "shudder", "amc+", "discovery+",
        "bollywood", "hollywood", "south", "tollywood", "kollywood", "dual audio",
        "hindi dubbed", "web series", "tv shows", "movies", "anime", "latest",
    )

    private val PLATFORM_LOGO_SUBSTRINGS = listOf(
        "rakuten viki", "viki rakuten", "disney+", "disney plus", "disney-",
        "prime video", "jiohotstar", "jio hotstar", "sony liv", "sonyliv",
        "hbo max", "apple tv+", "crunchyroll", "hoichoi", "jiocinema",
        "zee5", "mx player", "sun nxt", "altbalaji", "lionsgate play",
    )

    fun isPlatformLogoTitle(title: String): Boolean {
        val norm = title.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9+\\- ]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (norm in PLATFORM_LOGO_TITLES) return true
        val stripped = norm.replace(Regex("[+\\-]+"), "").trim()
        if (stripped in PLATFORM_LOGO_TITLES) return true
        // Catch short brand-only cards such as "Disney+ Shows", "Viki Originals", "SonyLiv OTT"
        val words = norm.split(' ').filter { it.isNotBlank() }
        if (words.size <= 3 && PLATFORM_LOGO_SUBSTRINGS.any { norm.contains(it) }) return true
        if (words.size == 2 && words[0] in PLATFORM_LOGO_TITLES &&
            words[1] in setOf("ott", "originals", "original", "shows", "movies", "series", "tv", "plus", "max", "live", "app", "channel", "hd")
        ) {
            return true
        }
        return false
    }

    private fun isJunkTitle(title: String): Boolean {
        val lower = title.lowercase(Locale.ROOT).trim()
        val blocked = setOf(
            "home", "login", "sign up", "register", "dmca", "privacy policy",
            "contact us", "disclaimer", "join telegram", "telegram", "download app",
            "advertisement", "cookie", "copyright", "next page", "previous",
            "hd", "sub", "dub", "new", "watch", "play", "download", "ongoing", "completed",
        )
        return lower in blocked ||
            isPlatformLogoTitle(lower) ||
            lower.startsWith("join our ") ||
            Regex("""^(ep|episode)\s*\d+$""").matches(lower)
    }

    fun cleanTitle(raw: String): String {
        return raw
            .replace(Regex("\\s+"), " ")
            .replace(Regex("(?i)^(download|watch\\s+online|watch)\\s+"), "")
            .replace(Regex("(?i)\\s*\\b(hd|fhd|uhd|sub|dub|ongoing|completed)\\s*$"), "")
            .trim()
            .trim('-', '|', ':', '•')
            .trim()
            .take(140)
    }

    /**
     * Produces a crisp MovieBox-style headline title by stripping release tags, codecs,
     * resolutions, empty parentheses, and audio bitrate noise (e.g., "King (2026) ( )" -> "King (2026)").
     */
    fun displayTitle(raw: String): String {
        val cleaned = raw
            .replace(Regex("\\s+"), " ")
            .replace(Regex("(?i)^(download|watch\\s+online|watch)\\s+"), "")
            .replace(Regex("\\|.*$"), "")
            .replace(Regex("\\[.*?\\]"), " ")
            .replace(Regex("(?i)\\b(2160p|1080p|720p|480p|360p|4k|uhd|fhd|hdrip|hdtc|hdcam|camrip|v3cam|web[- ]?dl|webrip|bluray|brrip|hdtv|dvdrip|hevc|avc|x264|x265|10bit|hdr10?|dolby|atmos|aac|dd5\\.1|dd2\\.0|ddp5\\.1|esubs?|msubs?|hc[- ]?esub|dual audio|multi audio|full movie|unrated|extended|remastered|clean|nf|amzn|jiohotstar|hotstar|zee5|sonyliv)\\b"), " ")
            .replace(Regex("(?i)\\b(hindi|english|bangla|bengali|tamil|telugu|malayalam|kannada|punjabi|korean|japanese)\\s*(&|and|/)?\\s*(hindi|english|bangla|bengali|tamil|telugu|malayalam|kannada|punjabi|korean|japanese)?\\b"), " ")
            .replace(Regex("\\(\\s*[^0-9a-zA-Z]*\\s*\\)"), " ")
            .replace(Regex("\\(\\s*(?:clean|dual|multi|hindi|english|bangla|dd2\\.0|dd5\\.1|esub)\\s*\\)", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\(\\s*\\)"), " ")
            .replace(Regex("\\s+[&+,/\\-]+\\s*$"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('-', '|', ':', '•', '&', ',')
            .trim()
        return if (cleaned.length >= 2) cleaned.take(72) else cleanTitle(raw).take(72)
    }

    private val SITE_SPAM_PATTERNS = listOf(
        "hdhub4u", "4khdhub", "hdplay4u", "animedekho", "india4movies",
        "movielinkbd", "novahd", "moviebox01", "yomi.to", "yomi.is", "welcome to official",
        "free download hd movies", "download hd movies", "join telegram",
        "looking for", "watch and get the full", "official website",
        "enjoy latest movies from bollywood", "south indian", "telegram channel",
        "bookmark yomi",
    )

    fun sanitizeSynopsis(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val collapsed = raw
            .replace(Regex("\\s+"), " ")
            .replace(Regex("(?i)^looking for .+?(download|watch)\\?\\s*"), "")
            .replace(Regex("(?i)watch and get the full\\s+full movie\\s*in\\s*\\|?\\s*hd quality\\.?"), "")
            .trim()
        val lower = collapsed.lowercase(Locale.ROOT)
        if (SITE_SPAM_PATTERNS.any { lower.contains(it) }) {
            // Try salvaging clean story sentences that don't mention site names or download spam
            val kept = collapsed
                .split(Regex("(?<=[.!?])\\s+"))
                .filter { sentence ->
                    val sLower = sentence.lowercase(Locale.ROOT)
                    sentence.length >= 18 && SITE_SPAM_PATTERNS.none { sLower.contains(it) }
                }
                .joinToString(" ")
                .trim()
            return kept.take(360)
        }
        return collapsed.take(360)
    }

    /**
     * Generates a canonical deduplication key so identical movies/anime found across
     * multiple configured sources collapse cleanly into a single card.
     */
    fun normalizeTitleKey(rawTitle: String): String {
        val cleaned = rawTitle.lowercase(Locale.ROOT)
            .replace(Regex("\\((19|20)\\d{2}\\)"), " ")
            .replace(Regex("\\b(19|20)\\d{2}\\b"), " ")
            .replace(Regex("\\[(.*?)\\]"), " ")
            .replace(Regex("\\b(480p|720p|1080p|2160p|4k|hdrip|hdtc|hdcam|web-dl|webrip|bluray|brrip|hdtv|hevc|x264|x265|hindi|english|bangla|bengali|tamil|telugu|dual audio|multi audio|dubbed|subbed|sub|dub|esub|hq|full movie|free|online|watch|download|season\\s*\\d+|s\\d+|complete|clean)\\b"), " ")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
        return cleaned.ifBlank { rawTitle.lowercase(Locale.ROOT).trim() }
    }

    fun classifyItem(
        source: SourceSiteEntity,
        title: String,
        pageUrl: String,
        posterUrl: String,
        discoveredAt: Long = System.currentTimeMillis(),
    ): MediaItemEntity {
        val lower = "$title $pageUrl ${source.category} ${source.languages}".lowercase(Locale.ROOT)

        val category = when {
            source.id == DefaultSources.PRIMARY_ANIME_SOURCE_ID ||
                source.category.contains("Anime", true) ||
                lower.contains("anime") ||
                lower.contains("donghua") ||
                lower.contains("ova") ||
                lower.contains("ona") ||
                Regex("(?i)\\b(naruto|one piece|solo leveling|jujutsu|demon slayer|attack on titan|bleach|dragon ball|dandadan|chainsaw man|death note|tokyo revengers|blue lock|my hero academia|spyxfamily|spy x family)\\b").containsMatchIn(title) ||
                (lower.contains("episode") && (lower.contains("sub") || lower.contains("dub"))) ->
                "Anime"
            lower.contains("season") ||
                lower.contains("/series/") ||
                lower.contains("/tv/") ||
                lower.contains("/show/") ||
                lower.contains("tv series") ||
                lower.contains("tv show") ||
                Regex("(?i)\\b(s\\d{1,2}\\s*(ep|e)?\\d{1,2}|web[- ]?series|complete season|full season|miniseries|mini[- ]series|episode\\s*\\d+|ep\\s*\\d+)\\b").containsMatchIn(title) ->
                "Series"
            else -> "Movie"
        }

        val languageTag = when {
            lower.contains("bangla") || lower.contains("bengali") || lower.contains("kolkata") || lower.contains("bongo") -> "Bangla"
            lower.contains("dual audio") -> "Dual Audio"
            lower.contains("hindi") -> "Hindi"
            lower.contains("english") || lower.contains("hollywood") -> "English"
            source.languages.contains("Bangla", true) -> "Bangla"
            source.languages.contains("Hindi", true) -> "Hindi"
            source.languages.contains("English", true) -> "English"
            else -> "All"
        }

        val qualityTag = when {
            lower.contains("2160p") || lower.contains("4k") -> "4K"
            lower.contains("1080p") -> "1080p"
            lower.contains("720p") -> "720p"
            lower.contains("480p") -> "480p"
            lower.contains("web-dl") || lower.contains("webrip") -> "WEB-DL"
            lower.contains("bluray") || lower.contains("brrip") -> "BluRay"
            lower.contains("hdrip") || lower.contains("hq") -> "HD"
            else -> ""
        }

        val yearTag = Regex("\\b(199\\d|20[0-2]\\d)\\b").find(title)?.value.orEmpty()

        return MediaItemEntity(
            id = UrlSecurity.sha256(pageUrl),
            sourceId = source.id,
            sourceName = source.name,
            title = cleanTitle(title),
            pageUrl = pageUrl,
            posterUrl = posterUrl,
            category = category,
            languageTag = languageTag,
            qualityTag = qualityTag,
            yearTag = yearTag,
            discoveredAt = discoveredAt,
            isNew = true,
        )
    }
}
