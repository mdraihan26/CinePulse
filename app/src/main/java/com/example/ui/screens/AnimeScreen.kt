package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.MediaItemEntity
import com.example.ui.components.MediaPosterCard
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurfaceContainer
import com.example.ui.theme.RoseAnime
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private val ANIME_FILTERS = listOf("All", "Hindi", "English", "Sub/Dub", "New")

@Composable
fun AnimeScreen(
    mediaItems: List<MediaItemEntity>,
    isSyncing: Boolean,
    onRefreshAnime: () -> Unit,
    onOpenMedia: (MediaItemEntity) -> Unit,
    onToggleBookmark: (MediaItemEntity) -> Unit,
    onOpenLibrary: () -> Unit = {},
    contentPadding: PaddingValues,
) {
    var activeFilter by remember { mutableStateOf("All") }

    val animeAll = remember(mediaItems) {
        mediaItems
            .filter {
                !com.example.data.SourceSyncEngine.isPlatformLogoTitle(it.title) && (
                    it.sourceId == com.example.data.DefaultSources.PRIMARY_ANIME_SOURCE_ID ||
                        it.category.equals("Anime", true) ||
                        it.title.contains("Anime", true)
                    )
            }
            .sortedWith(
                compareByDescending<MediaItemEntity> { it.sourceId == com.example.data.DefaultSources.PRIMARY_ANIME_SOURCE_ID }
                    .thenByDescending { it.posterUrl.isNotBlank() }
                    .thenByDescending { it.discoveredAt },
            )
    }

    val filtered = remember(animeAll, activeFilter) {
        when (activeFilter) {
            "Hindi" -> animeAll.filter { it.languageTag.equals("Hindi", true) || it.title.contains("Hindi", true) }
            "English" -> animeAll.filter { it.languageTag.equals("English", true) || it.title.contains("English", true) || it.title.contains("Dub", true) }
            "Sub/Dub" -> animeAll.filter { it.title.contains("Sub", true) || it.title.contains("Dub", true) || it.languageTag.equals("Dual Audio", true) }
            "New" -> animeAll.filter { it.isNew }
            else -> animeAll
        }
    }

    val gridRows3 = remember(filtered) { filtered.chunked(3) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .testTag("anime_screen"),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "anime_hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp),
            ) {
                val preview = if (LocalInspectionMode.current) {
                    painterResource(R.drawable.img_anime_accent_1798180700234)
                } else null
                AsyncImage(
                    model = R.drawable.img_anime_accent_1798180700234,
                    contentDescription = null,
                    placeholder = preview,
                    error = preview,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    ObsidianBg.copy(alpha = 0.45f),
                                    ObsidianBg.copy(alpha = 0.72f),
                                    ObsidianBg,
                                ),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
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
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = RoseAnime)
                            Text("Anime Zone", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = TextPrimary)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onOpenLibrary,
                                modifier = Modifier.testTag("anime_library_button"),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(ObsidianSurfaceContainer.copy(alpha = 0.85f))
                                        .border(1.dp, ObsidianOutline.copy(alpha = 0.7f), CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.BookmarkBorder,
                                        contentDescription = "My List",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            IconButton(
                                onClick = onRefreshAnime,
                                enabled = !isSyncing,
                                modifier = Modifier.testTag("anime_refresh_button"),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(RoseAnime.copy(alpha = 0.9f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isSyncing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = ObsidianBg,
                                        )
                                    } else {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh anime", tint = ObsidianBg, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = if (animeAll.isEmpty()) "Loading latest anime series & movies…" else "${animeAll.size} anime titles ready",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Hindi Dub, English Dub & Subbed • Direct Play",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
            }
        }

        item(key = "anime_filters") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(ANIME_FILTERS) { filter ->
                    val selected = filter == activeFilter
                    FilterChip(
                        selected = selected,
                        onClick = { activeFilter = filter },
                        label = { Text(filter) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RoseAnime,
                            selectedLabelColor = ObsidianBg,
                            containerColor = ObsidianSurfaceContainer,
                            labelColor = TextSecondary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = ObsidianOutline,
                            selectedBorderColor = RoseAnime,
                        ),
                        shape = RoundedCornerShape(16.dp),
                    )
                }
            }
        }

        if (gridRows3.isEmpty()) {
            item(key = "anime_empty") {
                Surface(
                    color = ObsidianSurfaceContainer,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .border(1.dp, ObsidianOutline.copy(alpha = 0.6f), RoundedCornerShape(20.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(color = RoseAnime, modifier = Modifier.size(36.dp))
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = RoseAnime, modifier = Modifier.size(40.dp))
                        }
                        Text(
                            text = if (isSyncing) "Loading anime titles & posters…" else "No anime matches yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                        Text(
                            text = "Tap Refresh to fetch the latest anime episodes, movies, and posters right inside CinePulse.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                        Button(
                            onClick = onRefreshAnime,
                            enabled = !isSyncing,
                            colors = ButtonDefaults.buttonColors(containerColor = RoseAnime, contentColor = ObsidianBg),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Refresh Anime", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            items(gridRows3, key = { row -> row.joinToString("_") { "an_${it.id}" } }) { triplet ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    triplet.forEach { item ->
                        com.example.ui.components.CompactMovieGridCard(
                            item = item,
                            onClick = { onOpenMedia(item) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(3 - triplet.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
