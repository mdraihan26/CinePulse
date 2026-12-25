package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.MediaItemEntity
import com.example.data.SourceSyncEngine
import com.example.data.WatchHistoryEntity
import com.example.ui.components.CompactMovieGridCard
import com.example.ui.components.ContinueWatchingCard
import com.example.ui.components.MediaPosterCard
import com.example.ui.components.TopTenPosterCard
import com.example.ui.components.WidescreenReleaseCard
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinemaCoral
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurfaceContainer
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.RoseAnime
import com.example.ui.theme.SkyBangla
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private data class HomeFilterChipSpec(
    val id: String,
    val label: String,
    val dotLetter: String? = null,
    val dotColor: Color = CinemaCoral,
)

/**
 * Separate renamed collection pills (no OTT logo cards ever appear inside the movie grid!).
 */
private val MOVIE_FILTER_CHIPS = listOf(
    HomeFilterChipSpec(id = "All", label = "Latest"),
    HomeFilterChipSpec(id = "Originals", label = "Originals", dotLetter = "O", dotColor = CinemaCoral),
    HomeFilterChipSpec(id = "PrimePicks", label = "Prime Picks", dotLetter = "P", dotColor = SkyBangla),
    HomeFilterChipSpec(id = "HotPicks", label = "Hot Picks", dotLetter = "H", dotColor = RoseAnime),
    HomeFilterChipSpec(id = "Classic", label = "Classics", dotLetter = "C", dotColor = AmberGold),
    HomeFilterChipSpec(id = "English", label = "Hollywood"),
    HomeFilterChipSpec(id = "Hindi", label = "Bollywood"),
    HomeFilterChipSpec(id = "Bangla", label = "Bangla"),
    HomeFilterChipSpec(id = "4K", label = "4K UHD"),
    HomeFilterChipSpec(id = "Top 10", label = "Top 10"),
)

private val SERIES_FILTER_CHIPS = listOf(
    HomeFilterChipSpec(id = "All", label = "Latest"),
    HomeFilterChipSpec(id = "HotPicks", label = "Trending", dotLetter = "T", dotColor = CinemaCoral),
    HomeFilterChipSpec(id = "English", label = "Hollywood"),
    HomeFilterChipSpec(id = "Hindi", label = "Bollywood"),
    HomeFilterChipSpec(id = "Bangla", label = "Bangla"),
    HomeFilterChipSpec(id = "4K", label = "4K UHD"),
    HomeFilterChipSpec(id = "Top 10", label = "Top 10"),
)

private val SERIES_TITLE_REGEX = Regex("(?i)\\b(season\\s*\\d*|s\\d{1,2}\\s*(ep|e)?\\d{1,2}|web[- ]?series|complete season|full season|miniseries|mini[- ]series|episode\\s*\\d+|ep\\s*\\d+)\\b")

private fun isAnimeCatalogItem(item: MediaItemEntity): Boolean =
    item.sourceId == com.example.data.DefaultSources.PRIMARY_ANIME_SOURCE_ID ||
        item.category.equals("Anime", true) ||
        item.pageUrl.contains("yomi.", true)

private fun isSeriesCatalogItem(item: MediaItemEntity): Boolean =
    !isAnimeCatalogItem(item) && (
        item.category.equals("Series", true) ||
            item.pageUrl.contains("/series/", true) ||
            item.pageUrl.contains("/tv/", true) ||
            item.pageUrl.contains("/show/", true) ||
            SERIES_TITLE_REGEX.containsMatchIn(item.title)
        )

/**
 * Clean MovieBox / HDPlay4u style Home interface:
 * 1. Compact top bar (CinePulse logo + Phone Video / Direct Link / Sync).
 * 2. Full-width rounded Search bar ("Title, year, genre, lang...").
 * 3. Horizontal Latest + renamed collection & genre pill row (zero OTT logo posters in movie grid!).
 * 4. "New Releases" horizontal widescreen 16:9 shelf with micro audio chips.
 * 5. "Now playing" 3-column compact portrait poster grid with count indicator.
 * 6. Curated horizontal shelves below (Top 10, Anime Zone, Bangla, Hindi, English, Series).
 */
@Composable
fun HomeScreen(
    mediaItems: List<MediaItemEntity>,
    watchHistory: List<WatchHistoryEntity>,
    activeFilter: String,
    searchQuery: String = "",
    isSearchingOnline: Boolean = false,
    isSyncingAll: Boolean,
    adShieldEnabled: Boolean,
    catalogMode: String = "Movie",
    onOpenLibrary: () -> Unit = {},
    onSelectFilter: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit = {},
    onSearchOnline: (String) -> Unit = {},
    onSyncAll: () -> Unit,
    onOpenPlayUrl: () -> Unit,
    onPickLocalVideo: () -> Unit,
    onOpenMedia: (MediaItemEntity) -> Unit,
    onToggleBookmark: (MediaItemEntity) -> Unit,
    onOpenHistory: (WatchHistoryEntity) -> Unit,
    contentPadding: PaddingValues,
) {
    val isSeriesMode = catalogMode.equals("Series", ignoreCase = true)
    val filterChips = remember(isSeriesMode) {
        if (isSeriesMode) SERIES_FILTER_CHIPS else MOVIE_FILTER_CHIPS
    }

    // Strictly separate Movie vs Series vs Anime catalogs with zero platform logos
    val baseItems = remember(mediaItems, isSeriesMode) {
        mediaItems.filter { item ->
            if (SourceSyncEngine.isPlatformLogoTitle(item.title)) return@filter false
            if (isAnimeCatalogItem(item)) return@filter false
            if (isSeriesMode) isSeriesCatalogItem(item) else !isSeriesCatalogItem(item)
        }
    }

    val topTenItems = remember(baseItems) {
        baseItems
            .sortedWith(
                compareByDescending<MediaItemEntity> { it.isNew }
                    .thenByDescending { it.qualityTag.contains("4K", true) || it.qualityTag.contains("1080p", true) }
                    .thenByDescending { it.discoveredAt },
            )
            .take(10)
    }

    val hindiMovies = remember(baseItems) {
        baseItems.filter {
            it.languageTag.equals("Hindi", true) ||
                it.languageTag.equals("Dual Audio", true) ||
                it.title.contains("Hindi", true)
        }
    }

    val banglaMovies = remember(baseItems) {
        baseItems.filter {
            it.languageTag.equals("Bangla", true) ||
                it.title.contains("Bangla", true) ||
                it.title.contains("Bengali", true)
        }
    }

    val englishMovies = remember(baseItems) {
        baseItems.filter {
            it.languageTag.equals("English", true) ||
                it.languageTag.equals("Dual Audio", true) ||
                it.title.contains("English", true) ||
                it.title.contains("Hollywood", true)
        }
    }

    val seriesItems = remember(baseItems) {
        baseItems.filter {
            it.category.equals("Series", true) ||
                it.title.contains("Season", true) ||
                it.title.contains("Episode", true) ||
                it.title.contains("Series", true)
        }
    }

    val fourKItems = remember(baseItems) {
        baseItems.filter {
            it.qualityTag.equals("4K", true) ||
                it.title.contains("4K", true) ||
                it.title.contains("2160p", true)
        }
    }

    val originalsItems = remember(baseItems) {
        baseItems.filter { it.category == "Series" || it.qualityTag.contains("1080p", true) || it.qualityTag.contains("4K", true) }
    }

    val primePicksItems = remember(baseItems) {
        baseItems.filter { it.languageTag == "Dual Audio" || it.languageTag == "English" || it.languageTag == "Hindi" }
    }

    val hotPicksItems = remember(baseItems) {
        baseItems.filter { it.isNew }.ifEmpty { topTenItems }
    }

    val classicsItems = remember(baseItems) {
        baseItems.filter { it.languageTag == "Bangla" || it.yearTag.toIntOrNull()?.let { y -> y < 2025 } == true }
            .ifEmpty { banglaMovies }
    }

    val newReleasesWide = remember(baseItems) { baseItems.take(12) }

    val filteredByChip = remember(baseItems, activeFilter) {
        when (activeFilter) {
            "Originals" -> originalsItems
            "PrimePicks" -> primePicksItems
            "HotPicks" -> hotPicksItems
            "Classic" -> classicsItems
            "Top 10" -> topTenItems
            "4K" -> fourKItems
            "Hindi" -> hindiMovies
            "Bangla" -> banglaMovies
            "English" -> englishMovies
            "New" -> baseItems.filter { it.isNew }
            else -> baseItems
        }
    }

    val trimmedQuery = searchQuery.trim()
    val filteredMedia = remember(filteredByChip, trimmedQuery) {
        if (trimmedQuery.isBlank()) {
            filteredByChip
        } else {
            val q = trimmedQuery.lowercase()
            filteredByChip.filter { item ->
                item.title.lowercase().contains(q) ||
                    item.yearTag.contains(q) ||
                    item.languageTag.lowercase().contains(q) ||
                    item.category.lowercase().contains(q) ||
                    item.qualityTag.lowercase().contains(q)
            }
        }
    }

    val gridRows3 = remember(filteredMedia) { filteredMedia.chunked(3) }
    val activeChipLabel = remember(activeFilter, filterChips, isSeriesMode) {
        filterChips.firstOrNull { it.id == activeFilter }?.label
            ?: if (isSeriesMode) "Web Series" else "Now playing"
    }
    val showWideNewReleases = activeFilter == "All" && trimmedQuery.isBlank() && newReleasesWide.isNotEmpty()
    val showExtraShelves = activeFilter == "All" && trimmedQuery.isBlank() && baseItems.isNotEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .testTag("home_screen_list"),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Compact Top Brand Bar (CinePulse + Local Video / Direct Link / Sync)
        item(key = "top_brand_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Brush.linearGradient(listOf(CinemaCoral, AmberGold))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = ObsidianBg,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Text(
                        text = if (isSeriesMode) "Series" else "Movies",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenLibrary,
                        modifier = Modifier.testTag("home_library_button"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ObsidianSurfaceContainer)
                                .border(0.8.dp, ObsidianOutline, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkBorder,
                                contentDescription = stringResource(R.string.nav_library),
                                tint = AmberGold,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onPickLocalVideo,
                        modifier = Modifier.testTag("home_local_video_button"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ObsidianSurfaceContainer)
                                .border(0.8.dp, ObsidianOutline, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = "Play phone video",
                                tint = TextPrimary,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenPlayUrl,
                        modifier = Modifier.testTag("home_play_url_button"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ObsidianSurfaceContainer)
                                .border(0.8.dp, ObsidianOutline, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = stringResource(R.string.action_play_url),
                                tint = SkyBangla,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onSyncAll,
                        enabled = !isSyncingAll,
                        modifier = Modifier.testTag("home_sync_all_button"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(CinemaCoral.copy(alpha = 0.92f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSyncingAll) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp,
                                    color = TextPrimary,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.action_sync_all),
                                    tint = TextPrimary,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Full-Width Rounded Search Bar ("Title, year, genre, lang...")
        item(key = "home_search_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .height(46.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(ObsidianSurfaceContainer)
                    .border(1.dp, ObsidianOutline.copy(alpha = 0.85f), RoundedCornerShape(24.dp))
                    .padding(horizontal = 14.dp)
                    .testTag("home_search_bar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = TextSecondary,
                    modifier = Modifier
                        .size(19.dp)
                        .clickable {
                            if (trimmedQuery.length >= 2) onSearchOnline(trimmedQuery)
                        },
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Title, year, genre, lang...",
                            color = TextSecondary.copy(alpha = 0.8f),
                            fontSize = 14.sp,
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(color = TextPrimary, fontSize = 14.sp),
                        cursorBrush = SolidColor(CinemaCoral),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                if (trimmedQuery.length >= 2) onSearchOnline(trimmedQuery)
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_search_input"),
                    )
                }
                if (isSearchingOnline) {
                    CircularProgressIndicator(
                        color = AmberGold,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )
                } else if (searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = TextSecondary,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { onSearchQueryChange("") },
                    )
                }
            }
        }

        // 3. Horizontal Filter & Renamed Collection Pill Row (separate from movie grid!)
        item(key = "home_filter_pills") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filterChips, key = { it.id }) { spec ->
                    val selected = spec.id == activeFilter
                    Surface(
                        color = if (selected) ObsidianSurfaceHigh else ObsidianSurfaceContainer,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .border(
                                width = 1.dp,
                                color = if (selected) Color.White.copy(alpha = 0.45f) else ObsidianOutline.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(22.dp),
                            )
                            .clickable { onSelectFilter(spec.id) }
                            .testTag("filter_chip_${spec.id.lowercase().replace(" ", "_")}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = if (spec.dotLetter != null) 10.dp else 14.dp,
                                vertical = 8.dp,
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (spec.dotLetter != null) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(spec.dotColor.copy(alpha = 0.22f))
                                        .border(0.8.dp, spec.dotColor.copy(alpha = 0.7f), RoundedCornerShape(6.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = spec.dotLetter,
                                        color = spec.dotColor,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                }
                            }
                            Text(
                                text = spec.label,
                                color = if (selected) TextPrimary else TextSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // 4. Continue Watching (only when user has watched something)
        item(key = "continue_section") {
            AnimatedVisibility(visible = watchHistory.isNotEmpty() && trimmedQuery.isBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.section_continue_watching),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(watchHistory.take(10), key = { it.id }) { entry ->
                            ContinueWatchingCard(
                                entry = entry,
                                onClick = { onOpenHistory(entry) },
                            )
                        }
                    }
                }
            }
        }

        // 5. "New Releases" Widescreen Horizontal Shelf (matches reference screenshot!)
        if (showWideNewReleases) {
            item(key = "new_releases_wide") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "New Releases",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(newReleasesWide, key = { "wide_${it.id}" }) { item ->
                            WidescreenReleaseCard(
                                item = item,
                                onClick = { onOpenMedia(item) },
                            )
                        }
                    }
                }
            }
        }

        // 6. "Now playing" Header + Count (matches reference screenshot "1–30 of 866")
        item(key = "now_playing_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (activeFilter == "All" && trimmedQuery.isBlank()) {
                        if (isSeriesMode) "All Web Series" else "Now playing"
                    } else if (trimmedQuery.isNotBlank()) {
                        "Results for \"$trimmedQuery\""
                    } else {
                        activeChipLabel
                    },
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary,
                )
                if (filteredMedia.isNotEmpty()) {
                    Text(
                        text = "1–${filteredMedia.size} of ${filteredMedia.size}",
                        fontSize = 12.sp,
                        color = TextSecondary,
                    )
                }
            }
        }

        // 7. 3-Column Compact Portrait Poster Grid (matches reference screenshot!)
        if (gridRows3.isEmpty()) {
            item(key = "empty_catalog") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .border(1.dp, ObsidianOutline.copy(alpha = 0.6f), RoundedCornerShape(18.dp)),
                    color = ObsidianSurfaceContainer,
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val preview = if (LocalInspectionMode.current) {
                            painterResource(R.drawable.img_empty_catalog_1798180697081)
                        } else {
                            null
                        }
                        AsyncImage(
                            model = R.drawable.img_empty_catalog_1798180697081,
                            contentDescription = null,
                            placeholder = preview,
                            error = preview,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth(0.75f)
                                .height(140.dp)
                                .clip(RoundedCornerShape(14.dp)),
                        )
                        Text(
                            text = when {
                                baseItems.isEmpty() -> stringResource(R.string.empty_catalog_title)
                                trimmedQuery.isNotBlank() -> "No matches for \"$trimmedQuery\""
                                else -> "No $activeChipLabel titles yet"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                        Text(
                            text = when {
                                trimmedQuery.isNotBlank() -> "Tap Search Online to scan all catalogs for this movie or anime."
                                else -> "Tap Refresh to load the latest movies, anime, and series, or use Direct Play to stream any video URL."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = {
                                    if (trimmedQuery.length >= 2) onSearchOnline(trimmedQuery) else onSyncAll()
                                },
                                enabled = !isSyncingAll && !isSearchingOnline,
                                colors = ButtonDefaults.buttonColors(containerColor = CinemaCoral),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("empty_sync_button"),
                            ) {
                                Icon(
                                    imageVector = if (trimmedQuery.length >= 2) Icons.Rounded.Search else Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (trimmedQuery.length >= 2) "Search Online" else stringResource(R.string.action_sync_all))
                            }
                            OutlinedButton(
                                onClick = onOpenPlayUrl,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("empty_direct_play_button"),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Direct Play")
                            }
                        }
                    }
                }
            }
        } else {
            val shownRows = if (showExtraShelves) gridRows3.take(10) else gridRows3
            items(shownRows, key = { row -> "grid3_" + row.joinToString("_") { it.id } }) { triplet ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    triplet.forEach { item ->
                        CompactMovieGridCard(
                            item = item,
                            onClick = { onOpenMedia(item) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(3 - triplet.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // 8. Curated Horizontal Shelves Below the Main 3-Column Grid
        if (showExtraShelves) {
            if (topTenItems.isNotEmpty()) {
                item(key = "shelf_top10") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ShelfHeader(
                            title = "Top 10 Trending",
                            accent = CinemaCoral,
                            actionLabel = "See All",
                            onAction = { onSelectFilter("Top 10") },
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            itemsIndexed(topTenItems, key = { _, it -> "top_${it.id}" }) { idx, item ->
                                TopTenPosterCard(
                                    rank = idx + 1,
                                    item = item,
                                    onClick = { onOpenMedia(item) },
                                    onToggleBookmark = { onToggleBookmark(item) },
                                )
                            }
                        }
                    }
                }
            }

            if (banglaMovies.isNotEmpty()) {
                item(key = "shelf_bangla") {
                    HorizontalMediaShelf(
                        title = if (isSeriesMode) "Bangla Series" else "Bangla Movies",
                        accent = SkyBangla,
                        items = banglaMovies.take(14),
                        onSeeAll = { onSelectFilter("Bangla") },
                        onOpenMedia = onOpenMedia,
                        onToggleBookmark = onToggleBookmark,
                    )
                }
            }

            if (hindiMovies.isNotEmpty()) {
                item(key = "shelf_hindi") {
                    HorizontalMediaShelf(
                        title = if (isSeriesMode) "Hindi Web Series" else "Bollywood & Hindi",
                        accent = AmberGold,
                        items = hindiMovies.take(14),
                        onSeeAll = { onSelectFilter("Hindi") },
                        onOpenMedia = onOpenMedia,
                        onToggleBookmark = onToggleBookmark,
                    )
                }
            }

            if (englishMovies.isNotEmpty()) {
                item(key = "shelf_english") {
                    HorizontalMediaShelf(
                        title = if (isSeriesMode) "English TV Shows" else "Hollywood & English",
                        accent = EmeraldLive,
                        items = englishMovies.take(14),
                        onSeeAll = { onSelectFilter("English") },
                        onOpenMedia = onOpenMedia,
                        onToggleBookmark = onToggleBookmark,
                    )
                }
            }
        }
    }
}

@Composable
private fun ShelfHeader(
    title: String,
    accent: Color,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(17.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accent),
            )
            Text(
                text = title,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
            )
        }
        TextButton(onClick = onAction) {
            Text(actionLabel, color = accent, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun HorizontalMediaShelf(
    title: String,
    accent: Color,
    items: List<MediaItemEntity>,
    onSeeAll: () -> Unit,
    onOpenMedia: (MediaItemEntity) -> Unit,
    onToggleBookmark: (MediaItemEntity) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ShelfHeader(
            title = title,
            accent = accent,
            actionLabel = "See All",
            onAction = onSeeAll,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items, key = { "${title}_${it.id}" }) { item ->
                MediaPosterCard(
                    item = item,
                    onClick = { onOpenMedia(item) },
                    onToggleBookmark = { onToggleBookmark(item) },
                    modifier = Modifier.width(136.dp),
                )
            }
        }
    }
}
