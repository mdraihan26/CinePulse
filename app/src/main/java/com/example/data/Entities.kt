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
    val items: List<SourceSiteEntity> = listOf(
        SourceSiteEntity(
            id = "4khdhub",
            name = "4KHDHub",
            url = "https://4khdhub.lol/",
            category = "Movies & Series",
            languages = "Hindi,English,Dual Audio,4K",
            accentColorHex = "#F59E0B",
            isDefault = true,
            displayOrder = 0,
        ),
        SourceSiteEntity(
            id = "hdhub4u",
            name = "HDHub4u",
            url = "https://new19.hdhub4u.cl/?utm=mn1",
            category = "Movies & Series",
            languages = "Hindi,English,Dual Audio",
            accentColorHex = "#FF4D5A",
            isDefault = true,
            displayOrder = 1,
        ),
        SourceSiteEntity(
            id = "animedekho",
            name = "AnimeDekho",
            url = "https://animedekho.tv/home/",
            category = "Anime",
            languages = "Hindi,English,Anime",
            accentColorHex = "#F472B6",
            isDefault = true,
            displayOrder = 2,
        ),
        SourceSiteEntity(
            id = "hdplay4u",
            name = "HDPlay4u",
            url = "https://hdplay4u.net/",
            category = "Movies & Series",
            languages = "Hindi,English",
            accentColorHex = "#34D399",
            isDefault = true,
            displayOrder = 3,
        ),
        SourceSiteEntity(
            id = "india4movies",
            name = "India4Movies",
            url = "https://go.india4movies.cloud/",
            category = "Movies",
            languages = "Hindi,South,English",
            accentColorHex = "#FFB020",
            isDefault = true,
            displayOrder = 4,
        ),
        SourceSiteEntity(
            id = "novahd",
            name = "NovaHD",
            url = "https://novahd.cc",
            category = "Movies & Series",
            languages = "English,Hindi",
            accentColorHex = "#818CF8",
            isDefault = true,
            displayOrder = 5,
        ),
        SourceSiteEntity(
            id = "movielinkbd",
            name = "MovieLinkBD",
            url = "https://qu8qwu.movielinkbd.cx/",
            category = "Bangla & Movies",
            languages = "Bangla,Hindi,English",
            accentColorHex = "#38BDF8",
            isDefault = true,
            displayOrder = 6,
        ),
        SourceSiteEntity(
            id = "moviebox01",
            name = "MovieBox",
            url = "https://moviebox01.com/",
            category = "Movies & Series",
            languages = "English,Hindi,Bangla",
            accentColorHex = "#22D3EE",
            isDefault = true,
            displayOrder = 7,
        ),
    )
}
