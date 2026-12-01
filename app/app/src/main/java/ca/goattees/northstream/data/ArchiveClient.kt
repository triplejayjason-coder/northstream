package ca.goattees.northstream.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Internet Archive access (v0.5.0, VOD — app-side only, plan §12).
 * NO backend changes: the app talks to archive.org directly.
 *
 * Only the public-domain **feature films** collection is searched —
 * that is the only VOD source in this build, under the §6.4 hard gate
 * (Internet Archive public-domain material is the documented
 * authorization basis; nothing else is listed, linked or played).
 *
 * - Search/browse: advancedsearch.php
 * - Files: metadata/{identifier} — prefer h.264 / MPEG4 .mp4
 * - Poster: services/img/{identifier}
 * - Playback: direct https://archive.org/download/{identifier}/{file}
 *
 * Series are NOT in this build: Archive titles are not grouped into
 * seasons and episodes in a form the app can use reliably, so episode
 * structure is not faked — movies only, series deferred.
 */
class ArchiveClient {

    companion object {
        private const val BASE = "https://archive.org"
        private const val COLLECTION = "feature_films"
        private const val PAGE_SIZE = 50

        /** Search/browse URL (used by the app; also the honest source label). */
        const val SOURCE_LABEL = "Internet Archive — public-domain feature films"
    }

    private val json = Json { ignoreUnknownKeys = true }

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /** Small in-memory poster cache (20 posters; never persisted). */
    private val posterCache = LruCache<String, Bitmap>(20)

    /**
     * Browse the collection (most-downloaded first) or search titles
     * within it. `query` blank = browse. Page is 1-based.
     */
    suspend fun searchMovies(query: String, page: Int = 1): List<ArchiveMovie> =
        withContext(Dispatchers.IO) {
            val q = if (query.isBlank()) {
                "collection:$COLLECTION"
            } else {
                val clean = query.trim()
                    .replace("(", "").replace(")", "")
                    .replace("\"", "")
                "collection:$COLLECTION AND title:($clean)"
            }
            val url = "$BASE/advancedsearch.php" +
                "?q=${encode(q)}" +
                "&fl%5B%5D=identifier&fl%5B%5D=title&fl%5B%5D=description" +
                "&fl%5B%5D=creator&fl%5B%5D=year" +
                "&rows=$PAGE_SIZE&page=${page.coerceAtLeast(1)}" +
                "&output=json&sort%5B%5D=downloads+desc"
            val body = getText(url)
            val element = runCatching { json.parseToJsonElement(body) }.getOrNull()
                ?: throw IllegalStateException("Internet Archive returned an unreadable response")
            val docs = element.jsonObject["response"]?.jsonObject?.get("docs")?.jsonArray
                ?: JsonArray(emptyList())
            docs.mapNotNull { parseMovie(it) }
        }

    private fun parseMovie(element: kotlinx.serialization.json.JsonElement): ArchiveMovie? {
        val obj = runCatching { element.jsonObject }.getOrNull() ?: return null
        val identifier = obj["identifier"]?.jsonPrimitive?.content ?: return null
        return ArchiveMovie(
            identifier = identifier,
            title = firstString(obj, "title") ?: identifier,
            description = firstString(obj, "description"),
            creator = firstString(obj, "creator"),
            year = firstString(obj, "year")
        )
    }

    /** A field that may be a string or a one-item array. */
    private fun firstString(obj: JsonObject, key: String): String? {
        val element = obj[key] ?: return null
        return when (element) {
            is JsonArray -> element.firstOrNull()?.jsonPrimitive?.content
            else -> runCatching { element.jsonPrimitive.content }.getOrNull()
        }?.takeIf { it.isNotBlank() }
    }

    /**
     * The playable MP4 for one item, or null when the item has no MP4
     * at all (shown honestly as unplayable, never substituted).
     * Prefers h.264 / MPEG4, then any .mp4; largest of the preferred
     * group wins (feature films usually carry exactly one).
     */
    suspend fun playableFile(identifier: String): ArchiveMovieFile? =
        withContext(Dispatchers.IO) {
            val body = getText("$BASE/metadata/${encode(identifier)}")
            val element = runCatching { json.parseToJsonElement(body) }.getOrNull()
                ?: return@withContext null
            val files = element.jsonObject["files"]?.jsonArray
                ?: return@withContext null
            val mp4s = files.mapNotNull { file ->
                val obj = runCatching { file.jsonObject }.getOrNull() ?: return@mapNotNull null
                val name = obj["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                if (!name.endsWith(".mp4", ignoreCase = true)) return@mapNotNull null
                ArchiveMovieFile(
                    name = name,
                    format = obj["format"]?.jsonPrimitive?.content,
                    sizeBytes = obj["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                )
            }
            if (mp4s.isEmpty()) return@withContext null
            val preferred = mp4s.filter {
                val format = it.format?.lowercase() ?: ""
                "h.264" in format || "h264" in format || "mpeg4" in format ||
                    "mpeg-4" in format
            }
            (preferred.ifEmpty { mp4s }).maxByOrNull { it.sizeBytes }
        }

    /** Poster bitmap for one item (cached in memory), or null. */
    suspend fun fetchPoster(identifier: String): Bitmap? =
        withContext(Dispatchers.IO) {
            posterCache.get(identifier)?.let { return@withContext it }
            val request = Request.Builder()
                .url("$BASE/services/img/${encode(identifier)}")
                .build()
            val bitmap = http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                response.body?.byteStream()?.use { stream ->
                    runCatching { BitmapFactory.decodeStream(stream) }.getOrNull()
                }
            }
            if (bitmap != null) posterCache.put(identifier, bitmap)
            bitmap
        }

    private fun getText(url: String): String {
        val request = Request.Builder().url(url).build()
        return http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Internet Archive returned HTTP ${response.code}")
            }
            response.body?.string()
                ?: throw IllegalStateException("Internet Archive returned an empty response")
        }
    }

    private fun encode(value: String): String =
        java.net.URLEncoder.encode(value, Charsets.UTF_8.name())
}
