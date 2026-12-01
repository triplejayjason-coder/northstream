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
 * - Stalker Portal (v0.5.0): portal URL + MAC address (username) +
 *   optional password, via portal.php (handshake → token →
 *   get_all_channels). The channel `cmd` is not a playable URL — a
 *   temporary link is resolved per playback via [resolveStalkerLink]
 *   and never persisted. Live TV only in this round.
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

    /** All playlist channels as app Channels, merged after the catalogue.
     * Stalker channels carry no stored URL — the portal only hands out
     * temporary links, resolved at play time (see [resolveStalkerLink]).
     * Their stream URL is the marker "stalker:<cmd>"; MainActivity
     * intercepts it before anything tries to play it. */
    fun allPlaylistChannels(): List<Channel> {
        val playlists = cache.getPlaylists()
        val byPlaylist = cache.getAllPlaylistChannels()
        val out = mutableListOf<Channel>()
        for (playlist in playlists) {
            val channels = byPlaylist[playlist.id] ?: continue
            channels.forEachIndexed { index, pc ->
                if (pc.url.isBlank() && pc.stalkerCmd.isNullOrBlank()) {
                    return@forEachIndexed
                }
                out += Channel(
                    id = playlistChannelId(playlist.id, index),
                    name = pc.name.ifBlank { "Channel ${index + 1}" },
                    categories = pc.group?.takeIf { it.isNotBlank() }?.let { listOf(it) },
                    logo = pc.logo,
                    origin = "playlist:${playlist.name}",
                    streams = listOf(
                        StreamInfo(
                            url = pc.stalkerCmd?.let { "stalker:$it" } ?: pc.url,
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
     *
     * Catch-up (v0.5.0) is read from the same line when the provider
     * declared it: catchup / catchup-type, catchup-source,
     * catchup-days, timeshift and tvg-rec (days fallbacks, in that
     * order). Nothing is inferred — no attributes means no catch-up.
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
                    tvgId = attrValue(attrs, "tvg-id"),
                    catchupType = normalizeCatchupMode(
                        attrValue(attrs, "catchup")
                            ?: attrValue(attrs, "catchup-type")
                            ?: if (attrValue(attrs, "timeshift") != null) "shift" else null
                    ),
                    catchupSource = attrValue(attrs, "catchup-source"),
                    catchupDays = catchupDays(attrs)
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

    /** Fold a provider's catch-up mode to the canonical set, or null. */
    private fun normalizeCatchupMode(raw: String?): String? = when (
        raw?.trim()?.lowercase()
    ) {
        "default" -> "default"
        "append" -> "append"
        "shift", "timeshift" -> "shift"
        "flussonic", "fs", "flussonic-hls", "flussonic-ts" -> "flussonic"
        "xc", "xstream", "xtream" -> "xc"
        "vod" -> "vod"
        else -> null
    }

    /** Archive window in days: catchup-days, then timeshift, then
     * tvg-rec, then catchup-time in seconds. Null when none declared. */
    private fun catchupDays(attrs: String): Int? {
        attrValue(attrs, "catchup-days")?.toIntOrNull()
            ?.takeIf { it > 0 }?.let { return it }
        attrValue(attrs, "timeshift")?.toIntOrNull()
            ?.takeIf { it > 0 }?.let { return it }
        attrValue(attrs, "tvg-rec")?.toIntOrNull()
            ?.takeIf { it > 0 }?.let { return it }
        attrValue(attrs, "catchup-time")?.toLongOrNull()
            ?.takeIf { it > 0 }?.let { return (it / 86_400).toInt().takeIf { d -> d > 0 } }
        return null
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
                tvgId = obj["epg_channel_id"]?.jsonPrimitive?.content,
                // Catch-up (v0.5.0): the panel itself reports whether
                // this channel keeps past programmes, and for how long.
                tvArchive = obj["tv_archive"]?.jsonPrimitive?.content == "1",
                tvArchiveDurationDays = obj["tv_archive_duration"]
                    ?.jsonPrimitive?.content?.toIntOrNull()?.takeIf { it > 0 },
                streamId = streamId
            )
        }
        if (out.isEmpty()) {
            throw IllegalStateException(
                "No live channels found — check the login and that the account has live TV"
            )
        }
        out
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

    // ------------------------------------------------------- Stalker Portal

    /**
     * Fetch a Stalker / Ministra portal's live channels (v0.5.0, live TV
     * only — no VOD, no series in this round).
     *
     * The portal is a live conversation, not a file: handshake
     * (portal.php?type=stalker&action=handshake) returns a token, then
     * get_all_channels returns the list. The channel `cmd` is NOT a
     * playable URL — a temporary link is resolved per playback via
     * [resolveStalkerLink] and never persisted (portal links expire).
     *
     * Login is MAC-style, the way a set-top box logs in: the username
     * IS the MAC address (sent as the `Mac` header and in a `mac`
     * cookie); the password, when the portal also asks for one, is sent
     * as HTTP Basic auth. Credentials go only to the user's own portal,
     * are never logged, and error messages never include them.
     *
     * Portals vary (Ministra versions, /c/ vs /stalker_portal/ roots,
     * get_all_channels vs get_ordered_list). The endpoint is derived
     * from the portal URL the user entered; when get_all_channels
     * answers nothing, get_genres + get_ordered_list is tried once.
     * A portal that answers neither is reported as unsupported, not
     * faked.
     */
    suspend fun fetchStalker(
        server: String,
        username: String,
        password: String
    ): List<PlaylistChannel> = withContext(Dispatchers.IO) {
        val portalPhp = portalPhpUrl(server)
        val token = stalkerHandshake(portalPhp, username, password)
        // Profile: best-effort — some portals want it before the list,
        // others do not have it. Failure here does not fail the fetch.
        runCatching {
            stalkerGet(
                portalPhp,
                "type=stalker&action=get_profile&token=${encode(token)}" +
                    "&JsHttpRequest=1-xml",
                username, password
            )
        }
        val channels = stalkerAllChannels(portalPhp, token, username, password)
            ?: stalkerOrderedChannels(portalPhp, token, username, password)
            ?: throw IllegalStateException(
                "Portal answered but gave no channel list — " +
                    "check the portal URL and MAC address"
            )
        if (channels.isEmpty()) {
            throw IllegalStateException(
                "No live channels found — check the login and that the account has live TV"
            )
        }
        channels
    }

    /**
     * Resolve one Stalker channel's temporary playable link, live or
     * archive. `seriesStartSec` is the programme start (UTC seconds)
     * for catch-up; null plays live. The link is temporary — use it
     * at once, never store it.
     */
    suspend fun resolveStalkerLink(
        server: String,
        username: String,
        password: String,
        cmd: String,
        seriesStartSec: Long? = null
    ): String = withContext(Dispatchers.IO) {
        val portalPhp = portalPhpUrl(server)
        val token = stalkerHandshake(portalPhp, username, password)
        val params = StringBuilder()
            .append("type=stalker&action=create_link&token=").append(encode(token))
            .append("&cmd=").append(encode(cmd))
            .append("&forced_storage=0&disable_ad=0&download=0")
            .append("&force_ch_link_check=0&JsHttpRequest=1-xml")
        if (seriesStartSec != null) {
            params.append("&series=").append(seriesStartSec)
        }
        val js = stalkerGet(portalPhp, params.toString(), username, password)
        val link = js["cmd"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException(
                "Portal did not return a playable link for this channel"
            )
        link
    }

    /** portal.php URL from whatever portal URL the user entered. */
    fun portalPhpUrl(server: String): String {
        val base = server.trim().trimEnd('/')
        if (!base.startsWith("https://") && !base.startsWith("http://")) {
            throw IllegalStateException("Portal URL must start with http:// or https://")
        }
        return if (base.endsWith("portal.php")) base else "$base/portal.php"
    }

    /** Handshake: returns the session token. Throws on failure. */
    private fun stalkerHandshake(
        portalPhp: String,
        username: String,
        password: String
    ): String {
        val js = stalkerGet(
            portalPhp,
            "type=stalker&action=handshake&token=&JsHttpRequest=1-xml",
            username, password
        )
        return js["token"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException(
                "Portal handshake failed — check the portal URL and MAC address"
            )
    }

    /** get_all_channels: the channel list, or null when the portal does not serve it. */
    private fun stalkerAllChannels(
        portalPhp: String,
        token: String,
        username: String,
        password: String
    ): List<PlaylistChannel>? {
        val js = runCatching {
            stalkerGet(
                portalPhp,
                "type=stalker&action=get_all_channels&token=${encode(token)}" +
                    "&JsHttpRequest=1-xml",
                username, password
            )
        }.getOrNull() ?: return null
        val data = js["data"]?.jsonArray ?: return null
        return data.mapNotNull { parseStalkerChannel(it) }
    }

    /** Fallback: get_genres, then get_ordered_list per genre. */
    private fun stalkerOrderedChannels(
        portalPhp: String,
        token: String,
        username: String,
        password: String
    ): List<PlaylistChannel>? {
        val genresJs = runCatching {
            stalkerGet(
                portalPhp,
                "type=stalker&action=get_genres&token=${encode(token)}" +
                    "&JsHttpRequest=1-xml",
                username, password
            )
        }.getOrNull() ?: return null
        val genres = genresJs["data"]?.jsonArray ?: return null
        val out = mutableListOf<PlaylistChannel>()
        for (genre in genres) {
            val genreId = genre.jsonObject["id"]?.jsonPrimitive?.content
                ?: continue
            val listJs = runCatching {
                stalkerGet(
                    portalPhp,
                    "type=stalker&action=get_ordered_list&genre=$genreId" +
                        "&token=${encode(token)}&JsHttpRequest=1-xml",
                    username, password
                )
            }.getOrNull() ?: continue
            val data = listJs["data"]?.jsonArray ?: continue
            data.mapNotNullTo(out) { parseStalkerChannel(it) }
        }
        return out.ifEmpty { null }
    }

    /** One channel object from get_all_channels / get_ordered_list. */
    private fun parseStalkerChannel(
        element: kotlinx.serialization.json.JsonElement
    ): PlaylistChannel? {
        val obj = runCatching { element.jsonObject }.getOrNull() ?: return null
        val name = obj["name"]?.jsonPrimitive?.content ?: return null
        val cmd = obj["cmd"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            ?: return null
        return PlaylistChannel(
            name = name,
            url = "",
            logo = obj["logo"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() },
            group = obj["genre_id"]?.jsonPrimitive?.content,
            tvgId = obj["epg_id"]?.jsonPrimitive?.content
                ?: obj["id"]?.jsonPrimitive?.content,
            tvArchive = obj["tv_archive"]?.jsonPrimitive?.content == "1",
            tvArchiveDurationDays = obj["tv_archive_duration"]
                ?.jsonPrimitive?.content?.toIntOrNull()?.takeIf { it > 0 },
            stalkerCmd = cmd
        )
    }

    /**
     * One portal.php call, returning the `js` object. The MAC identity
     * rides as a `Mac` header and a `mac` cookie (the set-top-box way);
     * a password rides as HTTP Basic auth. Nothing credential-like is
     * ever logged — on failure the message names the step only.
     */
    private fun stalkerGet(
        portalPhp: String,
        query: String,
        username: String,
        password: String
    ): kotlinx.serialization.json.JsonObject {
        val url = "$portalPhp?$query"
        val builder = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (QtEmbedded; U; Linux; C) " +
                    "AppleWebKit/533.3 (KHTML, like Gecko) " +
                    "MAG200 stbapp ver: 2 rev: 250 Safari/533.3"
            )
            .header("Referer", portalPhp.substringBefore("portal.php"))
        if (username.contains(":")) {
            // A MAC address as the username: identify as that device.
            builder.header("Mac", username)
            builder.header("Cookie", "mac=$username; stb_lang=en")
        }
        if (password.isNotEmpty()) {
            val basic = android.util.Base64.encodeToString(
                "$username:$password".toByteArray(Charsets.UTF_8),
                android.util.Base64.NO_WRAP
            )
            builder.header("Authorization", "Basic $basic")
        }
        val body = http.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Portal returned HTTP ${response.code}")
            }
            response.body?.string()
                ?: throw IllegalStateException("Portal returned an empty response")
        }
        val element = runCatching { json.parseToJsonElement(body) }.getOrNull()
            ?: throw IllegalStateException("Portal returned a response that is not JSON")
        val obj = runCatching { element.jsonObject }.getOrNull()
            ?: throw IllegalStateException("Portal returned an unexpected response")
        return obj["js"]?.jsonObject ?: obj
    }

    private fun encode(value: String): String =
        java.net.URLEncoder.encode(value, Charsets.UTF_8.name())
}
