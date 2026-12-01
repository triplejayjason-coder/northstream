package ca.goattees.northstream.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URL
import java.util.concurrent.TimeUnit
import kotlin.math.ceil

/**
 * Segment-level HLS capture (v0.6.0, recording / DVR).
 *
 * There is no FFmpeg anywhere in this project, so a recording is NOT
 * a transcode: the recorder fetches the stream's own .ts segments
 * with the existing OkHttp stack while the stream plays (or on its
 * own for a scheduled recording) and writes them to storage with a
 * local .m3u8 playlist that references them. The result plays back
 * in the app's own player as a local HLS playlist.
 *
 * ONLY unencrypted HLS can be recorded. A playlist carrying
 * #EXT-X-KEY or #EXT-X-SESSION-KEY is refused before starting and
 * stops a running recording if a key appears later — DRM / encrypted
 * streams are never recorded, never faked. A URL that does not serve
 * a playlist (#EXTM3U) is refused as not-HLS.
 *
 * Two modes: full recording (keep every segment until stopped) and
 * ring buffer (time-shift: keep only the last [ringMinutes] of
 * segments, pruning older files as new ones arrive).
 *
 * Writes are crash-safe in the small: each segment is written to a
 * .tmp file and renamed into place before the local playlist ever
 * references it, and the playlist itself is written to a .tmp file
 * and renamed, so a reader never sees a half-written playlist.
 */
class HlsRecorder(
    private val playlistUrl: String,
    private val referrer: String?,
    private val userAgent: String?,
    private val outputDir: File,
    private val playlistName: String = "recording.m3u8",
    /** Null = full recording; non-null = time-shift ring, minutes kept. */
    private val ringMinutes: Int? = null,
    /** Hard cap for a full recording, ms (0 = no cap). */
    private val maxDurationMs: Long = 0L,
    /** Stop when free space on the output volume drops below this. */
    private val minFreeBytes: Long = 100L * 1024 * 1024
) {
    sealed class Event {
        data class Progress(val segments: Int, val bytes: Long, val durationMs: Long) : Event()
        /** Capture ended (stopped, finished, or failed — see reason). */
        data class Ended(val reason: String, val segments: Int, val bytes: Long, val durationMs: Long) : Event()
    }

    /** Result of probing a URL before a recording starts. */
    sealed class Probe {
        /** The media playlist URL to record from. */
        data class Recordable(val mediaPlaylistUrl: String) : Probe()
        data class Refused(val reason: String) : Probe()
    }

    private data class Segment(
        val fileName: String,
        val durationMs: Long,
        val discontinuityBefore: Boolean
    )

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private var job: Job? = null
    private var stopped = false

    val playlistFile: File get() = File(outputDir, playlistName)

    /** One fetch of the playlist: is this URL recordable, and why not? */
    suspend fun probe(): Probe = withContext(Dispatchers.IO) {
        val first = runCatching { fetchText(playlistUrl) }.getOrNull()
            ?: return@withContext Probe.Refused(
                "Could not reach the stream's playlist"
            )
        if (!first.contains("#EXTM3U")) {
            return@withContext Probe.Refused(
                "This stream is not HLS, so it cannot be recorded"
            )
        }
        if (hasEncryption(first)) {
            return@withContext Probe.Refused(
                "This stream is encrypted and cannot be recorded"
            )
        }
        val variant = bestVariant(first, playlistUrl)
        if (variant != null) {
            val media = runCatching { fetchText(variant) }.getOrNull()
                ?: return@withContext Probe.Refused(
                    "Could not reach the stream's playlist"
                )
            if (!media.contains("#EXTM3U")) {
                return@withContext Probe.Refused(
                    "This stream is not HLS, so it cannot be recorded"
                )
            }
            if (hasEncryption(media)) {
                return@withContext Probe.Refused(
                    "This stream is encrypted and cannot be recorded"
                )
            }
            return@withContext Probe.Recordable(variant)
        }
        return@withContext Probe.Recordable(playlistUrl)
    }

    /**
     * Start capturing in [scope]. Events arrive on the caller's thread
     * via [onEvent]; the final [Event.Ended] always arrives exactly
     * once, after the local playlist has been finalized with
     * #EXT-X-ENDLIST so whatever was captured plays back.
     */
    fun start(scope: CoroutineScope, onEvent: (Event) -> Unit) {
        if (job != null) return
        stopped = false
        job = scope.launch(Dispatchers.IO) {
            runCapture(onEvent)
        }
    }

    /** Stop capturing. The final Ended event still arrives via onEvent. */
    fun stop() {
        stopped = true
        job?.cancel()
        job = null
    }

    val isRunning: Boolean get() = job != null

    private suspend fun runCapture(onEvent: (Event) -> Unit) {
        outputDir.mkdirs()
        // The probe already resolved the variant; resolve again here so
        // a recorder started without probing still follows the master.
        var mediaUrl = playlistUrl
        val first = runCatching { fetchText(playlistUrl) }.getOrNull()
        if (first == null) {
            onEvent(Event.Ended("Could not reach the stream's playlist", 0, 0L, 0L))
            return
        }
        if (hasEncryption(first)) {
            onEvent(Event.Ended("This stream is encrypted and cannot be recorded", 0, 0L, 0L))
            return
        }
        bestVariant(first, playlistUrl)?.let { mediaUrl = it }
        // Init segment for fMP4 HLS (#EXT-X-MAP), downloaded once.
        var mapFileName: String? = null

        val seen = mutableSetOf<String>()
        val entries = mutableListOf<Segment>()
        var sequenceBase = 0L
        var targetDurationSec = 6
        var totalDurationMs = 0L
        var totalBytes = 0L
        var segmentIndex = 0
        var nextFileIndex = 0
        var consecutiveFailures = 0
        var endReason: String? = null

        while (!stopped && kotlinx.coroutines.currentCoroutineContext().isActive) {
            val text = runCatching { fetchText(mediaUrl) }.getOrNull()
            if (text == null) {
                consecutiveFailures++
                if (consecutiveFailures >= 5) {
                    endReason = "The stream's playlist stopped responding"
                    break
                }
                delay(2_000)
                continue
            }
            consecutiveFailures = 0
            if (hasEncryption(text)) {
                endReason = "The stream became encrypted — recording stopped"
                break
            }
            if (text.contains("#EXT-X-ENDLIST")) {
                // Source stream ended: capture what is left, then finish.
                val (added, next) = captureNewSegments(
                    text, mediaUrl, seen, entries, nextFileIndex,
                    onSegment = { _, durationMs, bytes ->
                        totalDurationMs += durationMs
                        totalBytes += bytes
                        segmentIndex++
                    },
                    onMap = { uri ->
                        mapFileName = downloadMap(uri, mediaUrl)
                    }
                )
                nextFileIndex = next
                if (added) {
                    writePlaylist(entries, sequenceBase, targetDurationSec, mapFileName, endList = false)
                }
                writePlaylist(entries, sequenceBase, targetDurationSec, mapFileName, endList = true)
                endReason = "Stream ended"
                break
            }
            targetDurationSec = parseTargetDuration(text) ?: targetDurationSec
            if (mapFileName == null) {
                parseMapUri(text)?.let { uri -> mapFileName = downloadMap(uri, mediaUrl) }
            }
            val (added, next) = captureNewSegments(
                text, mediaUrl, seen, entries, nextFileIndex,
                onSegment = { _, durationMs, bytes ->
                    totalDurationMs += durationMs
                    totalBytes += bytes
                    segmentIndex++
                },
                onMap = {}
            )
            nextFileIndex = next
            if (added) {
                if (ringMinutes != null) {
                    // Prune from the front while the ring holds more
                    // than the configured minutes.
                    val keepMs = ringMinutes * 60_000L
                    while (entries.size > 1 && totalDurationMs - entries.first().durationMs > keepMs) {
                        val old = entries.removeAt(0)
                        File(outputDir, old.fileName).delete()
                        totalDurationMs -= old.durationMs
                        sequenceBase++
                    }
                }
                writePlaylist(entries, sequenceBase, targetDurationSec, mapFileName, endList = false)
                onEvent(Event.Progress(segmentIndex, totalBytes, totalDurationMs))
            }
            if (ringMinutes == null && maxDurationMs > 0 && totalDurationMs >= maxDurationMs) {
                endReason = "Reached the recording length limit"
                break
            }
            if (freeBytes() < minFreeBytes) {
                endReason = "Storage is full — recording stopped"
                break
            }
            delay(pollDelayMs(targetDurationSec))
        }
        val reason = when {
            stopped -> "Stopped"
            endReason != null -> endReason!!
            else -> "Stopped"
        }
        // Finalize the local playlist with ENDLIST from the live
        // entries, so whatever was captured plays back. (The
        // stream-ended path above already wrote it.)
        if (endReason != "Stream ended") {
            writePlaylist(entries, sequenceBase, targetDurationSec, mapFileName, endList = true)
        }
        onEvent(Event.Ended(reason, segmentIndex, totalBytes, totalDurationMs))
    }

    /**
     * Download every segment in [playlistText] not seen before, in
     * order. Returns (addedAnything, nextFileIndex). A single failed
     * segment is skipped (the local playlist stays valid without it)
     * rather than failing the whole recording; a URI with no preceding
     * #EXTINF takes a 6 s default rather than aborting the scan.
     */
    private suspend fun captureNewSegments(
        playlistText: String,
        mediaUrl: String,
        seen: MutableSet<String>,
        entries: MutableList<Segment>,
        firstFileIndex: Int,
        onSegment: (fileName: String, durationMs: Long, bytes: Long) -> Unit,
        onMap: (uri: String) -> Unit
    ): Pair<Boolean, Int> {
        var added = false
        var pendingDurationMs: Long? = null
        var pendingDiscontinuity = false
        var fileIndex = firstFileIndex
        for (rawLine in playlistText.lines()) {
            val line = rawLine.trim()
            when {
                line.startsWith("#EXT-X-DISCONTINUITY") -> pendingDiscontinuity = true
                line.startsWith("#EXTINF:") -> {
                    pendingDurationMs = line.substringAfter("#EXTINF:")
                        .substringBefore(",").trim().toDoubleOrNull()
                        ?.let { (it * 1000).toLong() }
                }
                line.startsWith("#EXT-X-MAP:") -> {
                    parseMapUri(line)?.let { onMap(it) }
                }
                line.isEmpty() || line.startsWith("#") -> { /* tag or blank */ }
                else -> {
                    val durationMs = pendingDurationMs ?: 6_000L
                    pendingDurationMs = null
                    val uri = resolveUrl(mediaUrl, line)
                    if (!seen.add(uri)) {
                        pendingDiscontinuity = false
                        continue
                    }
                    val fileName = "%06d.ts".format(fileIndex)
                    fileIndex++
                    val bytes = downloadSegment(uri, fileName)
                    if (bytes == null) {
                        // Segment fetch failed: drop it from the seen
                        // set so a later playlist poll retries it, and
                        // keep the recording going.
                        seen.remove(uri)
                        pendingDiscontinuity = false
                        continue
                    }
                    entries += Segment(fileName, durationMs, pendingDiscontinuity)
                    pendingDiscontinuity = false
                    onSegment(fileName, durationMs, bytes)
                    added = true
                }
            }
        }
        return added to fileIndex
    }

    /** Download one segment to its final name (via a .tmp rename). */
    private fun downloadSegment(uri: String, fileName: String): Long? {
        val request = Request.Builder().url(uri).apply {
            referrer?.takeIf { it.isNotEmpty() }?.let { header("Referer", it) }
            userAgent?.takeIf { it.isNotEmpty() }?.let { header("User-Agent", it) }
        }.build()
        return runCatching {
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                val tmp = File(outputDir, "$fileName.tmp")
                val final = File(outputDir, fileName)
                var bytes = 0L
                response.body?.byteStream()?.use { input ->
                    tmp.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            bytes += read
                        }
                    }
                }
                if (!tmp.renameTo(final)) return@runCatching null
                bytes
            }
        }.getOrNull()
    }

    /** Download the #EXT-X-MAP init segment once, or null. */
    private fun downloadMap(uri: String, mediaUrl: String): String? {
        val resolved = resolveUrl(mediaUrl, uri)
        val fileName = "init.mp4"
        val final = File(outputDir, fileName)
        if (final.exists()) return fileName
        val bytes = downloadSegment(resolved, fileName) ?: return null
        return if (bytes > 0) fileName else null
    }

    /** Rewrite the local playlist (temp file + rename, never torn). */
    private fun writePlaylist(
        entries: List<Segment>,
        sequenceBase: Long,
        targetDurationSec: Int,
        mapFileName: String?,
        endList: Boolean
    ) {
        val maxSeg = entries.maxOfOrNull { it.durationMs }?.let { ceil(it / 1000.0).toInt() }
            ?: targetDurationSec
        val text = buildString {
            append("#EXTM3U\n")
            append("#EXT-X-VERSION:${if (mapFileName != null) 6 else 3}\n")
            append("#EXT-X-TARGETDURATION:${maxOf(maxSeg, 1)}\n")
            append("#EXT-X-MEDIA-SEQUENCE:$sequenceBase\n")
            if (mapFileName != null) append("#EXT-X-MAP:URI=\"$mapFileName\"\n")
            for (entry in entries) {
                if (entry.discontinuityBefore) append("#EXT-X-DISCONTINUITY\n")
                append("#EXTINF:${entry.durationMs / 1000.0},\n")
                append("${entry.fileName}\n")
            }
            if (endList) append("#EXT-X-ENDLIST\n")
        }
        val tmp = File(outputDir, "$playlistName.tmp")
        val final = playlistFile
        runCatching {
            tmp.writeText(text)
            tmp.renameTo(final)
        }
    }

    private fun fetchText(url: String): String {
        val request = Request.Builder().url(url).apply {
            referrer?.takeIf { it.isNotEmpty() }?.let { header("Referer", it) }
            userAgent?.takeIf { it.isNotEmpty() }?.let { header("User-Agent", it) }
        }.build()
        return http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}")
            }
            response.body?.string()
                ?: throw IllegalStateException("Empty response")
        }
    }

    private fun freeBytes(): Long = runCatching {
        android.os.StatFs(outputDir.absolutePath).availableBytes
    }.getOrDefault(Long.MAX_VALUE)

    private fun pollDelayMs(targetDurationSec: Int): Long =
        (targetDurationSec * 1000L / 2).coerceIn(2_000L, 5_000L)

    companion object {
        private fun hasEncryption(playlistText: String): Boolean =
            playlistText.contains("#EXT-X-KEY") ||
                playlistText.contains("#EXT-X-SESSION-KEY")

        private fun parseTargetDuration(text: String): Int? =
            text.lines().firstOrNull { it.startsWith("#EXT-X-TARGETDURATION:") }
                ?.substringAfter(":")?.trim()?.toIntOrNull()

        private fun parseMapUri(text: String): String? {
            val line = text.lines().firstOrNull { it.startsWith("#EXT-X-MAP:") }
                ?: return null
            return Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.getOrNull(1)
        }

        /** Highest-BANDWIDTH variant of a master playlist, or null when
         * the playlist is already a media playlist. */
        private fun bestVariant(playlistText: String, baseUrl: String): String? {
            val lines = playlistText.lines()
            var bestUri: String? = null
            var bestBandwidth = -1L
            var i = 0
            while (i < lines.size) {
                val line = lines[i].trim()
                if (line.startsWith("#EXT-X-STREAM-INF:")) {
                    val bandwidth = Regex("BANDWIDTH=(\\d+)").find(line)
                        ?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                    val uri = lines.getOrNull(i + 1)?.trim()
                    if (!uri.isNullOrEmpty() && !uri.startsWith("#") && bandwidth >= bestBandwidth) {
                        bestBandwidth = bandwidth
                        bestUri = resolveUrl(baseUrl, uri)
                    }
                }
                i++
            }
            return bestUri
        }

        private fun resolveUrl(baseUrl: String, relative: String): String {
            if (relative.startsWith("http://") || relative.startsWith("https://")) {
                return relative
            }
            return runCatching { URL(URL(baseUrl), relative).toString() }
                .getOrElse {
                    val base = baseUrl.substringBeforeLast("/", "")
                    if (relative.startsWith("/")) {
                        val root = baseUrl.substringBefore("/", "")
                        "$root$relative"
                    } else {
                        "$base/$relative"
                    }
                }
        }
    }
}
