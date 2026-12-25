package com.example.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.widget.FrameLayout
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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
import com.example.ui.components.InlineMoviePlayerCard
import com.example.ui.components.MediaPosterCard
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinemaCoral
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurfaceContainer
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * MovieBox / HDPlay4u (G.O.A.T reference) Movie, Anime & Series Details screen:
 * 1. Top 16:9 rounded inline player card — plays right there in place via ExoPlayer or clean embed!
 * 2. Rounded dark metadata card with Title, Bookmark, Rating/Year/Duration/Quality pills,
 *    Synopsis, AUDIO pills, GENRES pills, CATEGORIES, DIRECTOR, and RELEASED date.
 * 3. Circular Cast avatars row.
 * 4. Servers selector card (Auto Best + live servers, instant switching).
 * 5. Seasons & Episodes (for Series / Anime).
 * 6. More Like This horizontal shelf (clean real movies/anime only).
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
    val context = LocalContext.current
    val activity = context as? Activity

    var activePageUrl by remember(initialPageUrl) { mutableStateOf(initialPageUrl) }
    var activeTitle by remember(initialTitle) { mutableStateOf(initialTitle) }
    var isResolving by remember { mutableStateOf(true) }
    var details by remember { mutableStateOf<ResolvedMediaDetails?>(null) }
    var directServers by remember { mutableStateOf<List<ResolvedStream>>(emptyList()) }
    var selectedServerMode by remember { mutableIntStateOf(-1) } // -1 = Auto (Best)
    var selectedAudio by remember { mutableStateOf("") }
    var selectedSeason by remember { mutableStateOf("Season 1") }
    var isBookmarked by remember { mutableStateOf(false) }
    var blockedRedirects by remember { mutableIntStateOf(0) }
    var showInlineWebEmbed by remember { mutableStateOf(false) }
    var activeInlineEmbedUrl by remember { mutableStateOf<String?>(null) }
    var webRendererCrashed by remember { mutableStateOf(false) }
    var customVideoView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var resolveTrigger by remember { mutableIntStateOf(0) }
    var autoPlaySignal by remember { mutableIntStateOf(0) }
    var pendingAutoPlay by remember { mutableStateOf(false) }

    val cleanDisplayTitle = remember(activeTitle) { SourceSyncEngine.displayTitle(activeTitle) }
    val activePoster = details?.posterUrl?.takeIf { it.isNotBlank() } ?: initialPosterUrl
    val effectiveServerIndex = if (selectedServerMode in directServers.indices) selectedServerMode else 0
    val chosenStream: ResolvedStream? = if (selectedServerMode == -1) {
        details?.bestAutoStream ?: directServers.firstOrNull()
    } else {
        directServers.getOrNull(selectedServerMode) ?: directServers.firstOrNull()
    }

    val realEmbedUrl = remember(details) {
        details?.embedPlayers
            ?.firstOrNull { UrlSecurity.isSafeHttpUrl(it.url) && !UrlSecurity.isTrailerOrSocialEmbedUrl(it.url) }
            ?.url
    }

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

    LaunchedEffect(audioOptions) {
        if (selectedAudio.isBlank() && audioOptions.isNotEmpty()) {
            selectedAudio = audioOptions.first()
        }
    }

    val seasons = remember(details) {
        details?.episodes.orEmpty().map { it.seasonLabel }.distinct().ifEmpty { emptyList() }
    }

    LaunchedEffect(seasons) {
        if (seasons.isNotEmpty() && selectedSeason !in seasons) {
            selectedSeason = seasons.first()
        }
    }

    fun exitFullscreenVideo() {
        customViewCallback?.onCustomViewHidden()
        customVideoView = null
        customViewCallback = null
        activity?.let { act ->
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            WindowCompat.getInsetsController(act.window, act.window.decorView)
                .show(WindowInsetsCompat.Type.systemBars())
        }
    }

    fun handleRequestPlay() {
        when {
            chosenStream != null -> {
                showInlineWebEmbed = false
                autoPlaySignal++
            }
            isResolving -> {
                pendingAutoPlay = true
                onMessage("Finding fastest HD server…")
            }
            realEmbedUrl != null && !webRendererCrashed -> {
                activeInlineEmbedUrl = realEmbedUrl
                showInlineWebEmbed = true
            }
            UrlSecurity.isRealMovieDetailUrl(activePageUrl) && !webRendererCrashed -> {
                activeInlineEmbedUrl = activePageUrl
                showInlineWebEmbed = true
                onMessage("Opening Clean Player inside CinePulse…")
            }
            else -> {
                pendingAutoPlay = true
                onMessage("Scanning alternate servers for $cleanDisplayTitle…")
                resolveTrigger++
            }
        }
    }

    fun cycleAudio() {
        if (audioOptions.size <= 1) return
        val nextIdx = (audioOptions.indexOf(selectedAudio) + 1) % audioOptions.size
        selectedAudio = audioOptions[nextIdx]
        onMessage("Audio: $selectedAudio")
    }

    fun cycleServer() {
        when {
            directServers.size > 1 -> {
                val next = (effectiveServerIndex + 1) % directServers.size
                selectedServerMode = next
                showInlineWebEmbed = false
                onMessage("Switched to ${directServers[next].serverName}")
            }
            details?.embedPlayers.orEmpty().isNotEmpty() -> {
                val embeds = details!!.embedPlayers
                val currIdx = embeds.indexOfFirst { it.url == activeInlineEmbedUrl }
                val next = embeds[(currIdx + 1) % embeds.size]
                webRendererCrashed = false
                activeInlineEmbedUrl = next.url
                showInlineWebEmbed = true
                onMessage("Switched to ${next.serverName}")
            }
            else -> resolveTrigger++
        }
    }

    LaunchedEffect(activePageUrl) {
        isBookmarked = checkIsBookmarked(activePageUrl)
    }

    LaunchedEffect(activePageUrl, resolveTrigger) {
        isResolving = true
        showInlineWebEmbed = false
        activeInlineEmbedUrl = null
        webRendererCrashed = false
        directServers = emptyList()
        selectedServerMode = -1
        val candidateUrls = if (activePageUrl == initialPageUrl && allSourcePageUrls.isNotEmpty()) {
            allSourcePageUrls
        } else {
            listOf(activePageUrl)
        }
        val resolved = DirectStreamResolver.resolveWithAutoMirrorSearch(candidateUrls, activeTitle)
        details = resolved
        directServers = resolved.directStreams
        isResolving = false
        if (pendingAutoPlay) {
            pendingAutoPlay = false
            if (resolved.directStreams.isNotEmpty()) {
                autoPlaySignal++
            } else {
                val firstEmbed = resolved.embedPlayers
                    .firstOrNull { UrlSecurity.isSafeHttpUrl(it.url) && !UrlSecurity.isTrailerOrSocialEmbedUrl(it.url) }
                    ?.url
                if (firstEmbed != null && !webRendererCrashed) {
                    activeInlineEmbedUrl = firstEmbed
                    showInlineWebEmbed = true
                } else if (UrlSecurity.isRealMovieDetailUrl(activePageUrl) && !webRendererCrashed) {
                    activeInlineEmbedUrl = activePageUrl
                    showInlineWebEmbed = true
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { exitFullscreenVideo() }
    }

    BackHandler {
        when {
            customVideoView != null -> exitFullscreenVideo()
            showInlineWebEmbed -> {
                showInlineWebEmbed = false
                activeInlineEmbedUrl = null
            }
            else -> onClose()
        }
    }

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
            // 1. EXACT G.O.A.T 16:9 Inline Player Card (plays right here in place!)
            item(key = "inline_player_card") {
                InlineMoviePlayerCard(
                    title = cleanDisplayTitle,
                    yearTag = yearTag,
                    audioOptions = audioOptions,
                    selectedAudio = selectedAudio,
                    qualityBadge = qualityTag,
                    durationLabel = details?.duration.orEmpty(),
                    posterUrl = activePoster,
                    activePageUrl = activePageUrl,
                    categoryTag = categoryTag,
                    isResolving = isResolving,
                    activeDirectStream = chosenStream,
                    directStreamCount = directServers.size,
                    autoPlaySignal = autoPlaySignal,
                    embedUrl = activeInlineEmbedUrl ?: realEmbedUrl,
                    showInlineWebEmbed = showInlineWebEmbed && !webRendererCrashed,
                    adShieldEnabled = adShieldEnabled,
                    activity = activity,
                    onBack = {
                        if (showInlineWebEmbed) {
                            showInlineWebEmbed = false
                            activeInlineEmbedUrl = null
                        } else {
                            onClose()
                        }
                    },
                    onRequestPlay = { handleRequestPlay() },
                    onCycleAudio = { cycleAudio() },
                    onCycleServer = { cycleServer() },
                    onOpenFullscreen = { stream, _ ->
                        onLaunchNativePlayer(
                            stream.url,
                            cleanDisplayTitle,
                            activePageUrl,
                            activePoster,
                            "",
                            stream.referer,
                            SourceSyncEngine.MOBILE_USER_AGENT,
                            directServers,
                            effectiveServerIndex,
                        )
                    },
                    onBlockedRedirect = {
                        if (blockedRedirects < 99) blockedRedirects++
                    },
                    onStreamCaptured = { captured ->
                        if (directServers.none { it.url == captured.url }) {
                            directServers = listOf(captured) + directServers
                            selectedServerMode = 0
                            showInlineWebEmbed = false
                            autoPlaySignal++
                        }
                    },
                    onRendererCrashed = {
                        webRendererCrashed = true
                        showInlineWebEmbed = false
                        activeInlineEmbedUrl = null
                        onMessage("Player reset — tap Play or try another server")
                    },
                    onShowCustomView = { v, cb ->
                        customVideoView = v
                        customViewCallback = cb
                    },
                    onHideCustomView = { exitFullscreenVideo() },
                    onMessage = onMessage,
                )
            }

            // 2. Rounded Dark Metadata Card (G.O.A.T reference!)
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
                        // Title + Bookmark Circle Button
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

                        // NR / ★ Rating | Year | Duration | Quality Outlined Pills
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
                                    text = if (categoryTag == "Anime") "ANIME" else "NR",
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

                        // Clean Synopsis
                        val synopsisText = details?.synopsis.orEmpty()
                        if (synopsisText.isNotBlank()) {
                            Text(
                                text = synopsisText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }

                        // AUDIO
                        if (audioOptions.isNotEmpty()) {
                            DetailSpecRow(label = "AUDIO") {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    audioOptions.forEach { lang ->
                                        val isSel = lang == selectedAudio
                                        OutlinedMetaPill(
                                            text = lang,
                                            textColor = if (isSel) TextPrimary else TextSecondary,
                                            borderColor = if (isSel) AmberGold else ObsidianOutline,
                                            bgColor = if (isSel) AmberGold.copy(alpha = 0.14f) else ObsidianSurfaceHigh.copy(alpha = 0.4f),
                                            modifier = Modifier.clickable {
                                                selectedAudio = lang
                                                onMessage("Audio: $lang")
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        // GENRES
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

                        // CATEGORIES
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

                        // DIRECTOR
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

                        // RELEASED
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

            // 3. Cast Circular Avatars (G.O.A.T reference!)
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

            // 4. Servers Card (Auto Best + live servers + Refresh button)
            item(key = "server_selector") {
                Surface(
                    color = ObsidianSurfaceContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ObsidianOutline.copy(alpha = 0.55f), RoundedCornerShape(16.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.Dns, contentDescription = null, tint = AmberGold, modifier = Modifier.size(18.dp))
                                Text("Servers", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (isResolving) {
                                    Text("Scanning…", style = MaterialTheme.typography.labelSmall, color = AmberGold)
                                } else if (blockedRedirects > 0) {
                                    Text("Blocked $blockedRedirects", style = MaterialTheme.typography.labelSmall, color = EmeraldLive)
                                }
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh servers",
                                    tint = AmberGold,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clickable { resolveTrigger++ }
                                        .testTag("detail_refresh_servers_button"),
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ServerChoiceChip(
                                label = "Auto (Best)",
                                sublabel = if (details?.bestAutoStream != null) "${details!!.bestAutoStream!!.formatBadge} Fast" else "Smart Pick",
                                selected = selectedServerMode == -1 && !showInlineWebEmbed,
                                isAuto = true,
                                isHealthy = true,
                                onClick = {
                                    selectedServerMode = -1
                                    showInlineWebEmbed = false
                                },
                                testTag = "server_chip_auto",
                            )
                            directServers.forEachIndexed { idx, stream ->
                                val speedTag = when {
                                    !stream.isHealthy -> "Slow"
                                    stream.latencyMs in 1..4000 -> "${stream.latencyMs}ms"
                                    else -> stream.formatBadge
                                }
                                ServerChoiceChip(
                                    label = stream.serverName,
                                    sublabel = "${stream.formatBadge} • $speedTag",
                                    selected = selectedServerMode == idx && !showInlineWebEmbed,
                                    isAuto = false,
                                    isHealthy = stream.isHealthy,
                                    onClick = {
                                        selectedServerMode = idx
                                        showInlineWebEmbed = false
                                    },
                                    testTag = "server_chip_$idx",
                                )
                            }
                            details?.embedPlayers.orEmpty().forEachIndexed { idx, embed ->
                                ServerChoiceChip(
                                    label = embed.serverName,
                                    sublabel = "Inline",
                                    selected = showInlineWebEmbed && activeInlineEmbedUrl == embed.url,
                                    isAuto = false,
                                    isHealthy = true,
                                    onClick = {
                                        webRendererCrashed = false
                                        activeInlineEmbedUrl = embed.url
                                        showInlineWebEmbed = true
                                    },
                                    testTag = "inline_server_chip_$idx",
                                )
                            }
                            if (directServers.isEmpty() && details?.embedPlayers.isNullOrEmpty() &&
                                UrlSecurity.isRealMovieDetailUrl(activePageUrl) && !webRendererCrashed
                            ) {
                                ServerChoiceChip(
                                    label = "Clean Player",
                                    sublabel = "In-App",
                                    selected = showInlineWebEmbed && activeInlineEmbedUrl == activePageUrl,
                                    isAuto = false,
                                    isHealthy = true,
                                    onClick = {
                                        webRendererCrashed = false
                                        activeInlineEmbedUrl = activePageUrl
                                        showInlineWebEmbed = true
                                    },
                                    testTag = "inline_clean_player_chip",
                                )
                            }
                        }

                        Text(
                            text = if (directServers.isEmpty() && details?.embedPlayers.isNullOrEmpty() && !isResolving) {
                                "Tap Play or Clean Player to stream directly inside CinePulse — ads & popups stay blocked."
                            } else {
                                "Tap any server to play directly inside the top player box."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                }
            }

            // 5. Episodes & Qualities (Anime / Series)
            val allEpisodes = details?.episodes.orEmpty()
            if (allEpisodes.isNotEmpty()) {
                item(key = "episodes") {
                    val filteredEps = allEpisodes.filter { it.seasonLabel == selectedSeason }.ifEmpty { allEpisodes }
                    val hasThumbs = filteredEps.any { it.thumbnailUrl.isNotBlank() }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Episodes & Qualities", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text("${filteredEps.size} items", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        if (seasons.size > 1) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(seasons) { s ->
                                    val active = s == selectedSeason
                                    Surface(
                                        color = if (active) CinemaCoral else ObsidianSurfaceContainer,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { selectedSeason = s },
                                    ) {
                                        Text(
                                            text = s,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TextPrimary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        )
                                    }
                                }
                            }
                        }
                        if (hasThumbs) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                filteredEps.take(16).forEach { ep ->
                                    EpisodeCardRow(
                                        episode = ep,
                                        isActive = ep.pageUrl == activePageUrl,
                                        sourcePageUrl = activePageUrl,
                                        onClick = {
                                            activeTitle = if (ep.label.contains("ep", true)) {
                                                "${SourceSyncEngine.displayTitle(initialTitle)} • ${ep.label}"
                                            } else initialTitle
                                            activePageUrl = ep.pageUrl
                                        },
                                    )
                                }
                            }
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                filteredEps.forEach { ep ->
                                    EpisodeChip(
                                        episode = ep,
                                        isActive = ep.pageUrl == activePageUrl,
                                        onClick = {
                                            activeTitle = if (ep.label.contains("ep", true)) {
                                                "${SourceSyncEngine.displayTitle(initialTitle)} • ${ep.label}"
                                            } else initialTitle
                                            activePageUrl = ep.pageUrl
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 6. More Like This Shelf (clean real movies/anime only!)
            if (relatedItems.isNotEmpty()) {
                item(key = "more_like_this") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "More Like This",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(relatedItems, key = { "rel_${it.id}" }) { rel ->
                                MediaPosterCard(
                                    item = rel,
                                    onClick = { onOpenRelated(rel) },
                                    onToggleBookmark = { onToggleRelatedBookmark(rel) },
                                    modifier = Modifier.width(136.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Fullscreen overlay if an inline web embed invokes fullscreen
        if (customVideoView != null) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                    }
                },
                update = { container ->
                    container.removeAllViews()
                    customVideoView?.let { v ->
                        (v.parent as? ViewGroup)?.removeView(v)
                        container.addView(
                            v,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            ),
                        )
                    }
                },
            )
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
private fun ServerChoiceChip(
    label: String,
    sublabel: String,
    selected: Boolean,
    isAuto: Boolean,
    isHealthy: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val borderColor = when {
        selected -> CinemaCoral
        isAuto -> EmeraldLive.copy(alpha = 0.45f)
        else -> ObsidianOutline
    }
    val bgColor = if (selected) CinemaCoral.copy(alpha = 0.22f) else ObsidianSurfaceHigh
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon(
                imageVector = if (isAuto) Icons.Rounded.AutoAwesome else Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = when {
                    selected -> CinemaCoral
                    isAuto -> EmeraldLive
                    isHealthy -> EmeraldLive
                    else -> TextSecondary
                },
                modifier = Modifier.size(15.dp),
            )
            Column {
                Text(label, style = MaterialTheme.typography.labelLarge, color = TextPrimary, maxLines = 1)
                Text(sublabel, style = MaterialTheme.typography.labelSmall, color = if (selected) AmberGold else TextSecondary, maxLines = 1)
            }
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
