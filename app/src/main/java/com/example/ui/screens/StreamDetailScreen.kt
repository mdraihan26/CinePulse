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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.example.ui.components.InlineLockedWebPlayer
import com.example.ui.components.MediaPosterCard
import com.example.ui.components.SmallPill
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinemaCoral
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurfaceContainer
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.SkyBangla
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * MovieBox / HDPlay4u / AnimeDekho inspired Movie, Anime & Series Details screen.
 * - Clean display title (no codec/resolution/site noise).
 * - Never renders raw website homepages or carousels inside the player stage.
 * - Silently searches mirrors across all backend sources for playable direct streams.
 * - Displays rating, duration, audio languages, genres, director, released date, cast,
 *   Auto (Best) server selector, seasons/episodes, and More Like This shelf.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    var selectedServerMode by remember { mutableStateOf<Int>(-1) } // -1 = Auto (Best)
    var selectedSeason by remember { mutableStateOf("Season 1") }
    var isBookmarked by remember { mutableStateOf(false) }
    var blockedRedirects by remember { mutableIntStateOf(0) }
    var showInlinePlayer by remember { mutableStateOf(false) }
    var activeInlineEmbedUrl by remember { mutableStateOf<String?>(null) }
    var webRendererCrashed by remember { mutableStateOf(false) }
    var customVideoView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var resolveTrigger by remember { mutableIntStateOf(0) }

    val cleanDisplayTitle = remember(activeTitle) { SourceSyncEngine.displayTitle(activeTitle) }
    val activePoster = details?.posterUrl?.takeIf { it.isNotBlank() } ?: initialPosterUrl
    val effectiveServerIndex = if (selectedServerMode in directServers.indices) selectedServerMode else 0
    val chosenStream: ResolvedStream? = if (selectedServerMode == -1) {
        details?.bestAutoStream ?: directServers.firstOrNull()
    } else {
        directServers.getOrNull(selectedServerMode) ?: directServers.firstOrNull()
    }

    // ONLY real video embed players (NEVER raw website homepage/article pages!)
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

    fun launchNativeStream(stream: ResolvedStream, index: Int) {
        showInlinePlayer = false
        activeInlineEmbedUrl = null
        onLaunchNativePlayer(
            stream.url,
            cleanDisplayTitle,
            activePageUrl,
            activePoster,
            "",
            stream.referer,
            SourceSyncEngine.MOBILE_USER_AGENT,
            directServers,
            index.coerceIn(0, (directServers.size - 1).coerceAtLeast(0)),
        )
    }

    fun triggerPlay() {
        when {
            chosenStream != null -> launchNativeStream(chosenStream, effectiveServerIndex)
            isResolving -> onMessage("Finding fastest playable mirror…")
            realEmbedUrl != null -> {
                webRendererCrashed = false
                activeInlineEmbedUrl = realEmbedUrl
                showInlinePlayer = true
                onMessage("Opening clean inline player…")
            }
            else -> {
                onMessage("Searching alternate servers for $cleanDisplayTitle…")
                resolveTrigger++
            }
        }
    }

    LaunchedEffect(activePageUrl) {
        isBookmarked = checkIsBookmarked(activePageUrl)
    }

    LaunchedEffect(activePageUrl, resolveTrigger) {
        isResolving = true
        showInlinePlayer = false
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
    }

    DisposableEffect(Unit) {
        onDispose { exitFullscreenVideo() }
    }

    BackHandler {
        when {
            customVideoView != null -> exitFullscreenVideo()
            showInlinePlayer -> {
                showInlinePlayer = false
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
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 40.dp),
        ) {
            // MovieBox-style Top 16:9 / Cinematic Player Stage
            item(key = "hero_stage") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(274.dp)
                        .background(Color.Black),
                ) {
                    val embedTarget = (activeInlineEmbedUrl ?: realEmbedUrl)
                        ?.takeIf { UrlSecurity.isSafeHttpUrl(it) && !UrlSecurity.isTrailerOrSocialEmbedUrl(it) }
                    if (showInlinePlayer && !webRendererCrashed && embedTarget != null) {
                        InlineLockedWebPlayer(
                            embedUrl = embedTarget,
                            activePageUrl = activePageUrl,
                            adShieldEnabled = adShieldEnabled,
                            activity = activity,
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding(),
                            onBlockedRedirect = {
                                if (blockedRedirects < 99) blockedRedirects++
                            },
                            onStreamCaptured = { captured ->
                                if (directServers.none { it.url == captured.url }) {
                                    directServers = listOf(captured) + directServers
                                }
                            },
                            onRendererCrashed = {
                                webRendererCrashed = true
                                showInlinePlayer = false
                                activeInlineEmbedUrl = null
                                onMessage("Player reset — tap Play or pick another server")
                            },
                            onShowCustomView = { v, cb ->
                                customVideoView = v
                                customViewCallback = cb
                            },
                            onHideCustomView = { exitFullscreenVideo() },
                        )
                    } else {
                        CinemaPosterImage(
                            posterUrl = activePoster,
                            sourcePageUrl = activePageUrl,
                            category = categoryTag,
                            contentDescription = cleanDisplayTitle,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            ObsidianBg.copy(alpha = 0.6f),
                                            ObsidianBg.copy(alpha = 0.16f),
                                            ObsidianBg.copy(alpha = 0.72f),
                                            ObsidianBg,
                                        ),
                                    ),
                                ),
                        )

                        // Center Play Trigger
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                                    .background(if (chosenStream != null) CinemaCoral.copy(alpha = 0.92f) else ObsidianBg.copy(alpha = 0.62f))
                                    .border(1.8.dp, TextPrimary.copy(alpha = 0.9f), CircleShape)
                                    .clickable { triggerPlay() }
                                    .testTag("detail_stage_play_button"),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isResolving) {
                                    CircularProgressIndicator(
                                        color = CinemaCoral,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(32.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = stringResource(R.string.action_play_hd),
                                        tint = TextPrimary,
                                        modifier = Modifier.size(40.dp),
                                    )
                                }
                            }
                            if (isResolving) {
                                SmallPill(
                                    text = "Auto-finding best HD stream…",
                                    background = ObsidianBg.copy(alpha = 0.78f),
                                    content = AmberGold,
                                )
                            } else if (chosenStream != null) {
                                SmallPill(
                                    text = "Ready • ${chosenStream.formatBadge} Direct",
                                    background = EmeraldLive.copy(alpha = 0.25f),
                                    content = EmeraldLive,
                                )
                            } else if (realEmbedUrl != null) {
                                SmallPill(
                                    text = "Ready • Clean Inline Player",
                                    background = ObsidianBg.copy(alpha = 0.78f),
                                    content = SkyBangla,
                                )
                            }
                        }

                        // Mini bottom player preview strip (MovieBox aesthetic)
                        if (audioOptions.isNotEmpty() || qualityTag.isNotBlank()) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    audioOptions.take(3).forEach { lang ->
                                        SmallPill(
                                            text = lang.take(3).uppercase(),
                                            background = ObsidianSurfaceHigh.copy(alpha = 0.86f),
                                            content = TextPrimary,
                                        )
                                    }
                                }
                                SmallPill(
                                    text = chosenStream?.let { "Auto • ${it.formatBadge}" }
                                        ?: qualityTag.ifBlank { "HD" },
                                    background = ObsidianSurfaceHigh.copy(alpha = 0.86f),
                                    content = AmberGold,
                                )
                            }
                        }
                    }

                    // Top Floating Navigation Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        IconButton(
                            onClick = {
                                if (showInlinePlayer) {
                                    showInlinePlayer = false
                                    activeInlineEmbedUrl = null
                                } else {
                                    onClose()
                                }
                            },
                            modifier = Modifier.testTag("detail_back_button"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(ObsidianBg.copy(alpha = 0.72f))
                                    .border(1.dp, ObsidianOutline.copy(alpha = 0.6f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.action_back),
                                    tint = TextPrimary,
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(ObsidianBg.copy(alpha = 0.72f))
                                .border(1.dp, EmeraldLive.copy(alpha = 0.42f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = EmeraldLive, modifier = Modifier.size(13.dp))
                            Text("In-App Locked", style = MaterialTheme.typography.labelSmall, color = EmeraldLive)
                        }
                    }
                }
            }

            // MovieBox Title, Meta Pills, Play CTA & Actions
            item(key = "details_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = cleanDisplayTitle,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                SmallPill(
                                    text = when (categoryTag) {
                                        "Anime" -> "Anime"
                                        "Series" -> "Web Series"
                                        else -> "Movie"
                                    },
                                    background = CinemaCoral.copy(alpha = 0.22f),
                                    content = CinemaCoral,
                                )
                                if (details?.rating?.isNotBlank() == true) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(AmberGold.copy(alpha = 0.2f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    ) {
                                        Icon(Icons.Rounded.Star, contentDescription = null, tint = AmberGold, modifier = Modifier.size(11.dp))
                                        Text(
                                            text = details!!.rating,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AmberGold,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                                if (yearTag.isNotBlank()) {
                                    SmallPill(text = yearTag, background = ObsidianSurfaceHigh, content = TextSecondary)
                                }
                                if (details?.duration?.isNotBlank() == true) {
                                    SmallPill(text = details!!.duration, background = ObsidianSurfaceHigh, content = TextSecondary)
                                }
                                if (qualityTag.isNotBlank()) {
                                    SmallPill(text = qualityTag, background = AmberGold.copy(alpha = 0.2f), content = AmberGold)
                                }
                            }
                        }
                        IconButton(
                            onClick = {
                                onToggleBookmark(activeTitle, activePageUrl, sourceName) { saved ->
                                    isBookmarked = saved
                                }
                            },
                            modifier = Modifier.testTag("detail_bookmark_icon_button"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(ObsidianSurfaceContainer)
                                    .border(1.dp, ObsidianOutline, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    contentDescription = stringResource(R.string.action_bookmark),
                                    tint = if (isBookmarked) AmberGold else TextPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }

                    // Prominent Play Button
                    Button(
                        onClick = { triggerPlay() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CinemaCoral,
                            contentColor = TextPrimary,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("detail_play_now_button"),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when {
                                isResolving -> "Finding Best Stream…"
                                chosenStream != null && selectedServerMode == -1 -> "Play Now  •  Auto (${chosenStream.formatBadge})"
                                chosenStream != null -> "Play Now  •  ${chosenStream.serverName}"
                                realEmbedUrl != null -> "Watch in CinePulse"
                                else -> "Find Playable Server"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    // Secondary Action Row: My List | Refresh | Inline
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                onToggleBookmark(activeTitle, activePageUrl, sourceName) { saved ->
                                    isBookmarked = saved
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("detail_bookmark_button"),
                        ) {
                            Icon(
                                imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = null,
                                tint = if (isBookmarked) AmberGold else TextPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (isBookmarked) "Saved" else "My List",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        OutlinedButton(
                            onClick = { resolveTrigger++ },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("detail_refresh_servers_button"),
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = TextPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Refresh",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                if (showInlinePlayer) {
                                    showInlinePlayer = false
                                    activeInlineEmbedUrl = null
                                } else if (realEmbedUrl != null) {
                                    webRendererCrashed = false
                                    activeInlineEmbedUrl = realEmbedUrl
                                    showInlinePlayer = true
                                } else {
                                    onMessage("No inline embed yet — tap Refresh to scan mirrors")
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("detail_inline_player_button"),
                        ) {
                            Icon(
                                Icons.Rounded.Tv,
                                contentDescription = null,
                                tint = AmberGold,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Inline",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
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
                }
            }

            // MovieBox Metadata Info Card (Audio, Genres, Director, Released)
            item(key = "moviebox_info_card") {
                val genres = details?.genres.orEmpty()
                val director = details?.director.orEmpty()
                val released = details?.releaseDate.orEmpty()
                if (audioOptions.isNotEmpty() || genres.isNotEmpty() || director.isNotBlank() || released.isNotBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        color = ObsidianSurfaceContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp)
                            .border(1.dp, ObsidianOutline.copy(alpha = 0.55f), RoundedCornerShape(16.dp)),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (audioOptions.isNotEmpty()) {
                                MetadataRow(label = "AUDIO") {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        audioOptions.forEach { lang ->
                                            SmallPill(
                                                text = lang,
                                                background = SkyBangla.copy(alpha = 0.16f),
                                                content = SkyBangla,
                                            )
                                        }
                                    }
                                }
                            }
                            if (genres.isNotEmpty()) {
                                MetadataRow(label = "GENRES") {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        genres.forEach { genre ->
                                            SmallPill(
                                                text = genre,
                                                background = ObsidianSurfaceHigh,
                                                content = TextPrimary,
                                            )
                                        }
                                    }
                                }
                            }
                            if (director.isNotBlank()) {
                                MetadataRow(label = "DIRECTOR") {
                                    Text(director, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                }
                            }
                            if (released.isNotBlank()) {
                                MetadataRow(label = "RELEASED") {
                                    Text(released, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                }
                            }
                        }
                    }
                }
            }

            // Server Selector Card (Auto Best + Live Servers)
            item(key = "server_selector") {
                Spacer(Modifier.height(14.dp))
                Surface(
                    color = ObsidianSurfaceContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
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
                            if (isResolving) {
                                Text("Scanning mirrors…", style = MaterialTheme.typography.labelSmall, color = AmberGold)
                            } else if (chosenStream != null && selectedServerMode == -1) {
                                val latency = if (chosenStream.latencyMs in 1..5000) " • ${chosenStream.latencyMs}ms" else ""
                                Text(
                                    text = "Best: ${chosenStream.serverName}$latency",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldLive,
                                )
                            } else if (blockedRedirects > 0) {
                                Text("Blocked $blockedRedirects popups", style = MaterialTheme.typography.labelSmall, color = EmeraldLive)
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ServerChoiceChip(
                                label = "Auto (Best)",
                                sublabel = if (details?.bestAutoStream != null) {
                                    "${details!!.bestAutoStream!!.formatBadge} Fast"
                                } else {
                                    "Smart Pick"
                                },
                                selected = selectedServerMode == -1,
                                isAuto = true,
                                isHealthy = true,
                                onClick = { selectedServerMode = -1 },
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
                                    selected = selectedServerMode == idx,
                                    isAuto = false,
                                    isHealthy = stream.isHealthy,
                                    onClick = { selectedServerMode = idx },
                                    testTag = "server_chip_$idx",
                                )
                            }

                            details?.embedPlayers.orEmpty().forEachIndexed { idx, embed ->
                                ServerChoiceChip(
                                    label = embed.serverName,
                                    sublabel = "Inline",
                                    selected = showInlinePlayer && activeInlineEmbedUrl == embed.url,
                                    isAuto = false,
                                    isHealthy = true,
                                    onClick = {
                                        webRendererCrashed = false
                                        activeInlineEmbedUrl = embed.url
                                        showInlinePlayer = true
                                    },
                                    testTag = "inline_server_chip_$idx",
                                )
                            }
                        }

                        Text(
                            text = if (directServers.isEmpty() && details?.embedPlayers.isNullOrEmpty() && !isResolving) {
                                "No direct stream was returned yet. Tap Refresh to rescan mirrors or use a direct link from Home."
                            } else {
                                "Auto (Best) checks live servers and switches automatically if any server drops."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                }
            }

            // Seasons & Episodes (AnimeDekho / MovieBox style!)
            val allEpisodes = details?.episodes.orEmpty()
            if (allEpisodes.isNotEmpty()) {
                item(key = "episodes") {
                    val filteredEps = allEpisodes.filter { it.seasonLabel == selectedSeason }
                        .ifEmpty { allEpisodes }
                    val hasThumbs = filteredEps.any { it.thumbnailUrl.isNotBlank() }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Episodes & Qualities",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                            )
                            Text(
                                text = "${filteredEps.size} items",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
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
                                            activeTitle = if (ep.label.contains("episode", true) || ep.label.contains("ep", true)) {
                                                "${SourceSyncEngine.displayTitle(initialTitle)} • ${ep.label}"
                                            } else {
                                                initialTitle
                                            }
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
                                            activeTitle = if (ep.label.contains("episode", true) || ep.label.contains("ep", true)) {
                                                "${SourceSyncEngine.displayTitle(initialTitle)} • ${ep.label}"
                                            } else {
                                                initialTitle
                                            }
                                            activePageUrl = ep.pageUrl
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Cast Avatars Row (MovieBox / AnimeDekho style!)
            val cast = details?.cast.orEmpty()
            if (cast.isNotEmpty()) {
                item(key = "cast_row") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Cast",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 18.dp),
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(cast, key = { it.name }) { member ->
                                CastAvatarItem(member = member)
                            }
                        }
                    }
                }
            }

            // More Like This horizontal shelf
            if (relatedItems.isNotEmpty()) {
                item(key = "more_like_this") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "More Like This",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 18.dp),
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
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

        // Fullscreen overlay when inline video requests fullscreen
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
private fun MetadataRow(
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
            modifier = Modifier.width(74.dp),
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
                Text(
                    text = episode.seasonLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = CinemaCoral,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = episode.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = if (isActive) CinemaCoral else TextSecondary,
                modifier = Modifier.size(24.dp),
            )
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
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    maxLines = 1,
                )
                Text(
                    text = sublabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) AmberGold else TextSecondary,
                    maxLines = 1,
                )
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
            .border(
                1.dp,
                if (isActive) CinemaCoral else ObsidianOutline,
                RoundedCornerShape(10.dp),
            )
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
