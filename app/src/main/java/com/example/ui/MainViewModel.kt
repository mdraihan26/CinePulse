package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.CinePulseApp
import com.example.data.CinePulseRepository
import com.example.data.DeviceEnv
import com.example.data.MediaItemEntity
import com.example.data.ResolvedStream
import com.example.data.SourceSiteEntity
import com.example.data.SourceSyncEngine
import com.example.data.SourceSyncWorker
import com.example.data.UrlSecurity
import com.example.data.UserSettings
import com.example.data.WatchHistoryEntity
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class MainTab {
    MOVIE,
    ANIME,
    SERIES,
}

data class BackgroundIndexTask(
    val sourceId: String,
    val url: String,
    val sourceName: String,
)

sealed interface OverlayScreen {
    data class Detail(
        val title: String,
        val pageUrl: String,
        val allSourcePageUrls: List<String> = emptyList(),
        val posterUrl: String = "",
        val sourceName: String = "",
        val languageTag: String = "",
        val qualityTag: String = "",
        val yearTag: String = "",
        val categoryTag: String = "Movie",
    ) : OverlayScreen

    data class Player(
        val streamUrl: String,
        val title: String,
        val pageUrl: String = "",
        val posterUrl: String = "",
        val sourceName: String = "",
        val referer: String = "",
        val userAgent: String = SourceSyncEngine.MOBILE_USER_AGENT,
        val servers: List<ResolvedStream> = emptyList(),
        val initialServerIndex: Int = 0,
    ) : OverlayScreen
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as CinePulseApp
    private val repository: CinePulseRepository = app.repository

    val sources: StateFlow<List<SourceSiteEntity>> = repository.sources
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val rawMediaItems: StateFlow<List<MediaItemEntity>> = repository.mediaItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Unified, deduplicated catalog: every movie, anime, and web series appears ONCE ("1 ta 1ta kore"),
     * keeping the cleanest title, best poster URL, highest quality badge, and bookmark flag.
     */
    val mediaItems: StateFlow<List<MediaItemEntity>> = repository.mediaItems
        .map { items -> deduplicateCatalog(items) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bookmarkedItems: StateFlow<List<MediaItemEntity>> = repository.bookmarkedItems
        .map { items -> deduplicateCatalog(items) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val watchHistory: StateFlow<List<WatchHistoryEntity>> = repository.watchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<UserSettings> = repository.settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    private val _selectedTab = MutableStateFlow(MainTab.MOVIE)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _showLibrarySheet = MutableStateFlow(false)
    val showLibrarySheet: StateFlow<Boolean> = _showLibrarySheet.asStateFlow()

    private val _activeFilter = MutableStateFlow("All")
    val activeFilter: StateFlow<String> = _activeFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isSyncingAll = MutableStateFlow(false)
    val isSyncingAll: StateFlow<Boolean> = _isSyncingAll.asStateFlow()

    private val _isSearchingOnline = MutableStateFlow(false)
    val isSearchingOnline: StateFlow<Boolean> = _isSearchingOnline.asStateFlow()

    private val _overlayStack = MutableStateFlow<List<OverlayScreen>>(emptyList())
    val overlayStack: StateFlow<List<OverlayScreen>> = _overlayStack.asStateFlow()

    private val _showPlayUrlDialog = MutableStateFlow(false)
    val showPlayUrlDialog: StateFlow<Boolean> = _showPlayUrlDialog.asStateFlow()

    private val _hiddenIndexTask = MutableStateFlow<BackgroundIndexTask?>(null)
    val hiddenIndexTask: StateFlow<BackgroundIndexTask?> = _hiddenIndexTask.asStateFlow()

    private val pendingSilentQueue = ArrayDeque<BackgroundIndexTask>()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage = _toastMessage.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.ensureDefaultSourcesSeeded()
            syncAllSources(silent = true)
        }
    }

    private fun deduplicateCatalog(items: List<MediaItemEntity>): List<MediaItemEntity> {
        if (items.isEmpty()) return emptyList()
        val grouped = LinkedHashMap<String, MediaItemEntity>()
        items.forEach { item ->
            if (SourceSyncEngine.isPlatformLogoTitle(item.title)) return@forEach
            val key = SourceSyncEngine.normalizeTitleKey(item.title)
            val existing = grouped[key]
            if (existing == null) {
                grouped[key] = item
            } else {
                val pickNew = when {
                    existing.posterUrl.isBlank() && item.posterUrl.isNotBlank() -> true
                    existing.category != "Anime" && item.category == "Anime" -> true
                    qualityRank(item.qualityTag) > qualityRank(existing.qualityTag) &&
                        (item.posterUrl.isNotBlank() || existing.posterUrl.isBlank()) -> true
                    else -> false
                }
                val winner = if (pickNew) item else existing
                grouped[key] = winner.copy(
                    posterUrl = winner.posterUrl.ifBlank { if (pickNew) existing.posterUrl else item.posterUrl },
                    yearTag = winner.yearTag.ifBlank { if (pickNew) existing.yearTag else item.yearTag },
                    qualityTag = if (qualityRank(item.qualityTag) >= qualityRank(existing.qualityTag)) {
                        item.qualityTag.ifBlank { existing.qualityTag }
                    } else {
                        existing.qualityTag
                    },
                    isBookmarked = existing.isBookmarked || item.isBookmarked,
                    isNew = existing.isNew || item.isNew,
                    discoveredAt = maxOf(existing.discoveredAt, item.discoveredAt),
                )
            }
        }
        return grouped.values.sortedWith(
            compareByDescending<MediaItemEntity> { it.posterUrl.isNotBlank() }
                .thenByDescending { it.discoveredAt },
        )
    }

    private fun qualityRank(tag: String): Int = when (tag.uppercase()) {
        "4K" -> 5
        "1080P" -> 4
        "BLURAY", "WEB-DL" -> 3
        "720P", "HD" -> 2
        "480P" -> 1
        else -> 0
    }

    private fun collectMatchingSourceUrls(title: String, primaryPageUrl: String): List<String> {
        val targetKey = SourceSyncEngine.normalizeTitleKey(title)
        val matches = rawMediaItems.value
            .filter { SourceSyncEngine.normalizeTitleKey(it.title) == targetKey }
            .sortedByDescending { if (it.posterUrl.isNotBlank()) 1 else 0 }
            .map { it.pageUrl }
        return (listOf(primaryPageUrl) + matches).distinct().take(4)
    }

    fun selectTab(tab: MainTab) {
        if (_selectedTab.value != tab) {
            _activeFilter.value = "All"
        }
        _selectedTab.value = tab
        if (tab == MainTab.ANIME && mediaItems.value.none {
                it.sourceId == com.example.data.DefaultSources.PRIMARY_ANIME_SOURCE_ID || it.category.equals("Anime", true)
            }
        ) {
            refreshAnimeCatalog()
        }
    }

    fun setShowLibrarySheet(show: Boolean) {
        _showLibrarySheet.value = show
    }

    fun setFilter(filter: String) {
        _activeFilter.value = filter
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setShowPlayUrlDialog(show: Boolean) {
        _showPlayUrlDialog.value = show
    }

    /**
     * Always opens the Netflix-style Movie/Anime/Series Details screen first.
     * Collects ALL matching backend source URLs for this title so Auto (Best) server
     * picks the fastest, highest-quality server across everything behind the scenes!
     */
    fun openMediaItem(item: MediaItemEntity) {
        viewModelScope.launch {
            repository.markMediaOpened(item)
        }
        val allUrls = collectMatchingSourceUrls(item.title, item.pageUrl)
        val resolvedCategory = when {
            item.sourceId == com.example.data.DefaultSources.PRIMARY_ANIME_SOURCE_ID ||
                item.category.equals("Anime", true) ||
                item.pageUrl.contains("yomi.", true) -> "Anime"
            item.category.equals("Series", true) ||
                item.pageUrl.contains("/series/", true) ||
                item.pageUrl.contains("/tv/", true) ||
                Regex("(?i)\\b(season\\s*\\d*|s\\d{1,2}\\s*(ep|e)\\d{1,2}|web[- ]?series|complete season)\\b").containsMatchIn(item.title) -> "Series"
            else -> "Movie"
        }
        pushOverlay(
            OverlayScreen.Detail(
                title = item.title,
                pageUrl = item.pageUrl,
                allSourcePageUrls = allUrls,
                posterUrl = item.posterUrl,
                sourceName = "",
                languageTag = item.languageTag,
                qualityTag = item.qualityTag,
                yearTag = item.yearTag,
                categoryTag = resolvedCategory,
            ),
        )
    }

    /**
     * Searches all enabled backend sources concurrently without showing any website name.
     */
    fun searchAllSourcesOnline(query: String) {
        val clean = query.trim()
        if (clean.length < 2 || _isSearchingOnline.value) return
        viewModelScope.launch {
            _isSearchingOnline.value = true
            emitToast("Searching movies & anime…")
            val enabled = sources.value.filter { it.isEnabled }
            val addedTotal = coroutineScope {
                enabled.map { src ->
                    async {
                        val outcome = SourceSyncEngine.searchSource(src, clean)
                        if (outcome.extractedItems.isNotEmpty()) {
                            repository.persistHarvestedItemsFromBrowser(src.id, outcome.extractedItems)
                        } else {
                            0
                        }
                    }
                }.awaitAll().sum()
            }
            _isSearchingOnline.value = false
            emitToast(
                if (addedTotal > 0) "Found $addedTotal new titles"
                else "Search complete",
            )
        }
    }

    fun openHistoryItem(entry: WatchHistoryEntity) {
        val isLocal = entry.streamUrl.startsWith("content://")
        if (isLocal) {
            openPlayer(
                streamUrl = entry.streamUrl,
                title = entry.title,
                pageUrl = entry.pageUrl,
                posterUrl = entry.posterUrl,
                sourceName = "Phone Video",
                referer = entry.referer,
            )
        } else if (UrlSecurity.isSafeHttpUrl(entry.pageUrl)) {
            val allUrls = collectMatchingSourceUrls(entry.title, entry.pageUrl)
            pushOverlay(
                OverlayScreen.Detail(
                    title = entry.title,
                    pageUrl = entry.pageUrl,
                    allSourcePageUrls = allUrls,
                    posterUrl = entry.posterUrl,
                    sourceName = "",
                ),
            )
        } else if (UrlSecurity.isSafeHttpUrl(entry.streamUrl)) {
            openPlayer(
                streamUrl = entry.streamUrl,
                title = entry.title,
                pageUrl = entry.pageUrl,
                posterUrl = entry.posterUrl,
                sourceName = "",
                referer = entry.referer,
            )
        }
    }

    fun openDirectUrl(rawUrl: String, title: String = "Direct Stream") {
        val safeUrl = UrlSecurity.normalizeAndValidateHttpUrl(rawUrl)
        if (safeUrl == null) {
            emitToast("Please enter a valid http:// or https:// link")
            return
        }
        _showPlayUrlDialog.value = false
        if (UrlSecurity.isDirectVideoStreamUrl(safeUrl)) {
            openPlayer(
                streamUrl = safeUrl,
                title = title.ifBlank { "Direct Stream" },
                pageUrl = safeUrl,
                sourceName = "Direct HD",
                referer = UrlSecurity.extractOrigin(safeUrl),
            )
        } else {
            pushOverlay(
                OverlayScreen.Detail(
                    title = title.ifBlank { "Now Streaming" },
                    pageUrl = safeUrl,
                    allSourcePageUrls = listOf(safeUrl),
                    sourceName = "",
                ),
            )
        }
    }

    fun openPlayer(
        streamUrl: String,
        title: String,
        pageUrl: String = "",
        posterUrl: String = "",
        sourceName: String = "",
        referer: String = "",
        userAgent: String = SourceSyncEngine.MOBILE_USER_AGENT,
        servers: List<ResolvedStream> = emptyList(),
        initialServerIndex: Int = 0,
    ) {
        val isLocal = streamUrl.startsWith("content://")
        val target = if (isLocal) streamUrl else UrlSecurity.normalizeAndValidateHttpUrl(streamUrl)
        if (target == null) {
            emitToast("Unsupported stream link")
            return
        }
        pushOverlay(
            OverlayScreen.Player(
                streamUrl = target,
                title = title.ifBlank { "Now Playing" },
                pageUrl = pageUrl,
                posterUrl = posterUrl,
                sourceName = if (isLocal) "Phone Video" else sourceName.ifBlank { "HD Stream" },
                referer = referer,
                userAgent = userAgent,
                servers = servers,
                initialServerIndex = initialServerIndex,
            ),
        )
    }

    fun openLocalVideo(uriString: String, title: String) {
        if (!uriString.startsWith("content://")) return
        openPlayer(
            streamUrl = uriString,
            title = title.ifBlank { "Local Video" },
            pageUrl = uriString,
            sourceName = "Phone Video",
        )
    }

    fun openInAppStreamDetailFallback(pageUrl: String, title: String, posterUrl: String, sourceName: String) {
        val safeUrl = UrlSecurity.normalizeAndValidateHttpUrl(pageUrl) ?: return
        popOverlay()
        val allUrls = collectMatchingSourceUrls(title, safeUrl)
        pushOverlay(
            OverlayScreen.Detail(
                title = title,
                pageUrl = safeUrl,
                allSourcePageUrls = allUrls,
                posterUrl = posterUrl,
                sourceName = "",
            ),
        )
    }

    private fun pushOverlay(screen: OverlayScreen) {
        val currentTop = _overlayStack.value.lastOrNull()
        if (currentTop == screen) return
        _overlayStack.value = _overlayStack.value + screen
    }

    fun popOverlay() {
        val current = _overlayStack.value
        if (current.isNotEmpty()) {
            _overlayStack.value = current.dropLast(1)
        }
    }

    fun refreshAnimeCatalog() {
        viewModelScope.launch {
            val animeSource = repository.getSourceById(com.example.data.DefaultSources.PRIMARY_ANIME_SOURCE_ID)
                ?: return@launch
            val added = repository.syncSourceById(animeSource.id)
            val refreshed = repository.getSourceById(animeSource.id)
            if (added > 0) {
                emitToast("Added $added new anime titles")
            } else if (refreshed != null && (refreshed.lastSyncStatus == SourceSiteEntity.SYNC_BROWSER_NEEDED || refreshed.itemCount == 0)) {
                enqueueSilentIndex(refreshed.id, refreshed.url, refreshed.name)
            }
        }
    }

    fun syncAllSources(silent: Boolean = false) {
        if (_isSyncingAll.value) return
        viewModelScope.launch {
            _isSyncingAll.value = true
            val newCount = repository.syncAllEnabledSources()
            _isSyncingAll.value = false

            val needsIndex = sources.value
                .filter {
                    it.isEnabled && (
                        it.lastSyncStatus == SourceSiteEntity.SYNC_BROWSER_NEEDED || it.itemCount == 0
                        )
                }
                .sortedByDescending { if (it.id == com.example.data.DefaultSources.PRIMARY_MOVIE_SOURCE_ID) 1 else 0 }

            if (!silent) {
                needsIndex.take(2).forEach { src ->
                    enqueueSilentIndex(src.id, src.url, src.name)
                }
                emitToast(
                    if (newCount > 0) "Added $newCount new titles"
                    else "Catalog refreshed",
                )
            } else if (!DeviceEnv.isEmulator()) {
                // On real phones, immediately queue hidden JS indexing for any empty/JS-gated catalog (hdplay4u + yomi)
                needsIndex.take(2).forEach { src ->
                    enqueueSilentIndex(src.id, src.url, src.name)
                }
            }
        }
    }

    private fun enqueueSilentIndex(sourceId: String, url: String, sourceName: String) {
        // Skip hidden Chromium WebView on emulators lacking a GPU render node (prevents rendernode/seed logs).
        // Pure-OkHttp HTML, WordPress REST API, and RSS feed fallbacks still run normally.
        if (DeviceEnv.isEmulator()) return
        val safe = UrlSecurity.normalizeAndValidateHttpUrl(url) ?: return
        val task = BackgroundIndexTask(sourceId = sourceId, url = safe, sourceName = sourceName)
        if (_hiddenIndexTask.value == null) {
            _hiddenIndexTask.value = task
        } else if (_hiddenIndexTask.value?.sourceId != sourceId && pendingSilentQueue.none { it.sourceId == sourceId }) {
            pendingSilentQueue.addLast(task)
        }
    }

    fun clearHiddenIndexTask() {
        _hiddenIndexTask.value = pendingSilentQueue.removeFirstOrNull()
    }

    fun ingestHarvestedItems(sourceId: String?, pageUrl: String, rawJson: String) {
        viewModelScope.launch {
            try {
                val source = (sourceId?.let { repository.getSourceById(it) })
                    ?: repository.findSourceMatchingUrl(pageUrl)
                    ?: return@launch
                val array = org.json.JSONArray(rawJson)
                val parsed = ArrayList<MediaItemEntity>(minOf(array.length(), 48))
                val now = System.currentTimeMillis()
                for (i in 0 until minOf(array.length(), 48)) {
                    val obj = array.optJSONObject(i) ?: continue
                    val href = UrlSecurity.normalizeAndValidateHttpUrl(obj.optString("url")) ?: continue
                    if (UrlSecurity.isJunkCatalogLink(href) || UrlSecurity.isAdOrPopupUrl(href)) continue
                    val title = SourceSyncEngine.cleanTitle(obj.optString("title"))
                    if (title.length < 3 || SourceSyncEngine.isPlatformLogoTitle(title)) continue
                    val poster = UrlSecurity.normalizeAndValidateHttpUrl(obj.optString("poster")).orEmpty()
                    parsed.add(
                        SourceSyncEngine.classifyItem(
                            source = source,
                            title = title,
                            pageUrl = href,
                            posterUrl = poster,
                            discoveredAt = now - i,
                        ),
                    )
                }
                if (parsed.isNotEmpty()) {
                    val added = repository.persistHarvestedItemsFromBrowser(source.id, parsed)
                    if (added > 0) {
                        emitToast("Added $added new titles")
                    }
                }
            } catch (_: Exception) {
                // Ignore malformed payload silently
            }
        }
    }

    fun toggleBookmark(item: MediaItemEntity) {
        viewModelScope.launch {
            repository.toggleBookmark(item)
        }
    }

    fun bookmarkWebPage(title: String, pageUrl: String, sourceName: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            repository.bookmarkWebPage(title, pageUrl, "")
            val saved = repository.isPageBookmarked(pageUrl)
            onDone(saved)
            emitToast(if (saved) "Saved to My List" else "Removed from My List")
        }
    }

    suspend fun isPageBookmarked(pageUrl: String): Boolean = repository.isPageBookmarked(pageUrl)

    fun saveWatchProgress(
        title: String,
        pageUrl: String,
        streamUrl: String,
        posterUrl: String,
        sourceName: String,
        referer: String,
        positionMs: Long,
        durationMs: Long,
    ) {
        viewModelScope.launch {
            repository.saveWatchProgress(
                title = title,
                pageUrl = pageUrl,
                streamUrl = streamUrl,
                posterUrl = posterUrl,
                sourceName = if (streamUrl.startsWith("content://")) "Phone Video" else "HD Stream",
                referer = referer,
                positionMs = positionMs,
                durationMs = durationMs,
            )
        }
    }

    suspend fun getSavedPositionMs(url: String): Long = repository.getSavedPositionMs(url)

    fun removeHistoryItem(id: String) {
        viewModelScope.launch { repository.removeHistoryItem(id) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            emitToast("Watch history cleared")
        }
    }

    fun updateAdShield(enabled: Boolean) {
        viewModelScope.launch { repository.settingsStore.setAdShieldEnabled(enabled) }
    }

    fun updateAutoSync(enabled: Boolean) {
        viewModelScope.launch {
            repository.settingsStore.setAutoSyncEnabled(enabled)
            SourceSyncWorker.schedule(app, enabled = enabled, intervalHours = settings.value.autoSyncIntervalHours)
        }
    }

    fun emitToast(message: String) {
        _toastMessage.tryEmit(message)
    }
}
