package ca.goattees.northstream.data

import ca.goattees.northstream.BuildConfig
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
 * dependency closure, plan §15 deviation).
 *
 * The backend is not deployed yet, so every call MUST handle an unreachable
 * backend and HTTP errors gracefully: the caller gets an [ApiResult] and
 * the UI shows "Backend unavailable" while the app still plays the
 * hardcoded test stream.
 *
 * Auth (plan §14): the read-only API token comes from the BuildConfig field
 * API_TOKEN (default ""). When empty, no Authorization header is sent;
 * when set, `Authorization: Bearer <token>` is sent. The token is treated
 * as public knowledge — it grants read-only access to public data only.
 * No token value is ever hard-coded here.
 */
class ApiClient {

    companion object {
        const val BASE_URL = "https://northstream.goat-tees.ca"
        const val CHANNELS_URL = "$BASE_URL/api/v1/channels"
        const val SOURCES_URL = "$BASE_URL/api/v1/sources"
        const val VERSION_URL = "$BASE_URL/api/v1/version"
        const val GUIDE_URL = "$BASE_URL/api/v1/guide"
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

    /**
     * Sources the app may show (GET /api/v1/sources — enabled AND approved
     * only, ordered by name). An empty list is honest: no source has been
     * approved yet. Failure is reported, never silently treated as "none".
     */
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

    suspend fun fetchVersion(): ApiResult<VersionInfo> = withContext(Dispatchers.IO) {
        try {
            http.newCall(request(VERSION_URL)).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext ApiResult.HttpError(
                        response.code, "HTTP ${response.code}"
                    )
                }
                val body = response.body?.string()
                    ?: return@withContext ApiResult.Failure("Empty response body")
                return@withContext try {
                    ApiResult.Ok(json.decodeFromString<VersionInfo>(body))
                } catch (e: Exception) {
                    ApiResult.Failure("Unparseable version payload: ${e.message}")
                }
            }
        } catch (e: Exception) {
            ApiResult.Failure(e.message ?: e.javaClass.simpleName)
        }
    }

    /**
     * TV guide (GET /api/v1/guide?from=<unix>&to=<unix>&channel_ids=<csv>,
     * Phase 5). from/to are Unix seconds UTC. The backend guide endpoint
     * may not exist yet — a 404 is reported honestly as an HttpError and
     * the caller falls back to the cached guide; programmes are never
     * invented. Empty "channels" is a valid empty guide.
     */
    suspend fun fetchGuide(
        fromUnix: Long,
        toUnix: Long,
        channelIds: List<Int>? = null
    ): ApiResult<GuideData> = withContext(Dispatchers.IO) {
        val url = StringBuilder("$GUIDE_URL?from=$fromUnix&to=$toUnix")
        if (!channelIds.isNullOrEmpty()) {
            url.append("&channel_ids=").append(channelIds.joinToString(","))
        }
        try {
            http.newCall(request(url.toString())).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext ApiResult.HttpError(
                        response.code, "HTTP ${response.code}"
                    )
                }
                val body = response.body?.string()
                    ?: return@withContext ApiResult.Failure("Empty response body")
                return@withContext try {
                    ApiResult.Ok(parseGuide(body))
                } catch (e: Exception) {
                    ApiResult.Failure("Unparseable guide payload: ${e.message}")
                }
            }
        } catch (e: Exception) {
            ApiResult.Failure(e.message ?: e.javaClass.simpleName)
        }
    }

    /**
     * Lenient channel parsing: accepts {"channels": [...]} or a bare array.
     * Each entry is decoded on its own — one malformed entry is skipped
     * instead of dropping the whole catalogue. If the payload held entries
     * but none decoded, that is a parse failure, not an empty catalogue.
     */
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

    /**
     * Lenient guide parsing: decodes the GuideData envelope, then each
     * channel entry on its own — one malformed channel entry is skipped
     * instead of dropping the whole guide. An empty "channels" array is
     * a valid empty guide. If the payload held entries but none decoded,
     * that is a parse failure, not an empty guide.
     */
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
