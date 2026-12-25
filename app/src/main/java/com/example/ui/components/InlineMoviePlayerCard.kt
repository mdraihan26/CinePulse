package com.example.ui.components

import android.app.Activity
import android.content.Intent
import android.view.View
import android.webkit.WebChromeClient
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
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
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
import com.example.ui.theme.CinemaCoral
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.ObsidianBg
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
 * MovieBox / HDPlay4u style 16:9 inline player card.
 * Plays resolved direct streams right inside the card via Media3 ExoPlayer (with seekbar,
 * play/pause, mute, lock, audio language chip, CC toggle, quality/server switch, and fullscreen handoff),
 * or loads a verified clean video embed frame when only an embed server is available.
 */
@OptIn(UnstableApi::class)
@ExperimentalMaterial3Api
@Composable
fun InlineMoviePlayerCard(
    title: String,
    yearTag: String,
    audioOptions: List<String>,
    selectedAudio: String,
    qualityBadge: String,
    durationLabel: String,
    posterUrl: String,
    activePageUrl: String,
    categoryTag: String,
    isResolving: Boolean,
    activeDirectStream: ResolvedStream?,
    directStreamCount: Int,
    autoPlaySignal: Int = 0,
    embedUrl: String?,
    showInlineWebEmbed: Boolean,
    adShieldEnabled: Boolean,
    activity: Activity?,
    onBack: () -> Unit,
    onRequestPlay: () -> Unit,
    onCycleAudio: () -> Unit,
    onCycleServer: () -> Unit,
    onOpenFullscreen: (ResolvedStream, Long) -> Unit,
    onBlockedRedirect: () -> Unit,
    onStreamCaptured: (ResolvedStream) -> Unit,
    onRendererCrashed: () -> Unit,
    onShowCustomView: (View, WebChromeClient.CustomViewCallback?) -> Unit,
    onHideCustomView: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var isNativePlayingActive by remember(activeDirectStream?.url) { mutableStateOf(false) }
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

    // Lazily create ExoPlayer ONLY when user starts native inline playback
    var exoPlayer by remember { mutableStateOf<ExoPlayer?>(null) }

    fun releaseInlinePlayer() {
        try {
            exoPlayer?.release()
        } catch (_: Throwable) {
            // Safe teardown
        }
        exoPlayer = null
        isNativePlayingActive = false
        isActuallyPlaying = false
        isBuffering = false
    }

    fun startOrToggleNativeStream(stream: ResolvedStream) {
        if (exoPlayer != null && isNativePlayingActive) {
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
            val okHttpFactory = OkHttpDataSource.Factory(SourceSyncEngine.sharedHttpClient)
                .setUserAgent(SourceSyncEngine.MOBILE_USER_AGENT)
                .apply {
                    if (stream.referer.isNotBlank()) {
                        setDefaultRequestProperties(mapOf("Referer" to stream.referer))
                    }
                }
            val dataSourceFactory = DefaultDataSource.Factory(context, okHttpFactory)
            val player = ExoPlayer.Builder(context)
                .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                .build()
            player.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isActuallyPlaying = playing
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
                    if (directStreamCount > 1) {
                        onMessage("Switching to next live server…")
                        onCycleServer()
                    } else {
                        onMessage("Stream error — try another server or Fullscreen")
                    }
                }
            })
            player.setMediaItem(MediaItem.fromUri(stream.url))
            player.prepare()
            player.playWhenReady = true
            player.volume = if (isMuted) 0f else 1f
            exoPlayer = player
            isNativePlayingActive = true
            isBuffering = true
        } catch (_: Throwable) {
            onMessage("Could not start stream inline — try Fullscreen")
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

    // Stop inline playback automatically if user switches to a different stream URL,
    // or start playing immediately when autoPlaySignal fires with a resolved/captured stream.
    LaunchedEffect(activeDirectStream?.url, showInlineWebEmbed, autoPlaySignal) {
        if (showInlineWebEmbed) {
            releaseInlinePlayer()
        } else if (activeDirectStream != null && autoPlaySignal > 0 && !isNativePlayingActive) {
            startOrToggleNativeStream(activeDirectStream)
        } else if (exoPlayer != null && activeDirectStream != null && isNativePlayingActive) {
            // Seamlessly switch server right inside the 16:9 box
            startOrToggleNativeStream(activeDirectStream)
        }
    }

    val safeEmbed = embedUrl?.takeIf {
        UrlSecurity.isSafeHttpUrl(it) && !UrlSecurity.isTrailerOrSocialEmbedUrl(it)
    }
    val subtitleMeta = buildString {
        if (yearTag.isNotBlank()) append(yearTag)
        if (audioOptions.isNotEmpty()) {
            if (isNotEmpty()) append("  •  ")
            append(audioOptions.joinToString(", "))
        }
    }
    val audioShort = selectedAudio.ifBlank { audioOptions.firstOrNull() ?: "HIN" }
        .take(3).uppercase(Locale.ROOT)
    val qualityLabel = when {
        activeDirectStream != null -> "Auto • ${activeDirectStream.formatBadge}"
        qualityBadge.isNotBlank() -> "Auto • $qualityBadge"
        else -> "Auto • HD"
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
        when {
            showInlineWebEmbed && safeEmbed != null -> {
                InlineLockedWebPlayer(
                    embedUrl = safeEmbed,
                    activePageUrl = activePageUrl,
                    adShieldEnabled = adShieldEnabled,
                    activity = activity,
                    modifier = Modifier.fillMaxSize(),
                    onBlockedRedirect = onBlockedRedirect,
                    onStreamCaptured = onStreamCaptured,
                    onRendererCrashed = onRendererCrashed,
                    onShowCustomView = onShowCustomView,
                    onHideCustomView = onHideCustomView,
                )
            }

            isNativePlayingActive && exoPlayer != null -> {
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
            }

            else -> {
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
                            if (activeDirectStream != null) {
                                startOrToggleNativeStream(activeDirectStream)
                            } else {
                                onRequestPlay()
                            }
                        },
                )
            }
        }

        // Overlay HUD (hidden when inline web embed is active so user can tap embed controls freely)
        if (!showInlineWebEmbed || safeEmbed == null) {
            AnimatedVisibility(
                visible = showControls || !isActuallyPlaying,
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
                                    Color.Black.copy(alpha = 0.14f),
                                    Color.Black.copy(alpha = 0.2f),
                                    Color.Black.copy(alpha = 0.86f),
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
                                .background(Color.Black.copy(alpha = 0.45f))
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
                                .background(Color.Black.copy(alpha = 0.45f))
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

                    // Middle-left Lock Toggle Button (exact G.O.A.T reference placement!)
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

                    // Center Play / Pause / Buffering Trigger
                    if (!isLocked) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(
                                    if (activeDirectStream != null || safeEmbed != null) {
                                        Color.Black.copy(alpha = 0.36f)
                                    } else {
                                        Color.Black.copy(alpha = 0.55f)
                                    },
                                )
                                .clickable {
                                    if (activeDirectStream != null) {
                                        startOrToggleNativeStream(activeDirectStream)
                                    } else {
                                        onRequestPlay()
                                    }
                                }
                                .testTag("inline_player_center_play"),
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                isResolving || isBuffering -> CircularProgressIndicator(
                                    color = AmberGold,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(30.dp),
                                )
                                isActuallyPlaying -> Icon(
                                    Icons.Rounded.Pause,
                                    contentDescription = "Pause",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(40.dp),
                                )
                                else -> Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = "Play",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(44.dp),
                                )
                            }
                        }
                    }

                    // Bottom Bar: Timestamps + Seekbar + Action Controls Row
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
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = if (isActuallyPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play or pause",
                                    tint = TextPrimary,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clickable {
                                            if (activeDirectStream != null) {
                                                startOrToggleNativeStream(activeDirectStream)
                                            } else {
                                                onRequestPlay()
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

                                // Audio language selector chip (e.g. HIN)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(onClick = onCycleAudio)
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                ) {
                                    Icon(Icons.Rounded.Mic, contentDescription = null, tint = CinemaCoral, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = audioShort,
                                        color = TextPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }

                                // CC subtitle toggle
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

                                // Auto • FHD / Server switcher
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(onClick = onCycleServer)
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.KeyboardArrowUp,
                                        contentDescription = null,
                                        tint = if (activeDirectStream != null) EmeraldLive else TextSecondary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = qualityLabel,
                                        color = TextPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }

                                // Fullscreen handoff to full-featured landscape ExoPlayer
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
                                            } else {
                                                onRequestPlay()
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

        // Small floating close bar ONLY when clean inline web embed is open
        if (showInlineWebEmbed && safeEmbed != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary, modifier = Modifier.size(18.dp))
                }
                Text(
                    text = "Clean Player",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldLive,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(ObsidianBg.copy(alpha = 0.72f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}
