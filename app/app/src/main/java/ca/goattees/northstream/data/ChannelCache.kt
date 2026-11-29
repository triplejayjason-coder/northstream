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
        const val DATABASE_VERSION = 2
        const val MAX_DIAGNOSTIC_ENTRIES = 200

        private const val TABLE_CHANNELS = "channels"
        private const val TABLE_DIAGNOSTICS = "diagnostics"
        private const val TABLE_PREFS = "channel_prefs"
    }

    private val json = Json { ignoreUnknownKeys = true }

    override fun onCreate(db: SQLiteDatabase) {
        createChannels(db)
        createPrefs(db)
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
