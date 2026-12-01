package ca.goattees.northstream.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** On-device per-channel management (Phase 3): favorites, hiding, local
 * display rename, and manual ordering. One row per channel, created
 * lazily — a channel with no row uses the defaults (not favorite, not
 * hidden, API name, appended at the end of the order). */
data class ChannelPrefs(
    val channelId: Int,
    val favorite: Boolean = false,
    val hidden: Boolean = false,
    val displayName: String? = null,
    val sortOrder: Int = 0
)

/**
 * On-device cache (plain SQLite — Room is NOT in the offline dependency
 * closure, plan §15 deviation; same cache function, no new dependency).
 *
 * - channels: cache of the API channel list, populated when the backend is
 *   reachable. The full channel JSON (streams included) is stored, so a
 *   cached channel can still play when the backend is unreachable. The
 *   home screen reads this when the backend is unreachable and labels it
 *   as cached data with its age.
 * - channel_prefs: favorites / hidden / display rename / sort order.
 * - diagnostics: bounded on-device log for the Anti-Freeze engine (§8.1) —
 *   rebuffer events, load errors, track changes, retry counts and recovery
 *   actions. Capped at ~200 entries; oldest dropped.
 */
class ChannelCache(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        const val DATABASE_NAME = "northstream.db"
        const val DATABASE_VERSION = 7
        const val MAX_DIAGNOSTIC_ENTRIES = 200

        private const val TABLE_CHANNELS = "channels"
        private const val TABLE_DIAGNOSTICS = "diagnostics"
        private const val TABLE_PREFS = "channel_prefs"
        private const val TABLE_EPG = "epg_programmes"
        private const val TABLE_PLAYLISTS = "user_playlists"
        private const val TABLE_PLAYLIST_CHANNELS = "playlist_channels"
        private const val TABLE_REMINDERS = "reminders"
        private const val TABLE_RECORDINGS = "recordings"
        private const val TABLE_SCHEDULED_RECORDINGS = "scheduled_recordings"
        private const val TABLE_SERIES_SUBSCRIPTIONS = "series_subscriptions"
        private const val TABLE_VOD_POSITIONS = "vod_positions"
    }

    private val json = Json { ignoreUnknownKeys = true }

    override fun onCreate(db: SQLiteDatabase) {
        createChannels(db)
        createPrefs(db)
        createEpg(db)
        createPlaylists(db)
        createReminders(db)
        createRecordings(db)
        db.execSQL(
            """CREATE TABLE $TABLE_DIAGNOSTICS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                ts INTEGER,
                type TEXT,
                message TEXT
            )"""
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            // v1 cached the Phase 2 model (String id, no streams) — it
            // cannot serve the Phase 3 model, so the cache is rebuilt from
            // the API on the next fetch. Diagnostics are preserved.
            db.execSQL("DROP TABLE IF EXISTS $TABLE_CHANNELS")
            createChannels(db)
            createPrefs(db)
        }
        if (oldVersion < 3) {
            // v3 adds the Phase 5 EPG cache only. Channels, prefs and
            // diagnostics are preserved untouched.
            createEpg(db)
        }
        if (oldVersion < 4) {
            // v4 adds user playlists (v0.4.0, TiviMate model). Everything
            // else is preserved untouched.
            createPlaylists(db)
        }
        if (oldVersion == 4) {
            // v5 adds a stored order for user playlists (v0.4.1): the
            // sort_order column on user_playlists, backfilled from the
            // row id so existing playlists keep the order they were
            // listed in (id ASC). Only a v4 database needs this — older
            // ones get the column from createPlaylists above, and fresh
            // installs from onCreate. Nothing else changes.
            db.execSQL(
                "ALTER TABLE $TABLE_PLAYLISTS " +
                    "ADD COLUMN sort_order INTEGER NOT NULL DEFAULT 0"
            )
            db.execSQL("UPDATE $TABLE_PLAYLISTS SET sort_order = id")
        }
        if (oldVersion < 6) {
            // v6 adds show reminders (v0.5.0). Everything else is
            // preserved untouched.
            createReminders(db)
        }
        if (oldVersion < 7) {
            // v7 adds recording / DVR + VOD continue-watching (v0.6.0).
            // Everything else is preserved untouched.
            createRecordings(db)
        }
    }

    private fun createChannels(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE $TABLE_CHANNELS (
                id INTEGER PRIMARY KEY,
                iptv_org_id TEXT,
                name TEXT,
                country TEXT,
                json TEXT,
                cached_at INTEGER
            )"""
        )
    }

    private fun createPrefs(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE $TABLE_PREFS (
                channel_id INTEGER PRIMARY KEY,
                favorite INTEGER NOT NULL DEFAULT 0,
                hidden INTEGER NOT NULL DEFAULT 0,
                display_name TEXT,
                sort_order INTEGER NOT NULL DEFAULT 0
            )"""
        )
    }

    /**
     * EPG cache (Phase 5): one row per programme. Times are stored in
     * milliseconds UTC; cached_at is stamped at replace time so the
     * guide's age can be reported like the channel cache's age.
     * Channel names/logos are NOT stored here — the caller resolves them
     * from the channel list, so a rename never leaves the guide stale.
     */
    private fun createEpg(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS $TABLE_EPG (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                channel_id INTEGER,
                title TEXT,
                description TEXT,
                start_ms INTEGER,
                stop_ms INTEGER,
                icon TEXT,
                categories_json TEXT,
                cached_at INTEGER
            )"""
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_epg_channel_start " +
                "ON $TABLE_EPG (channel_id, start_ms)"
        )
    }

    /** Replace the whole EPG cache with a fresh guide payload. */
    fun replaceGuide(channels: List<GuideChannel>) {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            db.delete(TABLE_EPG, null, null)
            for (channel in channels) {
                for (programme in channel.programmes) {
                    val values = ContentValues().apply {
                        put("channel_id", channel.channel_id)
                        put("title", programme.title)
                        put("description", programme.description)
                        put("start_ms", programme.start * 1_000)
                        put("stop_ms", programme.stop * 1_000)
                        put("icon", programme.icon)
                        put(
                            "categories_json",
                            programme.categories?.let { json.encodeToString(it) }
                        )
                        put("cached_at", now)
                    }
                    db.insert(TABLE_EPG, null, values)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Cached guide overlapping [fromMs, toMs), grouped per channel in
     * start order. channelIds null = all cached channels. Names/logos
     * come back empty — resolve them from the channel list.
     */
    fun getGuide(
        channelIds: List<Int>?,
        fromMs: Long,
        toMs: Long
    ): List<GuideChannel> {
        val args = mutableListOf<String>()
        val where = StringBuilder("stop_ms > ? AND start_ms < ?")
        args += fromMs.toString()
        args += toMs.toString()
        if (!channelIds.isNullOrEmpty()) {
            val placeholders = channelIds.joinToString(",") { "?" }
            where.append(" AND channel_id IN ($placeholders)")
            channelIds.forEach { args += it.toString() }
        }
        val grouped = linkedMapOf<Int, MutableList<GuideProgramme>>()
        readableDatabase.query(
            TABLE_EPG, null, where.toString(), args.toTypedArray(),
            null, null, "channel_id ASC, start_ms ASC"
        ).use { cursor ->
            val chCol = cursor.getColumnIndexOrThrow("channel_id")
            val titleCol = cursor.getColumnIndexOrThrow("title")
            val descCol = cursor.getColumnIndexOrThrow("description")
            val startCol = cursor.getColumnIndexOrThrow("start_ms")
            val stopCol = cursor.getColumnIndexOrThrow("stop_ms")
            val iconCol = cursor.getColumnIndexOrThrow("icon")
            val catCol = cursor.getColumnIndexOrThrow("categories_json")
            while (cursor.moveToNext()) {
                val categories = cursor.getString(catCol)?.let { raw ->
                    runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull()
                }
                val programme = GuideProgramme(
                    title = cursor.getString(titleCol) ?: "",
                    description = cursor.getString(descCol),
                    start = cursor.getLong(startCol) / 1_000,
                    stop = cursor.getLong(stopCol) / 1_000,
                    icon = cursor.getString(iconCol),
                    categories = categories
                )
                grouped.getOrPut(cursor.getInt(chCol)) { mutableListOf() } += programme
            }
        }
        return grouped.map { (channelId, programmes) ->
            GuideChannel(channel_id = channelId, programmes = programmes)
        }
    }

    /** Timestamp (ms) of the newest cached programme row, or 0 if never cached. */
    fun getGuideTimeMs(): Long {
        readableDatabase.rawQuery(
            "SELECT MAX(cached_at) FROM $TABLE_EPG", null
        ).use { cursor ->
            return if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else 0L
        }
    }

    /** Replace the whole channel cache with a fresh API payload. */
    fun replaceChannels(channels: List<Channel>) {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            db.delete(TABLE_CHANNELS, null, null)
            for (channel in channels) {
                val values = ContentValues().apply {
                    put("id", channel.id)
                    put("iptv_org_id", channel.iptv_org_id)
                    put("name", channel.name)
                    put("country", channel.country)
                    // Full channel JSON (streams included) — the cache is
                    // only useful if a cached channel can still play.
                    put("json", json.encodeToString(channel))
                    put("cached_at", now)
                }
                db.insertWithOnConflict(
                    TABLE_CHANNELS, null, values, SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            // Every cached channel gets a prefs row so ordering is stable:
            // new channels append after the existing order.
            var maxOrder = db.rawQuery(
                "SELECT MAX(sort_order) FROM $TABLE_PREFS", null
            ).use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getInt(0) else -1
            }
            for (channel in channels) {
                val exists = db.rawQuery(
                    "SELECT 1 FROM $TABLE_PREFS WHERE channel_id = ?",
                    arrayOf(channel.id.toString())
                ).use { cursor -> cursor.count > 0 }
                if (!exists) {
                    maxOrder++
                    val values = ContentValues().apply {
                        put("channel_id", channel.id)
                        put("favorite", 0)
                        put("hidden", 0)
                        put("sort_order", maxOrder)
                    }
                    db.insert(TABLE_PREFS, null, values)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** All cached channels, newest cache first. Empty list when never cached. */
    fun getCachedChannels(): List<Channel> {
        val out = mutableListOf<Channel>()
        readableDatabase.query(
            TABLE_CHANNELS, null, null, null, null, null, "cached_at DESC"
        ).use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow("id")
            val orgCol = cursor.getColumnIndexOrThrow("iptv_org_id")
            val nameCol = cursor.getColumnIndexOrThrow("name")
            val countryCol = cursor.getColumnIndexOrThrow("country")
            val jsonCol = cursor.getColumnIndexOrThrow("json")
            while (cursor.moveToNext()) {
                val raw = cursor.getString(jsonCol)
                val decoded = runCatching {
                    raw?.let { json.decodeFromString<Channel>(it) }
                }.getOrNull()
                out += decoded ?: Channel(
                    id = cursor.getInt(idCol),
                    iptv_org_id = cursor.getString(orgCol),
                    name = cursor.getString(nameCol),
                    country = cursor.getString(countryCol)
                )
            }
        }
        return out
    }

    /** Timestamp (ms) of the newest cached channel row, or 0 if never cached. */
    fun getCacheTimeMs(): Long {
        readableDatabase.rawQuery(
            "SELECT MAX(cached_at) FROM $TABLE_CHANNELS", null
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getLong(0) else 0L
        }
    }

    // ------------------------------------------------------------ channel prefs

    /** All stored channel prefs, keyed by channel id. */
    fun getChannelPrefs(): Map<Int, ChannelPrefs> {
        val out = mutableMapOf<Int, ChannelPrefs>()
        readableDatabase.query(
            TABLE_PREFS, null, null, null, null, null, null
        ).use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow("channel_id")
            val favCol = cursor.getColumnIndexOrThrow("favorite")
            val hidCol = cursor.getColumnIndexOrThrow("hidden")
            val nameCol = cursor.getColumnIndexOrThrow("display_name")
            val orderCol = cursor.getColumnIndexOrThrow("sort_order")
            while (cursor.moveToNext()) {
                val id = cursor.getInt(idCol)
                out[id] = ChannelPrefs(
                    channelId = id,
                    favorite = cursor.getInt(favCol) == 1,
                    hidden = cursor.getInt(hidCol) == 1,
                    displayName = cursor.getString(nameCol),
                    sortOrder = cursor.getInt(orderCol)
                )
            }
        }
        return out
    }

    fun setFavorite(channelId: Int, favorite: Boolean) =
        updatePref(channelId) { it.put("favorite", if (favorite) 1 else 0) }

    fun setHidden(channelId: Int, hidden: Boolean) =
        updatePref(channelId) { it.put("hidden", if (hidden) 1 else 0) }

    /** Null clears the local rename (the API name is shown again). */
    fun setDisplayName(channelId: Int, name: String?) =
        updatePref(channelId) { it.put("display_name", name) }

    /** Swap the sort order of two channels (move up / move down). */
    fun swapSortOrder(idA: Int, idB: Int) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val orderA = db.rawQuery(
                "SELECT sort_order FROM $TABLE_PREFS WHERE channel_id = ?",
                arrayOf(idA.toString())
            ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else null }
            val orderB = db.rawQuery(
                "SELECT sort_order FROM $TABLE_PREFS WHERE channel_id = ?",
                arrayOf(idB.toString())
            ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else null }
            if (orderA != null && orderB != null) {
                db.execSQL(
                    "UPDATE $TABLE_PREFS SET sort_order = ? WHERE channel_id = ?",
                    arrayOf<Any?>(orderB, idA)
                )
                db.execSQL(
                    "UPDATE $TABLE_PREFS SET sort_order = ? WHERE channel_id = ?",
                    arrayOf<Any?>(orderA, idB)
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Update-then-insert (no UPSERT: it needs SQLite 3.24, newer than the
     * minSdk 21 floor). A brand-new row appends at the end of the order.
     */
    private fun updatePref(channelId: Int, fill: (ContentValues) -> Unit) {
        val db = writableDatabase
        val values = ContentValues().apply { fill(this) }
        val updated = db.update(
            TABLE_PREFS, values, "channel_id = ?", arrayOf(channelId.toString())
        )
        if (updated == 0) {
            val maxOrder = db.rawQuery(
                "SELECT MAX(sort_order) FROM $TABLE_PREFS", null
            ).use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getInt(0) else -1
            }
            val insertValues = ContentValues().apply {
                put("channel_id", channelId)
                put("favorite", 0)
                put("hidden", 0)
                put("sort_order", maxOrder + 1)
                fill(this)
            }
            db.insertWithOnConflict(
                TABLE_PREFS, null, insertValues, SQLiteDatabase.CONFLICT_IGNORE
            )
        }
    }

    /**
     * User playlists (v0.4.0, TiviMate model): entered ON THE DEVICE and
     * stored here only — playlist data and credentials NEVER go to the
     * shared backend. The Xtream password lives in this table, on-device
     * only; it is never logged and never included in a backup export.
     * Playlist channels are stored as JSON rows; the app rebuilds them
     * into Channel objects with negative ids at load time.
     */
    private fun createPlaylists(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS $TABLE_PLAYLISTS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                kind TEXT NOT NULL,
                url TEXT NOT NULL,
                username TEXT,
                password TEXT,
                channel_count INTEGER NOT NULL DEFAULT 0,
                last_refresh_ms INTEGER NOT NULL DEFAULT 0,
                last_error TEXT,
                sort_order INTEGER NOT NULL DEFAULT 0
            )"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS $TABLE_PLAYLIST_CHANNELS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                playlist_id INTEGER NOT NULL,
                sort_index INTEGER NOT NULL,
                json TEXT NOT NULL
            )"""
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_playlist_channels_playlist " +
                "ON $TABLE_PLAYLIST_CHANNELS (playlist_id, sort_index)"
        )
    }

    /**
     * Show reminders (v0.5.0): set from a guide programme, stored
     * on-device only. `fired` = the start time arrived; `acknowledged`
     * = the user has seen the alert (or dismissed it). A reminder whose
     * start passed while the app was closed is still `fired` by the
     * alarm receiver, and shows as missed until acknowledged.
     */
    private fun createReminders(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS $TABLE_REMINDERS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                channel_id INTEGER NOT NULL,
                channel_name TEXT NOT NULL,
                programme_title TEXT NOT NULL,
                start_ms INTEGER NOT NULL,
                stop_ms INTEGER NOT NULL,
                created_ms INTEGER NOT NULL,
                fired INTEGER NOT NULL DEFAULT 0,
                acknowledged INTEGER NOT NULL DEFAULT 0
            )"""
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_reminders_start " +
                "ON $TABLE_REMINDERS (start_ms)"
        )
    }

    /**
     * Recording / DVR + VOD continue-watching (v0.6.0). Recordings are
     * folders of HLS segments plus a local playlist, written by the
     * segment recorder — the database holds only the folder path and
     * the recording's status, never the media itself.
     */
    private fun createRecordings(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS $TABLE_RECORDINGS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                channel_id INTEGER NOT NULL,
                channel_name TEXT NOT NULL,
                programme_title TEXT,
                started_ms INTEGER NOT NULL,
                ended_ms INTEGER NOT NULL DEFAULT 0,
                status TEXT NOT NULL,
                file_dir TEXT NOT NULL,
                playlist_name TEXT NOT NULL DEFAULT 'recording.m3u8',
                size_bytes INTEGER NOT NULL DEFAULT 0,
                duration_ms INTEGER NOT NULL DEFAULT 0,
                reason TEXT
            )"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS $TABLE_SCHEDULED_RECORDINGS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                channel_id INTEGER NOT NULL,
                channel_name TEXT NOT NULL,
                programme_title TEXT NOT NULL,
                start_ms INTEGER NOT NULL,
                stop_ms INTEGER NOT NULL,
                series_key TEXT,
                status TEXT NOT NULL DEFAULT 'scheduled',
                recording_id INTEGER,
                reason TEXT
            )"""
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_sched_start " +
                "ON $TABLE_SCHEDULED_RECORDINGS (start_ms)"
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS $TABLE_SERIES_SUBSCRIPTIONS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                channel_id INTEGER NOT NULL,
                channel_name TEXT NOT NULL,
                title_key TEXT NOT NULL,
                title_display TEXT NOT NULL,
                created_ms INTEGER NOT NULL,
                UNIQUE(channel_id, title_key)
            )"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS $TABLE_VOD_POSITIONS (
                identifier TEXT PRIMARY KEY,
                position_ms INTEGER NOT NULL,
                duration_ms INTEGER NOT NULL,
                updated_ms INTEGER NOT NULL
            )"""
        )
    }

    /** Insert a reminder; returns its row id. */
    fun addReminder(
        channelId: Int,
        channelName: String,
        programmeTitle: String,
        startMs: Long,
        stopMs: Long
    ): Long {
        val values = ContentValues().apply {
            put("channel_id", channelId)
            put("channel_name", channelName)
            put("programme_title", programmeTitle)
            put("start_ms", startMs)
            put("stop_ms", stopMs)
            put("created_ms", System.currentTimeMillis())
            put("fired", 0)
            put("acknowledged", 0)
        }
        return writableDatabase.insert(TABLE_REMINDERS, null, values)
    }

    /** True when a reminder already exists for this channel + programme start. */
    fun hasReminder(channelId: Int, startMs: Long): Boolean {
        readableDatabase.rawQuery(
            "SELECT 1 FROM $TABLE_REMINDERS WHERE channel_id = ? AND start_ms = ?",
            arrayOf(channelId.toString(), startMs.toString())
        ).use { cursor -> return cursor.count > 0 }
    }

    /** All reminders, soonest start first. */
    fun getReminders(): List<Reminder> {
        val out = mutableListOf<Reminder>()
        readableDatabase.query(
            TABLE_REMINDERS, null, null, null, null, null, "start_ms ASC"
        ).use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow("id")
            val chCol = cursor.getColumnIndexOrThrow("channel_id")
            val nameCol = cursor.getColumnIndexOrThrow("channel_name")
            val titleCol = cursor.getColumnIndexOrThrow("programme_title")
            val startCol = cursor.getColumnIndexOrThrow("start_ms")
            val stopCol = cursor.getColumnIndexOrThrow("stop_ms")
            val createdCol = cursor.getColumnIndexOrThrow("created_ms")
            val firedCol = cursor.getColumnIndexOrThrow("fired")
            val ackCol = cursor.getColumnIndexOrThrow("acknowledged")
            while (cursor.moveToNext()) {
                out += Reminder(
                    id = cursor.getInt(idCol),
                    channelId = cursor.getInt(chCol),
                    channelName = cursor.getString(nameCol) ?: "",
                    programmeTitle = cursor.getString(titleCol) ?: "",
                    startMs = cursor.getLong(startCol),
                    stopMs = cursor.getLong(stopCol),
                    createdMs = cursor.getLong(createdCol),
                    fired = cursor.getInt(firedCol) == 1,
                    acknowledged = cursor.getInt(ackCol) == 1
                )
            }
        }
        return out
    }

    /** One reminder by id, or null. */
    fun getReminder(id: Int): Reminder? =
        getReminders().firstOrNull { it.id == id }

    /** Reminders whose start time has arrived and have not fired yet. */
    fun getDueReminders(nowMs: Long): List<Reminder> =
        getReminders().filter { !it.fired && it.startMs <= nowMs }

    /** Reminders that fired but the user has not seen yet. */
    fun getUnacknowledgedFired(): List<Reminder> =
        getReminders().filter { it.fired && !it.acknowledged }

    /** Pending (not yet fired) reminders — for re-scheduling alarms after a reboot. */
    fun getPendingReminders(nowMs: Long): List<Reminder> =
        getReminders().filter { !it.fired && it.startMs > nowMs }

    fun markReminderFired(id: Int) {
        val values = ContentValues().apply { put("fired", 1) }
        writableDatabase.update(
            TABLE_REMINDERS, values, "id = ?", arrayOf(id.toString())
        )
    }

    fun acknowledgeReminder(id: Int) {
        val values = ContentValues().apply { put("acknowledged", 1) }
        writableDatabase.update(
            TABLE_REMINDERS, values, "id = ?", arrayOf(id.toString())
        )
    }

    fun deleteReminder(id: Int) {
        writableDatabase.delete(
            TABLE_REMINDERS, "id = ?", arrayOf(id.toString())
        )
    }

    // -------------------------------------------------------------- recordings

    /** Insert a recording row (status "recording"); returns its row id. */
    fun addRecording(
        channelId: Int,
        channelName: String,
        programmeTitle: String?,
        fileDir: String
    ): Long {
        val values = ContentValues().apply {
            put("channel_id", channelId)
            put("channel_name", channelName)
            put("programme_title", programmeTitle)
            put("started_ms", System.currentTimeMillis())
            put("status", "recording")
            put("file_dir", fileDir)
        }
        return writableDatabase.insert(TABLE_RECORDINGS, null, values)
    }

    /** Finalize a recording row when its capture ends. */
    fun finishRecording(
        id: Int,
        status: String,
        sizeBytes: Long,
        durationMs: Long,
        reason: String?
    ) {
        val values = ContentValues().apply {
            put("ended_ms", System.currentTimeMillis())
            put("status", status)
            put("size_bytes", sizeBytes)
            put("duration_ms", durationMs)
            put("reason", reason)
        }
        writableDatabase.update(
            TABLE_RECORDINGS, values, "id = ?", arrayOf(id.toString())
        )
    }

    /** All recordings, newest first. */
    fun getRecordings(): List<Recording> {
        val out = mutableListOf<Recording>()
        readableDatabase.query(
            TABLE_RECORDINGS, null, null, null, null, null, "started_ms DESC"
        ).use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow("id")
            val chCol = cursor.getColumnIndexOrThrow("channel_id")
            val nameCol = cursor.getColumnIndexOrThrow("channel_name")
            val titleCol = cursor.getColumnIndexOrThrow("programme_title")
            val startCol = cursor.getColumnIndexOrThrow("started_ms")
            val endCol = cursor.getColumnIndexOrThrow("ended_ms")
            val statusCol = cursor.getColumnIndexOrThrow("status")
            val dirCol = cursor.getColumnIndexOrThrow("file_dir")
            val listCol = cursor.getColumnIndexOrThrow("playlist_name")
            val sizeCol = cursor.getColumnIndexOrThrow("size_bytes")
            val durCol = cursor.getColumnIndexOrThrow("duration_ms")
            val reasonCol = cursor.getColumnIndexOrThrow("reason")
            while (cursor.moveToNext()) {
                out += Recording(
                    id = cursor.getInt(idCol),
                    channelId = cursor.getInt(chCol),
                    channelName = cursor.getString(nameCol) ?: "",
                    programmeTitle = cursor.getString(titleCol),
                    startedMs = cursor.getLong(startCol),
                    endedMs = cursor.getLong(endCol),
                    status = cursor.getString(statusCol) ?: "recording",
                    fileDir = cursor.getString(dirCol) ?: "",
                    playlistName = cursor.getString(listCol) ?: "recording.m3u8",
                    sizeBytes = cursor.getLong(sizeCol),
                    durationMs = cursor.getLong(durCol),
                    reason = cursor.getString(reasonCol)
                )
            }
        }
        return out
    }

    fun getRecording(id: Int): Recording? =
        getRecordings().firstOrNull { it.id == id }

    fun deleteRecording(id: Int) {
        writableDatabase.delete(
            TABLE_RECORDINGS, "id = ?", arrayOf(id.toString())
        )
    }

    /** Total bytes of finished recordings (for the storage display). */
    fun recordingsSizeBytes(): Long {
        readableDatabase.rawQuery(
            "SELECT COALESCE(SUM(size_bytes), 0) FROM $TABLE_RECORDINGS",
            null
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getLong(0) else 0L
        }
    }

    // ----------------------------------------------------- scheduled recordings

    /** Insert a scheduled recording; returns its row id, or -1 when one
     * already exists for this channel + programme start (no duplicates). */
    fun addScheduledRecording(
        channelId: Int,
        channelName: String,
        programmeTitle: String,
        startMs: Long,
        stopMs: Long,
        seriesKey: String?
    ): Long {
        val existing = readableDatabase.rawQuery(
            "SELECT 1 FROM $TABLE_SCHEDULED_RECORDINGS " +
                "WHERE channel_id = ? AND start_ms = ? AND status IN " +
                "('scheduled', 'recording')",
            arrayOf(channelId.toString(), startMs.toString())
        ).use { cursor -> cursor.count > 0 }
        if (existing) return -1
        val values = ContentValues().apply {
            put("channel_id", channelId)
            put("channel_name", channelName)
            put("programme_title", programmeTitle)
            put("start_ms", startMs)
            put("stop_ms", stopMs)
            put("series_key", seriesKey)
            put("status", "scheduled")
        }
        return writableDatabase.insert(TABLE_SCHEDULED_RECORDINGS, null, values)
    }

    /** All scheduled recordings, soonest start first. */
    fun getScheduledRecordings(): List<ScheduledRecording> {
        val out = mutableListOf<ScheduledRecording>()
        readableDatabase.query(
            TABLE_SCHEDULED_RECORDINGS, null, null, null, null, null,
            "start_ms ASC"
        ).use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow("id")
            val chCol = cursor.getColumnIndexOrThrow("channel_id")
            val nameCol = cursor.getColumnIndexOrThrow("channel_name")
            val titleCol = cursor.getColumnIndexOrThrow("programme_title")
            val startCol = cursor.getColumnIndexOrThrow("start_ms")
            val stopCol = cursor.getColumnIndexOrThrow("stop_ms")
            val keyCol = cursor.getColumnIndexOrThrow("series_key")
            val statusCol = cursor.getColumnIndexOrThrow("status")
            val recCol = cursor.getColumnIndexOrThrow("recording_id")
            val reasonCol = cursor.getColumnIndexOrThrow("reason")
            while (cursor.moveToNext()) {
                out += ScheduledRecording(
                    id = cursor.getInt(idCol),
                    channelId = cursor.getInt(chCol),
                    channelName = cursor.getString(nameCol) ?: "",
                    programmeTitle = cursor.getString(titleCol) ?: "",
                    startMs = cursor.getLong(startCol),
                    stopMs = cursor.getLong(stopCol),
                    seriesKey = cursor.getString(keyCol),
                    status = cursor.getString(statusCol) ?: "scheduled",
                    recordingId = if (cursor.isNull(recCol)) null else cursor.getInt(recCol),
                    reason = cursor.getString(reasonCol)
                )
            }
        }
        return out
    }

    /** Scheduled recordings whose start has arrived and whose programme
     * has not ended yet — the ones the foreground poll may start. */
    fun getDueScheduledRecordings(nowMs: Long): List<ScheduledRecording> =
        getScheduledRecordings().filter {
            it.status == "scheduled" && it.startMs <= nowMs && nowMs < it.stopMs
        }

    /** True when a live scheduled/recording row already covers this
     * channel + programme start. */
    fun hasScheduledRecording(channelId: Int, startMs: Long): Boolean {
        readableDatabase.rawQuery(
            "SELECT 1 FROM $TABLE_SCHEDULED_RECORDINGS " +
                "WHERE channel_id = ? AND start_ms = ? AND status IN " +
                "('scheduled', 'recording')",
            arrayOf(channelId.toString(), startMs.toString())
        ).use { cursor -> return cursor.count > 0 }
    }

    fun markScheduledRecording(id: Int, status: String, reason: String? = null) {
        val values = ContentValues().apply {
            put("status", status)
            put("reason", reason)
        }
        writableDatabase.update(
            TABLE_SCHEDULED_RECORDINGS, values, "id = ?",
            arrayOf(id.toString())
        )
    }

    fun linkScheduledToRecording(scheduledId: Int, recordingId: Int) {
        val values = ContentValues().apply {
            put("status", "recording")
            put("recording_id", recordingId)
        }
        writableDatabase.update(
            TABLE_SCHEDULED_RECORDINGS, values, "id = ?",
            arrayOf(scheduledId.toString())
        )
    }

    fun deleteScheduledRecording(id: Int) {
        writableDatabase.delete(
            TABLE_SCHEDULED_RECORDINGS, "id = ?", arrayOf(id.toString())
        )
    }

    // ----------------------------------------------------- series subscriptions

    /** Insert a series subscription; returns its row id, or -1 when
     * this channel + title is already subscribed. */
    fun addSeriesSubscription(
        channelId: Int,
        channelName: String,
        titleKey: String,
        titleDisplay: String
    ): Long {
        val values = ContentValues().apply {
            put("channel_id", channelId)
            put("channel_name", channelName)
            put("title_key", titleKey)
            put("title_display", titleDisplay)
            put("created_ms", System.currentTimeMillis())
        }
        return writableDatabase.insertWithOnConflict(
            TABLE_SERIES_SUBSCRIPTIONS, null, values,
            SQLiteDatabase.CONFLICT_IGNORE
        )
    }

    fun getSeriesSubscriptions(): List<SeriesSubscription> {
        val out = mutableListOf<SeriesSubscription>()
        readableDatabase.query(
            TABLE_SERIES_SUBSCRIPTIONS, null, null, null, null, null,
            "created_ms ASC"
        ).use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow("id")
            val chCol = cursor.getColumnIndexOrThrow("channel_id")
            val nameCol = cursor.getColumnIndexOrThrow("channel_name")
            val keyCol = cursor.getColumnIndexOrThrow("title_key")
            val dispCol = cursor.getColumnIndexOrThrow("title_display")
            val createdCol = cursor.getColumnIndexOrThrow("created_ms")
            while (cursor.moveToNext()) {
                out += SeriesSubscription(
                    id = cursor.getInt(idCol),
                    channelId = cursor.getInt(chCol),
                    channelName = cursor.getString(nameCol) ?: "",
                    titleKey = cursor.getString(keyCol) ?: "",
                    titleDisplay = cursor.getString(dispCol) ?: "",
                    createdMs = cursor.getLong(createdCol)
                )
            }
        }
        return out
    }

    /** True when a subscription already covers this channel + title. */
    fun hasSeriesSubscription(channelId: Int, titleKey: String): Boolean {
        readableDatabase.rawQuery(
            "SELECT 1 FROM $TABLE_SERIES_SUBSCRIPTIONS " +
                "WHERE channel_id = ? AND title_key = ?",
            arrayOf(channelId.toString(), titleKey)
        ).use { cursor -> return cursor.count > 0 }
    }

    fun deleteSeriesSubscription(id: Int) {
        writableDatabase.delete(
            TABLE_SERIES_SUBSCRIPTIONS, "id = ?", arrayOf(id.toString())
        )
    }

    // ---------------------------------------------------------- VOD positions

    /** Save a continue-watching position (insert-or-replace). */
    fun saveVodPosition(identifier: String, positionMs: Long, durationMs: Long) {
        val values = ContentValues().apply {
            put("identifier", identifier)
            put("position_ms", positionMs)
            put("duration_ms", durationMs)
            put("updated_ms", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(
            TABLE_VOD_POSITIONS, null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun clearVodPosition(identifier: String) {
        writableDatabase.delete(
            TABLE_VOD_POSITIONS, "identifier = ?",
            arrayOf(identifier)
        )
    }

    /** All saved VOD positions, keyed by Archive identifier. */
    fun getVodPositions(): Map<String, VodPosition> {
        val out = mutableMapOf<String, VodPosition>()
        readableDatabase.query(
            TABLE_VOD_POSITIONS, null, null, null, null, null, null
        ).use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow("identifier")
            val posCol = cursor.getColumnIndexOrThrow("position_ms")
            val durCol = cursor.getColumnIndexOrThrow("duration_ms")
            val updCol = cursor.getColumnIndexOrThrow("updated_ms")
            while (cursor.moveToNext()) {
                val id = cursor.getString(idCol) ?: continue
                out[id] = VodPosition(
                    identifier = id,
                    positionMs = cursor.getLong(posCol),
                    durationMs = cursor.getLong(durCol),
                    updatedMs = cursor.getLong(updCol)
                )
            }
        }
        return out
    }

    /** Replace all saved VOD positions with a downloaded copy
     * (cloud sync, v0.8.0 — last-write-wins per payload). */
    fun replaceVodPositions(positions: List<VodPosition>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_VOD_POSITIONS, null, null)
            for (position in positions) {
                val values = ContentValues().apply {
                    put("identifier", position.identifier)
                    put("position_ms", position.positionMs)
                    put("duration_ms", position.durationMs)
                    put("updated_ms", position.updatedMs)
                }
                db.insert(TABLE_VOD_POSITIONS, null, values)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Insert a user playlist; returns its row id. New playlists go at
     * the end of the stored order (max sort_order + 1). */
    fun addPlaylist(
        name: String,
        kind: String,
        url: String,
        username: String?,
        password: String?
    ): Long {
        val db = writableDatabase
        val maxOrder = db.rawQuery(
            "SELECT MAX(sort_order) FROM $TABLE_PLAYLISTS", null
        ).use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getInt(0) else -1
        }
        val values = ContentValues().apply {
            put("name", name)
            put("kind", kind)
            put("url", url)
            put("username", username)
            put("password", password)
            put("sort_order", maxOrder + 1)
        }
        return db.insert(TABLE_PLAYLISTS, null, values)
    }

    /** Rename a playlist's display name only — the URL / server login
     * underneath is untouched. */
    fun renamePlaylist(playlistId: Int, name: String) {
        val values = ContentValues().apply { put("name", name) }
        writableDatabase.update(
            TABLE_PLAYLISTS, values, "id = ?", arrayOf(playlistId.toString())
        )
    }

    /** Set one playlist's stored order directly (cloud sync, v0.8.0). */
    fun setPlaylistOrder(playlistId: Int, sortOrder: Int) {
        val values = ContentValues().apply { put("sort_order", sortOrder) }
        writableDatabase.update(
            TABLE_PLAYLISTS, values, "id = ?", arrayOf(playlistId.toString())
        )
    }

    /** Swap two playlists' stored order (Move up / Move down). */
    fun swapPlaylistOrder(idA: Int, idB: Int) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val orderA = db.rawQuery(
                "SELECT sort_order FROM $TABLE_PLAYLISTS WHERE id = ?",
                arrayOf(idA.toString())
            ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else null }
            val orderB = db.rawQuery(
                "SELECT sort_order FROM $TABLE_PLAYLISTS WHERE id = ?",
                arrayOf(idB.toString())
            ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else null }
            if (orderA != null && orderB != null) {
                db.execSQL(
                    "UPDATE $TABLE_PLAYLISTS SET sort_order = ? WHERE id = ?",
                    arrayOf<Any?>(orderB, idA)
                )
                db.execSQL(
                    "UPDATE $TABLE_PLAYLISTS SET sort_order = ? WHERE id = ?",
                    arrayOf<Any?>(orderA, idB)
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** All user playlists (passwords NOT included — see getPlaylistPassword),
     * in the user's stored order. */
    fun getPlaylists(): List<UserPlaylist> {
        val out = mutableListOf<UserPlaylist>()
        readableDatabase.query(
            TABLE_PLAYLISTS, null, null, null, null, null, "sort_order ASC, id ASC"
        ).use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow("id")
            val nameCol = cursor.getColumnIndexOrThrow("name")
            val kindCol = cursor.getColumnIndexOrThrow("kind")
            val urlCol = cursor.getColumnIndexOrThrow("url")
            val userCol = cursor.getColumnIndexOrThrow("username")
            val countCol = cursor.getColumnIndexOrThrow("channel_count")
            val refreshCol = cursor.getColumnIndexOrThrow("last_refresh_ms")
            val errCol = cursor.getColumnIndexOrThrow("last_error")
            val orderCol = cursor.getColumnIndexOrThrow("sort_order")
            while (cursor.moveToNext()) {
                out += UserPlaylist(
                    id = cursor.getInt(idCol),
                    name = cursor.getString(nameCol) ?: "",
                    kind = cursor.getString(kindCol) ?: "m3u",
                    url = cursor.getString(urlCol) ?: "",
                    username = cursor.getString(userCol),
                    channelCount = cursor.getInt(countCol),
                    lastRefreshMs = cursor.getLong(refreshCol),
                    lastError = cursor.getString(errCol),
                    sortOrder = cursor.getInt(orderCol)
                )
            }
        }
        return out
    }

    /** The stored Xtream password for one playlist (on-device only). */
    fun getPlaylistPassword(playlistId: Int): String? {
        readableDatabase.query(
            TABLE_PLAYLISTS, arrayOf("password"), "id = ?",
            arrayOf(playlistId.toString()), null, null, null
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    fun updatePlaylistMeta(
        playlistId: Int,
        channelCount: Int,
        lastRefreshMs: Long,
        lastError: String?
    ) {
        val values = ContentValues().apply {
            put("channel_count", channelCount)
            put("last_refresh_ms", lastRefreshMs)
            put("last_error", lastError)
        }
        writableDatabase.update(
            TABLE_PLAYLISTS, values, "id = ?", arrayOf(playlistId.toString())
        )
    }

    fun deletePlaylist(playlistId: Int) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(
                TABLE_PLAYLIST_CHANNELS, "playlist_id = ?",
                arrayOf(playlistId.toString())
            )
            db.delete(TABLE_PLAYLISTS, "id = ?", arrayOf(playlistId.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Replace a playlist's channels wholesale (one refresh = one replace). */
    fun replacePlaylistChannels(playlistId: Int, channels: List<PlaylistChannel>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(
                TABLE_PLAYLIST_CHANNELS, "playlist_id = ?",
                arrayOf(playlistId.toString())
            )
            channels.forEachIndexed { index, channel ->
                val values = ContentValues().apply {
                    put("playlist_id", playlistId)
                    put("sort_index", index)
                    put("json", json.encodeToString(channel))
                }
                db.insert(TABLE_PLAYLIST_CHANNELS, null, values)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** One playlist's channels, in playlist order. */
    fun getPlaylistChannels(playlistId: Int): List<PlaylistChannel> {
        val out = mutableListOf<PlaylistChannel>()
        readableDatabase.query(
            TABLE_PLAYLIST_CHANNELS, arrayOf("json"), "playlist_id = ?",
            arrayOf(playlistId.toString()), null, null, "sort_index ASC"
        ).use { cursor ->
            val jsonCol = cursor.getColumnIndexOrThrow("json")
            while (cursor.moveToNext()) {
                runCatching {
                    json.decodeFromString<PlaylistChannel>(cursor.getString(jsonCol))
                }.getOrNull()?.let { out += it }
            }
        }
        return out
    }

    /** Every playlist's channels, keyed by playlist id. */
    fun getAllPlaylistChannels(): Map<Int, List<PlaylistChannel>> {
        val out = mutableMapOf<Int, MutableList<PlaylistChannel>>()
        readableDatabase.query(
            TABLE_PLAYLIST_CHANNELS, arrayOf("playlist_id", "json"),
            null, null, null, null, "playlist_id ASC, sort_index ASC"
        ).use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow("playlist_id")
            val jsonCol = cursor.getColumnIndexOrThrow("json")
            while (cursor.moveToNext()) {
                runCatching {
                    json.decodeFromString<PlaylistChannel>(cursor.getString(jsonCol))
                }.getOrNull()?.let { channel ->
                    out.getOrPut(cursor.getInt(idCol)) { mutableListOf() } += channel
                }
            }
        }
        return out
    }

    /**
     * Restore channel prefs from a backup file (insert-or-replace per
     * row). Prefs for channels no longer in the catalogue are kept —
     * they apply again if the channel returns.
     */
    fun replaceChannelPrefs(prefs: List<ChannelPrefs>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (pref in prefs) {
                val values = ContentValues().apply {
                    put("channel_id", pref.channelId)
                    put("favorite", if (pref.favorite) 1 else 0)
                    put("hidden", if (pref.hidden) 1 else 0)
                    put("display_name", pref.displayName)
                    put("sort_order", pref.sortOrder)
                }
                db.insertWithOnConflict(
                    TABLE_PREFS, null, values, SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // -------------------------------------------------------------- diagnostics

    /** Append one diagnostics entry, then prune oldest beyond the cap. */
    fun addDiagnostic(type: String, message: String) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("ts", System.currentTimeMillis())
            put("type", type)
            put("message", message)
        }
        db.insert(TABLE_DIAGNOSTICS, null, values)
        db.execSQL(
            """DELETE FROM $TABLE_DIAGNOSTICS WHERE id NOT IN (
                SELECT id FROM $TABLE_DIAGNOSTICS ORDER BY id DESC LIMIT $MAX_DIAGNOSTIC_ENTRIES
            )"""
        )
    }

    /** Diagnostics entries, newest first. */
    fun getDiagnostics(limit: Int = MAX_DIAGNOSTIC_ENTRIES): List<DiagnosticEntry> {
        val out = mutableListOf<DiagnosticEntry>()
        readableDatabase.query(
            TABLE_DIAGNOSTICS, null, null, null, null, null,
            "id DESC", limit.toString()
        ).use { cursor ->
            val tsCol = cursor.getColumnIndexOrThrow("ts")
            val typeCol = cursor.getColumnIndexOrThrow("type")
            val msgCol = cursor.getColumnIndexOrThrow("message")
            while (cursor.moveToNext()) {
                out += DiagnosticEntry(
                    ts = cursor.getLong(tsCol),
                    type = cursor.getString(typeCol),
                    message = cursor.getString(msgCol)
                )
            }
        }
        return out
    }

    fun clearDiagnostics() {
        writableDatabase.delete(TABLE_DIAGNOSTICS, null, null)
    }
}

data class DiagnosticEntry(val ts: Long, val type: String, val message: String)
