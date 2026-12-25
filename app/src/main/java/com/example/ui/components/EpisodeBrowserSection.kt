package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ResolvedEpisode
import com.example.ui.theme.CinemaCoral
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurfaceContainer
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private val EpisodeAccent = Color(0xFF8B7CFF)

private fun extractEpisodeNumber(ep: ResolvedEpisode, fallbackIndex: Int): Int {
    val fromLabel = Regex("""(?i)(?:ep|episode|e)\s*0*(\d{1,4})""").find(ep.label)
        ?.groupValues?.getOrNull(1)?.toIntOrNull()
    if (fromLabel != null && fromLabel in 1..1500) return fromLabel
    val pureNum = ep.label.trim().toIntOrNull()
    if (pureNum != null && pureNum in 1..1500) return pureNum
    val fromUrl = Regex("""/(\d{1,4})/?$""").find(ep.pageUrl)?.groupValues?.getOrNull(1)?.toIntOrNull()
    if (fromUrl != null && fromUrl in 1..1500) return fromUrl
    return fallbackIndex + 1
}

/**
 * Sleek Episode Control Bar displayed directly underneath the 16:9 inline player
 * for Anime and Web Series: shows EP X / TOTAL, title, optional SUB/DUB pill,
 * and crisp < Prev / Next > controls. Zero ads, zero site names, zero server pickers.
 */
@Composable
fun EpisodeControlBar(
    episodes: List<ResolvedEpisode>,
    activePageUrl: String,
    activeEpisodeTitle: String,
    audioOptions: List<String>,
    onSelectEpisode: (ResolvedEpisode, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (episodes.isEmpty()) return

    val activeIdx = remember(episodes, activePageUrl) {
        episodes.indexOfFirst { it.pageUrl == activePageUrl }.coerceAtLeast(0)
    }
    val total = episodes.size
    val currentEp = episodes.getOrNull(activeIdx)
    val currentNum = if (currentEp != null) extractEpisodeNumber(currentEp, activeIdx) else activeIdx + 1
    val canPrev = activeIdx > 0
    val canNext = activeIdx < total - 1
    val hasSub = audioOptions.any { it.contains("sub", true) || it.contains("japanese", true) }
    val hasDub = audioOptions.any { it.contains("dub", true) || it.contains("hindi", true) || it.contains("english", true) }

    Surface(
        color = ObsidianSurfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(16.dp))
            .testTag("episode_control_bar"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "EP $currentNum",
                    color = EpisodeAccent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    text = "/ $total",
                    color = TextSecondary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (!currentEp?.seasonLabel.isNullOrBlank()) {
                    Spacer(Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ObsidianSurfaceHigh)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = currentEp!!.seasonLabel,
                            color = TextSecondary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            Text(
                text = activeEpisodeTitle.ifBlank { currentEp?.label ?: "Episode $currentNum" },
                color = TextPrimary,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (hasSub || hasDub) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(ObsidianSurfaceHigh)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (hasSub) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(EpisodeAccent)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text("SUB", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                        if (hasDub) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (!hasSub) EpisodeAccent else Color.Transparent)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    "DUB",
                                    color = if (!hasSub) Color.White else TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }

                // < Prev Button
                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianSurfaceHigh.copy(alpha = if (canPrev) 1f else 0.45f))
                        .border(
                            1.dp,
                            if (canPrev) ObsidianOutline else ObsidianOutline.copy(alpha = 0.35f),
                            RoundedCornerShape(12.dp),
                        )
                        .clickable(enabled = canPrev) {
                            val target = activeIdx - 1
                            onSelectEpisode(episodes[target], extractEpisodeNumber(episodes[target], target))
                        }
                        .padding(horizontal = 12.dp)
                        .testTag("episode_prev_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Previous episode",
                        tint = if (canPrev) TextPrimary else TextSecondary.copy(alpha = 0.4f),
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Prev",
                        color = if (canPrev) TextPrimary else TextSecondary.copy(alpha = 0.4f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                // Next > Button (Primary highlighted pill!)
                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (canNext) EpisodeAccent else ObsidianSurfaceHigh.copy(alpha = 0.45f))
                        .clickable(enabled = canNext) {
                            val target = activeIdx + 1
                            onSelectEpisode(episodes[target], extractEpisodeNumber(episodes[target], target))
                        }
                        .padding(horizontal = 16.dp)
                        .testTag("episode_next_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Next",
                        color = if (canNext) Color.White else TextSecondary.copy(alpha = 0.4f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Next episode",
                        tint = if (canNext) Color.White else TextSecondary.copy(alpha = 0.4f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/**
 * Full Anime/Series Episode Picker Card matching the sleek 6-column numbered grid design:
 * - Header: Play icon, "Episodes", total count badge, Oldest/Newest sort, Grid/List toggle.
 * - Quick jump: "Ep #" numeric input + Enter button.
 * - Season tabs (if multiple seasons exist).
 * - Paginated 6-column numbered rounded tiles (with active accent highlight) or compact List rows.
 */
@Composable
fun EpisodesGridCard(
    allEpisodes: List<ResolvedEpisode>,
    seasons: List<String>,
    selectedSeason: String,
    activePageUrl: String,
    onSelectSeason: (String) -> Unit,
    onSelectEpisode: (ResolvedEpisode, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val seasonFiltered = remember(allEpisodes, selectedSeason) {
        allEpisodes.filter { it.seasonLabel == selectedSeason }.ifEmpty { allEpisodes }
    }
    var sortNewestFirst by remember { mutableStateOf(false) }
    var isGridView by remember { mutableStateOf(true) }
    var jumpInput by remember { mutableStateOf("") }
    var selectedChunkIndex by remember(seasonFiltered.size) { mutableIntStateOf(0) }

    val ordered = remember(seasonFiltered, sortNewestFirst) {
        if (sortNewestFirst) seasonFiltered.reversed() else seasonFiltered
    }

    val pageSize = 48
    val chunkCount = remember(ordered.size) { ((ordered.size - 1) / pageSize) + 1 }
    val safeChunkIdx = selectedChunkIndex.coerceIn(0, (chunkCount - 1).coerceAtLeast(0))
    val visibleSlice = remember(ordered, safeChunkIdx) {
        val from = safeChunkIdx * pageSize
        val to = minOf(from + pageSize, ordered.size)
        ordered.subList(from, to)
    }

    fun jumpToEpisodeNumber() {
        val targetNum = jumpInput.trim().toIntOrNull() ?: return
        val matchIdx = seasonFiltered.indexOfFirst { idxMatch ->
            extractEpisodeNumber(idxMatch, seasonFiltered.indexOf(idxMatch)) == targetNum
        }.takeIf { it >= 0 } ?: (targetNum - 1).takeIf { it in seasonFiltered.indices }
        if (matchIdx != null) {
            val ep = seasonFiltered[matchIdx]
            onSelectEpisode(ep, extractEpisodeNumber(ep, matchIdx))
            jumpInput = ""
        }
    }

    Surface(
        color = ObsidianSurfaceContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(18.dp))
            .testTag("episodes_grid_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header row: Play icon + Episodes + Count + Sort + Grid/List toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = EpisodeAccent,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Episodes",
                        color = TextPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(ObsidianSurfaceHigh)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "${seasonFiltered.size}",
                            color = TextSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ObsidianSurfaceHigh)
                            .border(0.8.dp, ObsidianOutline.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                            .clickable { sortNewestFirst = !sortNewestFirst }
                            .padding(horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapVert,
                            contentDescription = "Sort episodes",
                            tint = TextSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = if (sortNewestFirst) "Newest" else "Oldest",
                            color = TextPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(ObsidianSurfaceHigh)
                            .border(0.8.dp, ObsidianOutline.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                            .padding(2.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isGridView) EpisodeAccent else Color.Transparent)
                                .clickable { isGridView = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GridView,
                                contentDescription = "Grid view",
                                tint = if (isGridView) Color.White else TextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (!isGridView) EpisodeAccent else Color.Transparent)
                                .clickable { isGridView = false },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ViewList,
                                contentDescription = "List view",
                                tint = if (!isGridView) Color.White else TextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            // Optional Season Selector
            if (seasons.size > 1) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(seasons) { season ->
                        val active = season == selectedSeason
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) EpisodeAccent else ObsidianSurfaceHigh)
                                .clickable { onSelectSeason(season) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = season,
                                color = if (active) Color.White else TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            // Quick Jump "Ep #" row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(86.dp)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianSurfaceHigh)
                        .border(0.8.dp, ObsidianOutline.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (jumpInput.isEmpty()) {
                        Text("Ep #", color = TextSecondary.copy(alpha = 0.75f), fontSize = 13.sp)
                    }
                    BasicTextField(
                        value = jumpInput,
                        onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) jumpInput = it },
                        singleLine = true,
                        textStyle = TextStyle(color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                        cursorBrush = SolidColor(EpisodeAccent),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Go,
                        ),
                        keyboardActions = KeyboardActions(onGo = { jumpToEpisodeNumber() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("episode_jump_input"),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianSurfaceHigh)
                        .border(0.8.dp, ObsidianOutline.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                        .clickable { jumpToEpisodeNumber() }
                        .testTag("episode_jump_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardReturn,
                        contentDescription = "Jump to episode",
                        tint = if (jumpInput.isNotBlank()) EpisodeAccent else TextSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                }

                // Range selector pills when there are many episodes (> 48)
                if (chunkCount > 1) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(start = 4.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        items(chunkCount) { cIdx ->
                            val startN = cIdx * pageSize + 1
                            val endN = minOf((cIdx + 1) * pageSize, ordered.size)
                            val active = cIdx == safeChunkIdx
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) EpisodeAccent.copy(alpha = 0.25f) else ObsidianSurfaceHigh)
                                    .border(
                                        0.8.dp,
                                        if (active) EpisodeAccent else ObsidianOutline.copy(alpha = 0.5f),
                                        RoundedCornerShape(8.dp),
                                    )
                                    .clickable { selectedChunkIndex = cIdx }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = "$startN–$endN",
                                    color = if (active) EpisodeAccent else TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }

            // Grid View (6-column numbered rounded tiles) vs Compact List View
            if (isGridView) {
                val rows = remember(visibleSlice) { visibleSlice.chunked(6) }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEachIndexed { rIdx, rowEps ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowEps.forEachIndexed { cIdx, ep ->
                                val globalIndex = safeChunkIdx * pageSize + rIdx * 6 + cIdx
                                val epNum = extractEpisodeNumber(
                                    ep,
                                    if (sortNewestFirst) ordered.size - 1 - globalIndex else globalIndex,
                                )
                                val isActive = ep.pageUrl == activePageUrl
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isActive) EpisodeAccent else ObsidianSurfaceHigh)
                                        .border(
                                            0.8.dp,
                                            if (isActive) EpisodeAccent else Color.White.copy(alpha = 0.05f),
                                            RoundedCornerShape(10.dp),
                                        )
                                        .clickable { onSelectEpisode(ep, epNum) }
                                        .testTag("episode_tile_$epNum"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "$epNum",
                                        color = if (isActive) Color.White else TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                            }
                            repeat(6 - rowEps.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    visibleSlice.forEachIndexed { idx, ep ->
                        val globalIndex = safeChunkIdx * pageSize + idx
                        val epNum = extractEpisodeNumber(
                            ep,
                            if (sortNewestFirst) ordered.size - 1 - globalIndex else globalIndex,
                        )
                        val isActive = ep.pageUrl == activePageUrl
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isActive) EpisodeAccent.copy(alpha = 0.22f) else ObsidianSurfaceHigh)
                                .border(
                                    0.8.dp,
                                    if (isActive) EpisodeAccent else Color.White.copy(alpha = 0.05f),
                                    RoundedCornerShape(12.dp),
                                )
                                .clickable { onSelectEpisode(ep, epNum) }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isActive) EpisodeAccent else CinemaCoral.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "$epNum",
                                    color = if (isActive) Color.White else CinemaCoral,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Text(
                                text = ep.label,
                                color = if (isActive) Color.White else TextPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play episode $epNum",
                                tint = if (isActive) EpisodeAccent else TextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
