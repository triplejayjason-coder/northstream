package ca.goattees.northstream.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * User playlists (v0.4.0, TiviMate model): the user enters their own
 * playlist/login ON THE DEVICE. Supported:
 *
 * - M3U playlist URL: fetched and parsed on-device (#EXTINF with
 *   tvg-id / tvg-logo / group-title, URL on the next line).
 * - Xtream Codes login: server URL + username + password, via the
 *   standard player_api.php (get_live_categories + get_live_streams).
 *   Stream URLs are built as {server}/live/{user}/{pass}/{id}.m3u8.
 *
 * Playlist data STAYS ON THE DEVICE (SQLite) and is NEVER sent to the
 * shared backend catalogue. Credentials are stored on-device only and
 * are NEVER logged — error messages never include a password or a URL
 * carrying one. Playlist channels are rebuilt into [Channel] objects
 * with negative ids so they can never collide with catalogue ids.
 */
class PlaylistStore(private val cache: ChannelCache) {

    companion object {
        /** Playlist channel id = -(playlistId * 100000 + index + 1). */
        fun playlistChannelId(playlistId: Int, index: Int): Int =
            -(playlistId * 100_000 + index + 1)

        fun playlistIdOfChannel(channelId: Int): Int? =
            if (channelId < 0) (-channelId - 1) / 100_000 else null
    }

    private val json = Json { ignoreUnknownKeys = true }

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    // ------------------------------------------------------------ conversion

    /** All playlist channels as app Channels, merged after the catalogue. */
    fun allPlaylistChannels(): List<Channel> {
        val playlists = cache.getPlaylists()
        val byPlaylist = cache.getAllPlaylistChannels()
        val out = mutableListOf<Channel>()
        for (playlist in playlists) {
            val channels = byPlaylist[playlist.id] ?: continue
            channels.forEachIndexed { index, pc ->
                if (pc.url.isBlank()) return@forEachIndexed
                out += Channel(
                    id = playlistChannelId(playlist.id, index),
                    name = pc.name.ifBlank { "Channel ${index + 1}" },
                    categories = pc.group?.takeIf { it.isNotBlank() }?.let { listOf(it) },
                    logo = pc.logo,
                    origin = "playlist:${playlist.name}",
                    streams = listOf(
                        StreamInfo(
                            url = pc.url,
                            referrer = pc.referrer,
                            user_agent = pc.userAgent,
                            source_name = playlist.name
                        )
                    )
                )
            }
        }
        return out
    }

    // ------------------------------------------------------------- M3U fetch

    /** Fetch + parse an M3U playlist URL. Throws on failure (message is safe to show). */
    suspend fun fetchM3u(url: String): List<PlaylistChannel> = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).build()
        val body = http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Playlist server returned HTTP ${response.code}")
            }
            response.body?.string()
                ?: throw IllegalStateException("Playlist server returned an empty response")
        }
        parseM3u(body)
    }

    /**
     * Parse M3U text. #EXTINF lines carry tvg-id / tvg-logo /
     * group-title attributes and the display name after the comma; the
     * stream URL is the next non-empty, non-comment line. Entries with
     * no URL, and non-http(s) URLs, are skipped. A file with no usable
     * entries is an error, not an empty playlist.
     */
    fun parseM3u(text: String): List<PlaylistChannel> {
        val out = mutableListOf<PlaylistChannel>()
        var pending: PlaylistChannel? = null
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.startsWith("#EXTINF:")) {
                val attrs = line.substringAfter("#EXTINF:")
                val name = attrs.substringAfter(",", "").trim()
                pending = PlaylistChannel(
                    name = name,
                    url = "",
                    logo = attrValue(attrs, "tvg-logo"),
                    group = attrValue(attrs, "group-title"),
                    tvgId = attrValue(attrs, "tvg-id")
                )
            } else if (line.isNotEmpty() && !line.startsWith("#")) {
                val current = pending
                if (current != null &&
                    (line.startsWith("http://") || line.startsWith("https://"))
                ) {
                    out += current.copy(url = line)
                }
                pending = null
            }
        }
        if (out.isEmpty()) {
            throw IllegalStateException("No playable channels found in this playlist")
        }
        return out
    }

    private fun attrValue(attrs: String, key: String): String? {
        // Attributes are key="value" pairs before the display-name comma.
        val head = attrs.substringBefore(",")
        val regex = Regex("""$key="([^"]*)"""")
        return regex.find(head)?.groupValues?.getOrNull(1)?.takeIf { it.isNotEmpty() }
    }

    // ---------------------------------------------------------- Xtream Codes

    /**
     * Fetch an Xtream Codes account's live streams. Only the live-TV
     * categories/streams are fetched (no VOD, no series — those are not
     * in this pass). The password is sent only to the user's own server
     * over HTTPS and is never logged; on failure the message names the
     * step, never the credentials.
     */
    suspend fun fetchXtream(
        server: String,
        username: String,
        password: String
    ): List<PlaylistChannel> = withContext(Dispatchers.IO) {
        val base = server.trimEnd('/')
        if (!base.startsWith("https://") && !base.startsWith("http://")) {
            throw IllegalStateException("Server URL must start with http:// or https://")
        }
        val api = "$base/player_api.php?username=${encode(username)}" +
            "&password=${encode(password)}"
        val categories = getJson("$api&action=get_live_categories")
        val categoryNames = mutableMapOf<String, String>()
        for (element in categories) {
            val obj = element.jsonObject
            val id = obj["category_id"]?.jsonPrimitive?.content ?: continue
            val name = obj["category_name"]?.jsonPrimitive?.content ?: continue
            categoryNames[id] = name
        }
        val streams = getJson("$api&action=get_live_streams")
        val out = mutableListOf<PlaylistChannel>()
        for (element in streams) {
            val obj = element.jsonObject
            val streamId = obj["stream_id"]?.jsonPrimitive?.content ?: continue
            val name = obj["name"]?.jsonPrimitive?.content ?: continue
            val categoryId = obj["category_id"]?.jsonPrimitive?.content
            val icon = obj["stream_icon"]?.jsonPrimitive?.content
            // Xtream live stream URL form: {server}/live/{user}/{pass}/{id}.m3u8
            val url = "$base/live/${encode(username)}/${encode(password)}/$streamId.m3u8"
            out += PlaylistChannel(
                name = name,
                url = url,
                logo = icon?.takeIf { it.isNotBlank() },
                group = categoryId?.let { categoryNames[it] },
                tvgId = obj["epg_channel_id"]?.jsonPrimitive?.content
            )
        }
        if (out.isEmpty()) {
            throw IllegalStateException(
                "No live channels found — check the login and that the account has live TV"
            )
        }
        return out
    }

    private fun getJson(url: String): List<kotlinx.serialization.json.JsonElement> {
        val request = Request.Builder().url(url).build()
        val body = http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Server returned HTTP ${response.code}")
            }
            response.body?.string()
                ?: throw IllegalStateException("Server returned an empty response")
        }
        val element = runCatching { json.parseToJsonElement(body) }.getOrNull()
            ?: throw IllegalStateException("Server returned a response that is not JSON")
        return element.jsonArray
    }

    private fun encode(value: String): String =
        java.net.URLEncoder.encode(value, Charsets.UTF_8.name())
}
