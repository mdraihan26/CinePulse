package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.MediaItemEntity
import com.example.data.SourceSiteEntity
import com.example.data.SourceSyncEngine
import com.example.data.UrlSecurity
import com.example.data.WatchHistoryEntity
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinemaCoral
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurfaceContainer
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.RoseAnime
import com.example.ui.theme.SkyBangla
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.parseHexColor

/**
 * Official adaptive multi-bitrate HLS test stream (Apple bipbop) with real selectable resolutions,
 * audio tracks, and closed captions so users can verify every built-in player feature immediately.
 */
const val ADAPTIVE_TEST_STREAM_URL =
    "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8"

@Composable
fun SourceQuickCard(
    source: SourceSiteEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = remember(source.accentColorHex) { parseHexColor(source.accentColorHex) }
    val statusText = when (source.lastSyncStatus) {
        SourceSiteEntity.SYNC_RUNNING -> stringResource(R.string.status_syncing)
        SourceSiteEntity.SYNC_OK -> if (source.itemCount > 0) "${source.itemCount} titles" else stringResource(R.string.status_synced)
        SourceSiteEntity.SYNC_BROWSER_NEEDED -> "Tap to load"
        SourceSiteEntity.SYNC_ERROR -> "Tap to sync"
        else -> stringResource(R.string.status_idle)
    }
    val statusColor = when (source.lastSyncStatus) {
        SourceSiteEntity.SYNC_OK -> EmeraldLive
        SourceSiteEntity.SYNC_RUNNING -> AmberGold
        SourceSiteEntity.SYNC_BROWSER_NEEDED -> SkyBangla
        SourceSiteEntity.SYNC_ERROR -> CinemaCoral
        else -> TextSecondary
    }
    val isAnime = source.category.contains("Anime", ignoreCase = true)

    Surface(
        modifier = modifier
            .width(154.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
            .testTag("source_quick_card_${source.id}"),
        color = ObsidianSurfaceContainer,
        tonalElevation = 2.dp,
    ) {
        Box {
            if (isAnime) {
                val preview = if (LocalInspectionMode.current) painterResource(R.drawable.img_anime_accent_1798180700234) else null
                AsyncImage(
                    model = R.drawable.img_anime_accent_1798180700234,
                    contentDescription = null,
                    placeholder = preview,
                    error = preview,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .background(ObsidianSurfaceContainer),
                    alpha = 0.22f,
                )
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(accent.copy(alpha = 0.16f), Color.Transparent),
                        ),
                    ),
            )
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(accent.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isAnime) Icons.Rounded.AutoAwesome else Icons.Rounded.Movie,
                            contentDescription = stringResource(R.string.cd_source_icon),
                            tint = accent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    when (source.lastSyncStatus) {
                        SourceSiteEntity.SYNC_RUNNING -> CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = accent,
                        )
                        SourceSiteEntity.SYNC_OK -> Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldLive,
                            modifier = Modifier.size(16.dp),
                        )
                        else -> Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Column {
                    Text(
                        text = source.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = source.category,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(statusColor),
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun MediaPosterCard(
    item: MediaItemEntity,
    onClick: () -> Unit,
    onToggleBookmark: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val langColor = when (item.languageTag) {
        "Bangla" -> SkyBangla
        "Hindi" -> AmberGold
        "English" -> EmeraldLive
        "Dual Audio" -> CinemaCoral
        else -> RoseAnime
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .border(1.dp, ObsidianOutline.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .testTag("media_card_${item.id}"),
        color = ObsidianSurfaceContainer,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .background(ObsidianSurfaceHigh),
            ) {
                CinemaPosterImage(
                    posterUrl = item.posterUrl,
                    sourcePageUrl = item.pageUrl,
                    category = item.category,
                    contentDescription = stringResource(R.string.cd_poster),
                    modifier = Modifier.fillMaxSize(),
                )

                // Bottom gradient scrim for readability
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, ObsidianBg.copy(alpha = 0.94f)),
                            ),
                        ),
                )

                // Direct Play indicator circle
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(ObsidianBg.copy(alpha = 0.62f))
                        .border(1.2.dp, TextPrimary.copy(alpha = 0.72f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.action_play_hd),
                        tint = TextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }

                // Top-left badges
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (item.isNew) {
                        SmallPill(text = stringResource(R.string.badge_new), background = CinemaCoral, content = TextPrimary)
                    }
                    if (item.qualityTag.isNotBlank()) {
                        SmallPill(text = item.qualityTag, background = ObsidianBg.copy(alpha = 0.8f), content = AmberGold)
                    }
                }

                // Bookmark button (48dp touch target)
                IconButton(
                    onClick = onToggleBookmark,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .testTag("bookmark_button_${item.id}"),
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(ObsidianBg.copy(alpha = 0.68f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (item.isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = stringResource(R.string.action_bookmark),
                            tint = if (item.isBookmarked) AmberGold else TextPrimary,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }

                // Bottom-left language & source badge
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SmallPill(
                        text = if (item.category == "Anime") "Anime" else item.languageTag,
                        background = langColor.copy(alpha = 0.22f),
                        content = langColor,
                    )
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = remember(item.title) { SourceSyncEngine.displayTitle(item.title) },
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = when (item.category) {
                            "Anime" -> "Anime"
                            "Series" -> "Web Series"
                            else -> "Movie"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (item.yearTag.isNotBlank()) {
                        Text(
                            text = item.yearTag,
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberGold,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Ranked poster card for the "Top 10" horizontal shelf with bold display rank numeral.
 */
@Composable
fun TopTenPosterCard(
    rank: Int,
    item: MediaItemEntity,
    onClick: () -> Unit,
    onToggleBookmark: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .width(172.dp)
            .height(216.dp)
            .clickable(onClick = onClick)
            .testTag("top10_card_$rank"),
    ) {
        Text(
            text = "$rank",
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 86.sp,
            color = CinemaCoral.copy(alpha = 0.9f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = (-2).dp, y = 10.dp),
        )
        MediaPosterCard(
            item = item,
            onClick = onClick,
            onToggleBookmark = onToggleBookmark,
            modifier = Modifier
                .width(136.dp)
                .align(Alignment.TopEnd),
        )
    }
}

/**
 * Extracts crisp 2-letter audio code micro-chips (e.g., HI, EN, BN, TA, TE, JA) from item metadata.
 */
fun extractAudioCodes(item: MediaItemEntity): List<String> {
    val combined = "${item.title} ${item.languageTag}"
    val codes = LinkedHashSet<String>()
    when {
        item.languageTag.equals("Dual Audio", true) -> {
            codes.add("HI")
            codes.add("EN")
        }
        item.languageTag.equals("Hindi", true) -> codes.add("HI")
        item.languageTag.equals("English", true) -> codes.add("EN")
        item.languageTag.equals("Bangla", true) -> codes.add("BN")
    }
    if (combined.contains("Hindi", true)) codes.add("HI")
    if (combined.contains("Tamil", true)) codes.add("TA")
    if (combined.contains("Telugu", true)) codes.add("TE")
    if (combined.contains("Malayalam", true)) codes.add("ML")
    if (combined.contains("Kannada", true)) codes.add("KN")
    if (combined.contains("English", true)) codes.add("EN")
    if (combined.contains("Bangla", true) || combined.contains("Bengali", true)) codes.add("BN")
    if (combined.contains("Korean", true)) codes.add("KO")
    if (combined.contains("Japanese", true) || item.category == "Anime") codes.add("JA")
    if (codes.isEmpty()) codes.add("HD")
    return codes.take(4)
}

@Composable
private fun MicroAudioChip(code: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color.Black.copy(alpha = 0.72f))
            .border(0.6.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp, vertical = 1.5.dp),
    ) {
        Text(
            text = code,
            color = TextPrimary,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 10.sp,
            maxLines = 1,
        )
    }
}

/**
 * Clean 16:9 widescreen card for "New Releases" shelf matching the reference Home layout:
 * unobstructed artwork, bottom-left micro audio chips, crisp title & year/quality subtitle below.
 */
@Composable
fun WidescreenReleaseCard(
    item: MediaItemEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cleanTitle = remember(item.title) { SourceSyncEngine.displayTitle(item.title) }
    val audioCodes = remember(item.title, item.languageTag, item.category) { extractAudioCodes(item) }
    val subtitleText = remember(item.yearTag, item.qualityTag, item.category) {
        buildString {
            if (item.yearTag.isNotBlank()) append(item.yearTag)
            if (item.qualityTag.isNotBlank()) {
                if (isNotEmpty()) append(" • ")
                append(item.qualityTag)
            } else {
                if (isNotEmpty()) append(" • ")
                append(if (item.category == "Series") "Series" else item.category)
            }
        }
    }
    Column(
        modifier = modifier
            .width(214.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("wide_card_${item.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianSurfaceHigh)
                .border(0.8.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp)),
        ) {
            CinemaPosterImage(
                posterUrl = item.posterUrl,
                sourcePageUrl = item.pageUrl,
                category = item.category,
                contentDescription = cleanTitle,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)),
                        ),
                    ),
            )
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 7.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                audioCodes.forEach { code -> MicroAudioChip(code = code) }
            }
        }
        Column(modifier = Modifier.padding(horizontal = 2.dp)) {
            Text(
                text = cleanTitle,
                color = TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitleText,
                color = TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
            )
        }
    }
}

/**
 * Compact 3-column portrait movie/series card matching the reference "Now playing" grid:
 * crisp poster, tiny corner format/rating badges, bottom-left micro audio pills, clean 1-line title.
 */
@Composable
fun CompactMovieGridCard(
    item: MediaItemEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cleanTitle = remember(item.title) { SourceSyncEngine.displayTitle(item.title) }
    val audioCodes = remember(item.title, item.languageTag, item.category) { extractAudioCodes(item) }
    val seasonBadge = remember(item.title) {
        Regex("(?i)(s\\d{1,2}(?:\\s*[-–]\\s*s\\d{1,2}|\\s*ep?\\d{1,2})?)")
            .find(item.title)?.value?.uppercase()?.replace(" ", "")
    }
    val topRightBadge = when {
        item.isNew -> "NEW" to CinemaCoral
        item.category == "Anime" -> "ANI" to RoseAnime
        item.qualityTag.equals("4K", true) -> "4K" to EmeraldLive
        item.qualityTag.isNotBlank() -> item.qualityTag.take(5).uppercase() to ObsidianBg.copy(alpha = 0.8f)
        else -> "HD" to ObsidianBg.copy(alpha = 0.72f)
    }
    val subtitleText = remember(item.yearTag, item.category, seasonBadge) {
        buildString {
            if (item.yearTag.isNotBlank()) append(item.yearTag)
            val tail = seasonBadge ?: when (item.category) {
                "Anime" -> "Anime"
                "Series" -> "Series"
                else -> "Movie"
            }
            if (isNotEmpty()) append(" • ")
            append(tail)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("grid_card_${item.id}"),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f)
                .clip(RoundedCornerShape(10.dp))
                .background(ObsidianSurfaceHigh)
                .border(0.7.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(10.dp)),
        ) {
            CinemaPosterImage(
                posterUrl = item.posterUrl,
                sourcePageUrl = item.pageUrl,
                category = item.category,
                contentDescription = cleanTitle,
                modifier = Modifier.fillMaxSize(),
            )
            // Crisp bottom gradient scrim for micro language pills
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f)),
                        ),
                    ),
            )
            // Top-left format pill (only if 4K / BluRay / WEB-DL)
            if (item.qualityTag.equals("4K", true) ||
                item.qualityTag.equals("BluRay", true) ||
                item.qualityTag.equals("WEB-DL", true)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(SkyBangla.copy(alpha = 0.88f))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = if (item.qualityTag.equals("4K", true)) "4K" else "HD+",
                        color = ObsidianBg,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                    )
                }
            }
            // Top-right compact badge
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(topRightBadge.second)
                    .border(0.5.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            ) {
                Text(
                    text = topRightBadge.first,
                    color = if (topRightBadge.second == EmeraldLive) ObsidianBg else TextPrimary,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
            // Bottom-left season badge + micro audio pills
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(5.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                if (!seasonBadge.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(AmberGold)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = seasonBadge,
                            color = ObsidianBg,
                            fontSize = 7.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    audioCodes.take(3).forEach { code -> MicroAudioChip(code = code) }
                }
            }
        }
        Column(modifier = Modifier.padding(horizontal = 1.dp)) {
            Text(
                text = cleanTitle,
                color = TextPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitleText,
                color = TextSecondary,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun ContinueWatchingCard(
    entry: WatchHistoryEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = if (entry.durationMs > 0L) {
        (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0.03f, 1f)
    } else {
        0.15f
    }
    Surface(
        modifier = modifier
            .width(230.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .border(1.dp, ObsidianOutline.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .testTag("continue_card_${entry.id}"),
        color = ObsidianSurfaceContainer,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .background(ObsidianSurfaceHigh),
            ) {
                CinemaPosterImage(
                    posterUrl = entry.posterUrl,
                    sourcePageUrl = entry.pageUrl,
                    category = if (entry.sourceName.contains("Anime", ignoreCase = true)) "Anime" else "Movie",
                    contentDescription = stringResource(R.string.cd_poster),
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ObsidianBg.copy(alpha = 0.3f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(CinemaCoral.copy(alpha = 0.92f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.cd_play_pause),
                            tint = TextPrimary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                if (entry.streamUrl.isNotBlank()) {
                    SmallPill(
                        text = "HD",
                        background = ObsidianBg.copy(alpha = 0.75f),
                        content = AmberGold,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp),
                    )
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = CinemaCoral,
                trackColor = ObsidianOutline,
            )
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (entry.streamUrl.startsWith("content://")) "Phone Video" else "Resume HD",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun SmallPill(
    text: String,
    background: Color,
    content: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(background)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
fun PlayDirectUrlDialog(
    onDismiss: () -> Unit,
    onPlay: (url: String, title: String) -> Unit,
    onPickLocalVideo: () -> Unit,
) {
    var url by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurfaceContainer,
        title = {
            Text(
                text = "Direct Play Player",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Paste any direct .m3u8 / .mp4 / .mkv stream link, play a video from your phone, or test the full-featured HD player (resolution, subtitles, 2x hold, swipe gestures).",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        error = null
                    },
                    label = { Text("https://…") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(it, color = CinemaCoral) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("direct_url_input"),
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title (optional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("direct_url_title_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onPickLocalVideo()
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_local_video_button"),
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Phone Video", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            onPlay(ADAPTIVE_TEST_STREAM_URL, "Adaptive HD Player Test")
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("test_hd_player_button"),
                    ) {
                        Icon(Icons.Rounded.SlowMotionVideo, contentDescription = null, tint = AmberGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Test Player", maxLines = 1)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val safe = UrlSecurity.normalizeAndValidateHttpUrl(url)
                    if (safe == null) {
                        error = "Enter a valid http:// or https:// link"
                    } else {
                        onPlay(safe, title.trim())
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = CinemaCoral),
                modifier = Modifier.testTag("direct_url_play_button"),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Play Now")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = TextSecondary)
            }
        },
    )
}
