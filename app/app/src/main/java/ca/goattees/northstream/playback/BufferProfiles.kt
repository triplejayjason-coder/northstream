package ca.goattees.northstream.playback

import android.app.ActivityManager
import android.content.Context
import androidx.media3.exoplayer.DefaultLoadControl

/**
 * Buffer profiles — concrete Media3 DefaultLoadControl values (plan §8.1).
 * No profile promises anything the LoadControl cannot do.
 */
enum class BufferProfile(
    val id: String,
    val label: String,
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val bufferForPlaybackMs: Int,
    val bufferForPlaybackAfterRebufferMs: Int
) {
    BALANCED(
        id = "balanced",
        label = "Balanced",
        minBufferMs = 30_000,
        maxBufferMs = 50_000,
        bufferForPlaybackMs = 2_500,
        bufferForPlaybackAfterRebufferMs = 5_000
    ),
    STABILITY(
        id = "stability",
        label = "Stability",
        minBufferMs = 60_000,
        maxBufferMs = 120_000,
        bufferForPlaybackMs = 5_000,
        bufferForPlaybackAfterRebufferMs = 10_000
    ),
    LOW_LATENCY(
        id = "low_latency",
        label = "Low Latency",
        minBufferMs = 10_000,
        maxBufferMs = 15_000,
        bufferForPlaybackMs = 1_000,
        bufferForPlaybackAfterRebufferMs = 2_000
    );

    fun buildLoadControl(): DefaultLoadControl =
        DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                minBufferMs, maxBufferMs,
                bufferForPlaybackMs, bufferForPlaybackAfterRebufferMs
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

    companion object {
        val DEFAULT = BALANCED

        fun fromId(id: String?): BufferProfile =
            entries.firstOrNull { it.id == id } ?: DEFAULT

        /**
         * The Stability profile's larger buffers are applied only where the
         * device can sustain them. Rule (v0.1.0, to be measured on the
         * reference device in Phase 6): require at least 1 GB of free-ish
         * heap headroom — memoryClass >= 256 MB. Otherwise fall back to
         * Balanced and say so in diagnostics.
         */
        fun resolveRequested(requested: BufferProfile, context: Context): BufferProfile {
            if (requested != STABILITY) return requested
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            return if (am.memoryClass >= 256) STABILITY else BALANCED
        }
    }
}
