package ca.goattees.northstream.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ca.goattees.northstream.playback.BufferProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "northstream_settings"
)

/**
 * App settings, persisted in DataStore (plan §8.1, §8.3).
 *
 * - Buffer profile: Balanced default, selectable in Settings → Playback.
 * - Startup toggle: "Start NorthStream automatically at device startup",
 *   default Off (Phase 6 feature; the BootReceiver + toggle are foundation
 *   only in this skeleton).
 * - API status: last fetch result + time, shown in Settings.
 */
class SettingsStore(private val context: Context) {

    companion object {
        private val KEY_BUFFER_PROFILE = stringPreferencesKey("buffer_profile")
        private val KEY_START_ON_BOOT = booleanPreferencesKey("start_on_boot")
        private val KEY_API_LAST_FETCH = longPreferencesKey("api_last_fetch_ms")
        private val KEY_API_LAST_RESULT = stringPreferencesKey("api_last_result")
    }

    val bufferProfile: Flow<BufferProfile> =
        context.settingsDataStore.data.map { prefs ->
            BufferProfile.fromId(prefs[KEY_BUFFER_PROFILE])
        }

    val startOnBoot: Flow<Boolean> =
        context.settingsDataStore.data.map { prefs ->
            prefs[KEY_START_ON_BOOT] ?: false
        }

    val apiLastFetchMs: Flow<Long> =
        context.settingsDataStore.data.map { prefs ->
            prefs[KEY_API_LAST_FETCH] ?: 0L
        }

    val apiLastResult: Flow<String> =
        context.settingsDataStore.data.map { prefs ->
            prefs[KEY_API_LAST_RESULT] ?: "Never fetched"
        }

    suspend fun setBufferProfile(profile: BufferProfile) {
        context.settingsDataStore.edit { it[KEY_BUFFER_PROFILE] = profile.id }
    }

    suspend fun setStartOnBoot(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_START_ON_BOOT] = enabled }
    }

    suspend fun recordApiFetch(result: String) {
        context.settingsDataStore.edit {
            it[KEY_API_LAST_FETCH] = System.currentTimeMillis()
            it[KEY_API_LAST_RESULT] = result
        }
    }

    /** Synchronous read for BootReceiver (runs before the UI exists). */
    suspend fun isStartOnBootEnabled(): Boolean =
        context.settingsDataStore.data.first()[KEY_START_ON_BOOT] ?: false
}
