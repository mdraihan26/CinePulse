package com.example.ui.screens

import androidx.annotation.OptIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.R
import com.example.data.ResolvedStream
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinemaCoral
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.ObsidianSurfaceContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

val SPEED_OPTIONS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f)
val SLEEP_TIMER_MINUTES = listOf(0, 15, 30, 45, 60)

enum class FrameRatioMode(val label: String) {
    FIT("Fit"),
    ZOOM("Zoom"),
    FILL("Fill"),
    RATIO_16_9("16:9"),
    RATIO_4_3("4:3"),
}

enum class SubtitleSizeOption(val label: String, val scaleSp: Float) {
    SMALL("Small", 14f),
    NORMAL("Normal", 18f),
    LARGE("Large", 22f),
    XL("XL", 26f),
}

data class VideoQualityOption(
    val label: String,
    val maxHeight: Int, // 0 = Auto
)

@OptIn(UnstableApi::class)
@Composable
fun QualitySelectionDialog(
    tracks: Tracks?,
    selectedMaxHeight: Int,
    onSelectQuality: (VideoQualityOption) -> Unit,
    onDismiss: () -> Unit,
) {
    // Gather real heights advertised by the active HLS/DASH/video stream
    val detectedHeights = buildSet {
        tracks?.groups?.filter { it.type == C.TRACK_TYPE_VIDEO }?.forEach { group ->
            for (i in 0 until group.length) {
                val h = group.getTrackFormat(i).height
                if (h > 0) add(h)
            }
        }
    }.sortedDescending()

    val options = buildList {
        add(VideoQualityOption("Auto (Recommended)", 0))
        if (detectedHeights.isNotEmpty()) {
            detectedHeights.forEach { h ->
                val tag = when {
                    h >= 2160 -> "${h}p • 4K"
                    h >= 1080 -> "${h}p • Full HD"
                    h >= 720 -> "${h}p • HD"
                    else -> "${h}p"
                }
                add(VideoQualityOption(tag, h))
            }
        } else {
            add(VideoQualityOption("Up to 1080p • Full HD", 1080))
            add(VideoQualityOption("Up to 720p • HD", 720))
            add(VideoQualityOption("Up to 480p • SD", 480))
            add(VideoQualityOption("Up to 360p • Data Saver", 360))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurfaceContainer,
        title = { Text("Video Resolution", color = TextPrimary) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { opt ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectQuality(opt)
                                onDismiss()
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selectedMaxHeight == opt.maxHeight, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(opt.label, color = TextPrimary)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close), color = TextSecondary)
            }
        },
    )
}

@Composable
fun FrameRatioDialog(
    current: FrameRatioMode,
    onSelect: (FrameRatioMode) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurfaceContainer,
        title = { Text("Frame Ratio", color = TextPrimary) },
        text = {
            Column {
                FrameRatioMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelect(mode)
                                onDismiss()
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = current == mode, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(mode.label, color = TextPrimary)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close), color = TextSecondary)
            }
        },
    )
}

@Composable
fun SpeedSelectionDialog(
    currentSpeed: Float,
    onSelect: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurfaceContainer,
        title = { Text("Playback Speed", color = TextPrimary) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = "Tip: Hold left or right side anytime for instant 2x boost.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AmberGold,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                SPEED_OPTIONS.forEach { speed ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelect(speed)
                                onDismiss()
                            }
                            .padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = currentSpeed == speed, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text("${speed}x", color = TextPrimary)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close), color = TextSecondary)
            }
        },
    )
}

@Composable
fun SleepTimerDialog(
    remainingMinutes: Int,
    onSelectMinutes: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurfaceContainer,
        title = { Text("Sleep Timer", color = TextPrimary) },
        text = {
            Column {
                SLEEP_TIMER_MINUTES.forEach { mins ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectMinutes(mins)
                                onDismiss()
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = remainingMinutes == mins, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (mins == 0) "Off" else "$mins minutes",
                            color = TextPrimary,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close), color = TextSecondary)
            }
        },
    )
}

@OptIn(UnstableApi::class)
@Composable
fun TracksSelectionDialog(
    tracks: Tracks?,
    exoPlayer: ExoPlayer,
    subtitleSize: SubtitleSizeOption,
    externalSubtitleName: String?,
    onSelectSubtitleSize: (SubtitleSizeOption) -> Unit,
    onPickExternalSubtitle: () -> Unit,
    onDismiss: () -> Unit,
) {
    val audioGroups = tracks?.groups?.filter { it.type == C.TRACK_TYPE_AUDIO }.orEmpty()
    val textGroups = tracks?.groups?.filter { it.type == C.TRACK_TYPE_TEXT }.orEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurfaceContainer,
        title = { Text("Audio & Subtitles", color = TextPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Audio Tracks", style = MaterialTheme.typography.titleSmall, color = AmberGold)
                if (audioGroups.isEmpty()) {
                    Text("Default stream audio", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                } else {
                    audioGroups.forEachIndexed { idx, group ->
                        val format = group.getTrackFormat(0)
                        val label = format.label ?: format.language ?: "Audio ${idx + 1}"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                        .buildUpon()
                                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
                                        .build()
                                    onDismiss()
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = group.isSelected, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(label, color = TextPrimary)
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text("Subtitles", style = MaterialTheme.typography.titleSmall, color = AmberGold)

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onPickExternalSubtitle()
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Subtitles, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = externalSubtitleName?.let { "Loaded: $it" } ?: "Load .SRT / .VTT Subtitle File",
                        maxLines = 1,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                .buildUpon()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                .build()
                            onDismiss()
                        }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = textGroups.none { it.isSelected }, onClick = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Off", color = TextPrimary)
                }
                textGroups.forEachIndexed { idx, group ->
                    val format = group.getTrackFormat(0)
                    val label = format.label ?: format.language ?: "Subtitle ${idx + 1}"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                    .buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
                                    .build()
                                onDismiss()
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = group.isSelected, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(label, color = TextPrimary)
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text("Subtitle Size", style = MaterialTheme.typography.titleSmall, color = AmberGold)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SubtitleSizeOption.entries.forEach { sizeOpt ->
                        FilterChip(
                            selected = subtitleSize == sizeOpt,
                            onClick = { onSelectSubtitleSize(sizeOpt) },
                            label = { Text(sizeOpt.label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CinemaCoral,
                                selectedLabelColor = TextPrimary,
                            ),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close), color = TextSecondary)
            }
        },
    )
}

@Composable
fun ServerSelectionDialog(
    servers: List<ResolvedStream>,
    activeServerIndex: Int,
    onSelectServer: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurfaceContainer,
        title = { Text("Select Server (Auto Failover)", color = TextPrimary) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = "Auto mode automatically switches to the next healthy server if playback drops.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmeraldLive,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                servers.forEachIndexed { idx, srv ->
                    val speed = when {
                        !srv.isHealthy -> "Fallback"
                        srv.latencyMs in 1..4000 -> "${srv.latencyMs}ms"
                        else -> "Live"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectServer(idx)
                                onDismiss()
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = activeServerIndex == idx, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (idx == 0) "${srv.serverName} • Auto Best" else srv.serverName,
                                color = TextPrimary,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "${srv.formatBadge} • $speed",
                                color = if (srv.isHealthy) EmeraldLive else TextSecondary,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close), color = TextSecondary)
            }
        },
    )
}
