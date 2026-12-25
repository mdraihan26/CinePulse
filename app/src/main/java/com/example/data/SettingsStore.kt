package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cinePulseDataStore by preferencesDataStore(name = "cinepulse_prefs")

data class UserSettings(
    val adShieldEnabled: Boolean = true,
    val streamDetectorEnabled: Boolean = true,
    val defaultDesktopMode: Boolean = false,
    val autoSyncEnabled: Boolean = true,
    val autoSyncIntervalHours: Int = 6,
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val AD_SHIELD = booleanPreferencesKey("ad_shield_enabled")
        val STREAM_DETECTOR = booleanPreferencesKey("stream_detector_enabled")
        val DESKTOP_MODE = booleanPreferencesKey("default_desktop_mode")
        val AUTO_SYNC = booleanPreferencesKey("auto_sync_enabled")
        val SYNC_INTERVAL = intPreferencesKey("auto_sync_interval_hours")
    }

    val settings: Flow<UserSettings> = context.cinePulseDataStore.data.map { prefs ->
        UserSettings(
            adShieldEnabled = prefs[Keys.AD_SHIELD] ?: true,
            streamDetectorEnabled = prefs[Keys.STREAM_DETECTOR] ?: true,
            defaultDesktopMode = prefs[Keys.DESKTOP_MODE] ?: false,
            autoSyncEnabled = prefs[Keys.AUTO_SYNC] ?: true,
            autoSyncIntervalHours = prefs[Keys.SYNC_INTERVAL] ?: 6,
        )
    }

    suspend fun setAdShieldEnabled(enabled: Boolean) {
        context.cinePulseDataStore.edit { it[Keys.AD_SHIELD] = enabled }
    }

    suspend fun setStreamDetectorEnabled(enabled: Boolean) {
        context.cinePulseDataStore.edit { it[Keys.STREAM_DETECTOR] = enabled }
    }

    suspend fun setDefaultDesktopMode(enabled: Boolean) {
        context.cinePulseDataStore.edit { it[Keys.DESKTOP_MODE] = enabled }
    }

    suspend fun setAutoSyncEnabled(enabled: Boolean) {
        context.cinePulseDataStore.edit { it[Keys.AUTO_SYNC] = enabled }
    }

    suspend fun setAutoSyncIntervalHours(hours: Int) {
        context.cinePulseDataStore.edit { it[Keys.SYNC_INTERVAL] = hours.coerceIn(1, 24) }
    }
}
