package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.CinePulseDatabase
import com.example.data.CinePulseRepository
import com.example.data.SettingsStore
import com.example.data.SourceSyncEngine
import com.example.data.SourceSyncWorker
import com.example.data.UrlSecurity
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class CinePulseApp : Application(), ImageLoaderFactory {
    lateinit var database: CinePulseDatabase
        private set

    lateinit var settingsStore: SettingsStore
        private set

    lateinit var repository: CinePulseRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = CinePulseDatabase.getInstance(this)
        settingsStore = SettingsStore(this)
        repository = CinePulseRepository(database, settingsStore)
        SourceSyncWorker.schedule(this, enabled = true, intervalHours = 6)
    }

    /**
     * Global Coil ImageLoader configured with browser User-Agent, automatic Referer header,
     * and memory/disk caching so movie, anime, and web series posters load reliably without 403s.
     */
    override fun newImageLoader(): ImageLoader {
        val imageClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val original = chain.request()
                val reqUrl = original.url.toString()
                val existingReferer = original.header("Referer")
                val builder = original.newBuilder()
                    .header("User-Agent", SourceSyncEngine.MOBILE_USER_AGENT)
                    .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                if (existingReferer.isNullOrBlank()) {
                    val origin = UrlSecurity.extractOrigin(reqUrl)
                    if (origin.isNotBlank()) {
                        builder.header("Referer", "$origin/")
                    }
                }
                chain.proceed(builder.build())
            }
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient(imageClient)
            .crossfade(true)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("poster_cache"))
                    .maxSizePercent(0.06)
                    .build()
            }
            .build()
    }
}
