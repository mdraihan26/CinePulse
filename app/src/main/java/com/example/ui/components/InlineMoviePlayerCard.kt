package com.example.ui.components

import android.content.Intent
import android.webkit.CookieManager
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.ResolvedStream
import com.example.data.SourceSyncEngine
import com.example.data.UrlSecurity
import com.example.ui.theme.AmberGold
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.util.Locale

private fun formatPlayerTime(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d", m, s)
    }
}

/**
 * Pure native 16:9 CinePulse inline movie/anime player card powered exclusively by Media3 ExoPlayer.
 * Zero third-party websites, zero logos, zero menus, and zero manual server pickers are ever shown!
 * Streams automatically receive Referer, Origin, User-Agent, and Cookie headers for reliable playback.
 */
@OptIn(UnstableApi::class)
@ExperimentalMaterial3Api
@Composable
fun InlineMoviePlayerCard(
    title: String,
    yearTag: String,
    audioOptions: List<String>,
    durationLabel: String,
    posterUrl: String,
    activePageUrl: String,
    categoryTag: String,
    isLoadingStream: Boolean,
    streamUnavailable: Boolean,
    activeDirectStream: ResolvedStream?,
    autoPlaySignal: Int = 0,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onStreamFailed: () -> Unit,
    onOpenFullscreen: (ResolvedStream, Long) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var isNativePlayingActive by remember { mutableStateOf(false) }
    var activeStreamUrl by remember { mutableStateOf("") }
    var isActuallyPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var isLocked by remember { mutableStateOf(false) }
    var captionsEnabled by remember { mutableStateOf(true) }
    var showControls by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekFraction by remember { mutableFloatStateOf(0f) }

    var exoPlayer by remember { mutableStateOf<ExoPlayer?>(null) }

    fun releaseInlinePlayer() {
        try {
            exoPlayer?.release()
        } catch (_: Throwable) {
            // Safe teardown
        }
        exoPlayer = null
        activeStreamUrl = ""
        isNativePlayingActive = false
        isActuallyPlaying = false
        isBuffering = false
    }

    fun buildAuthHeaders(stream: ResolvedStream): Map<String, String> {
        val headers = LinkedHashMap<String, String>()
        val refOrigin = UrlSecurity.extractOrigin(stream.referer)
            .ifBlank { stream.referer }
        if (refOrigin.isNotBlank()) {
            headers["Referer"] = if (refOrigin.endsWith("/")) refOrigin else "$refOrigin/"
            headers["Origin"] = refOrigin.trimEnd('/')
        }
        val cookieHeader = stream.cookies.ifBlank {
            try {
                val cm = CookieManager.getInstance()
                listOf(
                    cm.getCookie(stream.url).orEmpty(),
                    if (refOrigin.isNotBlank()) cm.getCookie(refOrigin).orEmpty() else "",
                ).filter { it.isNotBlank() }.distinct().joinToString("; ")
            } catch (_: Throwable) {
                ""
            }
        }
        if (cookieHeader.isNotBlank()) {
            headers["Cookie"] = cookieHeader
        }
        headers["Accept"] = "*/*"
        return headers
    }

    fun startOrToggleNativeStream(stream: ResolvedStream, forceRestart: Boolean = false) {
        if (!forceRestart && exoPlayer != null && isNativePlayingActive && activeStreamUrl == stream.url) {
            val player = exoPlayer!!
            if (player.isPlaying) {
                player.pause()
                isActuallyPlaying = false
            } else {
                player.play()
                isActuallyPlaying = true
            }
            return
        }
        releaseInlinePlayer()
        try {
            val okHttpFactory = OkHttpDataSource.Factory(SourceSyncEngine.playerHttpClient)
                .setUserAgent(SourceSyncEngine.MOBILE_USER_AGENT)
                .setDefaultRequestProperties(buildAuthHeaders(stream))
            val dataSourceFactory = DefaultDataSource.Factory(context, okHttpFactory)
            val player = ExoPlayer.Builder(context)
                .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                .build()
            player.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isActuallyPlaying = playing
                    if (playing) showControls = false
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    isBuffering = playbackState == Player.STATE_BUFFERING
                    if (playbackState == Player.STATE_READY && player.duration > 0L) {
                        durationMs = player.duration
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    isBuffering = false
                    isActuallyPlaying = false
                    onStreamFailed()
                }
            })
            player.setMediaItem(SourceSyncEngine.buildMediaItem(stream.url))
            player.prepare()
            player.playWhenReady = true
            player.volume = if (isMuted) 0f else 1f
            exoPlayer = player
            activeStreamUrl = stream.url
            isNativePlayingActive = true
            isBuffering = true
        } catch (_: Throwable) {
            onStreamFailed()
        }
    }

    // Automatically play the moment a valid direct stream is ready!
    LaunchedEffect(activeDirectStream?.url, autoPlaySignal) {
        val stream = activeDirectStream
        if (stream != null && (activeStreamUrl != stream.url || autoPlaySignal > 0 && !isNativePlayingActive)) {
            startOrToggleNativeStream(stream, forceRestart = activeStreamUrl != stream.url)
        } else if (stream == null && isNativePlayingActive) {
            releaseInlinePlayer()
        }
    }

    LaunchedEffect(exoPlayer, isNativePlayingActive, isSeeking) {
        while (exoPlayer != null && isNativePlayingActive) {
            val player = exoPlayer ?: break
            if (!isSeeking) {
                positionMs = player.currentPosition.coerceAtLeast(0L)
                if (player.duration > 0L) durationMs = player.duration
            }
            delay(450L)
        }
    }

    DisposableEffect(Unit) {
        onDispose { releaseInlinePlayer() }
    }

    val subtitleMeta = buildString {
        if (yearTag.isNotBlank()) append(yearTag)
        if (audioOptions.isNotEmpty()) {
            if (isNotEmpty()) append("  •  ")
            append(audioOptions.joinToString(", "))
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .testTag("inline_movie_player_card"),
    ) {
        if (isNativePlayingActive && exoPlayer != null) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { showControls = !showControls },
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        player = exoPlayer
                    }
                },
                update = { pv ->
                    if (pv.player !== exoPlayer) pv.player = exoPlayer
                },
            )
        } else {
            CinemaPosterImage(
                posterUrl = posterUrl,
                sourcePageUrl = activePageUrl,
                category = categoryTag,
                contentDescription = title,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        when {
                            activeDirectStream != null -> startOrToggleNativeStream(activeDirectStream)
                            !isLoadingStream -> onRetry()
                        }
                    },
            )
        }

        AnimatedVisibility(
            visible = showControls || !isActuallyPlaying || isLoadingStream || streamUnavailable,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.72f),
                                Color.Black.copy(alpha = 0.16f),
                                Color.Black.copy(alpha = 0.24f),
                                Color.Black.copy(alpha = 0.88f),
                            ),
                        ),
                    ),
            ) {
                // Top Row: Back arrow + Title + Audio line + Share icon
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.48f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            .clickable(onClick = onBack)
                            .testTag("inline_player_back_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = TextPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (subtitleMeta.isNotBlank()) {
                            Text(
                                text = subtitleMeta,
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.48f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            .clickable {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "Watch $title on CinePulse!")
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share"))
                            }
                            .testTag("inline_player_share_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Share,
                            contentDescription = "Share",
                            tint = TextPrimary,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }

                // Middle-left Lock Toggle
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 10.dp)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = if (isLocked) 0.72f else 0.45f))
                        .border(
                            0.8.dp,
                            if (isLocked) AmberGold else Color.White.copy(alpha = 0.22f),
                            CircleShape,
                        )
                        .clickable {
                            isLocked = !isLocked
                            onMessage(if (isLocked) "Controls locked" else "Controls unlocked")
                        }
                        .testTag("inline_player_lock_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = "Lock controls",
                        tint = if (isLocked) AmberGold else TextPrimary,
                        modifier = Modifier.size(17.dp),
                    )
                }

                // Center Play / Pause / Loading / Retry Trigger
                if (!isLocked) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.5f))
                                .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                .clickable {
                                    when {
                                        activeDirectStream != null -> startOrToggleNativeStream(activeDirectStream)
                                        !isLoadingStream -> onRetry()
                                    }
                                }
                                .testTag("inline_player_center_play"),
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                isLoadingStream || isBuffering -> CircularProgressIndicator(
                                    color = AmberGold,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(28.dp),
                                )
                                streamUnavailable && activeDirectStream == null -> Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = "Retry",
                                    tint = AmberGold,
                                    modifier = Modifier.size(30.dp),
                                )
                                isActuallyPlaying -> Icon(
                                    Icons.Rounded.Pause,
                                    contentDescription = "Pause",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(36.dp),
                                )
                                else -> Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = "Play",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(40.dp),
                                )
                            }
                        }

                        if (isLoadingStream && activeDirectStream == null) {
                            Text(
                                text = "Starting direct stream…",
                                color = TextPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.Black.copy(alpha = 0.58f))
                                    .padding(horizontal = 10.dp, vertical = 3.dp),
                            )
                        } else if (streamUnavailable && activeDirectStream == null) {
                            Text(
                                text = "Tap to retry",
                                color = AmberGold,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .padding(horizontal = 10.dp, vertical = 3.dp),
                            )
                        }
                    }
                }

                // Bottom Bar: Timestamps + Seekbar + Clean Minimal Controls (NO Server picker!)
                if (!isLocked) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = formatPlayerTime(
                                    if (isSeeking && durationMs > 0L) (seekFraction * durationMs).toLong() else positionMs,
                                ),
                                color = TextPrimary,
                                fontSize = 11.sp,
                            )
                            Text(
                                text = when {
                                    durationMs > 0L -> formatPlayerTime(durationMs)
                                    durationLabel.isNotBlank() -> durationLabel
                                    else -> "HD"
                                },
                                color = TextSecondary,
                                fontSize = 11.sp,
                            )
                        }

                        val progressValue = when {
                            isSeeking -> seekFraction
                            durationMs > 0L -> (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                            else -> 0f
                        }
                        Slider(
                            value = progressValue,
                            onValueChange = { frac ->
                                if (durationMs > 0L) {
                                    isSeeking = true
                                    seekFraction = frac
                                }
                            },
                            onValueChangeFinished = {
                                if (durationMs > 0L) {
                                    exoPlayer?.seekTo((seekFraction * durationMs).toLong())
                                }
                                isSeeking = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = AmberGold,
                                activeTrackColor = AmberGold,
                                inactiveTrackColor = Color.White.copy(alpha = 0.28f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(20.dp),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = if (isActuallyPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play or pause",
                                tint = TextPrimary,
                                modifier = Modifier
                                    .size(22.dp)
                                    .clickable {
                                        when {
                                            activeDirectStream != null -> startOrToggleNativeStream(activeDirectStream)
                                            !isLoadingStream -> onRetry()
                                        }
                                    },
                            )
                            Icon(
                                imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = "Mute toggle",
                                tint = TextPrimary,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable {
                                        isMuted = !isMuted
                                        exoPlayer?.volume = if (isMuted) 0f else 1f
                                    },
                            )

                            Spacer(Modifier.weight(1f))

                            Icon(
                                imageVector = Icons.Rounded.ClosedCaption,
                                contentDescription = "Subtitles",
                                tint = if (captionsEnabled) AmberGold else TextSecondary,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable {
                                        captionsEnabled = !captionsEnabled
                                        exoPlayer?.let { p ->
                                            p.trackSelectionParameters = p.trackSelectionParameters
                                                .buildUpon()
                                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !captionsEnabled)
                                                .build()
                                        }
                                        onMessage(if (captionsEnabled) "Subtitles ON" else "Subtitles OFF")
                                    },
                            )

                            Icon(
                                imageVector = Icons.Rounded.Fullscreen,
                                contentDescription = "Fullscreen",
                                tint = TextPrimary,
                                modifier = Modifier
                                    .size(22.dp)
                                    .clickable {
                                        if (activeDirectStream != null) {
                                            val pos = exoPlayer?.currentPosition ?: 0L
                                            releaseInlinePlayer()
                                            onOpenFullscreen(activeDirectStream, pos)
                                        } else if (!isLoadingStream) {
                                            onRetry()
                                        }
                                    }
                                    .testTag("inline_player_fullscreen_button"),
                            )
                        }
                    }
                }
            }
        }
    }
}
