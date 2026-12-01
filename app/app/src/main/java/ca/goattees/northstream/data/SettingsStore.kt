package ca.goattees.northstream.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ca.goattees.northstream.playback.BufferProfile
import ca.goattees.northstream.proapi.SettingsSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "northstream_settings"
)

/** Clock display format for the guide and header clock. */
enum class ClockFormat(val id: String, val label: String) {
    HOUR_24("24h", "24-hour"),
    HOUR_12("12h", "12-hour");

    companion object {
        val DEFAULT = HOUR_24
        fun fromId(id: String?): ClockFormat =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/** Player aspect mode. Fit shows the whole picture; Fill crops to fill
 * the screen (ExoPlayer SCALE_TO_FIT_WITH_CROPPING). */
enum class AspectMode(val id: String, val label: String) {
    FIT("fit", "Fit (whole picture)"),
    FILL("fill", "Fill (crop to screen)");

    companion object {
        val DEFAULT = FIT
        fun fromId(id: String?): AspectMode =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/**
 * App settings, persisted in DataStore (plan §8.1, §8.3).
 *
 * - Buffer profile: Balanced default, selectable in Settings → Playback.
 * - Startup toggle: "Start NorthStream automatically at device startup",
 *   default Off (BootReceiver only launches when this is on).
 * - Disabled sources: source ids the user switched off in Settings →
 *   Sources. Disabled sources' channels are hidden from Home (a channel
 *   still shows if it has a stream from an enabled source, or from no
 *   source at all). Nothing is deleted; the choice is local only.
 * - API status: last fetch result + time, shown in Settings.
 * - Appearance (v0.4.0): clock format (24h default), accent (GOAT red
 *   default; white is the only other choice — the theme stays black).
 * - Playback (v0.4.0): aspect mode, playback speed, decoder fallback
 *   (allow software fallback when hardware decoding fails — the only
 *   decode preference ExoPlayer can actually honour without extension
 *   decoders, which this build does not ship).
 * - TV Guide (v0.4.0): hours of guide fetched ahead (6h default).
 * - MultiView (v0.4.0, experimental): off by default.
 * - Parental controls (v0.4.0): PIN stored as a SHA-256 hash on-device
 *   only, never sent anywhere; locked categories / channel ids are
 *   local-only lists. A forgotten PIN resets by clearing app data.
 * - Recent searches (v0.4.0): last 10, local only.
 */
class SettingsStore(private val context: Context) {

    companion object {
        private val KEY_BUFFER_PROFILE = stringPreferencesKey("buffer_profile")
        private val KEY_START_ON_BOOT = booleanPreferencesKey("start_on_boot")
        private val KEY_API_LAST_FETCH = longPreferencesKey("api_last_fetch_ms")
        private val KEY_API_LAST_RESULT = stringPreferencesKey("api_last_result")
        private val KEY_DISABLED_SOURCES = stringPreferencesKey("disabled_source_ids")
        private val KEY_CLOCK_FORMAT = stringPreferencesKey("clock_format")
        private val KEY_ACCENT = stringPreferencesKey("accent")
        private val KEY_ASPECT_MODE = stringPreferencesKey("aspect_mode")
        private val KEY_PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        private val KEY_DECODER_FALLBACK = booleanPreferencesKey("decoder_fallback")
        private val KEY_GUIDE_HOURS_AHEAD = stringPreferencesKey("guide_hours_ahead")
        private val KEY_MULTIVIEW_ENABLED = booleanPreferencesKey("multiview_enabled")
        private val KEY_MULTIVIEW_LAYOUT = stringPreferencesKey("multiview_layout")
        private val KEY_PARENTAL_PIN_HASH = stringPreferencesKey("parental_pin_hash")
        private val KEY_LOCKED_CATEGORIES = stringPreferencesKey("locked_categories")
        private val KEY_LOCKED_CHANNELS = stringPreferencesKey("locked_channel_ids")
        private val KEY_RECENT_SEARCHES = stringPreferencesKey("recent_searches")
        private val KEY_RECORDING_STORAGE = stringPreferencesKey("recording_storage")
        private val KEY_TIMESHIFT_ENABLED = booleanPreferencesKey("timeshift_enabled")
        private val KEY_TIMESHIFT_MINUTES = stringPreferencesKey("timeshift_minutes")
        private val KEY_RECORDING_RETENTION_DAYS = stringPreferencesKey("recording_retention_days")
        private val KEY_MAX_RECORDING_MINUTES = stringPreferencesKey("max_recording_minutes")
        /** Companion phone-remote pairing token (v0.6.1): a random token
         * issued when the phone pairs with the 6-digit code. Stored
         * on-device only, never logged, never sent anywhere except as
         * the phone's credential on the local socket, and deliberately
         * NOT in the backup snapshot (like the parental PIN hash). */
        private val KEY_COMPANION_TOKEN = stringPreferencesKey("companion_token")

        /**
         * Cloud-sync dirty timestamps (v0.8.0): the last time local
         * data of each sync type changed, in Unix milliseconds. The
         * sync provider uploads a type only when its dirty time is
         * newer than the last server version it saw — this is what
         * makes offline edits win over an older server copy instead
         * of being silently overwritten by it. These are local
         * bookkeeping only; they are never uploaded.
         */
        private val KEY_SYNC_DIRTY_FAVOURITES = longPreferencesKey("sync_dirty_favourites")
        private val KEY_SYNC_DIRTY_PLAYLISTS = longPreferencesKey("sync_dirty_playlists")
        private val KEY_SYNC_DIRTY_SETTINGS = longPreferencesKey("sync_dirty_settings")
        private val KEY_SYNC_DIRTY_VOD_POSITIONS = longPreferencesKey("sync_dirty_vod_positions")

        const val ACCENT_RED = "red"
        const val ACCENT_WHITE = "white"
        /** Recording storage locations (v0.6.0): app-private external
         * storage (default) or app-private internal storage. */
        const val RECORDING_EXTERNAL = "external"
        const val RECORDING_INTERNAL = "internal"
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

    /** Source ids the user disabled in Settings → Sources (empty = all on). */
    val disabledSourceIds: Flow<Set<Int>> =
        context.settingsDataStore.data.map { prefs ->
            prefs[KEY_DISABLED_SOURCES]
                ?.split(",")
                ?.mapNotNull { it.trim().toIntOrNull() }
                ?.toSet() ?: emptySet()
        }

    val clockFormat: Flow<ClockFormat> =
        context.settingsDataStore.data.map { prefs ->
            ClockFormat.fromId(prefs[KEY_CLOCK_FORMAT])
        }

    /** Accent colour id: "red" (GOAT red, default) or "white". */
    val accent: Flow<String> =
        context.settingsDataStore.data.map { prefs ->
            prefs[KEY_ACCENT] ?: ACCENT_RED
        }

    val aspectMode: Flow<AspectMode> =
        context.settingsDataStore.data.map { prefs ->
            AspectMode.fromId(prefs[KEY_ASPECT_MODE])
        }

    val playbackSpeed: Flow<Float> =
        context.settingsDataStore.data.map { prefs ->
            prefs[KEY_PLAYBACK_SPEED] ?: 1.0f
        }

    /** Allow software decoder fallback when hardware decoding fails. */
    val decoderFallback: Flow<Boolean> =
        context.settingsDataStore.data.map { prefs ->
            prefs[KEY_DECODER_FALLBACK] ?: true
        }

    /** Hours of guide fetched ahead of now (6h default, 6/12/24). */
    val guideHoursAhead: Flow<Int> =
        context.settingsDataStore.data.map { prefs ->
            prefs[KEY_GUIDE_HOURS_AHEAD]?.toIntOrNull()?.takeIf { it in 1..24 } ?: 6
        }

    val multiViewEnabled: Flow<Boolean> =
        context.settingsDataStore.data.map { prefs ->
            prefs[KEY_MULTIVIEW_ENABLED] ?: false
        }

    /**
     * MultiView pane count (v0.5.0): 2 (default, the proven probe
     * layout) or 4 (2×2 grid — unproven on the reference hardware, the
     * plan calls four "a stretch"). Only 2 or 4 are ever stored.
     */
    val multiViewLayout: Flow<Int> =
        context.settingsDataStore.data.map { prefs ->
            prefs[KEY_MULTIVIEW_LAYOUT]?.toIntOrNull()
                ?.takeIf { it == 2 || it == 4 } ?: 2
        }

    /** SHA-256 hex of the parental PIN, or null when no PIN is set. */
    val parentalPinHash: Flow<String?> =
        context.settingsDataStore.data.map { prefs ->
            prefs[KEY_PARENTAL_PIN_HASH]
        }

    val lockedCategories: Flow<Set<String>> =
        context.settingsDataStore.data.map { prefs ->
            prefs[KEY_LOCKED_CATEGORIES]
                ?.split("\u001f")
                ?.filter { it.isNotEmpty() }
                ?.toSet() ?: emptySet()
        }

    val lockedChannelIds: Flow<Set<Int>> =
        context.settingsDataStore.data.map { prefs ->
            prefs[KEY_LOCKED_CHANNELS]
                ?.split(",")
                ?.mapNotNull { it.trim().toIntOrNull() }
                ?.toSet() ?: emptySet()
        }

    val recentSearches: Flow<List<String>> =
        context.settingsDataStore.data.map { prefs ->
            prefs[KEY_RECENT_SEARCHES]
                ?.split("\u001f")
                ?.filter { it.isNotEmpty() }
                ?: emptyList()
        }

    /**
     * Recording / DVR settings (v0.6.0).
     *
     * - Storage location: app-private external storage (default — the
     *   TV's own storage, no permission needed) or app-private internal
     *   storage. A user-picked folder is not offered: Fire TV has no
     *   reliable folder picker for it.
     * - Time-shift (pause live TV): the ring buffer that lets a paused
     *   live channel resume from the paused point. On by default; it
     *   costs bandwidth (the stream is fetched twice while watching)
     *   and disk (one ring of segments, pruned as it grows).
     * - Ring length: how far back the time-shift buffer keeps (15/30/60
     *   minutes, default 30).
     * - Retention: finished recordings older than this are deleted by
     *   cleanup (7/14/30 days, default 30; 0 = keep forever).
     * - Max recording length: one recording stops at this length
     *   (60/120/240 minutes, default 120) so a forgotten recording
     *   cannot fill the TV.
     */
    val recordingStorage: Flow<String> =
        context.settingsDataStore.data.map { prefs ->
            prefs[KEY_RECORDING_STORAGE]?.takeIf {
                it == RECORDING_INTERNAL || it == RECORDING_EXTERNAL
            } ?: RECORDING_EXTERNAL
        }

    val timeshiftEnabled: Flow<Boolean> =
        context.settingsDataStore.data.map { prefs ->
            prefs[KEY_TIMESHIFT_ENABLED] ?: true
        }

    val timeshiftMinutes: Flow<Int> =
        context.settingsDataStore.data.map { prefs ->
            prefs[KEY_TIMESHIFT_MINUTES]?.toIntOrNull()
                ?.takeIf { it == 15 || it == 30 || it == 60 } ?: 30
        }

    val recordingRetentionDays: Flow<Int> =
        context.settingsDataStore.data.map { prefs ->
            prefs[KEY_RECORDING_RETENTION_DAYS]?.toIntOrNull()
                ?.takeIf { it == 0 || it == 7 || it == 14 || it == 30 } ?: 30
        }

    val maxRecordingMinutes: Flow<Int> =
        context.settingsDataStore.data.map { prefs ->
            prefs[KEY_MAX_RECORDING_MINUTES]?.toIntOrNull()
                ?.takeIf { it == 60 || it == 120 || it == 240 } ?: 120
        }

    /** The companion pairing token, or null when no phone is paired. */
    val companionToken: Flow<String?> =
        context.settingsDataStore.data.map { prefs ->
            prefs[KEY_COMPANION_TOKEN]
        }

    /**
     * Mark one sync type dirty (v0.8.0): local data of that type
     * changed at this moment. Called by the activities whenever they
     * change favourites, playlists, settings or VOD positions — and
     * by the settings setters below for the settings type. Unlicensed
     * devices mark dirty too: the timestamps are what let an offline
     * edit win over an older server copy once the device is licensed.
     */
    suspend fun markSyncDirty(type: String) {
        val key = when (type) {
            "favourites" -> KEY_SYNC_DIRTY_FAVOURITES
            "playlists" -> KEY_SYNC_DIRTY_PLAYLISTS
            "settings" -> KEY_SYNC_DIRTY_SETTINGS
            "vod_positions" -> KEY_SYNC_DIRTY_VOD_POSITIONS
            else -> return
        }
        context.settingsDataStore.edit { it[key] = System.currentTimeMillis() }
    }

    /** Last local change time (Unix ms) for one sync type, or 0. */
    suspend fun syncDirtyMs(type: String): Long {
        val key = when (type) {
            "favourites" -> KEY_SYNC_DIRTY_FAVOURITES
            "playlists" -> KEY_SYNC_DIRTY_PLAYLISTS
            "settings" -> KEY_SYNC_DIRTY_SETTINGS
            "vod_positions" -> KEY_SYNC_DIRTY_VOD_POSITIONS
            else -> return 0L
        }
        return context.settingsDataStore.data.first()[key] ?: 0L
    }

    suspend fun setSourceEnabled(sourceId: Int, enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[KEY_DISABLED_SOURCES]
                ?.split(",")
                ?.mapNotNull { it.trim().toIntOrNull() }
                ?.toMutableSet() ?: mutableSetOf()
            if (enabled) current.remove(sourceId) else current.add(sourceId)
            prefs[KEY_DISABLED_SOURCES] = current.sorted().joinToString(",")
            prefs[KEY_SYNC_DIRTY_SETTINGS] = System.currentTimeMillis()
        }
    }

    suspend fun setBufferProfile(profile: BufferProfile) {
        context.settingsDataStore.edit {
            it[KEY_BUFFER_PROFILE] = profile.id
            it[KEY_SYNC_DIRTY_SETTINGS] = System.currentTimeMillis()
        }
    }

    suspend fun setStartOnBoot(enabled: Boolean) {
        context.settingsDataStore.edit {
            it[KEY_START_ON_BOOT] = enabled
            it[KEY_SYNC_DIRTY_SETTINGS] = System.currentTimeMillis()
        }
    }

    suspend fun setClockFormat(format: ClockFormat) {
        context.settingsDataStore.edit {
            it[KEY_CLOCK_FORMAT] = format.id
            it[KEY_SYNC_DIRTY_SETTINGS] = System.currentTimeMillis()
        }
    }

    suspend fun setAccent(accentId: String) {
        context.settingsDataStore.edit {
            it[KEY_ACCENT] = if (accentId == ACCENT_WHITE) ACCENT_WHITE else ACCENT_RED
            it[KEY_SYNC_DIRTY_SETTINGS] = System.currentTimeMillis()
        }
    }

    suspend fun setAspectMode(mode: AspectMode) {
        context.settingsDataStore.edit {
            it[KEY_ASPECT_MODE] = mode.id
            it[KEY_SYNC_DIRTY_SETTINGS] = System.currentTimeMillis()
        }
    }

    suspend fun setPlaybackSpeed(speed: Float) {
        context.settingsDataStore.edit {
            it[KEY_PLAYBACK_SPEED] = speed
            it[KEY_SYNC_DIRTY_SETTINGS] = System.currentTimeMillis()
        }
    }

    suspend fun setDecoderFallback(enabled: Boolean) {
        context.settingsDataStore.edit {
            it[KEY_DECODER_FALLBACK] = enabled
            it[KEY_SYNC_DIRTY_SETTINGS] = System.currentTimeMillis()
        }
    }

    suspend fun setGuideHoursAhead(hours: Int) {
        context.settingsDataStore.edit {
            it[KEY_GUIDE_HOURS_AHEAD] = hours.coerceIn(1, 24).toString()
            it[KEY_SYNC_DIRTY_SETTINGS] = System.currentTimeMillis()
        }
    }

    suspend fun setMultiViewEnabled(enabled: Boolean) {
        context.settingsDataStore.edit {
            it[KEY_MULTIVIEW_ENABLED] = enabled
            it[KEY_SYNC_DIRTY_SETTINGS] = System.currentTimeMillis()
        }
    }

    suspend fun setMultiViewLayout(panes: Int) {
        context.settingsDataStore.edit {
            it[KEY_MULTIVIEW_LAYOUT] = (if (panes == 4) 4 else 2).toString()
            it[KEY_SYNC_DIRTY_SETTINGS] = System.currentTimeMillis()
        }
    }

    suspend fun setParentalPinHash(hash: String?) {
        context.settingsDataStore.edit {
            if (hash == null) it.remove(KEY_PARENTAL_PIN_HASH)
            else it[KEY_PARENTAL_PIN_HASH] = hash
        }
    }

    suspend fun setLockedCategories(categories: Set<String>) {
        context.settingsDataStore.edit {
            it[KEY_LOCKED_CATEGORIES] = categories.joinToString("\u001f")
            it[KEY_SYNC_DIRTY_SETTINGS] = System.currentTimeMillis()
        }
    }

    suspend fun setLockedChannelIds(ids: Set<Int>) {
        context.settingsDataStore.edit {
            it[KEY_LOCKED_CHANNELS] = ids.sorted().joinToString(",")
            it[KEY_SYNC_DIRTY_SETTINGS] = System.currentTimeMillis()
        }
    }

    suspend fun setRecordingStorage(location: String) {
        context.settingsDataStore.edit {
            it[KEY_RECORDING_STORAGE] =
                if (location == RECORDING_INTERNAL) RECORDING_INTERNAL
                else RECORDING_EXTERNAL
            it[KEY_SYNC_DIRTY_SETTINGS] = System.currentTimeMillis()
        }
    }

    suspend fun setTimeshiftEnabled(enabled: Boolean) {
        context.settingsDataStore.edit {
            it[KEY_TIMESHIFT_ENABLED] = enabled
            it[KEY_SYNC_DIRTY_SETTINGS] = System.currentTimeMillis()
        }
    }

    suspend fun setTimeshiftMinutes(minutes: Int) {
        context.settingsDataStore.edit {
            it[KEY_TIMESHIFT_MINUTES] =
                (if (minutes == 15 || minutes == 60) minutes else 30).toString()
            it[KEY_SYNC_DIRTY_SETTINGS] = System.currentTimeMillis()
        }
    }

    suspend fun setRecordingRetentionDays(days: Int) {
        context.settingsDataStore.edit {
            it[KEY_RECORDING_RETENTION_DAYS] =
                (if (days == 0 || days == 7 || days == 14) days else 30).toString()
            it[KEY_SYNC_DIRTY_SETTINGS] = System.currentTimeMillis()
        }
    }

    suspend fun setMaxRecordingMinutes(minutes: Int) {
        context.settingsDataStore.edit {
            it[KEY_MAX_RECORDING_MINUTES] =
                (if (minutes == 60 || minutes == 240) minutes else 120).toString()
            it[KEY_SYNC_DIRTY_SETTINGS] = System.currentTimeMillis()
        }
    }

    /** Synchronous read for the companion server (token check per
     * message). Never logged. */
    suspend fun companionToken(): String? =
        context.settingsDataStore.data.first()[KEY_COMPANION_TOKEN]

    /** Store the token issued at pairing, or clear it on unpair. */
    suspend fun setCompanionToken(token: String?) {
        context.settingsDataStore.edit {
            if (token == null) it.remove(KEY_COMPANION_TOKEN)
            else it[KEY_COMPANION_TOKEN] = token
        }
    }

    suspend fun addRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        context.settingsDataStore.edit { prefs ->
            val current = prefs[KEY_RECENT_SEARCHES]
                ?.split("\u001f")
                ?.filter { it.isNotEmpty() }
                ?.toMutableList() ?: mutableListOf()
            current.remove(clean)
            current.add(0, clean)
            prefs[KEY_RECENT_SEARCHES] = current.take(10).joinToString("\u001f")
        }
    }

    suspend fun clearRecentSearches() {
        context.settingsDataStore.edit { it.remove(KEY_RECENT_SEARCHES) }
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

    // ------------------------------------------------------- backup / restore

    // The snapshot type lives in the :proapi module now (v0.8.0) so
    // the backup code and the sync code share one definition. What it
    // carries — and what it deliberately leaves out (parental PIN
    // hash, companion token, playlist credentials) — is documented
    // on the type itself in proapi/ProContract.kt.
    suspend fun snapshotSettings(): SettingsSnapshot {
        val prefs = context.settingsDataStore.data.first()
        return SettingsSnapshot(
            bufferProfile = prefs[KEY_BUFFER_PROFILE] ?: BufferProfile.DEFAULT.id,
            startOnBoot = prefs[KEY_START_ON_BOOT] ?: false,
            disabledSourceIds = prefs[KEY_DISABLED_SOURCES]
                ?.split(",")?.mapNotNull { it.trim().toIntOrNull() }?.toSet()
                ?: emptySet(),
            clockFormat = prefs[KEY_CLOCK_FORMAT] ?: ClockFormat.DEFAULT.id,
            accent = prefs[KEY_ACCENT] ?: ACCENT_RED,
            aspectMode = prefs[KEY_ASPECT_MODE] ?: AspectMode.DEFAULT.id,
            playbackSpeed = prefs[KEY_PLAYBACK_SPEED] ?: 1.0f,
            decoderFallback = prefs[KEY_DECODER_FALLBACK] ?: true,
            guideHoursAhead = prefs[KEY_GUIDE_HOURS_AHEAD]?.toIntOrNull() ?: 6,
            multiViewEnabled = prefs[KEY_MULTIVIEW_ENABLED] ?: false,
            multiViewLayout = prefs[KEY_MULTIVIEW_LAYOUT]?.toIntOrNull()
                ?.takeIf { it == 2 || it == 4 } ?: 2,
            lockedCategories = prefs[KEY_LOCKED_CATEGORIES]
                ?.split("\u001f")?.filter { it.isNotEmpty() }?.toSet() ?: emptySet(),
            lockedChannelIds = prefs[KEY_LOCKED_CHANNELS]
                ?.split(",")?.mapNotNull { it.trim().toIntOrNull() }?.toSet()
                ?: emptySet(),
            recordingStorage = prefs[KEY_RECORDING_STORAGE]
                ?.takeIf { it == RECORDING_INTERNAL || it == RECORDING_EXTERNAL }
                ?: RECORDING_EXTERNAL,
            timeshiftEnabled = prefs[KEY_TIMESHIFT_ENABLED] ?: true,
            timeshiftMinutes = prefs[KEY_TIMESHIFT_MINUTES]?.toIntOrNull()
                ?.takeIf { it == 15 || it == 30 || it == 60 } ?: 30,
            recordingRetentionDays = prefs[KEY_RECORDING_RETENTION_DAYS]?.toIntOrNull()
                ?.takeIf { it == 0 || it == 7 || it == 14 || it == 30 } ?: 30,
            maxRecordingMinutes = prefs[KEY_MAX_RECORDING_MINUTES]?.toIntOrNull()
                ?.takeIf { it == 60 || it == 120 || it == 240 } ?: 120
        )
    }

    /**
     * Restore settings from a snapshot. A restore is a local change,
     * so it marks the settings type dirty by default (the next sync
     * uploads the restored settings). The sync adapter passes
     * markDirty=false when applying a DOWNLOADED copy — stamping it
     * dirty there would bounce the same snapshot straight back to
     * the server as if it were a newer local edit.
     */
    suspend fun restoreSettings(snapshot: SettingsSnapshot, markDirty: Boolean = true) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_BUFFER_PROFILE] = snapshot.bufferProfile
            prefs[KEY_START_ON_BOOT] = snapshot.startOnBoot
            prefs[KEY_DISABLED_SOURCES] = snapshot.disabledSourceIds.sorted().joinToString(",")
            prefs[KEY_CLOCK_FORMAT] = snapshot.clockFormat
            prefs[KEY_ACCENT] = snapshot.accent
            prefs[KEY_ASPECT_MODE] = snapshot.aspectMode
            prefs[KEY_PLAYBACK_SPEED] = snapshot.playbackSpeed
            prefs[KEY_DECODER_FALLBACK] = snapshot.decoderFallback
            prefs[KEY_GUIDE_HOURS_AHEAD] = snapshot.guideHoursAhead.toString()
            prefs[KEY_MULTIVIEW_ENABLED] = snapshot.multiViewEnabled
            prefs[KEY_MULTIVIEW_LAYOUT] = snapshot.multiViewLayout.toString()
            prefs[KEY_LOCKED_CATEGORIES] = snapshot.lockedCategories.joinToString("\u001f")
            prefs[KEY_LOCKED_CHANNELS] = snapshot.lockedChannelIds.sorted().joinToString(",")
            prefs[KEY_RECORDING_STORAGE] = snapshot.recordingStorage
            prefs[KEY_TIMESHIFT_ENABLED] = snapshot.timeshiftEnabled
            prefs[KEY_TIMESHIFT_MINUTES] = snapshot.timeshiftMinutes.toString()
            prefs[KEY_RECORDING_RETENTION_DAYS] = snapshot.recordingRetentionDays.toString()
            prefs[KEY_MAX_RECORDING_MINUTES] = snapshot.maxRecordingMinutes.toString()
            // A restore is a local change: the restored settings are
            // newer than anything the server holds. (Skipped when
            // applying a downloaded copy — see the markDirty param.)
            if (markDirty) {
                prefs[KEY_SYNC_DIRTY_SETTINGS] = System.currentTimeMillis()
            }
        }
    }
}

/** SHA-256 hex of a parental PIN (on-device only, never sent anywhere). */
fun hashPin(pin: String): String {
    val digest = java.security.MessageDigest.getInstance("SHA-256")
    val bytes = digest.digest(pin.toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
}
