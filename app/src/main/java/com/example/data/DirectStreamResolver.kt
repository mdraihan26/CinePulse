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
    val cookies: String = "",
    val isDirectMedia: Boolean,
    val latencyMs: Long = -1L,
    val isHealthy: Boolean = true,
)

data class CastMember(
    val name: String,
    val photoUrl: String = "",
)

data class ResolvedEpisode(
    val label: String,
    val pageUrl: String,
    val thumbnailUrl: String = "",
    val seasonLabel: String = "Season 1",
)

data class ResolvedMediaDetails(
    val pageUrl: String,
    val synopsis: String = "",
    val posterUrl: String = "",
    val rating: String = "",
    val duration: String = "",
    val audioLanguages: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
    val director: String = "",
    val releaseDate: String = "",
    val cast: List<CastMember> = emptyList(),
    val directStreams: List<ResolvedStream> = emptyList(),
    val embedPlayers: List<ResolvedStream> = emptyList(),
    val episodes: List<ResolvedEpisode> = emptyList(),
    val bestAutoStream: ResolvedStream? = null,
    val requiresInlinePlayer: Boolean = false,
    val sniffQueueUrls: List<String> = emptyList(),
)

/**
 * Resolves playable video streams, checks each server's health & latency concurrently,
 * ranks the best working server automatically as "Auto (Best)", and extracts synopsis,
 * poster artwork, embedded player options, and episode lists — all strictly inside the app.
 */
object DirectStreamResolver {

    private val probeClient: OkHttpClient by lazy {
        SourceSyncEngine.sharedHttpClient.newBuilder()
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(2500, TimeUnit.MILLISECONDS)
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
        val mergedAudio = LinkedHashSet<String>()
        val mergedGenres = LinkedHashSet<String>()
        val mergedCast = LinkedHashMap<String, CastMember>()
        var bestSynopsis = ""
        var bestPoster = ""
        var bestRating = ""
        var bestDuration = ""
        var bestDirector = ""
        var bestReleaseDate = ""

        results.forEach { res ->
            if (bestSynopsis.isBlank() && res.synopsis.isNotBlank()) bestSynopsis = res.synopsis
            if (bestPoster.isBlank() && res.posterUrl.isNotBlank()) bestPoster = res.posterUrl
            if (bestRating.isBlank() && res.rating.isNotBlank()) bestRating = res.rating
            if (bestDuration.isBlank() && res.duration.isNotBlank()) bestDuration = res.duration
            if (bestDirector.isBlank() && res.director.isNotBlank()) bestDirector = res.director
            if (bestReleaseDate.isBlank() && res.releaseDate.isNotBlank()) bestReleaseDate = res.releaseDate
            mergedAudio.addAll(res.audioLanguages)
            mergedGenres.addAll(res.genres)
            res.cast.forEach { c -> mergedCast.putIfAbsent(c.name.lowercase(Locale.ROOT), c) }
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

        val sniffQueue = buildList {
            results.forEach { res ->
                res.embedPlayers.forEach { add(it.url) }
            }
            uniqueUrls.forEach { url ->
                if (UrlSecurity.isRealMovieDetailUrl(url)) add(url)
            }
        }.distinct().take(5)

        ResolvedMediaDetails(
            pageUrl = uniqueUrls.first(),
            synopsis = bestSynopsis,
            posterUrl = bestPoster,
            rating = bestRating,
            duration = bestDuration,
            audioLanguages = mergedAudio.toList().take(6),
            genres = mergedGenres.toList().take(5),
            director = bestDirector,
            releaseDate = bestReleaseDate,
            cast = mergedCast.values.toList().take(10),
            directStreams = rankedDirect,
            embedPlayers = cleanEmbeds,
            episodes = mergedEpisodes.values.toList(),
            bestAutoStream = bestAuto,
            requiresInlinePlayer = bestAuto == null,
            sniffQueueUrls = sniffQueue,
        )
    }

    /**
     * Fast resolver tuned for hdplay4u.net (Movies & Series) and yomi.to (Anime):
     * searches only the relevant catalog if no direct/embed/sniff URL is available yet.
     */
    suspend fun resolveWithAutoMirrorSearch(
        pageUrls: List<String>,
        title: String,
    ): ResolvedMediaDetails = withContext(Dispatchers.IO) {
        val initial = resolveAcrossSources(pageUrls, title)
        if (initial.directStreams.isNotEmpty() || initial.embedPlayers.isNotEmpty() || initial.sniffQueueUrls.isNotEmpty()) {
            return@withContext initial
        }
        val cleanQuery = SourceSyncEngine.displayTitle(title)
            .replace(Regex("\\((19|20)\\d{2}\\)"), "")
            .trim()
        if (cleanQuery.length < 2) return@withContext initial

        val targetKey = SourceSyncEngine.normalizeTitleKey(cleanQuery)
        val alreadyTried = pageUrls.toSet()
        val isAnimeUrl = pageUrls.any { it.contains("yomi.", ignoreCase = true) }
        val primarySource = DefaultSources.items.firstOrNull {
            if (isAnimeUrl) it.id == DefaultSources.PRIMARY_ANIME_SOURCE_ID
            else it.id == DefaultSources.PRIMARY_MOVIE_SOURCE_ID
        } ?: DefaultSources.items.firstOrNull() ?: return@withContext initial

        val discoveredUrl = try {
            val outcome = SourceSyncEngine.searchSource(primarySource, cleanQuery)
            outcome.extractedItems
                .firstOrNull { item ->
                    val key = SourceSyncEngine.normalizeTitleKey(item.title)
                    key == targetKey || key.contains(targetKey) || targetKey.contains(key)
                }
                ?.pageUrl
                ?.takeIf { it !in alreadyTried }
        } catch (_: Exception) {
            null
        } ?: return@withContext initial

        val merged = resolve(discoveredUrl, title)
        val mergedSniffQueue = (merged.sniffQueueUrls + initial.sniffQueueUrls + listOf(discoveredUrl) + pageUrls)
            .filter { UrlSecurity.isSafeHttpUrl(it) && !UrlSecurity.isAdOrPopupUrl(it) && !UrlSecurity.isTrailerOrSocialEmbedUrl(it) }
            .distinct()
            .take(4)
        merged.copy(
            synopsis = merged.synopsis.ifBlank { initial.synopsis },
            posterUrl = merged.posterUrl.ifBlank { initial.posterUrl },
            rating = merged.rating.ifBlank { initial.rating },
            duration = merged.duration.ifBlank { initial.duration },
            audioLanguages = merged.audioLanguages.ifEmpty { initial.audioLanguages },
            genres = merged.genres.ifEmpty { initial.genres },
            director = merged.director.ifBlank { initial.director },
            releaseDate = merged.releaseDate.ifBlank { initial.releaseDate },
            cast = merged.cast.ifEmpty { initial.cast },
            episodes = merged.episodes.ifEmpty { initial.episodes },
            sniffQueueUrls = mergedSniffQueue,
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
                    synopsis = if (fallbackTitle.isNotBlank()) "Watch $fallbackTitle directly inside CinePulse." else "",
                    requiresInlinePlayer = true,
                    sniffQueueUrls = listOfNotNull(safePage.takeIf { UrlSecurity.isRealMovieDetailUrl(it) }),
                )
            }

            if (html.contains("cf-browser-verification", ignoreCase = true) ||
                html.contains("Just a moment...", ignoreCase = true) ||
                html.contains("challenges.cloudflare.com", ignoreCase = true)
            ) {
                return@withContext ResolvedMediaDetails(
                    pageUrl = safePage,
                    synopsis = if (fallbackTitle.isNotBlank()) "Watch $fallbackTitle directly inside CinePulse." else "",
                    requiresInlinePlayer = true,
                    sniffQueueUrls = listOfNotNull(safePage.takeIf { UrlSecurity.isRealMovieDetailUrl(it) }),
                )
            }

            val doc = Jsoup.parse(html, safePage)

            posterUrl = UrlSecurity.normalizeAndValidateHttpUrl(
                doc.selectFirst("meta[property=og:image]")?.attr("content")
                    ?: doc.selectFirst("meta[name=twitter:image]")?.attr("content")
                    ?: doc.selectFirst("article img, .poster img, .thumb img")?.attr("abs:src"),
            ).orEmpty()

            synopsis = listOf(
                doc.selectFirst(".synopsis, .plot, .storyline, .overview, .wp-content p")?.text(),
                doc.selectFirst("meta[property=og:description]")?.attr("content"),
                doc.selectFirst("meta[name=description]")?.attr("content"),
                doc.select(".entry-content p").firstOrNull { p ->
                    p.text().length >= 35 && !p.text().contains("download", true)
                }?.text(),
            ).mapNotNull { SourceSyncEngine.sanitizeSynopsis(it) }
                .firstOrNull { it.length >= 20 }
                .orEmpty()

            val fullText = doc.text()
            val rating = Regex("""(?:IMDb|Rating)?\s*[:★]?\s*\b([1-9](?:\.\d)?)\s*/\s*10\b""", RegexOption.IGNORE_CASE)
                .find(fullText)?.groupValues?.getOrNull(1)
                ?: doc.selectFirst(".rating, .imdb, .score, [itemprop=ratingValue]")?.text()
                    ?.let { Regex("""\b([1-9](?:\.\d)?)\b""").find(it)?.groupValues?.getOrNull(1) }
                .orEmpty()
            val duration = Regex("""\b(\d\s*h\s*\d{1,2}\s*m|\d{2,3}\s*min)\b""", RegexOption.IGNORE_CASE)
                .find(fullText)?.groupValues?.getOrNull(1)
                .orEmpty()
            val audioSet = LinkedHashSet<String>()
            val langSource = "$fallbackTitle ${doc.select(".lang, .audio, .language, .entry-title, h1").text()}"
            listOf("Hindi", "English", "Bangla", "Tamil", "Telugu", "Malayalam", "Kannada", "Japanese", "Korean", "Punjabi")
                .forEach { lang ->
                    if (langSource.contains(lang, ignoreCase = true) ||
                        (lang == "Bangla" && langSource.contains("Bengali", true))
                    ) {
                        audioSet.add(lang)
                    }
                }
            val genres = doc.select("a[href*='/genre/'], .genres a, .genre a, [itemprop=genre]")
                .map { it.text().trim() }
                .filter { it.length in 3..22 && !it.contains("download", true) }
                .distinct()
                .take(5)
            val director = doc.selectFirst("[itemprop=director], .director a, .director")
                ?.text()?.replace(Regex("(?i)^director\\s*:?\\s*"), "")?.trim()?.take(48).orEmpty()
            val releaseDate = doc.selectFirst("[itemprop=datePublished], .release, time")
                ?.text()?.trim()?.take(24).orEmpty()
            val castMembers = doc.select(".cast .person, .cast-item, [itemprop=actor], .actors .person")
                .mapNotNull { el ->
                    val name = el.selectFirst(".name, [itemprop=name], figcaption, span")?.text()?.trim()
                        ?: el.text().trim()
                    if (name.length !in 2..36) return@mapNotNull null
                    val photo = el.selectFirst("img")?.let { img ->
                        resolveAbsUrl(
                            img.attr("data-src").ifBlank { img.attr("data-lazy-src") }.ifBlank { img.attr("src") },
                            safePage,
                        )
                    }.orEmpty()
                    CastMember(name = name, photoUrl = photo)
                }
                .distinctBy { it.name.lowercase(Locale.ROOT) }
                .take(10)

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

            // 2. Direct stream URLs inside scripts/JSON/JS-player-configs/base64
            collectStreamsFromHtml(html, pageOrigin, directList)

            // 3. Player <iframe> embeds & JS data-embed/data-player attributes (unwrap 1 hop quietly!)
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
            doc.select("[data-embed], [data-player], [data-video], [data-stream], [data-server-url]").forEach { node ->
                listOf("data-embed", "data-player", "data-video", "data-stream", "data-server-url").forEach { attr ->
                    val raw = node.attr(attr).trim()
                    if (raw.isBlank()) return@forEach
                    val abs = resolveAbsUrl(raw, safePage) ?: return@forEach
                    if (UrlSecurity.isDirectVideoStreamUrl(abs) && !directList.containsKey(abs)) {
                        val badge = UrlSecurity.detectStreamBadge(abs)
                        val hostTag = friendlyServerName(abs, directList.size + 1)
                        directList[abs] = ResolvedStream(
                            label = "$hostTag • $badge",
                            serverName = hostTag,
                            url = abs,
                            formatBadge = badge,
                            qualityScore = computeQualityScore(abs, badge) + 8,
                            referer = pageOrigin,
                            isDirectMedia = true,
                        )
                    } else if (UrlSecurity.isLikelyPlayerEmbedUrl(abs, pageOrigin)) {
                        iframeCandidates.add(abs)
                    }
                }
            }

            iframeCandidates.take(3).forEachIndexed { idx, embedUrl ->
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

            // 3.5 Anime / Series Episode List (strictly scoped — never grabs unrelated movie cards!)
            val yomiBaseSlug = if (safePage.contains("yomi.", true)) {
                Regex("""(https?://[^/]+/watch/[^/]+?)(?:/(\d+))?/?(?:\?.*)?$""").find(safePage)?.groupValues?.getOrNull(1)
            } else null

            val epCss = if (yomiBaseSlug != null) {
                ".episodelist a[href], .eplister a[href], .episodes a[href], .season-episodes a[href], a[href*='/watch/']"
            } else {
                ".episodelist a[href], .eplister a[href], .episodes a[href], .season-episodes a[href], .listing-ep a[href]"
            }
            doc.select(epCss).forEach { epEl ->
                if (episodeList.size >= 500) return@forEach
                val epUrl = resolveAbsUrl(epEl.attr("abs:href").ifBlank { epEl.attr("href") }, safePage) ?: return@forEach
                if (UrlSecurity.isAdOrPopupUrl(epUrl) || UrlSecurity.isJunkCatalogLink(epUrl)) return@forEach
                val epLabel = epEl.selectFirst(".ep-title, .numerando, .ep-num, .title, span")?.text()
                    ?.ifBlank { epEl.text() }
                    ?: epEl.text()
                val cleanEp = epLabel.replace(Regex("\\s+"), " ").trim().take(48)
                val isNumericWatchEp = yomiBaseSlug != null &&
                    epUrl.startsWith("$yomiBaseSlug/", ignoreCase = true) &&
                    Regex("""/(\d{1,4})/?$""").containsMatchIn(epUrl)
                if (yomiBaseSlug != null && epEl.attr("href").contains("/watch/", true) && !isNumericWatchEp) {
                    return@forEach
                }
                if (cleanEp.isBlank() || (!isNumericWatchEp && cleanEp.length < 2)) return@forEach
                val thumb = epEl.selectFirst("img")?.let { img ->
                    resolveAbsUrl(
                        img.attr("data-src").ifBlank { img.attr("data-lazy-src") }.ifBlank { img.attr("src") },
                        safePage,
                    )
                }.orEmpty()
                val seasonMatch = Regex("(?i)(?:season\\s*(\\d+)|s(\\d+))").find(cleanEp)
                val sNum = seasonMatch?.groupValues?.getOrNull(1)?.ifBlank { seasonMatch.groupValues.getOrNull(2).orEmpty() }
                val epNumFromUrl = if (isNumericWatchEp) Regex("""/(\d{1,4})/?$""").find(epUrl)?.groupValues?.getOrNull(1) else null
                val finalLabel = if (!epNumFromUrl.isNullOrBlank()) "EP $epNumFromUrl" else cleanEp
                episodeList.putIfAbsent(
                    epUrl,
                    ResolvedEpisode(
                        label = finalLabel,
                        pageUrl = epUrl,
                        thumbnailUrl = thumb,
                        seasonLabel = if (!sNum.isNullOrBlank()) "Season $sNum" else "Season 1",
                    ),
                )
            }

            // Synthesize full numbered episode range for yomi.to watch pages (e.g. "EP 1 / 500")
            if (yomiBaseSlug != null) {
                val totalMatch = Regex("""(?i)\bEP\s*\d+\s*/\s*(\d{1,4})\b""").find(fullText)
                val totalEps = totalMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 500) ?: 0
                if (totalEps > episodeList.size) {
                    for (epNum in 1..totalEps) {
                        val epUrl = "$yomiBaseSlug/$epNum"
                        episodeList.putIfAbsent(
                            epUrl,
                            ResolvedEpisode(
                                label = "EP $epNum",
                                pageUrl = epUrl,
                                thumbnailUrl = "",
                                seasonLabel = "Season 1",
                            ),
                        )
                    }
                }
            }

            // 4. Genuine Episode / Part links + external server hop candidates (NEVER match 4K/1080p/Watch Now movie cards!)
            val epRegex = Regex("(?i)\\b(episode\\s*\\d+|ep\\s*\\d+|s\\d{1,2}\\s*e\\d{1,2}|part\\s*\\d+)\\b")
            val externalServerHints = listOf(
                "hubcloud", "hubdrive", "hubcdn", "vcloud", "gdflix", "hdstream4u",
                "streamwish", "strwish", "vidhide", "filemoon", "streamtape", "dood", "voe",
                "mixdrop", "mp4upload", "pixeldrain", "gofile", "fastdl", "gamerxyt",
                "workers.dev", "r2.dev", "fsl", "as-cdn", "zephyrflick", "short.icu",
                "rubystm", "vidmoly", "uqload", "vidspeed", "embedrise", "streamhg",
                "hglink", "playnixes", "vidnest", "megaplay", "kwik",
            )
            val directButtonTextRegex = Regex("(?i)(instant|10gbps|fsl|pixelserver|direct|watch online|play now|cloud download|download here)")
            val serverHopCandidates = LinkedHashSet<String>()
            doc.select("a[href]").forEach { anchor ->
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
                if ((externalServerHints.any { lowerAbs.contains(it) } || directButtonTextRegex.containsMatchIn(text)) &&
                    serverHopCandidates.size < 4
                ) {
                    serverHopCandidates.add(abs)
                }

                if (episodeList.size < 60 && text.length in 3..58 && epRegex.containsMatchIn(text) &&
                    UrlSecurity.isSameSite(abs, safePage) && !UrlSecurity.isJunkCatalogLink(abs)
                ) {
                    val thumb = anchor.selectFirst("img")?.let { img ->
                        resolveAbsUrl(
                            img.attr("data-src").ifBlank { img.attr("data-lazy-src") }.ifBlank { img.attr("src") },
                            safePage,
                        )
                    }.orEmpty()
                    val seasonMatch = Regex("(?i)(?:season\\s*(\\d+)|s(\\d+)\\s*e\\d+)").find(text)
                    val sNum = seasonMatch?.groupValues?.getOrNull(1)?.ifBlank { seasonMatch.groupValues.getOrNull(2).orEmpty() }
                    episodeList.putIfAbsent(
                        abs,
                        ResolvedEpisode(
                            label = text,
                            pageUrl = abs,
                            thumbnailUrl = thumb,
                            seasonLabel = if (!sNum.isNullOrBlank()) "Season $sNum" else "Season 1",
                        ),
                    )
                }
            }

            // Quietly follow up to 2 fast hops on cloud/stream wrappers
            if (directList.isEmpty() && serverHopCandidates.isNotEmpty()) {
                val secondHopQueue = LinkedHashSet<Pair<String, String>>() // url to referer
                serverHopCandidates.take(2).forEachIndexed { idx, serverUrl ->
                    val hopOrigin = UrlSecurity.extractOrigin(serverUrl)
                    val (finalHopUrl, hopHtml) = fetchHtmlFollowingMetaAndJs(serverUrl, referer = safePage)
                        ?: return@forEachIndexed
                    val effectiveOrigin = UrlSecurity.extractOrigin(finalHopUrl).ifBlank { hopOrigin }.ifBlank { pageOrigin }
                    collectStreamsFromHtml(hopHtml, effectiveOrigin, directList)
                    val hopDoc = Jsoup.parse(hopHtml, finalHopUrl)
                    hopDoc.select("a[href], iframe[src], iframe[data-src], video[src], video source[src]").forEach { el ->
                        val raw = el.attr("abs:href")
                            .ifBlank { el.attr("abs:src") }
                            .ifBlank { el.attr("data-src") }
                        val nextUrl = resolveAbsUrl(raw, finalHopUrl) ?: return@forEach
                        if (UrlSecurity.isAdOrPopupUrl(nextUrl) || UrlSecurity.isTrailerOrSocialEmbedUrl(nextUrl)) return@forEach
                        if (UrlSecurity.isDirectVideoStreamUrl(nextUrl) && !directList.containsKey(nextUrl)) {
                            val badge = UrlSecurity.detectStreamBadge(nextUrl)
                            val hostTag = friendlyServerName(nextUrl, directList.size + 1)
                            directList[nextUrl] = ResolvedStream(
                                label = "$hostTag • $badge",
                                serverName = hostTag,
                                url = nextUrl,
                                formatBadge = badge,
                                qualityScore = computeQualityScore("${el.text()} $nextUrl", badge) + 6,
                                referer = effectiveOrigin,
                                isDirectMedia = true,
                            )
                        } else if (secondHopQueue.size < 4 &&
                            (externalServerHints.any { nextUrl.lowercase(Locale.ROOT).contains(it) } ||
                                directButtonTextRegex.containsMatchIn(el.text()))
                        ) {
                            secondHopQueue.add(nextUrl to finalHopUrl)
                        }
                    }
                    if (embedList.size < 5 && UrlSecurity.isLikelyPlayerEmbedUrl(finalHopUrl, pageOrigin)) {
                        val eName = friendlyEmbedName(finalHopUrl, embedList.size + idx + 1)
                        embedList.putIfAbsent(
                            finalHopUrl,
                            ResolvedStream(
                                label = eName,
                                serverName = eName,
                                url = finalHopUrl,
                                formatBadge = "WEB",
                                qualityScore = 8 - idx,
                                referer = safePage,
                                isDirectMedia = false,
                            ),
                        )
                    }
                }

                // Hop 2: follow at most 2 fast candidates
                if (directList.isEmpty() && secondHopQueue.isNotEmpty()) {
                    secondHopQueue.take(2).forEach { (hop2Url, ref) ->
                        val (finalHop2Url, hop2Html) = fetchHtmlFollowingMetaAndJs(hop2Url, referer = ref) ?: return@forEach
                        val hop2Origin = UrlSecurity.extractOrigin(finalHop2Url).ifBlank { ref }
                        collectStreamsFromHtml(hop2Html, hop2Origin, directList)
                        if (embedList.size < 5 && UrlSecurity.isLikelyPlayerEmbedUrl(finalHop2Url, pageOrigin)) {
                            val eName = friendlyEmbedName(finalHop2Url, embedList.size + 1)
                            embedList.putIfAbsent(
                                finalHop2Url,
                                ResolvedStream(
                                    label = eName,
                                    serverName = eName,
                                    url = finalHop2Url,
                                    formatBadge = "WEB",
                                    qualityScore = 6,
                                    referer = ref,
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

            val cleanTitle = SourceSyncEngine.displayTitle(fallbackTitle)
            val sniffQueue = buildList {
                embedList.keys.forEach { add(it) }
                iframeCandidates.forEach { add(it) }
                serverHopCandidates.take(1).forEach { add(it) }
                if (UrlSecurity.isRealMovieDetailUrl(safePage)) add(safePage)
            }.distinct().take(4)

            ResolvedMediaDetails(
                pageUrl = safePage,
                synopsis = synopsis.ifBlank {
                    if (cleanTitle.isNotBlank()) "Watch $cleanTitle directly inside CinePulse." else ""
                },
                posterUrl = posterUrl,
                rating = rating,
                duration = duration,
                audioLanguages = audioSet.toList(),
                genres = genres,
                director = director,
                releaseDate = releaseDate,
                cast = castMembers,
                directStreams = probedDirect,
                embedPlayers = embedList.values.toList(),
                episodes = episodeList.values.toList(),
                bestAutoStream = bestAuto,
                requiresInlinePlayer = bestAuto == null,
                sniffQueueUrls = sniffQueue,
            )
        }

    private val JS_PLAYER_CONFIG_REGEX = Regex(
        """(?i)(?:file|src|hls|video_url|streamUrl|stream_url)\s*[:=]\s*["'](https?:\\?/\\?/[^"'\s<>]+)["']""",
    )

    private fun collectStreamsFromHtml(
        html: String,
        referer: String,
        directList: LinkedHashMap<String, ResolvedStream>,
    ) {
        UrlSecurity.extractDirectStreamUrlsFromText(html).forEach { unwrapped ->
            if (!directList.containsKey(unwrapped)) {
                val badge = UrlSecurity.detectStreamBadge(unwrapped)
                val hostTag = friendlyServerName(unwrapped, directList.size + 1)
                directList[unwrapped] = ResolvedStream(
                    label = "$hostTag • $badge",
                    serverName = hostTag,
                    url = unwrapped,
                    formatBadge = badge,
                    qualityScore = computeQualityScore(unwrapped, badge) + 4,
                    referer = referer,
                    isDirectMedia = true,
                )
            }
        }
        val unescaped = html.replace("\\/", "/")
        JS_PLAYER_CONFIG_REGEX.findAll(unescaped).forEach { match ->
            val candidate = UrlSecurity.normalizeAndValidateHttpUrl(match.groupValues[1]) ?: return@forEach
            if (!UrlSecurity.isAdOrPopupUrl(candidate) &&
                !UrlSecurity.isTrailerOrSocialEmbedUrl(candidate) &&
                (UrlSecurity.isDirectVideoStreamUrl(candidate) || candidate.contains("master.txt", true)) &&
                !directList.containsKey(candidate)
            ) {
                val badge = UrlSecurity.detectStreamBadge(candidate)
                val hostTag = friendlyServerName(candidate, directList.size + 1)
                directList[candidate] = ResolvedStream(
                    label = "$hostTag • $badge",
                    serverName = hostTag,
                    url = candidate,
                    formatBadge = badge,
                    qualityScore = computeQualityScore(candidate, badge) + 5,
                    referer = referer,
                    isDirectMedia = true,
                )
            }
        }
        extractBase64Streams(html, referer).forEach { stream ->
            if (!directList.containsKey(stream.url)) {
                val hostTag = friendlyServerName(stream.url, directList.size + 1)
                directList[stream.url] = stream.copy(
                    label = "$hostTag • ${stream.formatBadge}",
                    serverName = hostTag,
                )
            }
        }
    }

    /**
     * Quickly pings candidate stream URLs with a lightweight Range request to detect live servers,
     * measure latency, and rank the fastest highest-quality stream first for Auto mode.
     */
    private suspend fun probeAndRankStreams(streams: List<ResolvedStream>): List<ResolvedStream> =
        coroutineScope {
            if (streams.isEmpty()) return@coroutineScope emptyList()
            // Skip redundant pre-flight round trip when there is only 1 stream so ExoPlayer starts instantly
            if (streams.size == 1) {
                return@coroutineScope listOf(streams.first().copy(isHealthy = true, latencyMs = 1L))
            }
            val probed = streams.take(4).map { stream ->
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
                            val ok = resp.code in 200..399 || resp.code == 416 || resp.code == 405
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

            val rest = streams.drop(4)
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

    private val META_REFRESH_REGEX = Regex(
        """(?i)<meta[^>]+http-equiv=["']?refresh["']?[^>]+content=["']?\d+\s*;\s*url=([^"'\s>]+)""",
    )
    private val JS_REDIRECT_REGEX = Regex(
        """(?i)(?:window\.location(?:\.href)?|document\.location|location\.replace)\s*(?:=|\()\s*["'](https?://[^"'\s<>]+)["']""",
    )

    private fun fetchHtmlFollowingMetaAndJs(
        initialUrl: String,
        referer: String,
        maxHops: Int = 2,
    ): Pair<String, String>? {
        var currentUrl = initialUrl
        var currentRef = referer
        repeat(maxHops + 1) {
            val html = fetchHtml(currentUrl, referer = currentRef) ?: return null
            val metaTarget = META_REFRESH_REGEX.find(html)?.groupValues?.getOrNull(1)
            val jsTarget = if (metaTarget.isNullOrBlank()) {
                JS_REDIRECT_REGEX.find(html)?.groupValues?.getOrNull(1)
            } else null
            val nextRaw = metaTarget ?: jsTarget
            if (nextRaw.isNullOrBlank() || html.length > 60_000) {
                return currentUrl to html
            }
            val nextUrl = resolveAbsUrl(nextRaw, currentUrl) ?: return currentUrl to html
            if (nextUrl == currentUrl || UrlSecurity.isAdOrPopupUrl(nextUrl) || UrlSecurity.isTrailerOrSocialEmbedUrl(nextUrl)) {
                return currentUrl to html
            }
            currentRef = currentUrl
            currentUrl = nextUrl
        }
        val finalHtml = fetchHtml(currentUrl, referer = currentRef) ?: return null
        return currentUrl to finalHtml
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
