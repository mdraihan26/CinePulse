package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.DeviceEnv
import com.example.ui.MainTab
import com.example.ui.MainViewModel
import com.example.ui.OverlayScreen
import com.example.ui.components.HiddenSourceIndexer
import com.example.ui.components.PlayDirectUrlDialog
import com.example.ui.screens.AnimeScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.StreamDetailScreen
import com.example.ui.screens.VideoPlayerScreen
import com.example.ui.theme.CinemaCoral
import com.example.ui.theme.CinemaCoralSoft
import com.example.ui.theme.CinePulseTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CinePulseTheme {
                CinePulseRoot(viewModel = viewModel)
            }
        }
    }
}

private data class NavDestination(
    val tab: MainTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val NAV_ITEMS = listOf(
    NavDestination(MainTab.MOVIE, R.string.nav_movie, Icons.Rounded.Movie, Icons.Outlined.Movie, "nav_movie"),
    NavDestination(MainTab.ANIME, R.string.nav_anime, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_anime"),
    NavDestination(MainTab.SERIES, R.string.nav_series, Icons.Rounded.Tv, Icons.Outlined.Tv, "nav_series"),
)

@Composable
private fun CinePulseRoot(viewModel: MainViewModel) {
    val context = LocalContext.current
    val mediaItems by viewModel.mediaItems.collectAsStateWithLifecycle()
    val bookmarkedItems by viewModel.bookmarkedItems.collectAsStateWithLifecycle()
    val watchHistory by viewModel.watchHistory.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val activeFilter by viewModel.activeFilter.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val isSyncingAll by viewModel.isSyncingAll.collectAsStateWithLifecycle()
    val isSearchingOnline by viewModel.isSearchingOnline.collectAsStateWithLifecycle()
    val overlayStack by viewModel.overlayStack.collectAsStateWithLifecycle()
    val showLibrarySheet by viewModel.showLibrarySheet.collectAsStateWithLifecycle()
    val showPlayUrlDialog by viewModel.showPlayUrlDialog.collectAsStateWithLifecycle()
    val hiddenIndexTask by viewModel.hiddenIndexTask.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    // Zero-permission Android document picker for playing local phone videos right inside CinePulse
    val localVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (_: SecurityException) {
                // Provider may not support persistable permissions; still plays for this session
            }
            val fileName = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')
                ?.replace('_', ' ')
                ?: "Local Video"
            viewModel.openLocalVideo(uri.toString(), fileName)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        if (overlayStack.isEmpty() && !DeviceEnv.isEmulator()) {
            hiddenIndexTask?.let { task ->
                HiddenSourceIndexer(
                    sourceId = task.sourceId,
                    targetUrl = task.url,
                    onHarvested = { sId, pageUrl, json ->
                        viewModel.ingestHarvestedItems(sId, pageUrl, json)
                    },
                    onFinished = viewModel::clearHiddenIndexTask,
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (useRail && overlayStack.isEmpty()) {
                    NavigationRail(
                        containerColor = ObsidianSurface,
                        contentColor = TextPrimary,
                        modifier = Modifier
                            .fillMaxHeight()
                            .statusBarsPadding()
                            .navigationBarsPadding(),
                    ) {
                        NAV_ITEMS.forEach { dest ->
                            val selected = selectedTab == dest.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CinemaCoral,
                                    selectedTextColor = TextPrimary,
                                    indicatorColor = CinemaCoralSoft,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }

                Scaffold(
                    containerColor = ObsidianBg,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (!useRail && overlayStack.isEmpty()) {
                            NavigationBar(
                                containerColor = ObsidianSurface,
                                tonalElevation = 0.dp,
                            ) {
                                NAV_ITEMS.forEach { dest ->
                                    val selected = selectedTab == dest.tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(dest.tab) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = stringResource(dest.labelRes),
                                            )
                                        },
                                        label = { Text(stringResource(dest.labelRes)) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = CinemaCoral,
                                            selectedTextColor = TextPrimary,
                                            indicatorColor = CinemaCoralSoft,
                                            unselectedIconColor = TextSecondary,
                                            unselectedTextColor = TextSecondary,
                                        ),
                                        modifier = Modifier.testTag(dest.testTag),
                                    )
                                }
                            }
                        }
                    },
                ) { innerPadding ->
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "tab_content",
                    ) { tab ->
                        when (tab) {
                            MainTab.MOVIE -> HomeScreen(
                                mediaItems = mediaItems,
                                watchHistory = watchHistory,
                                activeFilter = activeFilter,
                                searchQuery = searchQuery,
                                isSearchingOnline = isSearchingOnline,
                                isSyncingAll = isSyncingAll,
                                adShieldEnabled = settings.adShieldEnabled,
                                catalogMode = "Movie",
                                onOpenLibrary = { viewModel.setShowLibrarySheet(true) },
                                onSelectFilter = viewModel::setFilter,
                                onSearchQueryChange = viewModel::setSearchQuery,
                                onSearchOnline = viewModel::searchAllSourcesOnline,
                                onSyncAll = { viewModel.syncAllSources(silent = false) },
                                onOpenPlayUrl = { viewModel.setShowPlayUrlDialog(true) },
                                onPickLocalVideo = { localVideoPicker.launch(arrayOf("video/*")) },
                                onOpenMedia = viewModel::openMediaItem,
                                onToggleBookmark = viewModel::toggleBookmark,
                                onOpenHistory = viewModel::openHistoryItem,
                                contentPadding = innerPadding,
                            )

                            MainTab.ANIME -> AnimeScreen(
                                mediaItems = mediaItems,
                                isSyncing = isSyncingAll || hiddenIndexTask?.sourceId == com.example.data.DefaultSources.PRIMARY_ANIME_SOURCE_ID,
                                onRefreshAnime = viewModel::refreshAnimeCatalog,
                                onOpenMedia = viewModel::openMediaItem,
                                onToggleBookmark = viewModel::toggleBookmark,
                                onOpenLibrary = { viewModel.setShowLibrarySheet(true) },
                                contentPadding = innerPadding,
                            )

                            MainTab.SERIES -> HomeScreen(
                                mediaItems = mediaItems,
                                watchHistory = watchHistory,
                                activeFilter = activeFilter,
                                searchQuery = searchQuery,
                                isSearchingOnline = isSearchingOnline,
                                isSyncingAll = isSyncingAll,
                                adShieldEnabled = settings.adShieldEnabled,
                                catalogMode = "Series",
                                onOpenLibrary = { viewModel.setShowLibrarySheet(true) },
                                onSelectFilter = viewModel::setFilter,
                                onSearchQueryChange = viewModel::setSearchQuery,
                                onSearchOnline = viewModel::searchAllSourcesOnline,
                                onSyncAll = { viewModel.syncAllSources(silent = false) },
                                onOpenPlayUrl = { viewModel.setShowPlayUrlDialog(true) },
                                onPickLocalVideo = { localVideoPicker.launch(arrayOf("video/*")) },
                                onOpenMedia = viewModel::openMediaItem,
                                onToggleBookmark = viewModel::toggleBookmark,
                                onOpenHistory = viewModel::openHistoryItem,
                                contentPadding = innerPadding,
                            )
                        }
                    }
                }
            }
        }

        // Dismissible My List / History overlay accessible from all 3 tabs
        if (showLibrarySheet && overlayStack.isEmpty()) {
            BackHandler { viewModel.setShowLibrarySheet(false) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBg)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                LibraryScreen(
                    bookmarkedItems = bookmarkedItems,
                    watchHistory = watchHistory,
                    onOpenMedia = { item ->
                        viewModel.setShowLibrarySheet(false)
                        viewModel.openMediaItem(item)
                    },
                    onToggleBookmark = viewModel::toggleBookmark,
                    onOpenHistory = { entry ->
                        viewModel.setShowLibrarySheet(false)
                        viewModel.openHistoryItem(entry)
                    },
                    onRemoveHistory = viewModel::removeHistoryItem,
                    onClearHistory = viewModel::clearHistory,
                    onClose = { viewModel.setShowLibrarySheet(false) },
                    contentPadding = PaddingValues(0.dp),
                )
            }
        }

        // 100% Native In-App Overlays: StreamDetailScreen & Fullscreen ExoPlayer Cinema Player
        val topOverlay = overlayStack.lastOrNull()
        if (topOverlay != null) {
            when (topOverlay) {
                is OverlayScreen.Detail -> {
                    val related = remember(mediaItems, topOverlay.pageUrl, topOverlay.categoryTag, topOverlay.languageTag) {
                        mediaItems.filter { item ->
                            item.pageUrl != topOverlay.pageUrl && (
                                item.category.equals(topOverlay.categoryTag, ignoreCase = true) ||
                                    (topOverlay.languageTag.isNotBlank() && item.languageTag.equals(topOverlay.languageTag, ignoreCase = true))
                                )
                        }.take(12)
                    }
                    StreamDetailScreen(
                        initialTitle = topOverlay.title,
                        initialPageUrl = topOverlay.pageUrl,
                        allSourcePageUrls = topOverlay.allSourcePageUrls,
                        initialPosterUrl = topOverlay.posterUrl,
                        sourceName = topOverlay.sourceName,
                        languageTag = topOverlay.languageTag,
                        qualityTag = topOverlay.qualityTag,
                        yearTag = topOverlay.yearTag,
                        categoryTag = topOverlay.categoryTag,
                        adShieldEnabled = settings.adShieldEnabled,
                        relatedItems = related,
                        onClose = viewModel::popOverlay,
                        onLaunchNativePlayer = { streamUrl, title, pageUrl, posterUrl, sName, referer, ua, servers, selectedIdx ->
                            viewModel.openPlayer(
                                streamUrl = streamUrl,
                                title = title,
                                pageUrl = pageUrl,
                                posterUrl = posterUrl,
                                sourceName = sName,
                                referer = referer,
                                userAgent = ua,
                                servers = servers,
                                initialServerIndex = selectedIdx,
                            )
                        },
                        onOpenRelated = { item ->
                            viewModel.popOverlay()
                            viewModel.openMediaItem(item)
                        },
                        onToggleRelatedBookmark = viewModel::toggleBookmark,
                        onToggleBookmark = viewModel::bookmarkWebPage,
                        checkIsBookmarked = viewModel::isPageBookmarked,
                        onMessage = viewModel::emitToast,
                    )
                }

                is OverlayScreen.Player -> VideoPlayerScreen(
                    streamUrl = topOverlay.streamUrl,
                    title = topOverlay.title,
                    pageUrl = topOverlay.pageUrl,
                    posterUrl = topOverlay.posterUrl,
                    sourceName = topOverlay.sourceName,
                    referer = topOverlay.referer,
                    userAgent = topOverlay.userAgent,
                    servers = topOverlay.servers,
                    initialServerIndex = topOverlay.initialServerIndex,
                    onClose = viewModel::popOverlay,
                    onFallbackToBrowser = {
                        viewModel.openInAppStreamDetailFallback(
                            pageUrl = topOverlay.pageUrl.ifBlank { topOverlay.streamUrl },
                            title = topOverlay.title,
                            posterUrl = topOverlay.posterUrl,
                            sourceName = topOverlay.sourceName,
                        )
                    },
                    loadInitialPositionMs = viewModel::getSavedPositionMs,
                    onSaveProgress = { pos, dur ->
                        viewModel.saveWatchProgress(
                            title = topOverlay.title,
                            pageUrl = topOverlay.pageUrl,
                            streamUrl = topOverlay.streamUrl,
                            posterUrl = topOverlay.posterUrl,
                            sourceName = topOverlay.sourceName,
                            referer = topOverlay.referer,
                            positionMs = pos,
                            durationMs = dur,
                        )
                    },
                )
            }
        }

        if (showPlayUrlDialog) {
            PlayDirectUrlDialog(
                onDismiss = { viewModel.setShowPlayUrlDialog(false) },
                onPlay = { url, title -> viewModel.openDirectUrl(url, title) },
                onPickLocalVideo = { localVideoPicker.launch(arrayOf("video/*")) },
            )
        }
    }
}
