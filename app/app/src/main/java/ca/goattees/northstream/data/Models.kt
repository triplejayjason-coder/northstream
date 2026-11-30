package ca.goattees.northstream.data

import kotlinx.serialization.Serializable

/**
 * A stream as served by the backend API (GET /api/v1/channels).
 * Each stream carries its own referrer/user-agent (some sources require
 * them) and its source. Only approved+active streams are ever served.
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
    val source_name: String? = null
)

/**
 * A channel as served by the NorthStream backend API (GET /api/v1/channels).
 * `id` is a JSON integer and `streams` is an array — the Phase 2 model
 * (String id, single stream_url) could not decode the real payload.
 * No channel is ever invented client-side — an empty catalogue is shown
 * honestly as empty.
 */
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
    val streams: List<StreamInfo> = emptyList()
) {
    /** First playable stream, or null when the channel has none. */
    val firstStream: StreamInfo? get() = streams.firstOrNull { it.url.isNotEmpty() }

    /** First playable stream URL, or null when the channel has none. */
    val streamUrl: String? get() = firstStream?.url
}

/**
 * A source as served by GET /api/v1/sources (enabled AND approved only).
 * Approving a source never approves its streams — those need their own
 * stream_approvals decision before the channels endpoint serves them.
 */
@Serializable
data class SourceInfo(
    val id: Int = 0,
    val name: String = "",
    val type: String = "",
    val attribution: String? = null
)

/** Result of one API fetch attempt, for honest UI status reporting. */
sealed class ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>()
    data class HttpError(val code: Int, val message: String) : ApiResult<Nothing>()
    data class Failure(val message: String) : ApiResult<Nothing>()
}

/** Version manifest as served by GET /api/v1/version (plan §9.2). */
@Serializable
data class VersionInfo(
    val version_name: String? = null,
    val version_code: Int? = null,
    val apk_url: String? = null,
    val sha256: String? = null,
    val changelog: String? = null
)

/**
 * One programme in the TV guide (GET /api/v1/guide, Phase 5).
 * start/stop are Unix seconds UTC.
 */
@Serializable
data class GuideProgramme(
    val title: String = "",
    val description: String? = null,
    val start: Long = 0,
    val stop: Long = 0,
    val icon: String? = null,
    val categories: List<String>? = null
)

/** One channel's guide slice (GET /api/v1/guide, Phase 5). */
@Serializable
data class GuideChannel(
    val channel_id: Int = 0,
    val name: String = "",
    val logo: String? = null,
    val programmes: List<GuideProgramme> = emptyList()
)

/** Guide payload (GET /api/v1/guide, Phase 5). Programmes are ordered
 * by start ASC. An empty "channels" array is a valid empty guide. */
@Serializable
data class GuideData(
    val generated_at: String? = null,
    val from: Long = 0,
    val to: Long = 0,
    val truncated: Boolean = false,
    val channels: List<GuideChannel> = emptyList()
)
