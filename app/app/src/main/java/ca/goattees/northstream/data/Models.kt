package ca.goattees.northstream.data

import kotlinx.serialization.Serializable

/**
 * A channel as served by the NorthStream backend API (GET /api/v1/channels).
 * The backend is not deployed yet, so parsing is lenient: unknown fields are
 * ignored and the API client accepts either {"channels": [...]} or a bare
 * JSON array. No channel is ever invented client-side — an empty catalogue
 * is shown honestly as empty.
 */
@Serializable
data class Channel(
    val id: String = "",
    val iptv_org_id: String? = null,
    val name: String = "",
    val country: String? = null,
    val stream_url: String? = null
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
