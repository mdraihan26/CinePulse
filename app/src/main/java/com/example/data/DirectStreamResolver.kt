package com.example.data

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.util.Locale
import java.util.concurrent.TimeUnit

data class ResolvedStream(
    val label: String,
    val serverName: String,
    val url: String,
    val formatBadge: String,
    val qualityScore: Int = 0,
    val referer: String,
    val isDirectMedia: Boolean,
    val latencyMs: Long = -1L,
    val isHealthy: Boolean = true,
)

data class ResolvedEpisode(
    val label: String,
    val pageUrl: String,
)

data class ResolvedMediaDetails(
    val pageUrl: String,
    val synopsis: String = "",
    val posterUrl: String = "",
    val directStreams: List<ResolvedStream> = emptyList(),
    val embedPlayers: List<ResolvedStream> = emptyList(),
    val episodes: List<ResolvedEpisode> = emptyList(),
    val bestAutoStream: ResolvedStream? = null,
    val requiresInlinePlayer: Boolean = false,
)

/**
 * Resolves playable video streams, checks each server's health & latency concurrently,
 * ranks the best working server automatically as "Auto (Best)", and extracts synopsis,
 * poster artwork, embedded player options, and episode lists — all strictly inside the app.
 */
object DirectStreamResolver {

    private val probeClient: OkHttpClient by lazy {
        SourceSyncEngine.sharedHttpClient.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    /**
     * Resolves and merges streams from ALL matching source pages for a deduplicated title,
     * probes server health & latency concurrently, and ranks the single best working stream first.
     */
    suspend fun resolveAcrossSources(
        pageUrls: List<String>,
        fallbackTitle: String = "",
    ): ResolvedMediaDetails = withContext(Dispatchers.IO) {
        val uniqueUrls = pageUrls
            .mapNotNull { UrlSecurity.normalizeAndValidateHttpUrl(it) }
            .distinct()
            .take(4)
        if (uniqueUrls.isEmpty()) {
            return@withContext ResolvedMediaDetails(pageUrl = "", requiresInlinePlayer = true)
        }
        if (uniqueUrls.size == 1) {
            return@withContext resolve(uniqueUrls.first(), fallbackTitle)
        }

        val results = coroutineScope {
            uniqueUrls.map { url ->
                async(Dispatchers.IO) {
                    try {
                        resolve(url, fallbackTitle)
                    } catch (_: Exception) {
                        null
                    }
                }
            }.awaitAll().filterNotNull()
        }

        if (results.isEmpty()) {
            return@withContext ResolvedMediaDetails(
                pageUrl = uniqueUrls.first(),
                requiresInlinePlayer = true,
            )
        }

        val mergedDirect = LinkedHashMap<String, ResolvedStream>()
        val mergedEmbeds = LinkedHashMap<String, ResolvedStream>()
        val mergedEpisodes = LinkedHashMap<String, ResolvedEpisode>()
        var bestSynopsis = ""
        var bestPoster = ""

        results.forEach { res ->
            if (bestSynopsis.isBlank() && res.synopsis.isNotBlank()) bestSynopsis = res.synopsis
            if (bestPoster.isBlank() && res.posterUrl.isNotBlank()) bestPoster = res.posterUrl
            res.directStreams.forEach { s -> mergedDirect.putIfAbsent(s.url, s) }
            res.embedPlayers.forEach { e -> mergedEmbeds.putIfAbsent(e.url, e) }
            res.episodes.forEach { ep -> mergedEpisodes.putIfAbsent(ep.pageUrl, ep) }
        }

        val rankedDirect = mergedDirect.values.sortedWith(
            compareByDescending<ResolvedStream> { it.isHealthy }
                .thenByDescending { it.qualityScore }
                .thenBy { if (it.latencyMs < 0L) Long.MAX_VALUE else it.latencyMs },
        ).mapIndexed { idx, stream ->
            val label = "Server ${idx + 1}"
            stream.copy(serverName = label, label = "$label • ${stream.formatBadge}")
        }

        val cleanEmbeds = mergedEmbeds.values.take(6).mapIndexed { idx, embed ->
            val label = "Inline Server ${idx + 1}"
            embed.copy(serverName = label, label = label)
        }

        val bestAuto = rankedDirect.firstOrNull { it.isHealthy } ?: rankedDirect.firstOrNull()

        ResolvedMediaDetails(
            pageUrl = uniqueUrls.first(),
            synopsis = bestSynopsis,
            posterUrl = bestPoster,
            directStreams = rankedDirect,
            embedPlayers = cleanEmbeds,
            episodes = mergedEpisodes.values.toList(),
            bestAutoStream = bestAuto,
            requiresInlinePlayer = bestAuto == null,
        )
    }

    suspend fun resolve(pageUrl: String, fallbackTitle: String = ""): ResolvedMediaDetails =
        withContext(Dispatchers.IO) {
            val safePage = UrlSecurity.normalizeAndValidateHttpUrl(pageUrl)
                ?: return@withContext ResolvedMediaDetails(pageUrl = pageUrl, requiresInlinePlayer = true)

            if (UrlSecurity.isDirectVideoStreamUrl(safePage)) {
                val badge = UrlSecurity.detectStreamBadge(safePage)
                val single = ResolvedStream(
                    label = "Server 1 • $badge",
                    serverName = "Server 1 ($badge)",
                    url = safePage,
                    formatBadge = badge,
                    qualityScore = computeQualityScore(safePage, badge),
                    referer = UrlSecurity.extractOrigin(safePage),
                    isDirectMedia = true,
                    isHealthy = true,
                )
                return@withContext ResolvedMediaDetails(
                    pageUrl = safePage,
                    directStreams = listOf(single),
                    bestAutoStream = single,
                )
            }

            val pageOrigin = UrlSecurity.extractOrigin(safePage)
            val directList = LinkedHashMap<String, ResolvedStream>()
            val embedList = LinkedHashMap<String, ResolvedStream>()
            val episodeList = LinkedHashMap<String, ResolvedEpisode>()
            var synopsis = ""
            var posterUrl = ""

            val html = fetchHtml(safePage, referer = pageOrigin)
            if (html.isNullOrBlank()) {
                return@withContext ResolvedMediaDetails(
                    pageUrl = safePage,
                    synopsis = if (fallbackTitle.isNotBlank()) "Tap Play to start $fallbackTitle using Auto Server inside CinePulse." else "",
                    requiresInlinePlayer = true,
                )
            }

            if (html.contains("cf-browser-verification", ignoreCase = true) ||
                html.contains("Just a moment...", ignoreCase = true) ||
                html.contains("challenges.cloudflare.com", ignoreCase = true)
            ) {
                return@withContext ResolvedMediaDetails(
                    pageUrl = safePage,
                    synopsis = "This source uses quick verification. Tap Play or select Inline Server to watch directly inside CinePulse.",
                    requiresInlinePlayer = true,
                )
            }

            val doc = Jsoup.parse(html, safePage)

            posterUrl = UrlSecurity.normalizeAndValidateHttpUrl(
                doc.selectFirst("meta[property=og:image]")?.attr("content")
                    ?: doc.selectFirst("meta[name=twitter:image]")?.attr("content")
                    ?: doc.selectFirst("article img, .poster img, .thumb img")?.attr("abs:src"),
            ).orEmpty()

            synopsis = listOf(
                doc.selectFirst("meta[property=og:description]")?.attr("content"),
                doc.selectFirst("meta[name=description]")?.attr("content"),
                doc.selectFirst(".synopsis, .description, .entry-content p, .plot")?.text(),
            ).firstOrNull { !it.isNullOrBlank() && it.trim().length >= 20 }
                ?.replace(Regex("\\s+"), " ")
                ?.replace(Regex("(?i)^looking for .+?(download|watch)\\?\\s*"), "")
                ?.replace(Regex("(?i)watch and get the full\\s+full movie\\s*in\\s*\\|?\\s*hd quality\\.?"), "")
                ?.replace(Regex("\\s+"), " ")
                ?.trim()
                ?.take(340)
                .orEmpty()

            // 1. Direct <video> / <source> tags
            doc.select("video[src], video source[src], source[src]").forEach { el ->
                val src = resolveAbsUrl(el.attr("abs:src").ifBlank { el.attr("src") }, safePage) ?: return@forEach
                if (UrlSecurity.isDirectVideoStreamUrl(src) && !directList.containsKey(src)) {
                    val badge = UrlSecurity.detectStreamBadge(src)
                    val hostTag = friendlyServerName(src, directList.size + 1)
                    directList[src] = ResolvedStream(
                        label = "$hostTag • $badge",
                        serverName = hostTag,
                        url = src,
                        formatBadge = badge,
                        qualityScore = computeQualityScore(src, badge),
                        referer = pageOrigin,
                        isDirectMedia = true,
                    )
                }
            }

            // 2. Direct stream URLs inside scripts/JSON/base64
            UrlSecurity.extractDirectStreamUrlsFromText(html).forEach { streamUrl ->
                if (!directList.containsKey(streamUrl)) {
                    val badge = UrlSecurity.detectStreamBadge(streamUrl)
                    val hostTag = friendlyServerName(streamUrl, directList.size + 1)
                    directList[streamUrl] = ResolvedStream(
                        label = "$hostTag • $badge",
                        serverName = hostTag,
                        url = streamUrl,
                        formatBadge = badge,
                        qualityScore = computeQualityScore(streamUrl, badge),
                        referer = pageOrigin,
                        isDirectMedia = true,
                    )
                }
            }
            extractBase64Streams(html, pageOrigin).forEach { stream ->
                if (!directList.containsKey(stream.url)) {
                    val hostTag = friendlyServerName(stream.url, directList.size + 1)
                    directList[stream.url] = stream.copy(
                        label = "$hostTag • ${stream.formatBadge}",
                        serverName = hostTag,
                    )
                }
            }

            // 3. Player <iframe> embeds (unwrap 1 hop quietly!)
            val iframeCandidates = LinkedHashSet<String>()
            doc.select("iframe[src], iframe[data-src], iframe[data-litespeed-src]").forEach { iframe ->
                val raw = iframe.attr("abs:src")
                    .ifBlank { iframe.attr("data-src") }
                    .ifBlank { iframe.attr("data-litespeed-src") }
                val abs = resolveAbsUrl(raw, safePage) ?: return@forEach
                if (UrlSecurity.isLikelyPlayerEmbedUrl(abs, pageOrigin)) {
                    iframeCandidates.add(abs)
                }
            }

            iframeCandidates.take(5).forEachIndexed { idx, embedUrl ->
                val embedOrigin = UrlSecurity.extractOrigin(embedUrl)
                val embedHtml = fetchHtml(embedUrl, referer = safePage)
                if (!embedHtml.isNullOrBlank()) {
                    UrlSecurity.extractDirectStreamUrlsFromText(embedHtml).forEach { unwrapped ->
                        if (!directList.containsKey(unwrapped)) {
                            val badge = UrlSecurity.detectStreamBadge(unwrapped)
                            val hostTag = friendlyServerName(unwrapped, directList.size + 1)
                            directList[unwrapped] = ResolvedStream(
                                label = "$hostTag • $badge",
                                serverName = hostTag,
                                url = unwrapped,
                                formatBadge = badge,
                                qualityScore = computeQualityScore(unwrapped, badge) + 5,
                                referer = embedOrigin.ifBlank { pageOrigin },
                                isDirectMedia = true,
                            )
                        }
                    }
                    extractBase64Streams(embedHtml, embedOrigin.ifBlank { pageOrigin }).forEach { stream ->
                        if (!directList.containsKey(stream.url)) {
                            val hostTag = friendlyServerName(stream.url, directList.size + 1)
                            directList[stream.url] = stream.copy(
                                label = "$hostTag • ${stream.formatBadge}",
                                serverName = hostTag,
                            )
                        }
                    }
                }
                val embedName = friendlyEmbedName(embedUrl, idx + 1)
                embedList[embedUrl] = ResolvedStream(
                    label = embedName,
                    serverName = embedName,
                    url = embedUrl,
                    formatBadge = "WEB",
                    qualityScore = 10 - idx,
                    referer = safePage,
                    isDirectMedia = false,
                )
            }

            // 4. Episode / Part / Quality / Server links (also follow up to 2 real stream-host links!)
            val epRegex = Regex("(?i)(episode|ep\\s*\\d+|part\\s*\\d+|season\\s*\\d+|480p|720p|1080p|4k|watch now|play now|server\\s*\\d+)")
            val externalServerHints = listOf("hubcloud", "vcloud", "gdflix", "streamwish", "vidhide", "filemoon", "streamtape", "dood", "voe", "mixdrop", "mp4upload", "pixeldrain", "gofile", "fastdl")
            val serverHopCandidates = LinkedHashSet<String>()
            doc.select("a[href]").forEach { anchor ->
                if (episodeList.size >= 24) return@forEach
                val text = anchor.text().replace(Regex("\\s+"), " ").trim()
                val rawHref = anchor.attr("abs:href").ifBlank { anchor.attr("href") }
                val abs = resolveAbsUrl(rawHref, safePage) ?: return@forEach
                if (UrlSecurity.isAdOrPopupUrl(abs) || UrlSecurity.isTrailerOrSocialEmbedUrl(abs) || abs == safePage) return@forEach

                if (UrlSecurity.isDirectVideoStreamUrl(abs)) {
                    if (!directList.containsKey(abs)) {
                        val badge = UrlSecurity.detectStreamBadge(abs)
                        val hostTag = friendlyServerName(abs, directList.size + 1)
                        directList[abs] = ResolvedStream(
                            label = if (text.length in 3..28) text else "$hostTag • $badge",
                            serverName = hostTag,
                            url = abs,
                            formatBadge = badge,
                            qualityScore = computeQualityScore("$text $abs", badge),
                            referer = pageOrigin,
                            isDirectMedia = true,
                        )
                    }
                    return@forEach
                }

                val lowerAbs = abs.lowercase(Locale.ROOT)
                if (externalServerHints.any { lowerAbs.contains(it) } && serverHopCandidates.size < 3) {
                    serverHopCandidates.add(abs)
                }

                if (text.length in 3..56 && epRegex.containsMatchIn(text) &&
                    UrlSecurity.isSameSite(abs, safePage) && !UrlSecurity.isJunkCatalogLink(abs)
                ) {
                    episodeList.putIfAbsent(abs, ResolvedEpisode(label = text, pageUrl = abs))
                }
            }

            // Quietly peek at up to 2 external stream-host links to unwrap real direct video URLs
            if (directList.isEmpty() && serverHopCandidates.isNotEmpty()) {
                serverHopCandidates.take(2).forEachIndexed { idx, serverUrl ->
                    val hopOrigin = UrlSecurity.extractOrigin(serverUrl)
                    val hopHtml = fetchHtml(serverUrl, referer = safePage)
                    if (!hopHtml.isNullOrBlank()) {
                        UrlSecurity.extractDirectStreamUrlsFromText(hopHtml).forEach { unwrapped ->
                            if (!directList.containsKey(unwrapped)) {
                                val badge = UrlSecurity.detectStreamBadge(unwrapped)
                                val hostTag = friendlyServerName(unwrapped, directList.size + 1)
                                directList[unwrapped] = ResolvedStream(
                                    label = "$hostTag • $badge",
                                    serverName = hostTag,
                                    url = unwrapped,
                                    formatBadge = badge,
                                    qualityScore = computeQualityScore(unwrapped, badge) + 4,
                                    referer = hopOrigin.ifBlank { pageOrigin },
                                    isDirectMedia = true,
                                )
                            }
                        }
                        if (embedList.size < 4 && UrlSecurity.isLikelyPlayerEmbedUrl(serverUrl, pageOrigin)) {
                            val eName = friendlyEmbedName(serverUrl, embedList.size + idx + 1)
                            embedList.putIfAbsent(
                                serverUrl,
                                ResolvedStream(
                                    label = eName,
                                    serverName = eName,
                                    url = serverUrl,
                                    formatBadge = "WEB",
                                    qualityScore = 8 - idx,
                                    referer = safePage,
                                    isDirectMedia = false,
                                ),
                            )
                        }
                    }
                }
            }

            // 5. Smart Auto Server Health Check: probe top 6 direct servers concurrently
            val probedDirect = probeAndRankStreams(directList.values.toList())
            val bestAuto = probedDirect.firstOrNull { it.isHealthy }
                ?: probedDirect.firstOrNull()

            ResolvedMediaDetails(
                pageUrl = safePage,
                synopsis = synopsis.ifBlank {
                    if (fallbackTitle.isNotBlank()) "Watch $fallbackTitle right inside CinePulse. Auto Server automatically picks the fastest working HD server for smooth playback." else ""
                },
                posterUrl = posterUrl,
                directStreams = probedDirect,
                embedPlayers = embedList.values.toList(),
                episodes = episodeList.values.toList(),
                bestAutoStream = bestAuto,
                requiresInlinePlayer = bestAuto == null,
            )
        }

    /**
     * Quickly pings candidate stream URLs with a lightweight Range request to detect live servers,
     * measure latency, and rank the fastest highest-quality stream first for Auto mode.
     */
    private suspend fun probeAndRankStreams(streams: List<ResolvedStream>): List<ResolvedStream> =
        coroutineScope {
            if (streams.isEmpty()) return@coroutineScope emptyList()
            val probed = streams.take(6).map { stream ->
                async(Dispatchers.IO) {
                    val start = System.currentTimeMillis()
                    try {
                        val req = Request.Builder()
                            .url(stream.url)
                            .header("User-Agent", SourceSyncEngine.MOBILE_USER_AGENT)
                            .header("Range", "bytes=0-1")
                            .apply {
                                if (stream.referer.isNotBlank()) header("Referer", stream.referer)
                            }
                            .build()
                        probeClient.newCall(req).execute().use { resp ->
                            val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                            val ok = resp.code in 200..399
                            stream.copy(
                                isHealthy = ok,
                                latencyMs = latency,
                            )
                        }
                    } catch (_: Exception) {
                        stream.copy(isHealthy = false, latencyMs = 9999L)
                    }
                }
            }.awaitAll()

            val rest = streams.drop(6)
            (probed + rest).sortedWith(
                compareByDescending<ResolvedStream> { it.isHealthy }
                    .thenByDescending { it.qualityScore }
                    .thenBy { if (it.latencyMs < 0L) Long.MAX_VALUE else it.latencyMs },
            )
        }

    private fun computeQualityScore(url: String, badge: String): Int {
        val lower = url.lowercase(Locale.ROOT)
        var score = when (badge) {
            "HLS" -> 55
            "DASH" -> 50
            "MP4" -> 42
            "MKV" -> 38
            else -> 30
        }
        score += when {
            lower.contains("2160") || lower.contains("4k") -> 40
            lower.contains("1080") -> 30
            lower.contains("720") -> 20
            lower.contains("480") -> 10
            else -> 15
        }
        return score
    }

    private fun friendlyServerName(url: String, index: Int): String {
        val host = UrlSecurity.extractHost(url).lowercase(Locale.ROOT)
        return when {
            host.contains("cdn") -> "Turbo $index"
            host.contains("cloudflare") -> "Cloud $index"
            host.contains("stream") -> "HD Stream $index"
            else -> "Server $index"
        }
    }

    private fun friendlyEmbedName(url: String, index: Int): String = "Inline Server $index"

    private fun extractBase64Streams(html: String, referer: String): List<ResolvedStream> {
        val found = ArrayList<ResolvedStream>()
        val atobRegex = Regex("""atob\(["']([A-Za-z0-9+/=]{16,})["']\)""")
        atobRegex.findAll(html).take(12).forEach { match ->
            try {
                val decoded = String(Base64.decode(match.groupValues[1], Base64.DEFAULT))
                UrlSecurity.extractDirectStreamUrlsFromText(decoded).forEach { url ->
                    val badge = UrlSecurity.detectStreamBadge(url)
                    found.add(
                        ResolvedStream(
                            label = "Stream • $badge",
                            serverName = "Stream",
                            url = url,
                            formatBadge = badge,
                            qualityScore = computeQualityScore(url, badge),
                            referer = referer,
                            isDirectMedia = true,
                        ),
                    )
                }
            } catch (_: Exception) {
                // Skip invalid base64
            }
        }
        return found
    }

    private fun fetchHtml(url: String, referer: String): String? {
        val safe = UrlSecurity.normalizeAndValidateHttpUrl(url) ?: return null
        return try {
            val req = Request.Builder()
                .url(safe)
                .header("User-Agent", SourceSyncEngine.MOBILE_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9,bn;q=0.8,hi;q=0.8")
                .apply {
                    if (referer.isNotBlank()) header("Referer", referer)
                }
                .build()
            SourceSyncEngine.sharedHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveAbsUrl(raw: String, baseUrl: String): String? {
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
}
