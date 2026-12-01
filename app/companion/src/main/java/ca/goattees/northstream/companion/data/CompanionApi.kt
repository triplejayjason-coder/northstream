package ca.goattees.northstream.companion.data

import ca.goattees.northstream.companion.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Backend API client (OkHttp directly — Retrofit is NOT in the offline
 * dependency closure, same as the TV app).
 *
 * The phone fetches the channel catalogue, the guide and the source
 * list from the SAME backend API as the TV (GET /api/v1/channels,
 * /api/v1/guide, /api/v1/sources) with the same public read-only API
 * token. The socket to the TV is used ONLY for commands and
 * current-state queries (current channel, favourites list).
 *
 * Auth: the read-only API token comes from the BuildConfig field
 * API_TOKEN (default ""). When empty, no Authorization header is
 * sent; when set, `Authorization: Bearer <token>` is sent. The token
 * is treated as public knowledge — it grants read-only access to
 * public data only. No token value is ever hard-coded here.
 */
class CompanionApi {

    companion object {
        const val BASE_URL = "https://northstream.goat-tees.ca"
        const val CHANNELS_URL = "$BASE_URL/api/v1/channels"
        const val SOURCES_URL = "$BASE_URL/api/v1/sources"
        const val GUIDE_URL = "$BASE_URL/api/v1/guide"

        /** Guide requests are batched like the TV app (250/batch). */
        const val GUIDE_BATCH_SIZE = 250
    }

    private val json = Json { ignoreUnknownKeys = true }

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private fun request(url: String): Request {
        val builder = Request.Builder().url(url)
        val token = BuildConfig.API_TOKEN
        if (token.isNotEmpty()) {
            builder.header("Authorization", "Bearer $token")
        }
        return builder.build()
    }

    suspend fun fetchChannels(): ApiResult<List<Channel>> = withContext(Dispatchers.IO) {
        try {
            http.newCall(request(CHANNELS_URL)).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext ApiResult.HttpError(
                        response.code, "HTTP ${response.code}"
                    )
                }
                val body = response.body?.string()
                    ?: return@withContext ApiResult.Failure("Empty response body")
                return@withContext try {
                    ApiResult.Ok(parseChannels(body))
                } catch (e: Exception) {
                    ApiResult.Failure("Unparseable channel payload: ${e.message}")
                }
            }
        } catch (e: Exception) {
            ApiResult.Failure(e.message ?: e.javaClass.simpleName)
        }
    }

    suspend fun fetchSources(): ApiResult<List<SourceInfo>> = withContext(Dispatchers.IO) {
        try {
            http.newCall(request(SOURCES_URL)).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext ApiResult.HttpError(
                        response.code, "HTTP ${response.code}"
                    )
                }
                val body = response.body?.string()
                    ?: return@withContext ApiResult.Failure("Empty response body")
                return@withContext try {
                    ApiResult.Ok(parseSources(body))
                } catch (e: Exception) {
                    ApiResult.Failure("Unparseable sources payload: ${e.message}")
                }
            }
        } catch (e: Exception) {
            ApiResult.Failure(e.message ?: e.javaClass.simpleName)
        }
    }

    /**
     * TV guide (GET /api/v1/guide?from=<unix>&to=<unix>&channel_ids=<csv>).
     * from/to are Unix seconds UTC. Channel ids are batched in groups of
     * 250 so a large catalogue never overflows the guide service — the
     * same batching the TV app uses. A 404 is reported honestly as an
     * HttpError; programmes are never invented. Empty "channels" is a
     * valid empty guide.
     */
    suspend fun fetchGuide(
        fromUnix: Long,
        toUnix: Long,
        channelIds: List<Int>
    ): ApiResult<GuideData> = withContext(Dispatchers.IO) {
        val all = mutableListOf<GuideChannel>()
        var from = 0L
        var to = 0L
        var truncated = false
        for (batch in channelIds.chunked(GUIDE_BATCH_SIZE)) {
            val url = "$GUIDE_URL?from=$fromUnix&to=$toUnix" +
                "&channel_ids=" + batch.joinToString(",")
            try {
                http.newCall(request(url)).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext ApiResult.HttpError(
                            response.code, "HTTP ${response.code}"
                        )
                    }
                    val body = response.body?.string()
                        ?: return@withContext ApiResult.Failure("Empty response body")
                    val parsed = try {
                        parseGuide(body)
                    } catch (e: Exception) {
                        return@withContext ApiResult.Failure(
                            "Unparseable guide payload: ${e.message}"
                        )
                    }
                    all += parsed.channels
                    from = parsed.from
                    to = parsed.to
                    truncated = truncated || parsed.truncated
                }
            } catch (e: Exception) {
                return@withContext ApiResult.Failure(e.message ?: e.javaClass.simpleName)
            }
        }
        ApiResult.Ok(GuideData(from = from, to = to, truncated = truncated, channels = all))
    }

    /** Lenient channel parsing: accepts {"channels": [...]} or a bare array. */
    fun parseChannels(body: String): List<Channel> {
        val array = payloadArray(body, "channels")
        val decoded = array.mapNotNull { element ->
            runCatching { json.decodeFromJsonElement<Channel>(element) }.getOrNull()
        }
        if (array.isNotEmpty() && decoded.isEmpty()) {
            throw IllegalStateException(
                "No channel entries decoded (${array.size} in payload)"
            )
        }
        return decoded
    }

    /** Same lenient shape as parseChannels, for {"sources": [...]}. */
    fun parseSources(body: String): List<SourceInfo> {
        val array = payloadArray(body, "sources")
        val decoded = array.mapNotNull { element ->
            runCatching { json.decodeFromJsonElement<SourceInfo>(element) }.getOrNull()
        }
        if (array.isNotEmpty() && decoded.isEmpty()) {
            throw IllegalStateException(
                "No source entries decoded (${array.size} in payload)"
            )
        }
        return decoded
    }

    /** Lenient guide parsing: decodes the GuideData envelope, then each
     * channel entry on its own. */
    fun parseGuide(body: String): GuideData {
        val element = json.parseToJsonElement(body)
        val array = when (element) {
            is JsonObject -> element["channels"] as? JsonArray ?: JsonArray(emptyList())
            is JsonArray -> element
            else -> JsonArray(emptyList())
        }
        val decoded = array.mapNotNull { entry ->
            runCatching { json.decodeFromJsonElement<GuideChannel>(entry) }.getOrNull()
        }
        if (array.isNotEmpty() && decoded.isEmpty()) {
            throw IllegalStateException(
                "No guide channel entries decoded (${array.size} in payload)"
            )
        }
        val envelope = runCatching {
            json.decodeFromJsonElement<GuideData>(element)
        }.getOrNull()
        return (envelope ?: GuideData()).copy(channels = decoded)
    }

    private fun payloadArray(body: String, key: String): JsonArray {
        val element = json.parseToJsonElement(body)
        return when (element) {
            is JsonObject -> element[key] as? JsonArray ?: JsonArray(emptyList())
            is JsonArray -> element
            else -> JsonArray(emptyList())
        }
    }
}
