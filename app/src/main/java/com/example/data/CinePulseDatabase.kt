package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SourceSiteEntity::class,
        MediaItemEntity::class,
        WatchHistoryEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class CinePulseDatabase : RoomDatabase() {
    abstract fun sourceSiteDao(): SourceSiteDao
    abstract fun mediaItemDao(): MediaItemDao
    abstract fun watchHistoryDao(): WatchHistoryDao

    companion object {
        @Volatile
        private var instance: CinePulseDatabase? = null

        fun getInstance(context: Context): CinePulseDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    CinePulseDatabase::class.java,
                    "cinepulse.db",
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
