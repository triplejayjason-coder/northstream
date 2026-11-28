package ca.goattees.northstream.playback

import androidx.media3.common.C
import androidx.media3.common.ParserException
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import kotlin.math.min
import kotlin.random.Random

/**
 * Custom LoadErrorHandlingPolicy (plan §8.1): exponential backoff with
 * jitter, first retry ~1 s doubling to a 30 s cap, capped retries per
 * error type.
 *
 * - Transient errors (timeouts, 5xx, connection reset) are retried.
 * - Permanent errors (404, unsupported format / unparseable media, DRM)
 *   are NOT retried — the policy returns TIME_UNSET so the player surfaces
 *   a clear error instead of spinning forever.
 * - Retries stop when the user navigates away: the engine sets
 *   [retriesAllowed] false on stop, and the policy checks it.
 * - Total attempts are capped (MAX_RETRIES) so the app never hammers a
 *   source with excessive retry requests.
 */
class NorthStreamRetryPolicy : DefaultLoadErrorHandlingPolicy() {

    companion object {
        const val MAX_RETRIES = 8
        const val FIRST_RETRY_MS = 1_000L
        const val MAX_RETRY_MS = 30_000L
    }

    /** Set false by the engine when playback stops / user navigates away. */
    @Volatile
    var retriesAllowed: Boolean = true

    /** Set false by the engine while the network is down (no retrying into a dead network). */
    @Volatile
    var networkAvailable: Boolean = true

    /** Called by the engine's diagnostics log when a retry is scheduled. */
    var onRetry: ((error: java.io.IOException, delayMs: Long, attempt: Int) -> Unit)? = null

    override fun getMinimumLoadableRetryCount(dataType: Int): Int = MAX_RETRIES

    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        if (!retriesAllowed || !networkAvailable) return C.TIME_UNSET
        if (loadErrorInfo.errorCount > MAX_RETRIES) return C.TIME_UNSET
        if (isPermanentError(loadErrorInfo.exception)) return C.TIME_UNSET

        // Exponential backoff with jitter: 1s, 2s, 4s, 8s, 16s, 30s cap.
        val exponential = FIRST_RETRY_MS shl min(loadErrorInfo.errorCount - 1, 5)
        val capped = min(exponential, MAX_RETRY_MS)
        val jitter = Random.nextLong(0, capped / 4 + 1)
        val delay = capped + jitter
        onRetry?.invoke(loadErrorInfo.exception, delay, loadErrorInfo.errorCount)
        return delay
    }

    private fun isPermanentError(error: java.io.IOException): Boolean {
        // HTTP 4xx (except 408 Request Timeout and 429 Too Many Requests,
        // which are transient) — 404 in particular is never retried.
        val http = generateSequence(error) { it.cause as? java.io.IOException }
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()
        if (http != null) {
            return when (http.responseCode) {
                408, 429 -> false
                in 400..499 -> true
                else -> false
            }
        }
        // Unparseable / unsupported media will never parse on retry.
        if (error is ParserException) return true
        if (error.javaClass.name.contains("UnrecognizedInputFormat")) return true
        // DRM / decryption failures are permanent for this player.
        if (error.javaClass.name.contains("DrmSession")) return true
        return false
    }
}
