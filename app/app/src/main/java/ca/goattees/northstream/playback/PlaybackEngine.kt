package ca.goattees.northstream.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.view.SurfaceView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import ca.goattees.northstream.data.AspectMode
import ca.goattees.northstream.data.ChannelCache
import ca.goattees.northstream.data.StreamInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/**
 * Playback engine with the Anti-Freeze / Playback Stability Engine (§8.1)
 * built in from the start.
 *
 * - Buffer profiles are real DefaultLoadControl values (see BufferProfile).
 * - Stall/freeze detection: Player.Listener on playback state + a position
 *   watchdog (currentPosition checked every 2 s while playing; no
 *   advancement for 5 s = freeze; buffering timed, 15 s threshold).
 * - Recovery ladder, cheapest first: seek to live edge → re-prepare the
 *   same MediaSource → build a new MediaSource → recreate the player
 *   (last resort only, capped at 2 recreations per playback session).
 * - Custom LoadErrorHandlingPolicy: exponential backoff with jitter, first
 *   retry ~1 s doubling to a 30 s cap; transient errors retried, permanent
 *   errors not retried; retries stop when the user navigates away.
 * - NetworkCallback: on loss stop retrying and show an offline state; on
 *   return resume (re-prepare if needed).
 * - HLS adaptive bitrate via DefaultTrackSelector + DefaultBandwidthMeter
 *   where the source provides a multi-variant playlist. A single-variant
 *   source has nothing to adapt — no ABR is claimed there.
 * - Diagnostics: AnalyticsListener records rebuffer events (with duration),
 *   load errors, track changes, retry counts and recovery actions into a
 *   bounded on-device log (SQLite, max ~200 entries) viewable in Settings.
 *
 * Video surface: plain SurfaceView via player.setVideoSurfaceView()
 * (media3-ui is NOT in the offline closure — deliberately not depended on).
 */
data class PlaybackUiState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isOffline: Boolean = false,
    val errorMessage: String? = null,
    val rebufferCount: Int = 0,
    val recoveryStep: String? = null,
    val bitrateKbps: Long = 0,
    val positionMs: Long = 0,
    val durationMs: Long = 0
)

/** One selectable audio/subtitle track from the current stream. */
data class TrackOption(
    val rendererIndex: Int,
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String
)

/** The audio/subtitle tracks the current stream actually provides. */
data class TrackLists(
    val audio: List<TrackOption> = emptyList(),
    val selectedAudio: TrackOption? = null,
    val subtitles: List<TrackOption> = emptyList(),
    val selectedSubtitle: TrackOption? = null
)

class PlaybackEngine(
    private val context: Context,
    private val cache: ChannelCache,
    initialProfile: BufferProfile
) {
    companion object {
        /** Public Mux player-test HLS, multi-variant so ABR is exercised.
         * NEVER an iptv-org stream — those are unapproved. */
        const val TEST_STREAM_URL = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"

        private const val WATCHDOG_INTERVAL_MS = 2_000L
        private const val FREEZE_THRESHOLD_MS = 5_000L
        private const val BUFFERING_THRESHOLD_MS = 15_000L
        private const val MAX_PLAYER_RECREATIONS_PER_SESSION = 2
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    private val retryPolicy = NorthStreamRetryPolicy().also { policy ->
        policy.onRetry = { error, delayMs, attempt ->
            log("retry", "Retry #$attempt in ${delayMs}ms: ${error.message}")
        }
    }

    private var player: ExoPlayer? = null
    private var trackSelector: DefaultTrackSelector? = null
    private var bandwidthMeter: DefaultBandwidthMeter? = null
    private var mediaSourceFactory: DefaultMediaSourceFactory? = null
    private var surfaceView: SurfaceView? = null

    private var currentUrl: String? = null
    private var currentReferrer: String? = null
    private var currentUserAgent: String? = null
    private var currentLabel: String? = null

    // Stream fallback (v0.2.2): the candidates for the channel being
    // played, in order. The engine tries them in turn when a stream
    // fails before it ever plays (e.g. CBC Television's first link
    // returning 404) instead of failing the whole channel on one dead
    // link. Single-candidate plays (test stream, deep link) keep a
    // one-item list and behave exactly as before.
    private var streamCandidates: List<StreamInfo> = emptyList()
    private var candidateIndex = 0
    // Mime type for the current session (v0.5.0): null means the
    // long-standing HLS default (v0.2.1 fix — extensionless HLS links
    // are stated as APPLICATION_M3U8). VOD MP4 and MPEG-TS catch-up
    // pass their own type via playUrl; a rebuild (buffer profile /
    // decoder fallback / restore after stop) reuses the session type,
    // so a playing MP4 is never rebuilt as HLS.
    private var currentMimeType: String? = null
    private var currentProfile: BufferProfile = initialProfile
    private var resolvedProfile: BufferProfile =
        BufferProfile.resolveRequested(initialProfile, context)

    private var watchdogJob: Job? = null
    private var lastPositionMs: Long = -1L
    private var frozenMs: Long = 0L
    private var bufferingSinceMs: Long = 0L
    private var bufferingStartLogged = false
    private var rebufferCount = 0
    private var recoveryInFlight = false
    private var recoveryStepIndex = 0
    private var recreationsThisSession = 0
    private var hasPlayedOnce = false

    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var networkAvailable = true

    /** Current stream URL, if any — used by MainActivity to save/restore playback state. */
    val currentStreamUrl: String? get() = currentUrl

    /** Referer header of the current stream, if any — saved/restored with the URL. */
    val currentStreamReferrer: String? get() = currentReferrer

    /** User-Agent header of the current stream, if any — saved/restored with the URL. */
    val currentStreamUserAgent: String? get() = currentUserAgent

    /** Current playback position — used by MainActivity to save/restore playback state. */
    val currentPositionMs: Long get() = player?.currentPosition ?: 0L

    /** Current stream duration (0 when unknown / live) — used for VOD
     * continue-watching (a position near the end counts as finished). */
    val currentDurationMs: Long get() =
        player?.duration?.takeIf { it > 0 } ?: 0L

    /**
     * How far behind the live edge the player is, ms — used by
     * pause-live-TV to resume from the paused point in the time-shift
     * buffer. Null when the player is not on a live stream (VOD,
     * local playback) or the offset is unknown.
     */
    val currentLiveOffsetMs: Long? get() {
        val offset = player?.currentLiveOffset ?: return null
        return if (offset == C.TIME_UNSET) null else offset
    }

    /**
     * True while the player is on a local file (a recording or the
     * time-shift buffer). Local playback is never saved/restored
     * across onStop — the Recordings screen is its entry point.
     */
    var isLocalPlayback: Boolean = false
        private set

    /** Whether playback is currently running — used by MainActivity to save/restore playback state. */
    val isPlayingNow: Boolean get() = player?.isPlaying == true

    private val analyticsListener = object : AnalyticsListener {
        override fun onPlaybackStateChanged(
            eventTime: AnalyticsListener.EventTime, state: Int
        ) {
            updateState { it.copy(isBuffering = state == Player.STATE_BUFFERING) }
            if (state == Player.STATE_BUFFERING) {
                if (bufferingSinceMs == 0L) {
                    bufferingSinceMs = System.currentTimeMillis()
                    bufferingStartLogged = true
                }
            } else {
                if (bufferingStartLogged && bufferingSinceMs != 0L) {
                    val duration = System.currentTimeMillis() - bufferingSinceMs
                    if (hasPlayedOnce && duration > 0) {
                        rebufferCount++
                        log("rebuffer", "Rebuffered for ${duration}ms (count $rebufferCount)")
                        updateState { it.copy(rebufferCount = rebufferCount) }
                    }
                    bufferingSinceMs = 0L
                    bufferingStartLogged = false
                }
            }
            if (state == Player.STATE_READY) hasPlayedOnce = true
        }

        override fun onLoadError(
            eventTime: AnalyticsListener.EventTime,
            loadEventInfo: androidx.media3.exoplayer.source.LoadEventInfo,
            mediaLoadData: androidx.media3.exoplayer.source.MediaLoadData,
            error: java.io.IOException,
            wasCanceled: Boolean
        ) {
            log("load_error", "${error.javaClass.simpleName}: ${error.message}")
        }

        override fun onDownstreamFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            mediaLoadData: androidx.media3.exoplayer.source.MediaLoadData
        ) {
            val format = mediaLoadData.trackFormat
            if (format != null) {
                log(
                    "track_change",
                    "Track: ${format.width}x${format.height} @ ${format.bitrate / 1000} kbps" +
                        " (${format.sampleMimeType ?: "unknown"})"
                )
            }
        }

        override fun onBandwidthEstimate(
            eventTime: AnalyticsListener.EventTime,
            totalLoadTimeMs: Int,
            totalBytesLoaded: Long,
            bitrateEstimate: Long
        ) {
            // Round to reduce UI churn; 0 means "no estimate yet".
            val kbps = (bitrateEstimate / 50_000) * 50
            updateState { it.copy(bitrateKbps = kbps) }
        }

        override fun onDroppedVideoFrames(
            eventTime: AnalyticsListener.EventTime,
            droppedFrames: Int,
            elapsedMs: Long
        ) {
            if (droppedFrames > 0) {
                log("dropped_frames", "Dropped $droppedFrames frames over ${elapsedMs}ms")
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            updateState { it.copy(isPlaying = isPlaying) }
            // Ambient screen saver (v0.4.2): hold the screen on ONLY
            // while video is actually playing. The Fire TV ambient
            // screen saver kicked in mid-playback because nothing ever
            // held the screen on. keepScreenOn on the SurfaceView sets
            // FLAG_KEEP_SCREEN_ON on the window while the view is
            // visible; it releases automatically when the app
            // backgrounds, and every release path below clears it
            // explicitly too. One mechanism, one place: this covers the
            // single-stream player AND both MultiView probe panes,
            // because each engine owns its own surface — the screen
            // stays on while ANY pane is playing and releases when the
            // last one stops. Buffering still counts as playing
            // (ExoPlayer's isPlaying is true while buffering), so a
            // stalled stream does not let the saver in either.
            surfaceView?.keepScreenOn = isPlaying
        }

        override fun onPlayerError(error: PlaybackException) {
            val message = error.message ?: error.javaClass.simpleName
            log("player_error", "${error.errorCodeName}: $message")
            // Stream fallback (v0.2.2): a load-time failure on a stream
            // that never played moves to the next candidate instead of
            // failing the channel. When no fallback starts, the error
            // is surfaced as before.
            if (tryNextCandidate(error)) return
            updateState { it.copy(errorMessage = message) }
            // The retry policy / watchdog own recovery from here; the player
            // sits in STATE_IDLE until the ladder re-prepares it.
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                updateState { it.copy(errorMessage = null) }
                // Playback recovered — reset the ladder so a later stall
                // starts cheap again.
                recoveryStepIndex = 0
                recoveryInFlight = false
                updateState { it.copy(recoveryStep = null) }
            }
        }
    }

    // ------------------------------------------------------------------ API

    fun attachSurface(view: SurfaceView) {
        surfaceView = view
        // Ambient screen saver (v0.4.2): the SurfaceView holds the screen
        // on while video is actually playing (see onIsPlayingChanged).
        // A surface attached mid-playback (e.g. after an onStop/onStart
        // restore) must pick up the current state immediately.
        view.keepScreenOn = player?.isPlaying == true
        player?.setVideoSurfaceView(view)
    }

    fun detachSurface() {
        surfaceView?.keepScreenOn = false
        player?.setVideoSurfaceView(null)
        surfaceView = null
    }

    /**
     * Start playing a URL (a new playback session: counters reset).
     * Some streams require per-stream request headers — the backend serves
     * them as `referrer` / `user_agent` on the stream, and they are sent
     * as the HTTP `Referer` / `User-Agent` headers for every request this
     * stream makes (playlist + segments). Null/blank means no header.
     * A single URL is one candidate — the test stream and deep links
     * behave exactly as before.
     */
    fun play(url: String, referrer: String? = null, userAgent: String? = null, label: String? = null) {
        playCandidates(
            listOf(StreamInfo(url = url, referrer = referrer, user_agent = userAgent)),
            label
        )
    }

    /**
     * Start playing a channel: try its streams in order, falling back to
     * the next one when a stream fails before it ever plays (v0.2.2). A
     * channel with several variants (CBC Television has 14) no longer
     * dies on one dead link — a 404 on the first variant moves straight
     * to the second, and the Diagnostics log records each attempt.
     */
    fun playChannel(streams: List<StreamInfo>, label: String? = null) {
        playCandidates(streams.filter { it.url.isNotEmpty() }, label)
    }

    /**
     * Start playing one URL with an explicit mime type (v0.5.0): VOD
     * MP4 (MimeTypes.VIDEO_MP4), MPEG-TS catch-up (VIDEO_MP2T), or null
     * for the HLS default. The HLS default path is unchanged — this is
     * a separate entry point, not a change to play()/playChannel().
     * [startPositionMs] resumes VOD from a saved continue-watching
     * position (v0.6.0); 0 starts from the beginning.
     */
    fun playUrl(
        url: String,
        mimeType: String? = null,
        label: String? = null,
        startPositionMs: Long = 0L
    ) {
        if (url.isBlank()) return
        playCandidates(listOf(StreamInfo(url = url)), label, mimeType, startPositionMs)
    }

    /**
     * Play a local HLS playlist file (v0.6.0): a finished recording,
     * or the time-shift buffer. The playlist and its segments are
     * local files, so this uses a plain DefaultDataSource (file://)
     * instead of the OkHttp factory the remote streams need — a
     * separate builder, not a change to [buildMediaSource]. The
     * anti-freeze watchdog, buffer profile and keep-screen-on
     * handling all apply unchanged: it is the same player.
     */
    fun playLocalHls(file: java.io.File, label: String? = null, startPositionMs: Long = 0L) {
        if (!file.exists()) return
        isLocalPlayback = true
        streamCandidates = listOf(
            StreamInfo(url = android.net.Uri.fromFile(file).toString())
        )
        candidateIndex = 0
        currentMimeType = MimeTypes.APPLICATION_M3U8
        currentUrl = streamCandidates[0].url
        currentReferrer = null
        currentUserAgent = null
        label?.takeIf { it.isNotEmpty() }?.let { currentLabel = it }
        recreationsThisSession = 0
        recoveryStepIndex = 0
        recoveryInFlight = false
        hasPlayedOnce = false
        rebufferCount = 0
        updateState {
            it.copy(errorMessage = null, rebufferCount = 0, recoveryStep = null)
        }
        retryPolicy.retriesAllowed = true
        ensurePlayer()
        player?.setMediaSource(buildLocalMediaSource(file))
        player?.prepare()
        if (startPositionMs > 0) player?.seekTo(startPositionMs)
        player?.play()
        startWatchdog()
        registerNetworkCallback()
    }

    /** Seek the current playback (VOD resume, time-shift resume). */
    fun seekTo(positionMs: Long) {
        player?.seekTo(positionMs.coerceAtLeast(0L))
    }

    private fun playCandidates(
        candidates: List<StreamInfo>,
        label: String?,
        mimeType: String? = null,
        startPositionMs: Long = 0L
    ) {
        if (candidates.isEmpty()) return
        isLocalPlayback = false
        streamCandidates = candidates
        candidateIndex = 0
        currentMimeType = mimeType
        label?.takeIf { it.isNotEmpty() }?.let { currentLabel = it }
        recreationsThisSession = 0
        recoveryStepIndex = 0
        recoveryInFlight = false
        hasPlayedOnce = false
        rebufferCount = 0
        updateState {
            it.copy(errorMessage = null, rebufferCount = 0, recoveryStep = null)
        }
        retryPolicy.retriesAllowed = true
        ensurePlayer()
        playCandidate(0, startPositionMs)
        startWatchdog()
        registerNetworkCallback()
    }

    /** Load one candidate (URL + its own headers) into the player. */
    private fun playCandidate(index: Int, startPositionMs: Long = 0L) {
        val candidate = streamCandidates.getOrNull(index) ?: return
        candidateIndex = index
        currentUrl = candidate.url
        currentReferrer = candidate.referrer?.takeIf { it.isNotEmpty() }
        currentUserAgent = candidate.user_agent?.takeIf { it.isNotEmpty() }
        recoveryStepIndex = 0
        recoveryInFlight = false
        player?.setMediaSource(buildMediaSource(candidate.url))
        player?.prepare()
        if (startPositionMs > 0) player?.seekTo(startPositionMs)
        player?.play()
    }

    /**
     * Advance to the next stream candidate after a load-time failure, if
     * there is one. Returns true when a fallback started (the error is
     * then not surfaced — the next stream may play). Returns false when
     * the error stands and should be shown.
     */
    private fun tryNextCandidate(error: PlaybackException): Boolean {
        if (hasPlayedOnce) return false
        if (!networkAvailable) return false
        if (candidateIndex + 1 >= streamCandidates.size) return false
        // IO (2000s) and parsing (3000s) failures are load failures; a
        // load timeout (1003) counts too. Decoder, DRM and audio errors
        // do not — they would repeat on the next variant of the same
        // channel, so advancing would only burn through the list.
        val code = error.errorCode
        if (!(code in 2000..3999 || code == PlaybackException.ERROR_CODE_TIMEOUT)) return false
        val next = candidateIndex + 1
        log(
            "fallback",
            "Stream ${candidateIndex + 1} failed (${error.errorCodeName}), " +
                "trying stream ${next + 1} of ${streamCandidates.size}"
        )
        updateState { it.copy(errorMessage = null, recoveryStep = null) }
        playCandidate(next)
        return true
    }

    fun pause() {
        player?.pause()
    }

    fun resume() {
        player?.play()
    }

    /** Playback speed (player menu). 1.0 is normal; live streams may
     * ignore speeds other than 1.0 — that is the player's behaviour,
     * not a setting the app can force. */
    fun setPlaybackSpeed(speed: Float) {
        player?.setPlaybackSpeed(speed.coerceIn(0.25f, 2.0f))
    }

    /** Aspect mode (player menu): Fit shows the whole picture, Fill
     * crops to fill the screen. */
    fun setAspectMode(mode: AspectMode) {
        player?.videoScalingMode = when (mode) {
            AspectMode.FIT -> C.VIDEO_SCALING_MODE_SCALE_TO_FIT
            AspectMode.FILL -> C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
        }
    }

    /** Mute/unmute this engine (MultiView: only the focused stream
     * has audio). */
    fun setVolume(volume: Float) {
        player?.volume = volume.coerceIn(0f, 1f)
    }

    /**
     * Decoder fallback (Settings → Playback): allow a software decoder
     * when hardware decoding fails. This is the only decode preference
     * ExoPlayer can actually honour in this build (no extension
     * decoders are shipped), so it is presented as exactly that.
     * Applied at player build; a live player is rebuilt preserving
     * URL + position, like the buffer profile change.
     */
    var decoderFallback: Boolean = true
        private set

    fun applyDecoderFallback(enabled: Boolean) {
        if (enabled == decoderFallback) return
        decoderFallback = enabled
        val url = currentUrl ?: return
        val position = player?.currentPosition ?: 0L
        val wasPlaying = player?.isPlaying == true
        rebuildPlayer()
        player?.setMediaSource(buildMediaSource(url))
        player?.prepare()
        if (position > 0) player?.seekTo(position)
        if (wasPlaying) player?.play()
        log(
            "decoder",
            "Decoder fallback ${if (enabled) "enabled" else "disabled"} " +
                "(software fallback ${if (enabled) "allowed" else "not allowed"} " +
                "when hardware decoding fails)"
        )
    }

    // ------------------------------------------------------- track selection

    /**
     * The audio/subtitle tracks the current stream actually provides,
     * from the track selector's mapped info. Empty lists mean the
     * stream carries no such tracks — the player menu then says so
     * instead of offering choices that do nothing.
     */
    fun currentTracks(): TrackLists {
        val selector = trackSelector ?: return TrackLists()
        val mapped = selector.currentMappedTrackInfo ?: return TrackLists()
        val audio = mutableListOf<TrackOption>()
        val subtitles = mutableListOf<TrackOption>()
        var selectedAudio: TrackOption? = null
        var selectedSubtitle: TrackOption? = null
        for (renderer in 0 until mapped.rendererCount) {
            val type = mapped.getRendererType(renderer)
            if (type != C.TRACK_TYPE_AUDIO && type != C.TRACK_TYPE_TEXT) continue
            val groups = mapped.getTrackGroups(renderer)
            val isDisabled = selector.parameters.getRendererDisabled(renderer)
            for (groupIndex in 0 until groups.length) {
                val group = groups.get(groupIndex)
                for (trackIndex in 0 until group.length) {
                    val format = group.getFormat(trackIndex)
                    val label = listOfNotNull(
                        format.label,
                        format.language?.takeIf { it.isNotBlank() },
                        format.sampleMimeType
                    ).joinToString(" · ").ifEmpty { "Track ${trackIndex + 1}" }
                    val option = TrackOption(renderer, groupIndex, trackIndex, label)
                    when (type) {
                        C.TRACK_TYPE_AUDIO -> {
                            audio += option
                            if (!isDisabled &&
                                selector.parameters.getSelectionOverride(renderer, groups)
                                    ?.containsTrack(trackIndex) == true
                            ) selectedAudio = option
                        }
                        C.TRACK_TYPE_TEXT -> {
                            subtitles += option
                            if (!isDisabled &&
                                selector.parameters.getSelectionOverride(renderer, groups)
                                    ?.containsTrack(trackIndex) == true
                            ) selectedSubtitle = option
                        }
                    }
                }
            }
            // No explicit override: ExoPlayer picked the default track.
            if (type == C.TRACK_TYPE_AUDIO && selectedAudio == null && audio.isNotEmpty()) {
                selectedAudio = audio.first()
            }
        }
        return TrackLists(audio, selectedAudio, subtitles, selectedSubtitle)
    }

    /** Select an audio track (null = leave the player's default). */
    fun selectAudioTrack(option: TrackOption?) {
        val selector = trackSelector ?: return
        val mapped = selector.currentMappedTrackInfo ?: return
        val params = selector.parameters.buildUpon()
        if (option == null) {
            for (renderer in 0 until mapped.rendererCount) {
                if (mapped.getRendererType(renderer) == C.TRACK_TYPE_AUDIO) {
                    params.clearSelectionOverrides(renderer)
                    params.setRendererDisabled(renderer, false)
                }
            }
            selector.parameters = params.build()
            return
        }
        val groups = mapped.getTrackGroups(option.rendererIndex)
        params.setRendererDisabled(option.rendererIndex, false)
        params.setSelectionOverride(
            option.rendererIndex,
            groups,
            DefaultTrackSelector.SelectionOverride(option.groupIndex, option.trackIndex)
        )
        selector.parameters = params.build()
    }

    /** Select a subtitle track (null = subtitles off). */
    fun selectSubtitleTrack(option: TrackOption?) {
        val selector = trackSelector ?: return
        val mapped = selector.currentMappedTrackInfo ?: return
        val params = selector.parameters.buildUpon()
        if (option == null) {
            // Find the text renderer and disable it.
            for (renderer in 0 until mapped.rendererCount) {
                if (mapped.getRendererType(renderer) == C.TRACK_TYPE_TEXT) {
                    params.setRendererDisabled(renderer, true)
                }
            }
            selector.parameters = params.build()
            return
        }
        val groups = mapped.getTrackGroups(option.rendererIndex)
        params.setRendererDisabled(option.rendererIndex, false)
        params.setSelectionOverride(
            option.rendererIndex,
            groups,
            DefaultTrackSelector.SelectionOverride(option.groupIndex, option.trackIndex)
        )
        selector.parameters = params.build()
    }

    fun stop() {
        retryPolicy.retriesAllowed = false
        stopWatchdog()
        player?.stop()
        // onIsPlayingChanged fires false on stop, but clear explicitly:
        // stop() is a documented release point and must never leave the
        // screen held on after playback ends.
        surfaceView?.keepScreenOn = false
        streamCandidates = emptyList()
        candidateIndex = 0
        currentMimeType = null
        currentLabel = null
        isLocalPlayback = false
        updateState { it.copy(isPlaying = false) }
    }

    /**
     * Apply a new buffer profile. LoadControl is fixed at player build, so
     * a live player is rebuilt (preserving URL + position) when a stream is
     * loaded; otherwise the profile is just stored for the next build.
     */
    fun applyBufferProfile(profile: BufferProfile) {
        val resolved = BufferProfile.resolveRequested(profile, context)
        if (resolved != currentProfile.resolved(requested = profile)) {
            // resolveRequested fell back — record it.
            if (resolved != profile) {
                log("buffer_profile", "Stability profile not sustainable on this device; fell back to Balanced")
            }
        }
        currentProfile = profile
        resolvedProfile = resolved
        val url = currentUrl ?: return
        val position = player?.currentPosition ?: 0L
        val wasPlaying = player?.isPlaying == true
        rebuildPlayer()
        player?.setMediaSource(buildMediaSource(url))
        player?.prepare()
        if (position > 0) player?.seekTo(position)
        if (wasPlaying) player?.play()
        log("buffer_profile", "Buffer profile applied: ${resolved.label}")
    }

    /** Release the player surface/decoder (called from Activity.onStop). */
    fun releasePlayer() {
        stopWatchdog()
        retryPolicy.retriesAllowed = false
        // The listener is removed below, so no onIsPlayingChanged will
        // fire on release — clear the screen hold explicitly. The app
        // is backgrounding here; the saver is free to run again.
        surfaceView?.keepScreenOn = false
        player?.removeListener(playerListener)
        player?.removeAnalyticsListener(analyticsListener)
        player?.release()
        player = null
        trackSelector = null
        bandwidthMeter = null
        mediaSourceFactory = null
    }

    /** Restore after onStop release (called from Activity.onStart). */
    fun restoreAfterStop(
        url: String?,
        positionMs: Long,
        wasPlaying: Boolean,
        referrer: String? = null,
        userAgent: String? = null
    ) {
        if (url == null) return
        currentUrl = url
        currentReferrer = referrer?.takeIf { it.isNotEmpty() }
        currentUserAgent = userAgent?.takeIf { it.isNotEmpty() }
        retryPolicy.retriesAllowed = true
        ensurePlayer()
        player?.setMediaSource(buildMediaSource(url))
        player?.prepare()
        if (positionMs > 0) player?.seekTo(positionMs)
        if (wasPlaying) player?.play()
        startWatchdog()
        registerNetworkCallback()
    }

    /** Full teardown (called from Activity.onDestroy). */
    fun release() {
        stopWatchdog()
        unregisterNetworkCallback()
        releasePlayer()
        scope.coroutineContext[Job]?.cancel()
    }

    // ------------------------------------------------------- player building

    private fun ensurePlayer() {
        if (player == null) buildPlayer()
    }

    private fun rebuildPlayer() {
        val view = surfaceView
        player?.removeListener(playerListener)
        player?.removeAnalyticsListener(analyticsListener)
        player?.release()
        player = null
        buildPlayer()
        if (view != null) player?.setVideoSurfaceView(view)
    }

    private fun buildPlayer() {
        resolvedProfile = BufferProfile.resolveRequested(currentProfile, context)
        val meter = DefaultBandwidthMeter.Builder(context).build()
        bandwidthMeter = meter
        val selector = DefaultTrackSelector(context)
        trackSelector = selector
        val dataSourceFactory = OkHttpDataSource.Factory(OkHttpClient())
        val factory = DefaultMediaSourceFactory(context)
            .setDataSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(retryPolicy)
        mediaSourceFactory = factory
        val exo = ExoPlayer.Builder(context)
            .setTrackSelector(selector)
            .setBandwidthMeter(meter)
            .setRenderersFactory(
                DefaultRenderersFactory(context)
                    .setEnableDecoderFallback(decoderFallback)
            )
            .setLoadControl(resolvedProfile.buildLoadControl())
            .setMediaSourceFactory(factory)
            .build()
        exo.addListener(playerListener)
        exo.addAnalyticsListener(analyticsListener)
        surfaceView?.let { exo.setVideoSurfaceView(it) }
        player = exo
    }

    /**
     * Build the MediaSource for the current stream, with the stream's
     * per-stream request headers. Media3 has no per-item header API on
     * MediaItem itself, so the headers ride as default request properties
     * on a fresh OkHttp data source factory for this source. The factory
     * is rebuilt per stream (cheap — it holds no connections), so a
     * header never leaks into a different stream. The retry policy is
     * attached to every factory so recovery behaviour is unchanged.
     */
    private fun buildMediaSource(url: String): MediaSource {
        val headers = mutableMapOf<String, String>()
        currentReferrer?.takeIf { it.isNotEmpty() }?.let { headers["Referer"] = it }
        currentUserAgent?.takeIf { it.isNotEmpty() }?.let { headers["User-Agent"] = it }
        val dataSourceFactory = OkHttpDataSource.Factory(OkHttpClient())
            .setDefaultRequestProperties(headers)
        val factory = DefaultMediaSourceFactory(context)
            .setDataSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(retryPolicy)
        mediaSourceFactory = factory
        // Every stream in the catalogue is HLS, but the player only treats a
        // link as HLS when it ends in ".m3u8". Samsung's relay links
        // (jmp2.uk/stvp-<id>) and Plex's links (epg.provider.plex.tv/...) have
        // no extension, so the player fell back to treating the playlist text
        // as plain media and failed with UnrecognizedInputFormatException.
        // Stating the type explicitly fixes all of them. A session mime
        // type (VOD MP4, MPEG-TS catch-up) overrides the HLS default.
        val mimeType = currentMimeType ?: MimeTypes.APPLICATION_M3U8
        val mediaItem = MediaItem.Builder()
            .setUri(url)
            .setMimeType(mimeType)
            .build()
        return factory.createMediaSource(mediaItem)
    }

    private fun BufferProfile.resolved(requested: BufferProfile): BufferProfile =
        BufferProfile.resolveRequested(requested, context)

    /**
     * MediaSource for a local HLS playlist file (v0.6.0, recordings /
     * time-shift). DefaultDataSource handles file:// (and would handle
     * http:// too, but it is only ever used for local files here).
     * The retry policy is attached like every other factory, so
     * recovery behaviour is unchanged.
     */
    private fun buildLocalMediaSource(file: java.io.File): MediaSource {
        val dataSourceFactory = androidx.media3.datasource.DefaultDataSource.Factory(context)
        val factory = DefaultMediaSourceFactory(context)
            .setDataSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(retryPolicy)
        mediaSourceFactory = factory
        val mediaItem = MediaItem.Builder()
            .setUri(android.net.Uri.fromFile(file))
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .build()
        return factory.createMediaSource(mediaItem)
    }

    // ------------------------------------------------------------- watchdog

    private fun startWatchdog() {
        stopWatchdog()
        lastPositionMs = -1L
        frozenMs = 0L
        watchdogJob = scope.launch {
            while (isActive) {
                delay(WATCHDOG_INTERVAL_MS)
                checkWatchdog()
            }
        }
    }

    private fun stopWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = null
    }

    private fun checkWatchdog() {
        val exo = player ?: return
        updateState {
            it.copy(
                positionMs = exo.currentPosition,
                durationMs = if (exo.duration < 0) 0 else exo.duration
            )
        }
        if (!exo.isPlaying) {
            frozenMs = 0L
            return
        }
        val pos = exo.currentPosition
        if (lastPositionMs >= 0 && pos == lastPositionMs) {
            frozenMs += WATCHDOG_INTERVAL_MS
            if (frozenMs >= FREEZE_THRESHOLD_MS) {
                log("freeze", "Position stalled for ${frozenMs}ms while playing")
                frozenMs = 0L
                walkRecoveryLadder("freeze")
            }
        } else {
            frozenMs = 0L
        }
        lastPositionMs = pos

        if (exo.playbackState == Player.STATE_BUFFERING && bufferingSinceMs != 0L) {
            val bufferingFor = System.currentTimeMillis() - bufferingSinceMs
            if (bufferingFor >= BUFFERING_THRESHOLD_MS) {
                log("buffering", "Buffering for ${bufferingFor}ms (threshold ${BUFFERING_THRESHOLD_MS}ms)")
                bufferingSinceMs = System.currentTimeMillis()
                walkRecoveryLadder("buffering")
            }
        }
    }

    // -------------------------------------------------------- recovery ladder

    /**
     * Controlled recovery ladder, cheapest first. Never loops without a cap:
     * each walk advances one step; the player-recreation step is capped at
     * [MAX_PLAYER_RECREATIONS_PER_SESSION] per session, after which the
     * ladder stops and the error is surfaced to the user.
     */
    private fun walkRecoveryLadder(reason: String) {
        if (recoveryInFlight) return
        val exo = player ?: return
        val url = currentUrl ?: return
        recoveryInFlight = true
        when (recoveryStepIndex) {
            0 -> {
                log("recovery", "Step 1/4 ($reason): seek to live edge")
                updateState { it.copy(recoveryStep = "Seeking to live edge…") }
                exo.seekToDefaultPosition()
                recoveryStepIndex = 1
                recoveryInFlight = false
            }
            1 -> {
                log("recovery", "Step 2/4 ($reason): re-prepare same MediaSource")
                updateState { it.copy(recoveryStep = "Re-preparing stream…") }
                exo.prepare()
                recoveryStepIndex = 2
                recoveryInFlight = false
            }
            2 -> {
                log("recovery", "Step 3/4 ($reason): build a new MediaSource")
                updateState { it.copy(recoveryStep = "Rebuilding stream source…") }
                val position = exo.currentPosition
                exo.setMediaSource(buildMediaSource(url))
                exo.prepare()
                if (position > 0) exo.seekTo(position)
                exo.play()
                recoveryStepIndex = 3
                recoveryInFlight = false
            }
            else -> {
                if (recreationsThisSession >= MAX_PLAYER_RECREATIONS_PER_SESSION) {
                    log(
                        "recovery",
                        "Step 4/4 ($reason): player recreation cap reached " +
                            "($MAX_PLAYER_RECREATIONS_PER_SESSION/session) — stopping, error surfaced"
                    )
                    updateState {
                        it.copy(
                            recoveryStep = null,
                            errorMessage = "Stream keeps failing — please try again later"
                        )
                    }
                    recoveryInFlight = false
                    return
                }
                recreationsThisSession++
                log(
                    "recovery",
                    "Step 4/4 ($reason): recreating player " +
                        "($recreationsThisSession/$MAX_PLAYER_RECREATIONS_PER_SESSION this session)"
                )
                updateState { it.copy(recoveryStep = "Restarting player…") }
                val position = exo.currentPosition
                rebuildPlayer()
                player?.setMediaSource(buildMediaSource(url))
                player?.prepare()
                if (position > 0) player?.seekTo(position)
                player?.play()
                recoveryStepIndex = 0
                recoveryInFlight = false
            }
        }
    }

    // ------------------------------------------------------ network handling

    private fun registerNetworkCallback() {
        if (networkCallback != null) return
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                networkAvailable = true
                retryPolicy.networkAvailable = true
                updateState { it.copy(isOffline = false) }
                log("network", "Connectivity returned — resuming")
                // ExoPlayer must only be touched on the thread it was
                // created on (main). This callback runs on the system's
                // ConnectivityThread, so ALL player access — including the
                // playbackState read — goes through the main-thread scope.
                // Calling exo.prepare()/exo.play() here directly threw
                // IllegalStateException on ConnectivityThread and killed
                // the process (v0.1.1 crash).
                scope.launch {
                    val exo = player
                    if (exo != null && currentUrl != null &&
                        (exo.playbackState == Player.STATE_IDLE || exo.playbackState == Player.STATE_ENDED)
                    ) {
                        exo.prepare()
                        exo.play()
                    }
                }
            }

            override fun onLost(network: Network) {
                networkAvailable = false
                retryPolicy.networkAvailable = false
                updateState { it.copy(isOffline = true) }
                log("network", "Connectivity lost — retries paused, offline state shown")
                scope.launch { player?.pause() }
            }
        }
        networkCallback = callback
        cm.registerNetworkCallback(request, callback)
    }

    private fun unregisterNetworkCallback() {
        val callback = networkCallback ?: return
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        runCatching { cm.unregisterNetworkCallback(callback) }
        networkCallback = null
    }

    // -------------------------------------------------------------- helpers

    private fun log(type: String, message: String) {
        // Tag every entry with the channel being played, so a photo of the
        // log names the channel each error belongs to.
        val tagged = currentLabel?.let { "[$it] $message" } ?: message
        runCatching { cache.addDiagnostic(type, tagged) }
    }

    private fun updateState(transform: (PlaybackUiState) -> PlaybackUiState) {
        _uiState.value = transform(_uiState.value)
    }
}
