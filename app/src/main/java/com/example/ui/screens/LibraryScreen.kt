package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.MediaItemEntity
import com.example.data.WatchHistoryEntity
import com.example.ui.components.CinemaPosterImage
import com.example.ui.components.MediaPosterCard
import com.example.ui.components.SmallPill
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinemaCoral
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurfaceContainer
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun LibraryScreen(
    bookmarkedItems: List<MediaItemEntity>,
    watchHistory: List<WatchHistoryEntity>,
    onOpenMedia: (MediaItemEntity) -> Unit,
    onToggleBookmark: (MediaItemEntity) -> Unit,
    onOpenHistory: (WatchHistoryEntity) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onClose: (() -> Unit)? = null,
    contentPadding: PaddingValues,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val bookmarkPairs = remember(bookmarkedItems) { bookmarkedItems.chunked(2) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(top = contentPadding.calculateTopPadding() + 14.dp)
            .testTag("library_screen"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (onClose != null) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("library_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = TextPrimary,
                        )
                    }
                }
                Text(
                    text = "Your Library",
                    style = MaterialTheme.typography.headlineLarge,
                    color = TextPrimary,
                )
            }
            if (selectedTab == 1 && watchHistory.isNotEmpty()) {
                TextButton(
                    onClick = onClearHistory,
                    modifier = Modifier.testTag("library_clear_history_button"),
                ) {
                    Text(stringResource(R.string.action_clear_history), color = CinemaCoral)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = ObsidianBg,
            contentColor = CinemaCoral,
            modifier = Modifier.padding(horizontal = 20.dp),
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Watchlist (${bookmarkedItems.size})") },
                icon = { Icon(Icons.Rounded.Bookmark, contentDescription = null, modifier = Modifier.size(18.dp)) },
                selectedContentColor = CinemaCoral,
                unselectedContentColor = TextSecondary,
                modifier = Modifier.testTag("library_tab_watchlist"),
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("History (${watchHistory.size})") },
                icon = { Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp)) },
                selectedContentColor = CinemaCoral,
                unselectedContentColor = TextSecondary,
                modifier = Modifier.testTag("library_tab_history"),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = 16.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp,
                start = 20.dp,
                end = 20.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (selectedTab == 0) {
                if (bookmarkPairs.isEmpty()) {
                    item(key = "empty_watchlist") {
                        LibraryEmptyState(
                            text = stringResource(R.string.empty_library_watchlist),
                        )
                    }
                } else {
                    items(bookmarkPairs, key = { row -> row.joinToString("_") { it.id } }) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            pair.forEach { item ->
                                MediaPosterCard(
                                    item = item,
                                    onClick = { onOpenMedia(item) },
                                    onToggleBookmark = { onToggleBookmark(item) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            } else {
                if (watchHistory.isEmpty()) {
                    item(key = "empty_history") {
                        LibraryEmptyState(
                            text = stringResource(R.string.empty_library_history),
                        )
                    }
                } else {
                    items(watchHistory, key = { it.id }) { entry ->
                        HistoryRowCard(
                            entry = entry,
                            onClick = { onOpenHistory(entry) },
                            onDelete = { onRemoveHistory(entry.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRowCard(
    entry: WatchHistoryEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val progress = if (entry.durationMs > 0L) {
        (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        color = ObsidianSurfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .border(1.dp, ObsidianOutline.copy(alpha = 0.55f), RoundedCornerShape(16.dp)),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(64.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ObsidianSurfaceHigh),
                contentAlignment = Alignment.Center,
            ) {
                CinemaPosterImage(
                    posterUrl = entry.posterUrl,
                    sourcePageUrl = entry.pageUrl,
                    category = if (entry.sourceName.contains("Anime", ignoreCase = true)) "Anime" else "Movie",
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                )
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(26.dp),
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (entry.streamUrl.startsWith("content://")) "Phone Video" else "HD Stream",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                    if (entry.streamUrl.isNotBlank()) {
                        SmallPill(text = "HD", background = AmberGold.copy(alpha = 0.18f), content = AmberGold)
                    }
                }
                if (entry.durationMs > 0L) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = CinemaCoral,
                        trackColor = ObsidianOutline,
                    )
                }
            }

            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun LibraryEmptyState(text: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val preview = if (LocalInspectionMode.current) {
            painterResource(R.drawable.img_empty_catalog_1798180697081)
        } else null
        AsyncImage(
            model = R.drawable.img_empty_catalog_1798180697081,
            contentDescription = null,
            placeholder = preview,
            error = preview,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(160.dp)
                .clip(RoundedCornerShape(18.dp)),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center,
        )
    }
}
