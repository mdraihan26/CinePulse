package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.MediaItemEntity
import com.example.data.SourceSyncEngine
import com.example.data.WatchHistoryEntity
import com.example.ui.components.CinemaPosterImage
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
import com.example.ui.theme.RoseAnime
import com.example.ui.theme.SkyBangla
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private val HOME_FILTERS = listOf("All", "Top 10", "4K", "Hindi", "Anime", "Bangla", "English", "Series", "New")

@Composable
fun HomeScreen(
    mediaItems: List<MediaItemEntity>,
    watchHistory: List<WatchHistoryEntity>,
    activeFilter: String,
    isSyncingAll: Boolean,
    adShieldEnabled: Boolean,
    onSelectFilter: (String) -> Unit,
    onSyncAll: () -> Unit,
    onOpenPlayUrl: () -> Unit,
    onPickLocalVideo: () -> Unit,
    onOpenMedia: (MediaItemEntity) -> Unit,
    onToggleBookmark: (MediaItemEntity) -> Unit,
    onOpenHistory: (WatchHistoryEntity) -> Unit,
    contentPadding: PaddingValues,
) {
    val baseItems = mediaItems

    val topTenItems = remember(baseItems) {
        baseItems
            .sortedWith(compareByDescending<MediaItemEntity> { it.isNew }.thenByDescending { it.qualityTag.contains("4K") || it.qualityTag.contains("1080p") }.thenByDescending { it.discoveredAt })
            .take(10)
    }

    val hindiMovies = remember(baseItems) {
        baseItems.filter {
            it.languageTag.equals("Hindi", true) ||
                it.languageTag.equals("Dual Audio", true) ||
                it.title.contains("Hindi", true) ||
                it.sourceId == "india4movies"
        }.take(16)
    }

    val animeItems = remember(baseItems) {
        baseItems.filter {
            it.category.equals("Anime", true) ||
                it.sourceId == "animedekho" ||
                it.title.contains("Anime", true)
        }.take(16)
    }

    val banglaMovies = remember(baseItems) {
        baseItems.filter {
            it.languageTag.equals("Bangla", true) ||
                it.sourceId == "movielinkbd" ||
                it.title.contains("Bangla", true) ||
                it.title.contains("Bengali", true)
        }.take(16)
    }

    val englishMovies = remember(baseItems) {
        baseItems.filter {
            it.languageTag.equals("English", true) ||
                it.languageTag.equals("Dual Audio", true) ||
                it.title.contains("English", true) ||
                it.title.contains("Hollywood", true)
        }.take(16)
    }

    val seriesItems = remember(baseItems) {
        baseItems.filter {
            it.category.equals("Series", true) ||
                it.title.contains("Season", true) ||
                it.title.contains("Episode", true) ||
                it.title.contains("Series", true)
        }.take(16)
    }

    val fourKItems = remember(baseItems) {
        baseItems.filter {
            it.qualityTag.equals("4K", true) ||
                it.title.contains("4K", true) ||
                it.title.contains("2160p", true) ||
                it.sourceId == "4khdhub"
        }.take(24)
    }

    val newReleasesWide = remember(baseItems) { baseItems.take(10) }

    val filteredMedia = remember(baseItems, activeFilter) {
        when (activeFilter) {
            "Top 10" -> topTenItems
            "4K" -> fourKItems
            "Hindi" -> hindiMovies
            "Anime" -> animeItems
            "Bangla" -> banglaMovies
            "English" -> englishMovies
            "Series" -> seriesItems
            "New" -> baseItems.filter { it.isNew }
            else -> baseItems
        }
    }

    val pairRows = remember(filteredMedia) { filteredMedia.chunked(2) }
    val newCount = remember(mediaItems) { mediaItems.count { it.isNew } }
    val showCategorizedShelves = activeFilter == "All" && baseItems.isNotEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .testTag("home_screen_list"),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Netflix-style Featured Spotlight Hero Header
        item(key = "hero") {
            val featured = remember(topTenItems) { topTenItems.firstOrNull() }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (featured != null) 316.dp else 248.dp),
            ) {
                if (featured != null) {
                    CinemaPosterImage(
                        posterUrl = featured.posterUrl,
                        sourcePageUrl = featured.pageUrl,
                        category = featured.category,
                        contentDescription = featured.title,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    val preview = if (LocalInspectionMode.current) {
                        painterResource(R.drawable.img_hero_cinema_1798180699659)
                    } else {
                        null
                    }
                    AsyncImage(
                        model = R.drawable.img_hero_cinema_1798180699659,
                        contentDescription = null,
                        placeholder = preview,
                        error = preview,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    ObsidianBg.copy(alpha = 0.62f),
                                    ObsidianBg.copy(alpha = 0.22f),
                                    ObsidianBg.copy(alpha = 0.8f),
                                    ObsidianBg,
                                ),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Top brand bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                            Column {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                                if (adShieldEnabled) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Shield,
                                            contentDescription = null,
                                            tint = EmeraldLive,
                                            modifier = Modifier.size(11.dp),
                                        )
                                        Text(
                                            text = "In-App Shield ON",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EmeraldLive,
                                        )
                                    }
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onPickLocalVideo,
                                modifier = Modifier.testTag("home_local_video_button"),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(ObsidianSurfaceContainer.copy(alpha = 0.85f))
                                        .border(1.dp, ObsidianOutline, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FolderOpen,
                                        contentDescription = "Play phone video",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            IconButton(
                                onClick = onOpenPlayUrl,
                                modifier = Modifier.testTag("home_play_url_button"),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(ObsidianSurfaceContainer.copy(alpha = 0.85f))
                                        .border(1.dp, ObsidianOutline, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Link,
                                        contentDescription = stringResource(R.string.action_play_url),
                                        tint = TextPrimary,
                                        modifier = Modifier.size(18.dp),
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
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(CinemaCoral.copy(alpha = 0.92f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isSyncingAll) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = TextPrimary,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = stringResource(R.string.action_sync_all),
                                            tint = TextPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Bottom hero content: Netflix spotlight when indexed items exist
                    val featuredItem = remember(topTenItems) { topTenItems.firstOrNull() }
                    if (featuredItem != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                HeroBadge(text = "FEATURED", color = CinemaCoral)
                                HeroBadge(text = featuredItem.category.uppercase(), color = RoseAnime)
                                if (featuredItem.languageTag.isNotBlank()) {
                                    HeroBadge(text = featuredItem.languageTag.uppercase(), color = SkyBangla)
                                }
                                if (featuredItem.qualityTag.isNotBlank()) {
                                    HeroBadge(text = featuredItem.qualityTag, color = AmberGold)
                                }
                            }
                            Text(
                                text = remember(featuredItem.title) { SourceSyncEngine.displayTitle(featuredItem.title) },
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${featuredItem.category}  •  Auto Best Server",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = { onOpenMedia(featuredItem) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CinemaCoral,
                                        contentColor = TextPrimary,
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("hero_featured_play_button"),
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Play", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { onToggleBookmark(featuredItem) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("hero_featured_mylist_button"),
                                ) {
                                    Icon(
                                        imageVector = if (featuredItem.isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                        contentDescription = null,
                                        tint = if (featuredItem.isBookmarked) AmberGold else TextPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(if (featuredItem.isBookmarked) "Saved" else "My List", color = TextPrimary)
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                HeroBadge(text = "TOP 10", color = CinemaCoral)
                                HeroBadge(text = "HINDI", color = AmberGold)
                                HeroBadge(text = "ANIME", color = RoseAnime)
                                HeroBadge(text = "BANGLA", color = SkyBangla)
                                HeroBadge(text = "ENGLISH", color = EmeraldLive)
                            }
                            Text(
                                text = "Stream everything right here.",
                                style = MaterialTheme.typography.headlineLarge,
                                color = TextPrimary,
                            )
                            Text(
                                text = "Movies, Anime & Web Series • Auto Best Server",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                    }
                }
            }
        }

        // Category Tag Chips
        item(key = "filters") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(HOME_FILTERS) { filter ->
                    val selected = filter == activeFilter
                    val label = when {
                        filter == "New" && newCount > 0 -> "New ($newCount)"
                        filter == "Top 10" -> "Top 10"
                        else -> filter
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFilter(filter) },
                        label = { Text(text = label, style = MaterialTheme.typography.labelLarge) },
                        leadingIcon = if (filter == "Top 10") {
                            {
                                Icon(
                                    Icons.Rounded.Whatshot,
                                    contentDescription = null,
                                    tint = if (selected) TextPrimary else CinemaCoral,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CinemaCoral,
                            selectedLabelColor = TextPrimary,
                            containerColor = ObsidianSurfaceContainer,
                            labelColor = TextSecondary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = ObsidianOutline,
                            selectedBorderColor = CinemaCoral,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("filter_chip_${filter.lowercase().replace(" ", "_")}"),
                    )
                }
            }
        }

        // Continue Watching Shelf
        item(key = "continue_section") {
            AnimatedVisibility(visible = watchHistory.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.section_continue_watching),
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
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

        // Curated Horizontal Shelves (New Releases widescreen, Top 10, Hindi, Anime, Bangla, English, Series)
        if (showCategorizedShelves) {
            if (newReleasesWide.isNotEmpty()) {
                item(key = "shelf_new_wide") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ShelfHeader(
                            title = "New Releases",
                            accent = AmberGold,
                            actionLabel = "See All",
                            onAction = { onSelectFilter("New") },
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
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

            if (topTenItems.isNotEmpty()) {
                item(key = "shelf_top10") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ShelfHeader(
                            title = "Top 10 Movies & Shows",
                            accent = CinemaCoral,
                            actionLabel = "See All",
                            onAction = { onSelectFilter("Top 10") },
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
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

            if (hindiMovies.isNotEmpty()) {
                item(key = "shelf_hindi") {
                    HorizontalMediaShelf(
                        title = "Hindi Movies",
                        accent = AmberGold,
                        items = hindiMovies,
                        onSeeAll = { onSelectFilter("Hindi") },
                        onOpenMedia = onOpenMedia,
                        onToggleBookmark = onToggleBookmark,
                    )
                }
            }

            if (animeItems.isNotEmpty()) {
                item(key = "shelf_anime") {
                    HorizontalMediaShelf(
                        title = "Anime Zone",
                        accent = RoseAnime,
                        items = animeItems,
                        onSeeAll = { onSelectFilter("Anime") },
                        onOpenMedia = onOpenMedia,
                        onToggleBookmark = onToggleBookmark,
                    )
                }
            }

            if (banglaMovies.isNotEmpty()) {
                item(key = "shelf_bangla") {
                    HorizontalMediaShelf(
                        title = "Bangla Movies",
                        accent = SkyBangla,
                        items = banglaMovies,
                        onSeeAll = { onSelectFilter("Bangla") },
                        onOpenMedia = onOpenMedia,
                        onToggleBookmark = onToggleBookmark,
                    )
                }
            }

            if (englishMovies.isNotEmpty()) {
                item(key = "shelf_english") {
                    HorizontalMediaShelf(
                        title = "English Movies",
                        accent = EmeraldLive,
                        items = englishMovies,
                        onSeeAll = { onSelectFilter("English") },
                        onOpenMedia = onOpenMedia,
                        onToggleBookmark = onToggleBookmark,
                    )
                }
            }

            if (seriesItems.isNotEmpty()) {
                item(key = "shelf_series") {
                    HorizontalMediaShelf(
                        title = "Web Series & Shows",
                        accent = CinemaCoral,
                        items = seriesItems,
                        onSeeAll = { onSelectFilter("Series") },
                        onOpenMedia = onOpenMedia,
                        onToggleBookmark = onToggleBookmark,
                    )
                }
            }
        }

        // Latest From Your Sources Header
        item(key = "latest_header") {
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
                    Text(
                        text = when (activeFilter) {
                            "Top 10" -> "Top 10 Trending"
                            "All" -> stringResource(R.string.section_latest_releases)
                            else -> "$activeFilter Collection"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                }
                if (filteredMedia.isNotEmpty()) {
                    Text(
                        text = "${filteredMedia.size} items",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                    )
                }
            }
        }

        // Media Grid Rows or Friendly Empty State
        if (pairRows.isEmpty()) {
            item(key = "empty_catalog") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .border(1.dp, ObsidianOutline.copy(alpha = 0.6f), RoundedCornerShape(20.dp)),
                    color = ObsidianSurfaceContainer,
                    shape = RoundedCornerShape(20.dp),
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
                                .height(145.dp)
                                .clip(RoundedCornerShape(16.dp)),
                        )
                        Text(
                            text = if (mediaItems.isEmpty()) {
                                stringResource(R.string.empty_catalog_title)
                            } else {
                                "No $activeFilter titles yet"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                        )
                        Text(
                            text = if (mediaItems.isEmpty()) {
                                "Tap Refresh to load the latest movies, anime, and web series, or use Direct Play to stream any video URL or phone video right now."
                            } else {
                                "Tap Refresh to load more $activeFilter titles."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = onSyncAll,
                                enabled = !isSyncingAll,
                                colors = ButtonDefaults.buttonColors(containerColor = CinemaCoral),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("empty_sync_button"),
                            ) {
                                if (isSyncingAll) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = TextPrimary,
                                    )
                                } else {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(if (isSyncingAll) "Syncing…" else stringResource(R.string.action_sync_all))
                            }
                            OutlinedButton(
                                onClick = onOpenPlayUrl,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("empty_direct_play_button"),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Direct Play")
                            }
                        }
                    }
                }
            }
        } else {
            items(pairRows, key = { row -> row.joinToString("_") { it.id } }) { pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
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
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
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
            .padding(horizontal = 20.dp),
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
                    .height(18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accent),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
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
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { "${title}_${it.id}" }) { item ->
                MediaPosterCard(
                    item = item,
                    onClick = { onOpenMedia(item) },
                    onToggleBookmark = { onToggleBookmark(item) },
                    modifier = Modifier.width(142.dp),
                )
            }
        }
    }
}

@Composable
private fun HeroBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.2f))
            .border(0.8.dp, color.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
        )
    }
}
