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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.R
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
 * Netflix-style Movie / Anime / Series Details screen.
 * Shows full artwork, metadata badges, synopsis, Auto (Best) server health ranking,
 * prominent Play CTA, Watchlist toggle, Episodes/Qualities, and More Like This shelf.
 * The inline fallback WebView is NEVER mounted automatically — only when requested.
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
    var selectedServerMode by remember { mutableStateOf<Int>(-1) } // -1 = Auto (Best), >=0 = manual direct index
    var isBookmarked by remember { mutableStateOf(false) }
    var blockedRedirects by remember { mutableIntStateOf(0) }
    var showInlinePlayer by remember { mutableStateOf(false) }
    var activeInlineEmbedUrl by remember { mutableStateOf<String?>(null) }
    var webRendererCrashed by remember { mutableStateOf(false) }
    var customVideoView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var resolveTrigger by remember { mutableIntStateOf(0) }

    val activePoster = details?.posterUrl?.takeIf { it.isNotBlank() } ?: initialPosterUrl
    val effectiveServerIndex = if (selectedServerMode in directServers.indices) selectedServerMode else 0
    val chosenStream: ResolvedStream? = if (selectedServerMode == -1) {
        details?.bestAutoStream ?: directServers.firstOrNull()
    } else {
        directServers.getOrNull(selectedServerMode) ?: directServers.firstOrNull()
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
            activeTitle,
            activePageUrl,
            activePoster,
            sourceName,
            stream.referer,
            SourceSyncEngine.MOBILE_USER_AGENT,
            directServers,
            index.coerceIn(0, (directServers.size - 1).coerceAtLeast(0)),
        )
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
        val resolved = DirectStreamResolver.resolveAcrossSources(candidateUrls, activeTitle)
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

    val defaultEmbedUrl = remember(details, activePageUrl) {
        details?.embedPlayers
            ?.firstOrNull { UrlSecurity.isSafeHttpUrl(it.url) && !UrlSecurity.isTrailerOrSocialEmbedUrl(it.url) }
            ?.url
            ?: activePageUrl.takeIf {
                UrlSecurity.isSafeHttpUrl(it) && !UrlSecurity.isTrailerOrSocialEmbedUrl(it)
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
            contentPadding = PaddingValues(bottom = 36.dp),
        ) {
            // Netflix-style Full-Bleed Backdrop Hero Stage
            item(key = "hero_backdrop") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(310.dp)
                        .background(Color.Black),
                ) {
                    if (showInlinePlayer && !webRendererCrashed) {
                        val embedTarget = (activeInlineEmbedUrl ?: defaultEmbedUrl)
                            ?.takeIf { UrlSecurity.isSafeHttpUrl(it) && !UrlSecurity.isTrailerOrSocialEmbedUrl(it) }
                        if (embedTarget != null) {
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
                                    onMessage("Inline player reset — tap Play or try another server")
                                },
                                onShowCustomView = { v, cb ->
                                    customVideoView = v
                                    customViewCallback = cb
                                },
                                onHideCustomView = { exitFullscreenVideo() },
                            )
                        }
                    } else {
                        CinemaPosterImage(
                            posterUrl = activePoster,
                            sourcePageUrl = activePageUrl,
                            category = categoryTag,
                            contentDescription = activeTitle,
                            modifier = Modifier.fillMaxSize(),
                        )
                        // Deep cinematic vignette scrim
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            ObsidianBg.copy(alpha = 0.55f),
                                            ObsidianBg.copy(alpha = 0.18f),
                                            ObsidianBg.copy(alpha = 0.78f),
                                            ObsidianBg,
                                        ),
                                    ),
                                ),
                        )

                        // Center quick Play badge when user taps artwork directly
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(66.dp)
                                .clip(CircleShape)
                                .background(ObsidianBg.copy(alpha = 0.55f))
                                .border(1.5.dp, TextPrimary.copy(alpha = 0.9f), CircleShape)
                                .clickable {
                                    if (chosenStream != null) {
                                        launchNativeStream(chosenStream, effectiveServerIndex)
                                    } else if (!isResolving) {
                                        val target = defaultEmbedUrl
                                        if (target != null) {
                                            webRendererCrashed = false
                                            activeInlineEmbedUrl = target
                                            showInlinePlayer = true
                                        } else {
                                            onMessage("No playable server found yet — try Refresh later")
                                        }
                                    }
                                }
                                .testTag("detail_stage_play_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isResolving) {
                                CircularProgressIndicator(
                                    color = CinemaCoral,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(30.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.action_play_hd),
                                    tint = TextPrimary,
                                    modifier = Modifier.size(38.dp),
                                )
                            }
                        }
                    }

                    // Minimal Floating Top Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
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
                                .border(1.dp, EmeraldLive.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = EmeraldLive, modifier = Modifier.size(13.dp))
                            Text("In-App Locked", style = MaterialTheme.typography.labelSmall, color = EmeraldLive)
                        }
                    }
                }
            }

            // Title, Poster Thumb, Tags, Primary Play Button & Action Row
            item(key = "details_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        CinemaPosterImage(
                            posterUrl = activePoster,
                            sourcePageUrl = activePageUrl,
                            category = categoryTag,
                            contentDescription = activeTitle,
                            modifier = Modifier
                                .width(92.dp)
                                .aspectRatio(0.68f)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, ObsidianOutline, RoundedCornerShape(12.dp)),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = activeTitle,
                                style = MaterialTheme.typography.headlineSmall,
                                color = TextPrimary,
                                maxLines = 3,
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
                                if (languageTag.isNotBlank() && languageTag != "All") {
                                    SmallPill(text = languageTag, background = SkyBangla.copy(alpha = 0.2f), content = SkyBangla)
                                }
                                if (qualityTag.isNotBlank()) {
                                    SmallPill(text = qualityTag, background = AmberGold.copy(alpha = 0.2f), content = AmberGold)
                                }
                                if (yearTag.isNotBlank()) {
                                    SmallPill(text = yearTag, background = ObsidianSurfaceHigh, content = TextSecondary)
                                }
                            }
                        }
                    }

                    // Prominent Netflix-style Play Button
                    Button(
                        onClick = {
                            if (chosenStream != null) {
                                launchNativeStream(chosenStream, effectiveServerIndex)
                            } else if (isResolving) {
                                onMessage("Checking fastest Auto Server…")
                            } else {
                                val target = defaultEmbedUrl
                                if (target != null) {
                                    webRendererCrashed = false
                                    activeInlineEmbedUrl = target
                                    showInlinePlayer = true
                                    onMessage("Opening inline player inside CinePulse…")
                                } else {
                                    onMessage("No playable server found yet — try Refresh later")
                                }
                            }
                        },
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
                                isResolving -> "Finding Best Server…"
                                chosenStream != null && selectedServerMode == -1 -> "Play  •  Auto (${chosenStream.formatBadge})"
                                chosenStream != null -> "Play  •  ${chosenStream.serverName}"
                                else -> "Play in CinePulse"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    // Secondary Action Row: + My List | Refresh | Inline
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
                                } else {
                                    val target = defaultEmbedUrl
                                    if (target != null) {
                                        webRendererCrashed = false
                                        activeInlineEmbedUrl = target
                                        showInlinePlayer = true
                                    } else {
                                        onMessage("No playable server found yet — try Refresh later")
                                    }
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

                    // Synopsis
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

            // Server Selector Card (Auto Best default + Manual Servers)
            item(key = "server_selector") {
                Spacer(Modifier.height(18.dp))
                Surface(
                    color = ObsidianSurfaceContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .border(1.dp, ObsidianOutline.copy(alpha = 0.6f), RoundedCornerShape(16.dp)),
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
                                Text("Server", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            }
                            if (isResolving) {
                                Text("Checking speed…", style = MaterialTheme.typography.labelSmall, color = AmberGold)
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
                            // Auto (Best) Chip — ALWAYS default!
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
                            text = "Auto (Best) checks live servers and switches automatically if any server drops.",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                }
            }

            // Episodes / Qualities
            val episodes = details?.episodes.orEmpty()
            if (episodes.isNotEmpty()) {
                item(key = "episodes") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Episodes & Qualities",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            episodes.forEach { ep ->
                                EpisodeChip(
                                    episode = ep,
                                    isActive = ep.pageUrl == activePageUrl,
                                    onClick = {
                                        activeTitle = if (ep.label.contains("episode", true) || ep.label.contains("ep", true)) {
                                            "$initialTitle • ${ep.label}"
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
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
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
