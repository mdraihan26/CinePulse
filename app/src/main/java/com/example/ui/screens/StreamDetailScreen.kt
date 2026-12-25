package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CastMember
import com.example.data.DirectStreamResolver
import com.example.data.MediaItemEntity
import com.example.data.ResolvedEpisode
import com.example.data.ResolvedMediaDetails
import com.example.data.ResolvedStream
import com.example.data.SourceSyncEngine
import com.example.data.UrlSecurity
import com.example.ui.components.CinemaPosterImage
import com.example.ui.components.CleanIsolatedEmbedPlayer
import com.example.ui.components.CompactMovieGridCard
import com.example.ui.components.EpisodeControlBar
import com.example.ui.components.EpisodesGridCard
import com.example.ui.components.HiddenStreamSniffer
import com.example.ui.components.InlineMoviePlayerCard
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinemaCoral
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurfaceContainer
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Pure direct-play Movie, Anime & Series detail screen:
 * - Zero third-party websites ever displayed inside the player card.
 * - Zero manual server picker ("r kono server dite hobe na direct movie paly hobe").
 * - Runs fast HTTP extraction first, then an invisible 1x1px HiddenStreamSniffer in the background
 *   to extract the real .m3u8/.mp4 stream + Cookies + Referer, and plays it straight in Media3 ExoPlayer!
 * - Silently fails over to the next working stream if one drops.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun StreamDetailScreen(
    initialTitle: String,
    initialPageUrl: String,
    allSourcePageUrls: List<String> = emptyList(),
    initialPosterUrl: String,
    sourceName: String = "",
    languageTag: String,
    qualityTag: String,
    yearTag: String,
    categoryTag: String = "Movie",
    adShieldEnabled: Boolean,
    relatedItems: List<MediaItemEntity> = emptyList(),
    onClose: () -> Unit,
    onLaunchNativePlayer: (
        streamUrl: String,
        title: String,
        pageUrl: String,
        posterUrl: String,
        sourceName: String,
        referer: String,
        userAgent: String,
        servers: List<ResolvedStream>,
        selectedServerIndex: Int,
    ) -> Unit,
    onOpenRelated: (MediaItemEntity) -> Unit = {},
    onToggleRelatedBookmark: (MediaItemEntity) -> Unit = {},
    onToggleBookmark: (title: String, pageUrl: String, sourceName: String, onDone: (Boolean) -> Unit) -> Unit,
    checkIsBookmarked: suspend (String) -> Boolean,
    onMessage: (String) -> Unit,
) {
    var activePageUrl by remember(initialPageUrl) { mutableStateOf(initialPageUrl) }
    var activeTitle by remember(initialTitle) { mutableStateOf(initialTitle) }
    var isResolving by remember { mutableStateOf(true) }
    var isSniffing by remember { mutableStateOf(false) }
    var streamUnavailable by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf<ResolvedMediaDetails?>(null) }
    var resolvedQueue by remember { mutableStateOf<List<ResolvedStream>>(emptyList()) }
    var activeStreamIndex by remember { mutableIntStateOf(0) }
    var sniffCandidates by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedSeason by remember { mutableStateOf("Season 1") }
    var stickyEpisodes by remember(initialPageUrl) { mutableStateOf<List<ResolvedEpisode>>(emptyList()) }
    var activeEpisodeLabel by remember(initialPageUrl) { mutableStateOf("") }
    var fallbackEmbed by remember(initialPageUrl) { mutableStateOf<Pair<String, String>?>(null) }
    var isBookmarked by remember { mutableStateOf(false) }
    var resolveTrigger by remember { mutableIntStateOf(0) }
    var autoPlaySignal by remember { mutableIntStateOf(0) }

    val isMovieOnly = categoryTag.equals("Movie", ignoreCase = true) &&
        !activePageUrl.contains("yomi.", ignoreCase = true)

    val cleanDisplayTitle = remember(activeTitle) { SourceSyncEngine.displayTitle(activeTitle) }
    val activePoster = details?.posterUrl?.takeIf { it.isNotBlank() } ?: initialPosterUrl
    val currentStream: ResolvedStream? = resolvedQueue.getOrNull(activeStreamIndex)

    val audioOptions = remember(details, languageTag) {
        val list = details?.audioLanguages.orEmpty().toMutableList()
        if (list.isEmpty() && languageTag.isNotBlank() && languageTag != "All") {
            if (languageTag == "Dual Audio") {
                list.add("Hindi")
                list.add("English")
            } else {
                list.add(languageTag)
            }
        }
        list.distinct()
    }

    val displayEpisodes = remember(details, stickyEpisodes, isMovieOnly) {
        if (isMovieOnly) emptyList()
        else if ((details?.episodes?.size ?: 0) >= stickyEpisodes.size) details?.episodes.orEmpty()
        else stickyEpisodes
    }

    val seasons = remember(displayEpisodes) {
        displayEpisodes.map { it.seasonLabel }.distinct()
    }

    LaunchedEffect(seasons) {
        if (seasons.isNotEmpty() && selectedSeason !in seasons) {
            selectedSeason = seasons.first()
        }
    }

    LaunchedEffect(activePageUrl) {
        isBookmarked = checkIsBookmarked(activePageUrl)
    }

    // Step 1: Fast HTTP extraction + auto-mirror discovery; if no static stream found,
    // Step 2: Launch invisible HiddenStreamSniffer in the background to capture live .m3u8/.mp4!
    LaunchedEffect(activePageUrl, resolveTrigger) {
        isResolving = true
        isSniffing = false
        streamUnavailable = false
        fallbackEmbed = null
        resolvedQueue = emptyList()
        activeStreamIndex = 0
        sniffCandidates = emptyList()

        val candidateUrls = if (activePageUrl == initialPageUrl && allSourcePageUrls.isNotEmpty()) {
            allSourcePageUrls
        } else {
            listOf(activePageUrl)
        }

        val resolved = DirectStreamResolver.resolveWithAutoMirrorSearch(candidateUrls, activeTitle)
        details = resolved
        if (!isMovieOnly && resolved.episodes.size >= stickyEpisodes.size && resolved.episodes.isNotEmpty()) {
            stickyEpisodes = resolved.episodes
        }
        isResolving = false

        if (resolved.directStreams.isNotEmpty()) {
            resolvedQueue = resolved.directStreams
            activeStreamIndex = 0
            autoPlaySignal++
        } else {
            val queue = (resolved.sniffQueueUrls + candidateUrls)
                .filter { UrlSecurity.isSafeHttpUrl(it) && !UrlSecurity.isAdOrPopupUrl(it) && !UrlSecurity.isTrailerOrSocialEmbedUrl(it) }
                .distinct()
                .take(4)
            if (queue.isNotEmpty()) {
                sniffCandidates = queue
                isSniffing = true
            } else {
                val firstEmbed = resolved.embedPlayers.firstOrNull { !UrlSecurity.isCatalogWebsiteHost(it.url) }
                if (firstEmbed != null) {
                    fallbackEmbed = firstEmbed.url to firstEmbed.referer
                } else {
                    streamUnavailable = true
                }
            }
        }
    }

    // Silent automatic failover when a stream fails — tries next stream, then sniffer, then isolated embed!
    fun handleStreamFailed() {
        val nextIdx = activeStreamIndex + 1
        if (nextIdx < resolvedQueue.size) {
            activeStreamIndex = nextIdx
            autoPlaySignal++
        } else if (!isSniffing && sniffCandidates.isEmpty()) {
            val fallbackQueue = (details?.sniffQueueUrls.orEmpty() + listOf(activePageUrl))
                .filter { UrlSecurity.isSafeHttpUrl(it) && !UrlSecurity.isAdOrPopupUrl(it) && !UrlSecurity.isTrailerOrSocialEmbedUrl(it) }
                .distinct()
                .take(4)
            if (fallbackQueue.isNotEmpty()) {
                resolvedQueue = emptyList()
                activeStreamIndex = 0
                sniffCandidates = fallbackQueue
                isSniffing = true
            } else {
                val firstEmbed = details?.embedPlayers?.firstOrNull { !UrlSecurity.isCatalogWebsiteHost(it.url) }
                if (firstEmbed != null) {
                    fallbackEmbed = firstEmbed.url to firstEmbed.referer
                } else {
                    resolvedQueue = emptyList()
                    streamUnavailable = true
                }
            }
        } else {
            val firstEmbed = details?.embedPlayers?.firstOrNull { !UrlSecurity.isCatalogWebsiteHost(it.url) }
            if (firstEmbed != null) {
                fallbackEmbed = firstEmbed.url to firstEmbed.referer
            } else {
                resolvedQueue = emptyList()
                streamUnavailable = true
            }
        }
    }

    BackHandler { onClose() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .testTag("stream_detail_screen"),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Clean 16:9 Direct Player Card (with full-viewport HiddenStreamSniffer behind poster!)
            item(key = "inline_player_card") {
                Box(modifier = Modifier.fillMaxWidth()) {
                    // Background sniffer has REAL 16:9 dimensions behind opaque player so Chromium never throttles lazy iframes
                    if (isSniffing && sniffCandidates.isNotEmpty() && fallbackEmbed == null) {
                        HiddenStreamSniffer(
                            candidateUrls = sniffCandidates,
                            initialReferer = UrlSecurity.extractOrigin(activePageUrl),
                            adShieldEnabled = adShieldEnabled,
                            modifier = Modifier.matchParentSize(),
                            onStreamCaptured = { captured ->
                                isSniffing = false
                                streamUnavailable = false
                                fallbackEmbed = null
                                resolvedQueue = listOf(captured) + resolvedQueue.filterNot { it.url == captured.url }
                                activeStreamIndex = 0
                                autoPlaySignal++
                            },
                            onEmbedDiscovered = { embedUrl, ref ->
                                isSniffing = false
                                if (resolvedQueue.isEmpty()) {
                                    streamUnavailable = false
                                    fallbackEmbed = embedUrl to ref
                                }
                            },
                            onEpisodesDiscovered = { foundEps ->
                                if (!isMovieOnly && foundEps.size > stickyEpisodes.size) {
                                    stickyEpisodes = foundEps
                                }
                            },
                            onExhausted = {
                                isSniffing = false
                                val firstEmbed = details?.embedPlayers?.firstOrNull { !UrlSecurity.isCatalogWebsiteHost(it.url) }
                                if (resolvedQueue.isEmpty()) {
                                    if (firstEmbed != null) {
                                        fallbackEmbed = firstEmbed.url to firstEmbed.referer
                                    } else {
                                        streamUnavailable = true
                                    }
                                }
                            },
                        )
                    }

                    val activeEmbed = fallbackEmbed
                    if (activeEmbed != null && currentStream == null) {
                        CleanIsolatedEmbedPlayer(
                            embedUrl = activeEmbed.first,
                            referer = activeEmbed.second,
                            adShieldEnabled = adShieldEnabled,
                            onBack = onClose,
                            onDirectStreamSniffed = { captured ->
                                fallbackEmbed = null
                                streamUnavailable = false
                                resolvedQueue = listOf(captured)
                                activeStreamIndex = 0
                                autoPlaySignal++
                            },
                        )
                    } else {
                        InlineMoviePlayerCard(
                            title = cleanDisplayTitle,
                            yearTag = yearTag,
                            audioOptions = audioOptions,
                            durationLabel = details?.duration.orEmpty(),
                            posterUrl = activePoster,
                            activePageUrl = activePageUrl,
                            categoryTag = categoryTag,
                            isLoadingStream = isResolving || isSniffing,
                            streamUnavailable = streamUnavailable,
                            activeDirectStream = currentStream,
                            autoPlaySignal = autoPlaySignal,
                            onBack = onClose,
                            onRetry = { resolveTrigger++ },
                            onStreamFailed = { handleStreamFailed() },
                            onOpenFullscreen = { stream, _ ->
                                onLaunchNativePlayer(
                                    stream.url,
                                    cleanDisplayTitle,
                                    activePageUrl,
                                    activePoster,
                                    "",
                                    stream.referer,
                                    SourceSyncEngine.MOBILE_USER_AGENT,
                                    resolvedQueue,
                                    activeStreamIndex,
                                )
                            },
                            onMessage = onMessage,
                        )
                    }
                }
            }

            // 1b. Sleek Episode Control Bar (< Prev | Next >) directly below the player for Anime & Series
            if (displayEpisodes.isNotEmpty()) {
                item(key = "episode_control_bar") {
                    EpisodeControlBar(
                        episodes = displayEpisodes,
                        activePageUrl = activePageUrl,
                        activeEpisodeTitle = activeEpisodeLabel.ifBlank { cleanDisplayTitle },
                        audioOptions = audioOptions,
                        onSelectEpisode = { ep, epNum ->
                            activeEpisodeLabel = if (ep.label.isNotBlank()) ep.label else "Episode $epNum"
                            activeTitle = "${SourceSyncEngine.displayTitle(initialTitle)} • EP $epNum"
                            activePageUrl = ep.pageUrl
                        },
                    )
                }
            }

            // 2. Clean Dark Metadata Card (G.O.A.T reference layout — NO Servers Box!)
            item(key = "metadata_card") {
                Surface(
                    color = ObsidianSurfaceContainer,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(18.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = cleanDisplayTitle,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            IconButton(
                                onClick = {
                                    onToggleBookmark(activeTitle, activePageUrl, sourceName) { saved ->
                                        isBookmarked = saved
                                    }
                                },
                                modifier = Modifier.testTag("detail_bookmark_button"),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(ObsidianSurfaceHigh)
                                        .border(1.dp, ObsidianOutline.copy(alpha = 0.7f), CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                        contentDescription = stringResource(R.string.action_bookmark),
                                        tint = if (isBookmarked) AmberGold else TextPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (details?.rating?.isNotBlank() == true) {
                                OutlinedMetaPill(
                                    text = "★ ${details!!.rating}",
                                    textColor = AmberGold,
                                    borderColor = AmberGold.copy(alpha = 0.55f),
                                )
                            } else {
                                OutlinedMetaPill(
                                    text = if (categoryTag == "Anime") "ANIME" else "HD",
                                    textColor = TextSecondary,
                                    borderColor = ObsidianOutline,
                                )
                            }
                            if (yearTag.isNotBlank()) {
                                OutlinedMetaPill(text = yearTag, textColor = TextPrimary, borderColor = ObsidianOutline)
                            }
                            if (details?.duration?.isNotBlank() == true) {
                                OutlinedMetaPill(text = details!!.duration, textColor = TextPrimary, borderColor = ObsidianOutline)
                            }
                            if (qualityTag.isNotBlank()) {
                                OutlinedMetaPill(
                                    text = qualityTag,
                                    textColor = AmberGold,
                                    borderColor = AmberGold.copy(alpha = 0.7f),
                                    bgColor = AmberGold.copy(alpha = 0.12f),
                                )
                            }
                        }

                        val synopsisText = details?.synopsis.orEmpty()
                        if (synopsisText.isNotBlank()) {
                            Text(
                                text = synopsisText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }

                        if (audioOptions.isNotEmpty()) {
                            DetailSpecRow(label = "AUDIO") {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    audioOptions.forEach { lang ->
                                        OutlinedMetaPill(
                                            text = lang,
                                            textColor = TextPrimary,
                                            borderColor = ObsidianOutline,
                                        )
                                    }
                                }
                            }
                        }

                        val genres = details?.genres.orEmpty()
                        if (genres.isNotEmpty()) {
                            DetailSpecRow(label = "GENRES") {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    genres.forEach { g ->
                                        OutlinedMetaPill(text = g, textColor = TextSecondary, borderColor = ObsidianOutline)
                                    }
                                }
                            }
                        }

                        DetailSpecRow(label = "CATEGORIES") {
                            OutlinedMetaPill(
                                text = when (categoryTag) {
                                    "Anime" -> "Anime"
                                    "Series" -> "Web Series"
                                    else -> "Movie"
                                },
                                textColor = TextPrimary,
                                borderColor = ObsidianOutline,
                            )
                        }

                        if (details?.director?.isNotBlank() == true) {
                            DetailSpecRow(label = "DIRECTOR") {
                                Text(
                                    text = details!!.director,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    textDecoration = TextDecoration.Underline,
                                )
                            }
                        }

                        if (details?.releaseDate?.isNotBlank() == true) {
                            DetailSpecRow(label = "RELEASED") {
                                Text(
                                    text = details!!.releaseDate,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                )
                            }
                        }
                    }
                }
            }

            // 3. Cast Circular Avatars
            val cast = details?.cast.orEmpty()
            if (cast.isNotEmpty()) {
                item(key = "cast_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Cast",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(cast, key = { it.name }) { member ->
                                CastAvatarItem(member = member)
                            }
                        }
                    }
                }
            }

            // 4. Episodes 6-column Numbered Grid & List Card (matches user's Anime/Series screenshots!)
            if (displayEpisodes.isNotEmpty()) {
                item(key = "episodes") {
                    EpisodesGridCard(
                        allEpisodes = displayEpisodes,
                        seasons = seasons,
                        selectedSeason = selectedSeason,
                        activePageUrl = activePageUrl,
                        onSelectSeason = { selectedSeason = it },
                        onSelectEpisode = { ep, epNum ->
                            activeEpisodeLabel = if (ep.label.isNotBlank()) ep.label else "Episode $epNum"
                            activeTitle = "${SourceSyncEngine.displayTitle(initialTitle)} • EP $epNum"
                            activePageUrl = ep.pageUrl
                        },
                    )
                }
            }

            // 5. More Like This Shelf (clean compact poster cards)
            if (relatedItems.isNotEmpty()) {
                item(key = "more_like_this") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "More Like This",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(relatedItems, key = { "rel_${it.id}" }) { rel ->
                                CompactMovieGridCard(
                                    item = rel,
                                    onClick = { onOpenRelated(rel) },
                                    modifier = Modifier.width(114.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OutlinedMetaPill(
    text: String,
    textColor: Color,
    borderColor: Color,
    bgColor: Color = ObsidianSurfaceHigh.copy(alpha = 0.5f),
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .padding(horizontal = 11.dp, vertical = 5.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = textColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun DetailSpecRow(
    label: String,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(86.dp),
        )
        Box(modifier = Modifier.weight(1f)) {
            content()
        }
    }
}

@Composable
private fun CastAvatarItem(member: CastMember) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.width(68.dp),
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(ObsidianSurfaceHigh)
                .border(1.dp, ObsidianOutline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (member.photoUrl.isNotBlank()) {
                AsyncImage(
                    model = member.photoUrl,
                    contentDescription = member.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = member.name.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    color = AmberGold,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Text(
            text = member.name,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 2,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EpisodeCardRow(
    episode: ResolvedEpisode,
    isActive: Boolean,
    sourcePageUrl: String,
    onClick: () -> Unit,
) {
    Surface(
        color = if (isActive) CinemaCoral.copy(alpha = 0.2f) else ObsidianSurfaceContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, if (isActive) CinemaCoral else ObsidianOutline.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CinemaPosterImage(
                posterUrl = episode.thumbnailUrl,
                sourcePageUrl = sourcePageUrl,
                category = "Anime",
                contentDescription = episode.label,
                modifier = Modifier
                    .width(96.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp)),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(episode.seasonLabel, style = MaterialTheme.typography.labelSmall, color = CinemaCoral, fontWeight = FontWeight.Bold)
                Text(episode.label, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = if (isActive) CinemaCoral else TextSecondary, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun EpisodeChip(
    episode: ResolvedEpisode,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        color = if (isActive) CinemaCoral.copy(alpha = 0.24f) else ObsidianSurfaceContainer,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, if (isActive) CinemaCoral else ObsidianOutline, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
    ) {
        Text(
            text = episode.label,
            style = MaterialTheme.typography.labelLarge,
            color = if (isActive) CinemaCoral else TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
        )
    }
}
