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
 * Series (v0.6.0): the classic TV collection, grouped ONLY where the
 * uploader-written title carries an explicit season/episode marker
 * (see groupSeriesEpisodes) — no metadata fields for series/season/
 * episode exist on these items, so no structure is ever invented.
 * A title with no marker is shown as a single title, plainly.
 */
class ArchiveClient {

    companion object {
        private const val BASE = "https://archive.org"
        private const val COLLECTION = "feature_films"
        private const val SERIES_COLLECTION = "classic_tv"
        private const val PAGE_SIZE = 50

        /** Search/browse URL (used by the app; also the honest source label). */
        const val SOURCE_LABEL = "Internet Archive — public-domain feature films"
        const val SERIES_SOURCE_LABEL = "Internet Archive — classic TV"

        /**
         * Group Archive titles into series (v0.6.0).
         *
         * The grouping the Archive data actually supports, verified
         * against archive.org 2026-12-01: classic TV items carry NO
         * `series` / `season` / `episode` metadata fields (a real item's
         * metadata has title, creator, date, description, collection —
         * nothing else), and the `series` metadata field that does
         * exist in the index is dominated by community-TV meeting
         * recordings with no season/episode at all (662k movies match
         * `series:*`, none of the classic_tv items do). What classic TV
         * uploaders DO write into the title is an explicit marker —
         * "S01E16", "S01 E01", "Season 1 Episode 3", "Ep01" — so the
         * marker in the uploader-written title is the grouping signal.
         * A title with no marker is never placed in a series: it is
         * returned in [SeriesSearchResult.ungrouped] and shown as a
         * single title that the Archive gives no season/episode
         * structure for.
         */
        fun groupSeriesEpisodes(
            movies: List<ArchiveMovie>,
            totalFound: Int
        ): SeriesSearchResult {
            val grouped = linkedMapOf<String, MutableList<ArchiveEpisode>>()
            val displayNames = mutableMapOf<String, String>()
            val ungrouped = mutableListOf<ArchiveMovie>()
            for (movie in movies) {
                val parsed = parseEpisodeMarker(movie.title)
                if (parsed == null) {
                    ungrouped += movie
                    continue
                }
                val (seriesName, season, episode, episodeTitle) = parsed
                val key = normalizeSeriesName(seriesName)
                if (key.isEmpty()) {
                    ungrouped += movie
                    continue
                }
                displayNames.getOrPut(key) { seriesName }
                grouped.getOrPut(key) { mutableListOf() } += ArchiveEpisode(
                    movie = movie,
                    season = season,
                    episode = episode,
                    episodeTitle = episodeTitle
                )
            }
            val groups = grouped.map { (key, episodes) ->
                ArchiveSeriesGroup(
                    key = key,
                    name = displayNames[key] ?: key,
                    episodes = episodes.sortedWith(
                        compareBy<ArchiveEpisode> { it.season == null }
                            .thenBy { it.season }
                            .thenBy { it.episode }
                    )
                )
            }.sortedByDescending { it.episodeCount }
            return SeriesSearchResult(
                groups = groups,
                ungrouped = ungrouped,
                totalFound = totalFound,
                partial = totalFound > movies.size
            )
        }

        /** Series name, season (null = episode number only), episode, episode title — or null. */
        private fun parseEpisodeMarker(
            title: String
        ): Quad<String, Int?, Int, String>? {
            val seasonEpisode = Regex(
                "(?i)\\bs(\\d{1,2})\\s*e(\\d{1,2})\\b"
            ).find(title)
                ?: Regex(
                    "(?i)\\bseason\\s+(\\d{1,2})\\s*(?:,|&)?\\s*episode\\s+(\\d{1,2})\\b"
                ).find(title)
            if (seasonEpisode != null) {
                val season = seasonEpisode.groupValues[1].toIntOrNull() ?: return null
                val episode = seasonEpisode.groupValues[2].toIntOrNull() ?: return null
                val (series, episodeTitle) = splitSeriesTitle(title, seasonEpisode.range)
                return Quad(series, season, episode, episodeTitle.ifEmpty { "Episode $episode" })
            }
            val episodeOnly = Regex("(?i)\\bep\\.?\\s*(\\d{1,3})\\b").find(title)
                ?: Regex("(?i)\\bepisode\\s+(\\d{1,3})\\b").find(title)
            if (episodeOnly != null) {
                val episode = episodeOnly.groupValues[1].toIntOrNull() ?: return null
                val (series, episodeTitle) = splitSeriesTitle(title, episodeOnly.range)
                return Quad(series, null, episode, episodeTitle.ifEmpty { "Episode $episode" })
            }
            return null
        }

        /**
         * Split a title around its marker into (series name, episode
         * title). Titles come in two shapes, both seen in the Archive:
         * "V The Series (1984-85) s01e16 The Littlest Dragon" (series
         * before the marker, episode after it) and "The Beverly
         * Hillbillies - The Clampetts Strike Oil S01 E01" (episode
         * title before the marker, after the last " - "). When the
         * marker is at the end and the text before it has a " - " or
         * " : " separator, the last segment is the episode title.
         */
        private fun splitSeriesTitle(
            title: String,
            markerRange: IntRange
        ): Pair<String, String> {
            val pre = title.substring(0, markerRange.first).trim()
            val post = title.substring(markerRange.last + 1)
                .trim().trimStart('-', ':', '–', '—', ',').trim()
            if (post.isEmpty()) {
                val sep = listOf(" - ", " : ", " — ", " – ")
                    .mapNotNull { s ->
                        val idx = pre.lastIndexOf(s)
                        if (idx > 0) idx to s else null
                    }.maxByOrNull { it.first }
                if (sep != null) {
                    val series = pre.substring(0, sep.first).trim()
                    val episodeTitle = pre.substring(sep.first + sep.second.length).trim()
                    if (series.isNotEmpty() && episodeTitle.isNotEmpty()) {
                        return series to episodeTitle
                    }
                }
            }
            val series = pre.trimEnd('-', ':', '–', '—', ',', ' ').trim()
            return series to post
        }

        /** Grouping key: lowercase, no leading "the", alphanumerics only. */
        private fun normalizeSeriesName(name: String): String {
            val stripped = name.lowercase().trim().removePrefix("the ").trim()
            return stripped.filter { it.isLetterOrDigit() }
        }

        private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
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

    /**
     * Search the classic TV collection for series (v0.6.0). `query`
     * blank = browse most-downloaded classic TV titles. Only
     * mediatype:movies items are returned (the collection also holds
     * audio). Grouping is done by [groupSeriesEpisodes] — only titles
     * with an explicit season/episode marker are grouped.
     */
    suspend fun searchSeries(query: String, page: Int = 1): SeriesSearchResult =
        withContext(Dispatchers.IO) {
            val q = if (query.isBlank()) {
                "collection:$SERIES_COLLECTION AND mediatype:movies"
            } else {
                val clean = query.trim()
                    .replace("(", "").replace(")", "")
                    .replace("\"", "")
                "collection:$SERIES_COLLECTION AND mediatype:movies " +
                    "AND title:($clean)"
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
            val response = element.jsonObject["response"]?.jsonObject
            val totalFound = response?.get("numFound")?.jsonPrimitive?.content
                ?.toIntOrNull() ?: 0
            val docs = response?.get("docs")?.jsonArray ?: JsonArray(emptyList())
            groupSeriesEpisodes(docs.mapNotNull { parseMovie(it) }, totalFound)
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
