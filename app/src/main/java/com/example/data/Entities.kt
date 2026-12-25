package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "source_sites")
data class SourceSiteEntity(
    @PrimaryKey val id: String,
    val name: String,
    val url: String,
    val category: String,
    val languages: String,
    val accentColorHex: String,
    val isEnabled: Boolean = true,
    val isDefault: Boolean = false,
    val lastSyncedAt: Long = 0L,
    val lastSyncStatus: String = SYNC_IDLE,
    val itemCount: Int = 0,
    val displayOrder: Int = 0,
) {
    companion object {
        const val SYNC_IDLE = "idle"
        const val SYNC_RUNNING = "syncing"
        const val SYNC_OK = "ok"
        const val SYNC_BROWSER_NEEDED = "browser_needed"
        const val SYNC_ERROR = "error"
    }
}

@Entity(tableName = "media_items")
data class MediaItemEntity(
    @PrimaryKey val id: String,
    val sourceId: String,
    val sourceName: String,
    val title: String,
    val pageUrl: String,
    val posterUrl: String = "",
    val category: String = "Movie",
    val languageTag: String = "All",
    val qualityTag: String = "",
    val yearTag: String = "",
    val isBookmarked: Boolean = false,
    val discoveredAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = 0L,
    val isNew: Boolean = true,
)

@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val pageUrl: String,
    val streamUrl: String = "",
    val posterUrl: String = "",
    val sourceName: String = "",
    val referer: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val watchedAt: Long = System.currentTimeMillis(),
)

object DefaultSources {
    const val PRIMARY_MOVIE_SOURCE_ID = "hdplay4u"
    const val PRIMARY_MOVIE_SOURCE_URL = "https://hdplay4u.net/"
    const val PRIMARY_ANIME_SOURCE_ID = "yomi"
    const val PRIMARY_ANIME_SOURCE_URL = "https://yomi.to/"

    val keptSourceIds: List<String> = listOf(PRIMARY_MOVIE_SOURCE_ID, PRIMARY_ANIME_SOURCE_ID)

    val items: List<SourceSiteEntity> = listOf(
        SourceSiteEntity(
            id = PRIMARY_MOVIE_SOURCE_ID,
            name = "Cinema",
            url = PRIMARY_MOVIE_SOURCE_URL,
            category = "Movies & Series",
            languages = "Hindi,English,Dual Audio,Bangla",
            accentColorHex = "#FF4D5A",
            isEnabled = true,
            isDefault = true,
            displayOrder = 0,
        ),
        SourceSiteEntity(
            id = PRIMARY_ANIME_SOURCE_ID,
            name = "Anime",
            url = PRIMARY_ANIME_SOURCE_URL,
            category = "Anime",
            languages = "English,Japanese,Sub,Dub,Anime",
            accentColorHex = "#8B7CFF",
            isEnabled = true,
            isDefault = true,
            displayOrder = 1,
        ),
    )
}
