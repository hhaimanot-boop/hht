package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.zemaDataStore by preferencesDataStore(name = "zema_preferences")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val AUDIO_ONLY_TV_DEFAULT = booleanPreferencesKey("audio_only_tv_default")
        val DATA_SAVER_ENABLED = booleanPreferencesKey("data_saver_enabled")
        val PURE_OLED_BLACK = booleanPreferencesKey("pure_oled_black")
        val HIGH_CONTRAST_LIGHT = booleanPreferencesKey("high_contrast_light")
        val BILINGUAL_LABELS = booleanPreferencesKey("bilingual_labels")
        val LARGE_TOUCH_CONTROLS = booleanPreferencesKey("large_touch_controls")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val VOICE_ANNOUNCEMENTS = booleanPreferencesKey("voice_announcements")
        val DEFAULT_SLEEP_MINUTES = intPreferencesKey("default_sleep_minutes")
        val LAST_STATION_ID = stringPreferencesKey("last_station_id")
        val FAVORITE_IDS = stringSetPreferencesKey("favorite_station_ids")
    }

    val settingsFlow: Flow<AppSettings> = context.zemaDataStore.data.map { prefs ->
        AppSettings(
            audioOnlyTvDefault = prefs[Keys.AUDIO_ONLY_TV_DEFAULT] ?: true,
            dataSaverEnabled = prefs[Keys.DATA_SAVER_ENABLED] ?: true,
            pureOledBlack = prefs[Keys.PURE_OLED_BLACK] ?: true,
            highContrastLight = prefs[Keys.HIGH_CONTRAST_LIGHT] ?: false,
            bilingualLabels = prefs[Keys.BILINGUAL_LABELS] ?: true,
            largeTouchControls = prefs[Keys.LARGE_TOUCH_CONTROLS] ?: false,
            autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
            voiceAnnouncements = prefs[Keys.VOICE_ANNOUNCEMENTS] ?: true,
            defaultSleepMinutes = prefs[Keys.DEFAULT_SLEEP_MINUTES] ?: 0,
            lastStationId = prefs[Keys.LAST_STATION_ID] ?: "",
        )
    }

    val favoriteIdsFlow: Flow<Set<String>> = context.zemaDataStore.data.map { prefs ->
        prefs[Keys.FAVORITE_IDS] ?: setOf("et_sheger_102", "intl_bbc_world", "intl_aje_audio")
    }

    suspend fun toggleFavorite(stationId: String) {
        context.zemaDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_IDS]
                ?: setOf("et_sheger_102", "intl_bbc_world", "intl_aje_audio")
            prefs[Keys.FAVORITE_IDS] = if (current.contains(stationId)) {
                current - stationId
            } else {
                current + stationId
            }
        }
    }

    suspend fun setFavorite(stationId: String, isFavorite: Boolean) {
        context.zemaDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_IDS]
                ?: setOf("et_sheger_102", "intl_bbc_world", "intl_aje_audio")
            prefs[Keys.FAVORITE_IDS] = if (isFavorite) {
                current + stationId
            } else {
                current - stationId
            }
        }
    }

    suspend fun setAudioOnlyTvDefault(enabled: Boolean) {
        context.zemaDataStore.edit { it[Keys.AUDIO_ONLY_TV_DEFAULT] = enabled }
    }

    suspend fun setDataSaverEnabled(enabled: Boolean) {
        context.zemaDataStore.edit { it[Keys.DATA_SAVER_ENABLED] = enabled }
    }

    suspend fun setPureOledBlack(enabled: Boolean) {
        context.zemaDataStore.edit { it[Keys.PURE_OLED_BLACK] = enabled }
    }

    suspend fun setHighContrastLight(enabled: Boolean) {
        context.zemaDataStore.edit { it[Keys.HIGH_CONTRAST_LIGHT] = enabled }
    }

    suspend fun setBilingualLabels(enabled: Boolean) {
        context.zemaDataStore.edit { it[Keys.BILINGUAL_LABELS] = enabled }
    }

    suspend fun setLargeTouchControls(enabled: Boolean) {
        context.zemaDataStore.edit { it[Keys.LARGE_TOUCH_CONTROLS] = enabled }
    }

    suspend fun setAutoReconnect(enabled: Boolean) {
        context.zemaDataStore.edit { it[Keys.AUTO_RECONNECT] = enabled }
    }

    suspend fun setVoiceAnnouncements(enabled: Boolean) {
        context.zemaDataStore.edit { it[Keys.VOICE_ANNOUNCEMENTS] = enabled }
    }

    suspend fun setLastStationId(stationId: String) {
        context.zemaDataStore.edit { it[Keys.LAST_STATION_ID] = stationId }
    }

    suspend fun setDefaultSleepMinutes(minutes: Int) {
        context.zemaDataStore.edit { it[Keys.DEFAULT_SLEEP_MINUTES] = minutes }
    }
}
