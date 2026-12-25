package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.net.Uri
import android.util.TypedValue
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.ResolvedStream
import com.example.data.SourceSyncEngine
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinemaCoral
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurfaceContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.util.Locale

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    streamUrl: String,
    title: String,
    pageUrl: String,
    posterUrl: String,
    sourceName: String,
    referer: String,
    userAgent: String,
    servers: List<ResolvedStream> = emptyList(),
    initialServerIndex: Int = 0,
    onClose: () -> Unit,
    onFallbackToBrowser: () -> Unit,
    loadInitialPositionMs: suspend (String) -> Long,
    onSaveProgress: (positionMs: Long, durationMs: Long) -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var bufferedMs by remember { mutableLongStateOf(0L) }
    var isSeeking by remember { mutableStateOf(false) }

    var controlsVisible by remember { mutableStateOf(true) }
    var controlsLocked by remember { mutableStateOf(false) }
    var isLandscape by remember { mutableStateOf(true) }
    var frameRatio by remember { mutableStateOf(FrameRatioMode.FIT) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var isHoldBoosting2x by remember { mutableStateOf(false) }
    var selectedMaxHeight by remember { mutableIntStateOf(0) }
    var subtitleSize by remember { mutableStateOf(SubtitleSizeOption.NORMAL) }
    var externalSubtitleName by remember { mutableStateOf<String?>(null) }
    var sleepTimerMinutes by remember { mutableIntStateOf(0) }
    var sleepRemainingSec by remember { mutableIntStateOf(0) }

    var showSpeedDialog by remember { mutableStateOf(false) }
    var showTracksDialog by remember { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var showRatioDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showServerDialog by remember { mutableStateOf(false) }
    var currentTracks by remember { mutableStateOf<Tracks?>(null) }

    var activeServerIndex by remember(streamUrl, initialServerIndex) {
        mutableIntStateOf(initialServerIndex.coerceIn(0, (servers.size - 1).coerceAtLeast(0)))
    }
    var triedServerIndices by remember(streamUrl) { mutableStateOf(setOf(activeServerIndex)) }
    var autoFailoverHint by remember { mutableStateOf<String?>(null) }
    val activeStreamUrl = servers.getOrNull(activeServerIndex)?.url ?: streamUrl
    val activeReferer = servers.getOrNull(activeServerIndex)?.referer?.ifBlank { referer } ?: referer
    val activeServerLabel = servers.getOrNull(activeServerIndex)?.serverName

    var doubleTapHint by remember { mutableStateOf<String?>(null) }
    var doubleTapAccumulator by remember { mutableIntStateOf(0) }
    var doubleTapSideLeft by remember { mutableStateOf<Boolean?>(null) }
    var gestureHudLabel by remember { mutableStateOf<String?>(null) }
    var gestureHudFraction by remember { mutableFloatStateOf(0f) }
    var isBrightnessHud by remember { mutableStateOf(false) }
    var horizontalSeekPreview by remember { mutableStateOf<String?>(null) }

    val activeCookies = servers.getOrNull(activeServerIndex)?.cookies.orEmpty()
    // Build ExoPlayer supporting BOTH network HLS/DASH/MP4 streams AND local content:// phone videos
    val exoPlayer = remember(activeStreamUrl, activeReferer, activeCookies, userAgent) {
        val headers = mutableMapOf<String, String>()
        if (activeReferer.isNotBlank()) {
            headers["Referer"] = if (activeReferer.endsWith("/")) activeReferer else "$activeReferer/"
            headers["Origin"] = activeReferer.trimEnd('/')
        }
        val resolvedCookies = activeCookies.ifBlank {
            try {
                val cm = android.webkit.CookieManager.getInstance()
                listOf(
                    cm.getCookie(activeStreamUrl).orEmpty(),
                    if (activeReferer.isNotBlank()) cm.getCookie(activeReferer).orEmpty() else "",
                ).filter { it.isNotBlank() }.distinct().joinToString("; ")
            } catch (_: Throwable) {
                ""
            }
        }
        if (resolvedCookies.isNotBlank()) {
            headers["Cookie"] = resolvedCookies
        }
        headers["Accept"] = "*/*"
        val httpFactory = OkHttpDataSource.Factory(SourceSyncEngine.playerHttpClient)
            .setUserAgent(userAgent.ifBlank { SourceSyncEngine.MOBILE_USER_AGENT })
            .setDefaultRequestProperties(headers)
        val combinedFactory = DefaultDataSource.Factory(context, httpFactory)

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(combinedFactory))
            .build().apply {
                setMediaItem(SourceSyncEngine.buildMediaItem(activeStreamUrl))
                prepare()
                playWhenReady = true
            }
    }

    // Zero-permission Android document picker for external .srt / .vtt subtitles
    val subtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "Subtitle"
            val mime = if (fileName.endsWith(".vtt", ignoreCase = true)) {
                MimeTypes.TEXT_VTT
            } else {
                MimeTypes.APPLICATION_SUBRIP
            }
            val subConfig = MediaItem.SubtitleConfiguration.Builder(uri)
                .setMimeType(mime)
                .setLanguage("en")
                .setLabel(fileName)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            val curPos = exoPlayer.currentPosition
            val item = MediaItem.Builder()
                .setUri(activeStreamUrl)
                .setSubtitleConfigurations(listOf(subConfig))
                .build()
            exoPlayer.setMediaItem(item, curPos)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
            externalSubtitleName = fileName.take(22)
        }
    }

    // Resume from last saved position
    LaunchedEffect(activeStreamUrl) {
        val savedPos = loadInitialPositionMs(streamUrl)
        if (savedPos > 3000L && positionMs < 3000L) {
            exoPlayer.seekTo(savedPos)
        } else if (positionMs > 3000L) {
            exoPlayer.seekTo(positionMs)
        }
    }

    // Fullscreen immersive orientation
    LaunchedEffect(isLandscape) {
        activity?.let { act ->
            act.requestedOrientation = if (isLandscape) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

    DisposableEffect(exoPlayer, lifecycleOwner) {
        val lifecycleObserver = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    playbackError = null
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                currentTracks = tracks
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                // Automatic Server Failover: jump to next healthy/untried direct server seamlessly!
                val nextIdx = servers.indices.firstOrNull { it !in triedServerIndices }
                if (nextIdx != null) {
                    val nextSrv = servers[nextIdx]
                    triedServerIndices = triedServerIndices + nextIdx
                    autoFailoverHint = "Auto Server • Switching to ${nextSrv.serverName}…"
                    isBuffering = true
                    playbackError = null
                    activeServerIndex = nextIdx
                } else {
                    playbackError = error.localizedMessage ?: "Stream playback failed"
                }
            }
        }
        exoPlayer.addListener(listener)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            onSaveProgress(exoPlayer.currentPosition.coerceAtLeast(0L), exoPlayer.duration.coerceAtLeast(0L))
            exoPlayer.removeListener(listener)
            exoPlayer.release()
            activity?.let { act ->
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                WindowCompat.getInsetsController(act.window, act.window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
                val lp = act.window.attributes
                lp.screenBrightness = -1f
                act.window.attributes = lp
            }
        }
    }

    // Periodic progress, auto-save, and sleep timer countdown
    LaunchedEffect(exoPlayer, isSeeking) {
        var tick = 0
        while (true) {
            if (!isSeeking) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                durationMs = exoPlayer.duration.coerceAtLeast(0L)
                bufferedMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
            }
            tick++
            if (tick % 10 == 0 && exoPlayer.currentPosition > 1000L) {
                onSaveProgress(exoPlayer.currentPosition.coerceAtLeast(0L), exoPlayer.duration.coerceAtLeast(0L))
            }
            if (tick % 2 == 0 && sleepRemainingSec > 0) {
                sleepRemainingSec--
                if (sleepRemainingSec == 0) {
                    sleepTimerMinutes = 0
                    exoPlayer.pause()
                    controlsVisible = true
                }
            }
            delay(500L)
        }
    }

    // Auto-hide controls while playing
    val anyDialogOpen = showSpeedDialog || showTracksDialog || showQualityDialog || showRatioDialog || showSleepDialog || showServerDialog
    LaunchedEffect(controlsVisible, isPlaying, controlsLocked, anyDialogOpen) {
        if (controlsVisible && isPlaying && !controlsLocked && !anyDialogOpen) {
            delay(3600L)
            controlsVisible = false
        }
    }

    // Reset transient hints
    LaunchedEffect(autoFailoverHint) {
        if (autoFailoverHint != null) {
            delay(2200L)
            autoFailoverHint = null
        }
    }
    LaunchedEffect(doubleTapHint) {
        if (doubleTapHint != null) {
            delay(800L)
            doubleTapHint = null
            doubleTapAccumulator = 0
            doubleTapSideLeft = null
        }
    }
    LaunchedEffect(gestureHudLabel) {
        if (gestureHudLabel != null) {
            delay(900L)
            gestureHudLabel = null
        }
    }

    BackHandler {
        if (controlsLocked) {
            controlsVisible = true
        } else {
            onClose()
        }
    }

    val resizeMode = when (frameRatio) {
        FrameRatioMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        FrameRatioMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    }

    val videoContainerModifier = when (frameRatio) {
        FrameRatioMode.RATIO_16_9 -> Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
        FrameRatioMode.RATIO_4_3 -> Modifier
            .fillMaxWidth()
            .aspectRatio(4f / 3f)
        else -> Modifier.fillMaxSize()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("video_player_screen"),
    ) {
        // Video surface with custom frame ratio & styled subtitle rendering
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            AndroidView(
                modifier = videoContainerModifier,
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        this.resizeMode = resizeMode
                        subtitleView?.apply {
                            setStyle(
                                CaptionStyleCompat(
                                    AndroidColor.WHITE,
                                    AndroidColor.argb(135, 0, 0, 0),
                                    AndroidColor.TRANSPARENT,
                                    CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                                    AndroidColor.BLACK,
                                    null,
                                ),
                            )
                            setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, subtitleSize.scaleSp)
                        }
                        player = exoPlayer
                    }
                },
                update = { view ->
                    view.resizeMode = resizeMode
                    view.subtitleView?.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, subtitleSize.scaleSp)
                },
            )
        }

        // Unified gesture layer:
        // - Single tap: toggle controls
        // - Double tap left/right: -10s / +10s (accumulates!)
        // - Press & Hold either side: instant 2x speed boost (releases back to normal speed!)
        // - Vertical drag left: Brightness HUD | Vertical drag right: Volume HUD
        // - Horizontal drag: Scrub/Seek preview
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(controlsLocked, playbackSpeed) {
                    detectTapGestures(
                        onTap = { controlsVisible = !controlsVisible },
                        onDoubleTap = { offset ->
                            if (controlsLocked) return@detectTapGestures
                            val isLeft = offset.x < size.width / 2f
                            val delta = if (isLeft) -10_000L else 10_000L
                            val target = (exoPlayer.currentPosition + delta)
                                .coerceIn(0L, exoPlayer.duration.coerceAtLeast(0L))
                            exoPlayer.seekTo(target)
                            positionMs = target
                            doubleTapAccumulator = if (doubleTapSideLeft == isLeft) doubleTapAccumulator + 10 else 10
                            doubleTapSideLeft = isLeft
                            doubleTapHint = if (isLeft) "−${doubleTapAccumulator}s" else "+${doubleTapAccumulator}s"
                        },
                        onLongPress = {
                            if (controlsLocked) return@detectTapGestures
                            isHoldBoosting2x = true
                            exoPlayer.playbackParameters = PlaybackParameters(2.0f)
                        },
                    )
                }
                .pointerInput(playbackSpeed) {
                    // Detect finger lift to smoothly end the 2x speed boost
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                        } while (event.changes.any { it.pressed })
                        if (isHoldBoosting2x) {
                            isHoldBoosting2x = false
                            exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
                        }
                    }
                }
                .pointerInput(controlsLocked) {
                    detectVerticalDragGestures { change, dragAmount ->
                        if (controlsLocked) return@detectVerticalDragGestures
                        change.consume()
                        val isLeft = change.position.x < size.width / 2f
                        val deltaFraction = -dragAmount / (size.height * 0.7f)
                        if (isLeft && activity != null) {
                            isBrightnessHud = true
                            val lp = activity.window.attributes
                            val current = if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness
                            val updated = (current + deltaFraction).coerceIn(0.05f, 1f)
                            lp.screenBrightness = updated
                            activity.window.attributes = lp
                            gestureHudFraction = updated
                            gestureHudLabel = "${(updated * 100).toInt()}%"
                        } else {
                            isBrightnessHud = false
                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                            val targetFraction = ((curVol / maxVol) + deltaFraction).coerceIn(0f, 1f)
                            audioManager.setStreamVolume(
                                AudioManager.STREAM_MUSIC,
                                (targetFraction * maxVol).toInt(),
                                0,
                            )
                            gestureHudFraction = targetFraction
                            gestureHudLabel = "${(targetFraction * 100).toInt()}%"
                        }
                    }
                }
                .pointerInput(controlsLocked, durationMs) {
                    var dragStartPos = 0L
                    var dragOffsetMs = 0L
                    detectHorizontalDragGestures(
                        onDragStart = {
                            if (!controlsLocked && durationMs > 0L) {
                                dragStartPos = exoPlayer.currentPosition
                                dragOffsetMs = 0L
                                isSeeking = true
                            }
                        },
                        onDragEnd = {
                            if (!controlsLocked && durationMs > 0L) {
                                val target = (dragStartPos + dragOffsetMs).coerceIn(0L, durationMs)
                                exoPlayer.seekTo(target)
                                positionMs = target
                            }
                            isSeeking = false
                            horizontalSeekPreview = null
                        },
                        onDragCancel = {
                            isSeeking = false
                            horizontalSeekPreview = null
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            if (controlsLocked || durationMs <= 0L) return@detectHorizontalDragGestures
                            change.consume()
                            val deltaMs = (dragAmount / size.width.toFloat()) * 90_000L
                            dragOffsetMs += deltaMs.toLong()
                            val preview = (dragStartPos + dragOffsetMs).coerceIn(0L, durationMs)
                            positionMs = preview
                            val sign = if (dragOffsetMs >= 0L) "+" else "−"
                            horizontalSeekPreview = "$sign${formatTime(kotlin.math.abs(dragOffsetMs))}  •  ${formatTime(preview)}"
                        },
                    )
                },
        )

        // Buffering spinner
        if (isBuffering && playbackError == null) {
            CircularProgressIndicator(
                color = CinemaCoral,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(48.dp),
            )
        }

        // Auto Server Failover Toast Pill
        AnimatedVisibility(
            visible = autoFailoverHint != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 60.dp),
        ) {
            Surface(
                color = ObsidianBg.copy(alpha = 0.88f),
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Dns, contentDescription = null, tint = EmeraldLive, modifier = Modifier.size(16.dp))
                    Text(autoFailoverHint.orEmpty(), style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                }
            }
        }

        // 2x Hold Fast-Forward Pill (Top Center)
        AnimatedVisibility(
            visible = isHoldBoosting2x,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 18.dp),
        ) {
            Surface(
                color = CinemaCoral.copy(alpha = 0.92f),
                shape = RoundedCornerShape(20.dp),
                shadowElevation = 6.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("2x", style = MaterialTheme.typography.titleSmall, color = TextPrimary, fontWeight = FontWeight.ExtraBold)
                    Icon(Icons.Rounded.FastForward, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Horizontal Seek Preview Pill
        AnimatedVisibility(
            visible = horizontalSeekPreview != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Surface(
                color = ObsidianBg.copy(alpha = 0.84f),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    text = horizontalSeekPreview.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    color = AmberGold,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                )
            }
        }

        // Double tap seek feedback (aligned to tapped side!)
        AnimatedVisibility(
            visible = doubleTapHint != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(
                    when (doubleTapSideLeft) {
                        true -> Alignment.CenterStart
                        false -> Alignment.CenterEnd
                        null -> Alignment.Center
                    },
                )
                .padding(horizontal = 42.dp),
        ) {
            Surface(
                color = ObsidianBg.copy(alpha = 0.8f),
                shape = CircleShape,
            ) {
                Text(
                    text = doubleTapHint.orEmpty(),
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp),
                )
            }
        }

        // Brightness / Volume vertical HUD
        AnimatedVisibility(
            visible = gestureHudLabel != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(if (isBrightnessHud) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = 26.dp),
        ) {
            Surface(
                color = ObsidianBg.copy(alpha = 0.84f),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (isBrightnessHud) Icons.Rounded.BrightnessHigh else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = null,
                        tint = if (isBrightnessHud) AmberGold else EmeraldLive,
                        modifier = Modifier.size(22.dp),
                    )
                    LinearProgressIndicator(
                        progress = { gestureHudFraction },
                        modifier = Modifier
                            .width(84.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = if (isBrightnessHud) AmberGold else EmeraldLive,
                        trackColor = Color.White.copy(alpha = 0.25f),
                    )
                    Text(gestureHudLabel.orEmpty(), style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                }
            }
        }

        // Controls Overlay
        AnimatedVisibility(
            visible = controlsVisible && playbackError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (controlsLocked) {
                Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                    Surface(
                        color = ObsidianBg.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(20.dp)
                            .clickable { controlsLocked = false }
                            .testTag("player_unlock_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = stringResource(R.string.cd_unlock), tint = AmberGold)
                            Text("Locked • Tap to unlock", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.74f),
                                    Color.Transparent,
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.88f),
                                ),
                            ),
                        ),
                ) {
                    // Top bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .align(Alignment.TopCenter),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("player_back_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = TextPrimary)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = buildString {
                                    val label = when {
                                        activeStreamUrl.startsWith("content://") -> "Phone Video"
                                        !activeServerLabel.isNullOrBlank() -> "Auto • $activeServerLabel"
                                        else -> "HD Stream"
                                    }
                                    append(label)
                                    append("  •  ")
                                    append(if (selectedMaxHeight == 0) "Auto" else "${selectedMaxHeight}p")
                                    if (sleepRemainingSec > 0) append("  •  Sleep ${sleepRemainingSec / 60}m")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                            )
                        }
                        IconButton(
                            onClick = { showSleepDialog = true },
                            modifier = Modifier.testTag("player_sleep_button"),
                        ) {
                            Icon(
                                Icons.Rounded.Bedtime,
                                contentDescription = "Sleep timer",
                                tint = if (sleepRemainingSec > 0) AmberGold else TextPrimary,
                            )
                        }
                        IconButton(
                            onClick = { controlsLocked = true },
                            modifier = Modifier.testTag("player_lock_button"),
                        ) {
                            Icon(Icons.Rounded.LockOpen, contentDescription = stringResource(R.string.cd_lock), tint = TextPrimary)
                        }
                        IconButton(
                            onClick = { isLandscape = !isLandscape },
                            modifier = Modifier.testTag("player_rotate_button"),
                        ) {
                            Icon(Icons.Rounded.ScreenRotation, contentDescription = stringResource(R.string.cd_rotate), tint = TextPrimary)
                        }
                    }

                    // Center transport controls
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = {
                                val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                                exoPlayer.seekTo(target)
                                positionMs = target
                            },
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f)),
                        ) {
                            Icon(Icons.Rounded.Replay10, contentDescription = stringResource(R.string.cd_rewind), tint = TextPrimary, modifier = Modifier.size(30.dp))
                        }
                        IconButton(
                            onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                            modifier = Modifier
                                .size(70.dp)
                                .clip(CircleShape)
                                .background(CinemaCoral.copy(alpha = 0.94f))
                                .testTag("player_play_pause_button"),
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.cd_play_pause),
                                tint = TextPrimary,
                                modifier = Modifier.size(38.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                val target = (exoPlayer.currentPosition + 10_000L).coerceAtMost(exoPlayer.duration.coerceAtLeast(0L))
                                exoPlayer.seekTo(target)
                                positionMs = target
                            },
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f)),
                        ) {
                            Icon(Icons.Rounded.Forward10, contentDescription = stringResource(R.string.cd_forward), tint = TextPrimary, modifier = Modifier.size(30.dp))
                        }
                    }

                    // Bottom scrubber & rich control strip
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .align(Alignment.BottomCenter),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(formatTime(positionMs), style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                            Slider(
                                value = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                                onValueChange = { fraction ->
                                    isSeeking = true
                                    positionMs = (fraction * durationMs).toLong()
                                },
                                onValueChangeFinished = {
                                    exoPlayer.seekTo(positionMs)
                                    isSeeking = false
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = CinemaCoral,
                                    activeTrackColor = CinemaCoral,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.28f),
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            Text(formatTime(durationMs), style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PlayerChipAction(
                                icon = Icons.Rounded.HighQuality,
                                label = if (selectedMaxHeight == 0) "Auto" else "${selectedMaxHeight}p",
                                onClick = { showQualityDialog = true },
                                testTag = "player_quality_button",
                            )
                            PlayerChipAction(
                                icon = Icons.Rounded.Speed,
                                label = "${playbackSpeed}x",
                                onClick = { showSpeedDialog = true },
                                testTag = "player_speed_button",
                            )
                            PlayerChipAction(
                                icon = Icons.Rounded.AspectRatio,
                                label = frameRatio.label,
                                onClick = { showRatioDialog = true },
                                testTag = "player_resize_button",
                            )
                            PlayerChipAction(
                                icon = Icons.Rounded.ClosedCaption,
                                label = "Sub",
                                onClick = { showTracksDialog = true },
                                testTag = "player_tracks_button",
                            )
                            if (servers.size > 1) {
                                PlayerChipAction(
                                    icon = Icons.Rounded.Dns,
                                    label = "Server",
                                    onClick = { showServerDialog = true },
                                    testTag = "player_server_button",
                                )
                            }
                            if (pageUrl.isNotBlank() && pageUrl != activeStreamUrl) {
                                PlayerChipAction(
                                    icon = Icons.Rounded.OpenInBrowser,
                                    label = "Inline",
                                    onClick = onFallbackToBrowser,
                                    testTag = "player_web_fallback_button",
                                )
                            }
                        }
                    }
                }
            }
        }

        // Error card with Retry + Inline fallback
        if (playbackError != null) {
            Surface(
                color = ObsidianSurfaceContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 28.dp),
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = CinemaCoral, modifier = Modifier.size(40.dp))
                    Text(stringResource(R.string.player_error_title), style = MaterialTheme.typography.titleMedium, color = TextPrimary, textAlign = TextAlign.Center)
                    Text(stringResource(R.string.player_error_subtitle), style = MaterialTheme.typography.bodySmall, color = TextSecondary, textAlign = TextAlign.Center)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = {
                            playbackError = null
                            isBuffering = true
                            exoPlayer.prepare()
                            exoPlayer.play()
                        }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_retry))
                        }
                        if (pageUrl.isNotBlank() && !streamUrl.startsWith("content://")) {
                            Button(
                                onClick = onFallbackToBrowser,
                                colors = ButtonDefaults.buttonColors(containerColor = CinemaCoral),
                            ) {
                                Text("Inline Player")
                            }
                        }
                    }
                    TextButton(onClick = onClose) {
                        Text(stringResource(R.string.action_close), color = TextSecondary)
                    }
                }
            }
        }
    }

    if (showQualityDialog) {
        QualitySelectionDialog(
            tracks = currentTracks,
            selectedMaxHeight = selectedMaxHeight,
            onSelectQuality = { opt ->
                selectedMaxHeight = opt.maxHeight
                val builder = exoPlayer.trackSelectionParameters.buildUpon()
                if (opt.maxHeight == 0) {
                    builder.clearVideoSizeConstraints()
                } else {
                    builder.setMaxVideoSize(Int.MAX_VALUE, opt.maxHeight)
                }
                exoPlayer.trackSelectionParameters = builder.build()
            },
            onDismiss = { showQualityDialog = false },
        )
    }

    if (showRatioDialog) {
        FrameRatioDialog(
            current = frameRatio,
            onSelect = { frameRatio = it },
            onDismiss = { showRatioDialog = false },
        )
    }

    if (showSpeedDialog) {
        SpeedSelectionDialog(
            currentSpeed = playbackSpeed,
            onSelect = { speed ->
                playbackSpeed = speed
                exoPlayer.playbackParameters = PlaybackParameters(speed)
            },
            onDismiss = { showSpeedDialog = false },
        )
    }

    if (showSleepDialog) {
        SleepTimerDialog(
            remainingMinutes = sleepTimerMinutes,
            onSelectMinutes = { mins ->
                sleepTimerMinutes = mins
                sleepRemainingSec = mins * 60
            },
            onDismiss = { showSleepDialog = false },
        )
    }

    if (showTracksDialog) {
        TracksSelectionDialog(
            tracks = currentTracks,
            exoPlayer = exoPlayer,
            subtitleSize = subtitleSize,
            externalSubtitleName = externalSubtitleName,
            onSelectSubtitleSize = { subtitleSize = it },
            onPickExternalSubtitle = { subtitlePicker.launch(arrayOf("*/*")) },
            onDismiss = { showTracksDialog = false },
        )
    }

    if (showServerDialog && servers.isNotEmpty()) {
        ServerSelectionDialog(
            servers = servers,
            activeServerIndex = activeServerIndex,
            onSelectServer = { idx ->
                triedServerIndices = setOf(idx)
                playbackError = null
                isBuffering = true
                activeServerIndex = idx
            },
            onDismiss = { showServerDialog = false },
        )
    }
}

@Composable
private fun PlayerChipAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = TextPrimary, maxLines = 1)
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}
