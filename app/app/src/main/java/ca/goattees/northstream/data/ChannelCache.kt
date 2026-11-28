package ca.goattees.northstream.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * On-device cache (plain SQLite — Room is NOT in the offline dependency
 * closure, plan §15 deviation; same cache function, no new dependency).
 *
 * - channels: cache of the API channel list, populated when the backend is
 *   reachable. The home screen reads this when the backend is unreachable
 *   and labels it as cached data with its age.
 * - diagnostics: bounded on-device log for the Anti-Freeze engine (§8.1) —
 *   rebuffer events, load errors, track changes, retry counts and recovery
 *   actions. Capped at ~200 entries; oldest dropped.
 */
class ChannelCache(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        const val DATABASE_NAME = "northstream.db"
        const val DATABASE_VERSION = 1
        const val MAX_DIAGNOSTIC_ENTRIES = 200

        private const val TABLE_CHANNELS = "channels"
        private const val TABLE_DIAGNOSTICS = "diagnostics"
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE $TABLE_CHANNELS (
                id TEXT PRIMARY KEY,
                iptv_org_id TEXT,
                name TEXT,
                country TEXT,
                json TEXT,
                cached_at INTEGER
            )"""
        )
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
        // v1 skeleton: no migrations yet.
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
                    // Keep the raw channel JSON for forward-compatibility.
                    put("json", channelJson(channel))
                    put("cached_at", now)
                }
                db.insertWithOnConflict(
                    TABLE_CHANNELS, null, values, SQLiteDatabase.CONFLICT_REPLACE
                )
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
            while (cursor.moveToNext()) {
                out += Channel(
                    id = cursor.getString(idCol),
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

    private fun channelJson(channel: Channel): String {
        // Minimal hand-rolled JSON (no extra dependency); the cache table's
        // structured columns are authoritative, this is a forward-compat blob.
        fun esc(s: String?) = (s ?: "").replace("\\", "\\\\").replace("\"", "\\\"")
        return """{"id":"${esc(channel.id)}","iptv_org_id":"${esc(channel.iptv_org_id)}","name":"${esc(channel.name)}","country":"${esc(channel.country)}","stream_url":"${esc(channel.stream_url)}"}"""
    }
}

data class DiagnosticEntry(val ts: Long, val type: String, val message: String)
