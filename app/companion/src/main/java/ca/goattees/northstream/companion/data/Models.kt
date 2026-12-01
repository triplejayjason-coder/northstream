package ca.goattees.northstream.companion.data

import kotlinx.serialization.Serializable

/**
 * Catalogue models — the same shapes the TV app decodes from the
 * North Streams backend (GET /api/v1/channels, /api/v1/guide,
 * /api/v1/sources). The phone fetches the catalogue and guide from
 * the SAME backend API as the TV, with the same read-only token; the
 * socket to the TV carries only commands and current-state queries.
 */

@Serializable
data class StreamInfo(
    val id: Int = 0,
    val title: String? = null,
    val url: String = "",
    val quality: String? = null,
    val referrer: String? = null,
    val user_agent: String? = null,
    val source_id: Int? = null,
    val source_name: String? = null,
    val playback_method: String? = null
)

@Serializable
data class Channel(
    val id: Int = 0,
    val iptv_org_id: String? = null,
    val name: String = "",
    val network: String? = null,
    val country: String? = null,
    val categories: List<String>? = null,
    val languages: List<String>? = null,
    val website: String? = null,
    val logo: String? = null,
    val access_class: String? = null,
    val streams: List<StreamInfo> = emptyList()
) {
    val firstStream: StreamInfo? get() = streams.firstOrNull { it.url.isNotEmpty() }
}

@Serializable
data class SourceInfo(
    val id: Int = 0,
    val name: String = "",
    val type: String = "",
    val attribution: String? = null
)

/** One programme in the TV guide (GET /api/v1/guide). start/stop are
 * Unix seconds UTC. */
@Serializable
data class GuideProgramme(
    val title: String = "",
    val description: String? = null,
    val start: Long = 0,
    val stop: Long = 0,
    val icon: String? = null,
    val categories: List<String>? = null
)

/** One channel's guide slice (GET /api/v1/guide). */
@Serializable
data class GuideChannel(
    val channel_id: Int = 0,
    val name: String = "",
    val logo: String? = null,
    val programmes: List<GuideProgramme> = emptyList()
)

/** Guide payload (GET /api/v1/guide). Programmes are ordered by start
 * ASC. An empty "channels" array is a valid empty guide. */
@Serializable
data class GuideData(
    val generated_at: String? = null,
    val from: Long = 0,
    val to: Long = 0,
    val truncated: Boolean = false,
    val channels: List<GuideChannel> = emptyList()
)

/** Result of one API fetch attempt, for honest UI status reporting. */
sealed class ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>()
    data class HttpError(val code: Int, val message: String) : ApiResult<Nothing>()
    data class Failure(val message: String) : ApiResult<Nothing>()
}
