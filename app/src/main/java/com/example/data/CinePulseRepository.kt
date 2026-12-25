package com.example.data

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class CinePulseRepository(
    private val db: CinePulseDatabase,
    val settingsStore: SettingsStore,
) {
    private val sourceDao = db.sourceSiteDao()
    private val mediaDao = db.mediaItemDao()
    private val historyDao = db.watchHistoryDao()

    val sources: Flow<List<SourceSiteEntity>> = sourceDao.observeAll()
    val mediaItems: Flow<List<MediaItemEntity>> = mediaDao.observeAll()
    val bookmarkedItems: Flow<List<MediaItemEntity>> = mediaDao.observeBookmarked()
    val watchHistory: Flow<List<WatchHistoryEntity>> = historyDao.observeRecent()

    suspend fun ensureDefaultSourcesSeeded() {
        val keepIds = DefaultSources.keptSourceIds
        val existingById = sourceDao.getAll().associateBy { it.id }
        val toUpsert = DefaultSources.items.mapNotNull { def ->
            val existing = existingById[def.id]
            if (existing == null || existing.url != def.url || !existing.isEnabled) {
                def.copy(
                    lastSyncedAt = existing?.lastSyncedAt ?: 0L,
                    lastSyncStatus = existing?.lastSyncStatus ?: SourceSiteEntity.SYNC_IDLE,
                    itemCount = existing?.itemCount ?: 0,
                )
            } else {
                null
            }
        }
        if (toUpsert.isNotEmpty()) {
            sourceDao.upsertAll(toUpsert)
        }
        // Unlink and purge all other sources & stale cached movie links immediately
        sourceDao.deleteExceptIds(keepIds)
        mediaDao.deleteAllNotFromSources(keepIds)
        // Clean up any stale OTT logo/platform cards cached from older builds
        purgePlatformLogoRows()
    }

    private suspend fun purgePlatformLogoRows() {
        val badIds = mediaDao.getAllSnapshot()
            .filter { item ->
                SourceSyncEngine.isPlatformLogoTitle(item.title) ||
                    UrlSecurity.isJunkCatalogLink(item.pageUrl)
            }
            .map { it.id }
        if (badIds.isNotEmpty()) {
            badIds.chunked(200).forEach { chunk -> mediaDao.deleteByIds(chunk) }
        }
    }

    suspend fun resetDefaultSources() {
        val keepIds = DefaultSources.keptSourceIds
        val existingById = sourceDao.getAll().associateBy { it.id }
        val merged = DefaultSources.items.map { def ->
            val current = existingById[def.id]
            def.copy(
                lastSyncedAt = current?.lastSyncedAt ?: 0L,
                lastSyncStatus = current?.lastSyncStatus ?: SourceSiteEntity.SYNC_IDLE,
                itemCount = current?.itemCount ?: 0,
            )
        }
        sourceDao.deleteExceptIds(keepIds)
        mediaDao.deleteAllNotFromSources(keepIds)
        sourceDao.upsertAll(merged)
    }

    suspend fun syncAllEnabledSources(): Int = coroutineScope {
        val enabled = sourceDao.getEnabled()
        if (enabled.isEmpty()) return@coroutineScope 0
        val counts = enabled.map { source ->
            async { syncSource(source) }
        }.awaitAll()
        counts.sum()
    }

    suspend fun syncSourceById(sourceId: String): Int {
        val source = sourceDao.getById(sourceId) ?: return 0
        return syncSource(source)
    }

    private suspend fun syncSource(source: SourceSiteEntity): Int {
        sourceDao.updateStatus(source.id, SourceSiteEntity.SYNC_RUNNING)
        val outcome = SourceSyncEngine.fetchSource(source)
        val now = System.currentTimeMillis()
        val insertedCount = if (outcome.extractedItems.isNotEmpty()) {
            persistExtractedItems(source.id, outcome.extractedItems)
        } else {
            0
        }
        val totalForSource = mediaDao.countForSource(source.id)
        sourceDao.updateSyncResult(
            id = source.id,
            status = outcome.status,
            syncedAt = now,
            count = totalForSource,
        )
        return insertedCount
    }

    /**
     * Persists items discovered either from OkHttp+Jsoup or from the WebView DOM harvester.
     * Existing bookmarked/opened states are preserved; newly seen items get isNew = true.
     */
    suspend fun persistHarvestedItemsFromBrowser(
        sourceId: String,
        items: List<MediaItemEntity>,
    ): Int {
        if (items.isEmpty()) return 0
        val inserted = persistExtractedItems(sourceId, items)
        val totalForSource = mediaDao.countForSource(sourceId)
        sourceDao.updateSyncResult(
            id = sourceId,
            status = SourceSiteEntity.SYNC_OK,
            syncedAt = System.currentTimeMillis(),
            count = totalForSource,
        )
        return inserted
    }

    private suspend fun persistExtractedItems(
        sourceId: String,
        items: List<MediaItemEntity>,
    ): Int {
        val existingCount = mediaDao.countForSource(sourceId)
        val normalized = items.map { item ->
            // On very first sync for a source, don't flood every card with "NEW"
            if (existingCount == 0) item.copy(isNew = false) else item.copy(isNew = true)
        }
        val results = mediaDao.insertIgnoreAll(normalized)
        var newlyAdded = 0
        results.forEachIndexed { idx, rowId ->
            val item = normalized[idx]
            if (rowId != -1L) {
                newlyAdded++
            } else if (item.posterUrl.isNotBlank()) {
                mediaDao.backfillPoster(item.id, item.posterUrl)
            }
        }
        return newlyAdded
    }

    suspend fun getSourceById(id: String): SourceSiteEntity? = sourceDao.getById(id)

    suspend fun findSourceMatchingUrl(url: String): SourceSiteEntity? {
        val host = UrlSecurity.extractHost(url).lowercase()
        return sourceDao.getAll().firstOrNull { source ->
            val sHost = UrlSecurity.extractHost(source.url).lowercase()
            host == sHost || host.endsWith(".$sHost") || sHost.endsWith(".$host")
        }
    }

    suspend fun addOrUpdateSource(
        id: String?,
        name: String,
        rawUrl: String,
        category: String,
        languages: String,
        accentColorHex: String,
    ): Result<SourceSiteEntity> {
        val safeUrl = UrlSecurity.normalizeAndValidateHttpUrl(rawUrl)
            ?: return Result.failure(IllegalArgumentException("Please enter a valid http:// or https:// URL."))
        val trimmedName = name.trim().ifBlank { UrlSecurity.extractHost(safeUrl) }
        val existing = id?.let { sourceDao.getById(it) }
        val nextOrder = sourceDao.getAll().maxOfOrNull { it.displayOrder }?.plus(1) ?: 0
        val entity = existing?.copy(
            name = trimmedName,
            url = safeUrl,
            category = category.ifBlank { "Movies & Series" },
            languages = languages.ifBlank { "Hindi,English" },
            accentColorHex = accentColorHex.ifBlank { "#FF4D5A" },
        ) ?: SourceSiteEntity(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = trimmedName,
            url = safeUrl,
            category = category.ifBlank { "Movies & Series" },
            languages = languages.ifBlank { "Hindi,English" },
            accentColorHex = accentColorHex.ifBlank { "#FF4D5A" },
            isEnabled = true,
            isDefault = false,
            displayOrder = nextOrder,
        )
        sourceDao.upsert(entity)
        return Result.success(entity)
    }

    suspend fun toggleSourceEnabled(id: String, enabled: Boolean) {
        sourceDao.setEnabled(id, enabled)
    }

    suspend fun deleteSource(id: String) {
        mediaDao.deleteUnbookmarkedForSource(id)
        sourceDao.deleteById(id)
    }

    suspend fun toggleBookmark(item: MediaItemEntity) {
        mediaDao.setBookmarked(item.id, !item.isBookmarked)
    }

    suspend fun bookmarkWebPage(title: String, pageUrl: String, sourceName: String) {
        val safeUrl = UrlSecurity.normalizeAndValidateHttpUrl(pageUrl) ?: return
        val id = UrlSecurity.sha256(safeUrl)
        val existing = mediaDao.getById(id)
        if (existing != null) {
            mediaDao.setBookmarked(id, !existing.isBookmarked)
        } else {
            val matchedSource = findSourceMatchingUrl(safeUrl)
            val fallbackSource = matchedSource ?: SourceSiteEntity(
                id = "web",
                name = sourceName.ifBlank { UrlSecurity.extractHost(safeUrl) },
                url = safeUrl,
                category = "Movie",
                languages = "All",
                accentColorHex = "#FF4D5A",
            )
            val classified = SourceSyncEngine.classifyItem(
                source = fallbackSource,
                title = title.ifBlank { UrlSecurity.extractHost(safeUrl) },
                pageUrl = safeUrl,
                posterUrl = "",
            ).copy(isBookmarked = true, isNew = false, lastOpenedAt = System.currentTimeMillis())
            mediaDao.upsert(classified)
        }
    }

    suspend fun isPageBookmarked(pageUrl: String): Boolean {
        val safeUrl = UrlSecurity.normalizeAndValidateHttpUrl(pageUrl) ?: return false
        return mediaDao.getById(UrlSecurity.sha256(safeUrl))?.isBookmarked == true
    }

    suspend fun markMediaOpened(item: MediaItemEntity) {
        mediaDao.markOpened(item.id, System.currentTimeMillis())
    }

    suspend fun saveWatchProgress(
        title: String,
        pageUrl: String,
        streamUrl: String,
        posterUrl: String,
        sourceName: String,
        referer: String,
        positionMs: Long,
        durationMs: Long,
    ) {
        val keyUrl = streamUrl.ifBlank { pageUrl }
        if (keyUrl.isBlank()) return
        val entry = WatchHistoryEntity(
            id = UrlSecurity.sha256(keyUrl),
            title = title.ifBlank { UrlSecurity.extractHost(keyUrl) },
            pageUrl = pageUrl.ifBlank { streamUrl },
            streamUrl = streamUrl,
            posterUrl = posterUrl,
            sourceName = sourceName.ifBlank { UrlSecurity.extractHost(keyUrl) },
            referer = referer,
            positionMs = positionMs.coerceAtLeast(0L),
            durationMs = durationMs.coerceAtLeast(0L),
            watchedAt = System.currentTimeMillis(),
        )
        historyDao.upsert(entry)
    }

    suspend fun getSavedPositionMs(url: String): Long {
        if (url.isBlank()) return 0L
        return historyDao.getById(UrlSecurity.sha256(url))?.positionMs ?: 0L
    }

    suspend fun removeHistoryItem(id: String) = historyDao.deleteById(id)

    suspend fun clearHistory() = historyDao.clearAll()
}
