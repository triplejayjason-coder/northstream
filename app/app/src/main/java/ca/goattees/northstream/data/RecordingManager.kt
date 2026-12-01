package ca.goattees.northstream.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import java.io.File

/**
 * Recording / DVR orchestration (v0.6.0).
 *
 * Owns the [HlsRecorder] instances (manual recordings, scheduled
 * recordings, the time-shift ring buffer), the storage locations, and
 * the foreground poll that starts scheduled recordings and sweeps
 * expired ones. It never touches playback — the player and the
 * recorder are independent, so a scheduled recording can run while
 * the user watches another channel.
 *
 * Honest limits, stated here and in the UI:
 * - A recording can only START while North Streams is open (foreground
 *   poll). Fire OS background limits mean a closed app cannot
 *   reliably start itself; a programme whose whole slot passed while
 *   the app was closed is marked "missed", never claimed recorded.
 * - A recording STOPS when the app leaves the foreground (onStop) —
 *   the capture is finalized with what was recorded, and the row says
 *   so. Background recording is NOT shipped; it would need a
 *   foreground service that is unproven on Fire OS.
 * - At most [MAX_CONCURRENT_RECORDINGS] recordings run at once.
 * - Only unencrypted HLS is recorded (the recorder probes first and
 *   refuses anything else, honestly, with the reason).
 */
class RecordingManager(
    private val context: Context,
    private val cache: ChannelCache,
    private val settingsStore: SettingsStore
) {
    companion object {
        const val MAX_CONCURRENT_RECORDINGS = 2
        const val MIN_FREE_TO_START_BYTES = 200L * 1024 * 1024
        const val MIN_FREE_TO_CONTINUE_BYTES = 100L * 1024 * 1024
        const val PLAYLIST_NAME = "recording.m3u8"
        const val TIMESHIFT_PLAYLIST = "timeshift.m3u8"
    }

    sealed class StartResult {
        data class Started(val recording: Recording) : StartResult()
        data class Refused(val reason: String) : StartResult()
    }

    data class StorageInfo(
        val rootLabel: String,
        val freeBytes: Long,
        val usedByRecordingsBytes: Long
    )

    /** Called on the manager's IO scope for progress + end events. */
    var onRecordingEvent: ((recordingId: Int, event: HlsRecorder.Event) -> Unit)? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private data class ActiveRecording(
        val recorder: HlsRecorder,
        val scheduledId: Int?,
        val stopAtMs: Long,
        var stopReason: String? = null,
        var stopComplete: Boolean = false
    )

    private data class TimeshiftSession(
        val recorder: HlsRecorder,
        val channelId: Int,
        val dir: File,
        var durationMs: Long = 0L,
        var segments: Int = 0
    )

    private val active = mutableMapOf<Int, ActiveRecording>()
    private var timeshift: TimeshiftSession? = null

    // -------------------------------------------------------------- storage

    /** Recording root for the configured location (created if needed).
     * External app-private storage is the default; internal app
     * storage is the alternative. Both need no permission. A custom
     * folder is NOT offered — Fire TV has no reliable folder picker
     * for it, and shipping an untestable picker would be worse. */
    suspend fun recordingRoot(): File {
        val location = runCatching { settingsStore.recordingStorage.first() }
            .getOrDefault(SettingsStore.RECORDING_EXTERNAL)
        val base = if (location == SettingsStore.RECORDING_INTERNAL) {
            context.filesDir
        } else {
            context.getExternalFilesDir(null) ?: context.filesDir
        }
        return File(base, "recordings").apply { mkdirs() }
    }

    suspend fun storageInfo(): StorageInfo {
        val root = recordingRoot()
        return StorageInfo(
            rootLabel = root.absolutePath,
            freeBytes = freeBytes(root),
            usedByRecordingsBytes = cache.recordingsSizeBytes()
        )
    }

    private fun freeBytes(dir: File): Long = runCatching {
        android.os.StatFs(dir.absolutePath).availableBytes
    }.getOrDefault(Long.MAX_VALUE)

    private fun dirSize(dir: File): Long {
        var total = 0L
        dir.listFiles()?.forEach { file ->
            total += if (file.isDirectory) dirSize(file) else file.length()
        }
        return total
    }

    // ------------------------------------------------------------- recording

    /**
     * Start a recording now (manual, or a scheduled one the poll
     * decided to start). Probes the stream first — encrypted, non-HLS
     * or unreachable streams are refused with the reason, and no row
     * is left behind for a refused attempt.
     */
    suspend fun startRecording(
        channelId: Int,
        channelName: String,
        programmeTitle: String?,
        url: String,
        referrer: String?,
        userAgent: String?,
        stopAtMs: Long,
        scheduledId: Int?
    ): StartResult {
        if (active.size >= MAX_CONCURRENT_RECORDINGS) {
            return StartResult.Refused(
                "Already recording $MAX_CONCURRENT_RECORDINGS programmes — " +
                    "stop one first"
            )
        }
        val root = recordingRoot()
        if (freeBytes(root) < MIN_FREE_TO_START_BYTES) {
            return StartResult.Refused(
                "Not enough free storage to start a recording " +
                    "(need ${formatBytes(MIN_FREE_TO_START_BYTES)} free)"
            )
        }
        val maxMinutes = runCatching { settingsStore.maxRecordingMinutes.first() }
            .getOrDefault(120)
        val dir = File(root, "rec-${System.currentTimeMillis()}").apply { mkdirs() }
        val recorder = HlsRecorder(
            playlistUrl = url,
            referrer = referrer,
            userAgent = userAgent,
            outputDir = dir,
            playlistName = PLAYLIST_NAME,
            ringMinutes = null,
            maxDurationMs = maxMinutes * 60_000L,
            minFreeBytes = MIN_FREE_TO_CONTINUE_BYTES
        )
        when (val probe = recorder.probe()) {
            is HlsRecorder.Probe.Refused -> {
                dir.deleteRecursively()
                return StartResult.Refused(probe.reason)
            }
            is HlsRecorder.Probe.Recordable -> { /* capture follows the variant itself */ }
        }
        val recordingId = cache.addRecording(
            channelId, channelName, programmeTitle, dir.absolutePath
        ).toInt()
        val session = ActiveRecording(recorder, scheduledId, stopAtMs)
        active[recordingId] = session
        if (scheduledId != null) {
            cache.linkScheduledToRecording(scheduledId, recordingId)
        }
        recorder.start(scope) { event ->
            when (event) {
                is HlsRecorder.Event.Progress -> {
                    onRecordingEvent?.invoke(recordingId, event)
                }
                is HlsRecorder.Event.Ended -> {
                    finalizeRecording(recordingId, event)
                }
            }
        }
        return StartResult.Started(
            cache.getRecording(recordingId)
                ?: Recording(
                    id = recordingId, channelId = channelId,
                    channelName = channelName, programmeTitle = programmeTitle,
                    startedMs = System.currentTimeMillis(),
                    fileDir = dir.absolutePath
                )
        )
    }

    /** Stop a recording; the Ended event finalizes the row. */
    fun stopRecording(recordingId: Int, reason: String, complete: Boolean) {
        val session = active[recordingId] ?: return
        session.stopReason = reason
        session.stopComplete = complete
        session.recorder.stop()
    }

    private fun finalizeRecording(recordingId: Int, event: HlsRecorder.Event.Ended) {
        val session = active.remove(recordingId) ?: return
        val recording = cache.getRecording(recordingId) ?: return
        val size = dirSize(File(recording.fileDir))
        val stopReason = session.stopReason
        val status = when {
            event.segments == 0 -> "failed"
            stopReason != null -> if (session.stopComplete) "complete" else "stopped"
            event.reason == "Stream ended" -> "complete"
            else -> "stopped"
        }
        val reason = when {
            event.segments == 0 -> event.reason
            stopReason != null -> if (session.stopComplete) null else stopReason
            status == "complete" -> null
            else -> event.reason
        }
        cache.finishRecording(
            recordingId, status, size, event.durationMs, reason
        )
        session.scheduledId?.let { cache.markScheduledRecording(it, "done") }
        onRecordingEvent?.invoke(recordingId, event)
    }

    /** Stop everything (app leaving the foreground): recordings are
     * finalized with what was captured, and the rows say the app went
     * to the background. */
    fun stopAll(reason: String) {
        stopTimeshift()
        for ((id, _) in active.toList()) {
            stopRecording(id, reason, complete = false)
        }
    }

    // ------------------------------------------------------------- scheduling

    /**
     * Foreground sweep (called from the app's poll while it is open):
     * mark scheduled rows whose programme ended without starting as
     * missed, stop recordings whose programme ended, and tidy
     * scheduled rows whose recording already finished.
     */
    fun sweep(nowMs: Long) {
        for (sched in cache.getScheduledRecordings()) {
            if (sched.status == "scheduled" && sched.stopMs <= nowMs) {
                cache.markScheduledRecording(
                    sched.id, "missed",
                    "The app was closed for the whole programme"
                )
            }
            if (sched.status == "recording" && sched.recordingId != null &&
                !active.containsKey(sched.recordingId)
            ) {
                cache.markScheduledRecording(sched.id, "done")
            }
        }
        for ((id, session) in active.toList()) {
            if (session.stopAtMs > 0 && nowMs >= session.stopAtMs) {
                stopRecording(id, "Programme ended", complete = true)
            }
        }
    }

    /** Cancel a scheduled recording (stops its recording if running). */
    fun cancelScheduled(sched: ScheduledRecording) {
        sched.recordingId?.let { stopRecording(it, "Cancelled", complete = false) }
        cache.deleteScheduledRecording(sched.id)
    }

    // ------------------------------------------------------- series recording

    /** Normalized programme title for series matching (exact match,
     * case-insensitive, whitespace collapsed). */
    fun normalizeTitle(title: String): String =
        title.lowercase().trim().replace(Regex("\\s+"), " ")

    /**
     * Apply series subscriptions to a fresh guide: for every
     * subscription, schedule every future programme on that channel
     * whose normalized title matches exactly, unless one is already
     * scheduled. Returns how many were created. Showings beyond the
     * guide window are not known yet — they are picked up at the next
     * guide refresh.
     */
    fun applySeriesSubscriptions(guide: List<GuideChannel>, nowMs: Long): Int {
        val subs = cache.getSeriesSubscriptions()
        if (subs.isEmpty()) return 0
        var created = 0
        for (sub in subs) {
            val channelGuide = guide.firstOrNull { it.channel_id == sub.channelId }
                ?: continue
            for (programme in channelGuide.programmes) {
                if (programme.stop * 1_000 <= nowMs) continue
                if (normalizeTitle(programme.title) != sub.titleKey) continue
                val key = "series:${sub.channelId}:${sub.titleKey}"
                val id = cache.addScheduledRecording(
                    sub.channelId, sub.channelName, programme.title,
                    programme.start * 1_000, programme.stop * 1_000, key
                )
                if (id > 0) created++
            }
        }
        return created
    }

    /** Subscribe to a series; returns false when already subscribed. */
    fun subscribeSeries(
        channelId: Int,
        channelName: String,
        programmeTitle: String
    ): Boolean {
        val key = normalizeTitle(programmeTitle)
        val id = cache.addSeriesSubscription(
            channelId, channelName, key, programmeTitle
        )
        return id > 0
    }

    fun cancelSubscription(sub: SeriesSubscription) {
        // Scheduled recordings the subscription already created stay —
        // they are real programmes. Only future ones stop appearing.
        cache.deleteSeriesSubscription(sub.id)
    }

    // -------------------------------------------------------------- timeshift

    /**
     * Start the time-shift ring buffer for the channel being watched.
     * Returns false when time-shift is off, storage is short, or the
     * stream cannot be captured (encrypted / not HLS) — pausing then
     * behaves as a plain pause. The buffer runs while the channel
     * plays and stops when playback stops.
     */
    suspend fun startTimeshift(
        channelId: Int,
        url: String,
        referrer: String?,
        userAgent: String?
    ): Boolean {
        stopTimeshift()
        if (!runCatching { settingsStore.timeshiftEnabled.first() }.getOrDefault(true)) {
            return false
        }
        val ringMinutes = runCatching { settingsStore.timeshiftMinutes.first() }
            .getOrDefault(30)
        val root = recordingRoot()
        if (freeBytes(root) < MIN_FREE_TO_START_BYTES) return false
        val dir = File(root, "timeshift/$channelId").apply {
            deleteRecursively()
            mkdirs()
        }
        val recorder = HlsRecorder(
            playlistUrl = url,
            referrer = referrer,
            userAgent = userAgent,
            outputDir = dir,
            playlistName = TIMESHIFT_PLAYLIST,
            ringMinutes = ringMinutes,
            minFreeBytes = MIN_FREE_TO_CONTINUE_BYTES
        )
        when (recorder.probe()) {
            is HlsRecorder.Probe.Refused -> {
                dir.deleteRecursively()
                return false
            }
            is HlsRecorder.Probe.Recordable -> { /* capture follows the variant itself */ }
        }
        val session = TimeshiftSession(recorder, channelId, dir)
        timeshift = session
        recorder.start(scope) { event ->
            when (event) {
                is HlsRecorder.Event.Progress -> {
                    session.durationMs = event.durationMs
                    session.segments = event.segments
                }
                is HlsRecorder.Event.Ended -> {
                    if (timeshift == session) timeshift = null
                }
            }
        }
        return true
    }

    fun stopTimeshift() {
        timeshift?.recorder?.stop()
        timeshift = null
    }

    fun isTimeshifting(): Boolean = timeshift != null

    /** The local time-shift playlist, when the buffer has segments. */
    fun timeshiftFile(): File? {
        val session = timeshift ?: return null
        if (session.segments == 0) return null
        return File(session.dir, TIMESHIFT_PLAYLIST).takeIf { it.exists() }
    }

    /** How much time the ring buffer currently holds, ms. */
    fun timeshiftDurationMs(): Long = timeshift?.durationMs ?: 0L

    // -------------------------------------------------------------- cleanup

    /** Delete one recording (files + row). */
    fun deleteRecording(recording: Recording) {
        stopRecording(recording.id, "Deleted", complete = false)
        runCatching { File(recording.fileDir).deleteRecursively() }
        cache.deleteRecording(recording.id)
    }

    /**
     * Delete finished recordings older than the retention setting.
     * Returns how many were deleted. Retention 0 = never delete.
     */
    suspend fun deleteOldRecordings(): Int {
        val retentionDays = runCatching {
            settingsStore.recordingRetentionDays.first()
        }.getOrDefault(30)
        if (retentionDays <= 0) return 0
        val cutoff = System.currentTimeMillis() - retentionDays * 86_400_000L
        var deleted = 0
        for (recording in cache.getRecordings()) {
            if (recording.status == "recording") continue
            if (recording.startedMs < cutoff) {
                deleteRecording(recording)
                deleted++
            }
        }
        return deleted
    }

    /** Full teardown (called from Activity.onDestroy). */
    fun release() {
        stopAll("App closed")
        scope.coroutineContext[Job]?.cancel()
    }
}

/** "1:23:45" / "12:34" for a duration in ms. */
fun formatRecordingDuration(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

/** "84 MB" / "1.2 GB" / "512 KB" for a byte count. */
fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000L -> "%.1f GB".format(bytes / 1_000_000_000.0)
    bytes >= 1_000_000L -> "%.0f MB".format(bytes / 1_000_000.0)
    bytes >= 1_000L -> "%.0f KB".format(bytes / 1_000.0)
    else -> "$bytes B"
}
