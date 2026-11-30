package ca.goattees.northstream

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import ca.goattees.northstream.data.ApiClient
import ca.goattees.northstream.data.ApiResult
import ca.goattees.northstream.data.Channel
import ca.goattees.northstream.data.ChannelCache
import ca.goattees.northstream.data.ChannelPrefs
import ca.goattees.northstream.data.DiagnosticEntry
import ca.goattees.northstream.data.GuideChannel
import ca.goattees.northstream.data.SettingsStore
import ca.goattees.northstream.data.SourceInfo
import ca.goattees.northstream.playback.BufferProfile
import ca.goattees.northstream.playback.PlaybackEngine
import ca.goattees.northstream.ui.CategoryGroup
import ca.goattees.northstream.ui.DiagnosticsScreen
import ca.goattees.northstream.ui.GuideScreen
import ca.goattees.northstream.ui.HomeScreen
import ca.goattees.northstream.ui.ManageChannelsScreen
import ca.goattees.northstream.ui.PlayerScreen
import ca.goattees.northstream.ui.SettingsScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * MainActivity (plan §8.4) — singleTask, LEANBACK_LAUNCHER + LAUNCHER only,
 * no CATEGORY_HOME (NorthStream is an app, not a launcher).
 *
 * Lifecycle (§8.4): playback state (current stream, position, UI focus) is
 * saved in onPause and restored in onResume; the player surface/decoder is
 * released in onStop and restored in onStart; onNewIntent is handled.
 * No stock-launcher assumptions anywhere.
 */
class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_STREAM_URL = "ca.goattees.northstream.STREAM_URL"
        private const val PREFS_PLAYBACK = "northstream_playback"
        private const val KEY_URL = "stream_url"
        private const val KEY_REFERRER = "referrer"
        private const val KEY_USER_AGENT = "user_agent"
        private const val KEY_POSITION = "position_ms"
        private const val KEY_PLAYING = "was_playing"
        private const val KEY_SCREEN = "screen"
        private const val SCREEN_PLAYER = "player"
        private const val SCREEN_HOME = "home"
    }

    private enum class Screen { GUIDE, HOME, PLAYER, SETTINGS, DIAGNOSTICS, MANAGE }

    private lateinit var settingsStore: SettingsStore
    private lateinit var cache: ChannelCache
    private lateinit var apiClient: ApiClient
    private lateinit var engine: PlaybackEngine
    private lateinit var playbackPrefs: SharedPreferences

    private var screen by mutableStateOf(Screen.GUIDE)
    private var channels by mutableStateOf<List<Channel>>(emptyList())
    private var guide by mutableStateOf<List<GuideChannel>>(emptyList())
    private var guideStatus by mutableStateOf<String?>(null)
    private var sources by mutableStateOf<List<SourceInfo>>(emptyList())
    private var sourcesStatus by mutableStateOf("Sources not fetched yet")
    private var prefs by mutableStateOf<Map<Int, ChannelPrefs>>(emptyMap())
    private var backendStatus by mutableStateOf("Connecting to backend…")
    private var isCachedData by mutableStateOf(false)
    private var cacheAgeText by mutableStateOf<String?>(null)
    private var backendVersionText by mutableStateOf("unknown")
    private var playerTitle by mutableStateOf("Test Stream")
    private var diagnostics by mutableStateOf<List<DiagnosticEntry>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settingsStore = SettingsStore(applicationContext)
        cache = ChannelCache(applicationContext)
        apiClient = ApiClient()
        engine = PlaybackEngine(applicationContext, cache, BufferProfile.DEFAULT)
        playbackPrefs = getSharedPreferences(PREFS_PLAYBACK, MODE_PRIVATE)

        // Keep the engine on the persisted buffer profile.
        lifecycleScope.launch {
            settingsStore.bufferProfile.collect { profile ->
                engine.applyBufferProfile(profile)
            }
        }

        refreshChannels()

        setContent {
            androidx.tv.material3.MaterialTheme {
                val bufferProfile by settingsStore.bufferProfile
                    .collectAsState(initial = BufferProfile.DEFAULT)
                val startOnBoot by settingsStore.startOnBoot
                    .collectAsState(initial = false)
                val apiLastResult by settingsStore.apiLastResult
                    .collectAsState(initial = "Never fetched")
                val apiLastFetchMs by settingsStore.apiLastFetchMs
                    .collectAsState(initial = 0L)
                val disabledSources by settingsStore.disabledSourceIds
                    .collectAsState(initial = emptySet())

                val visibleChannels = visibleChannels(channels, disabledSources)
                val favoriteChannels = visibleChannels.filter { isFavorite(it) }
                val groups = categoryGroups(visibleChannels)
                val manageList = orderedChannels(channels)

                when (screen) {
                    Screen.GUIDE -> GuideScreen(
                        channels = visibleChannels,
                        guide = guide,
                        displayName = { displayName(it) },
                        isFavorite = { isFavorite(it) },
                        guideStatus = guideStatus,
                        onPlayChannel = { channel ->
                            val streams = channel.streams.filter { it.url.isNotEmpty() }
                            if (streams.isNotEmpty()) {
                                playerTitle = displayName(channel)
                                engine.playChannel(streams, label = displayName(channel))
                                screen = Screen.PLAYER
                            }
                        },
                        onOpenChannelList = { screen = Screen.HOME },
                        onOpenSettings = { screen = Screen.SETTINGS },
                        onOpenDiagnostics = {
                            diagnostics = cache.getDiagnostics()
                            screen = Screen.DIAGNOSTICS
                        },
                        onManageChannels = { screen = Screen.MANAGE }
                    )
                    Screen.HOME -> HomeScreen(
                        channels = visibleChannels,
                        favorites = favoriteChannels,
                        groups = groups,
                        displayName = { displayName(it) },
                        backendStatus = backendStatus,
                        isCachedData = isCachedData,
                        cacheAgeText = cacheAgeText,
                        onPlayTestStream = {
                            playerTitle = "Test Stream"
                            engine.play(PlaybackEngine.TEST_STREAM_URL, label = "Test Stream")
                            screen = Screen.PLAYER
                        },
                        onPlayChannel = { channel ->
                            val streams = channel.streams.filter { it.url.isNotEmpty() }
                            if (streams.isNotEmpty()) {
                                playerTitle = displayName(channel)
                                engine.playChannel(streams, label = displayName(channel))
                                screen = Screen.PLAYER
                            }
                        },
                        onOpenSettings = { screen = Screen.SETTINGS },
                        onOpenDiagnostics = {
                            diagnostics = cache.getDiagnostics()
                            screen = Screen.DIAGNOSTICS
                        },
                        onManageChannels = { screen = Screen.MANAGE },
                        onOpenGuide = { screen = Screen.GUIDE }
                    )
                    Screen.PLAYER -> PlayerScreen(
                        engine = engine,
                        title = playerTitle,
                        onBack = {
                            engine.stop()
                            clearPlaybackState()
                            screen = Screen.GUIDE
                        }
                    )
                    Screen.SETTINGS -> SettingsScreen(
                        bufferProfile = bufferProfile,
                        startOnBoot = startOnBoot,
                        apiLastResult = apiLastResult,
                        apiLastFetchText = if (apiLastFetchMs > 0) {
                            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                                .format(Date(apiLastFetchMs))
                        } else {
                            "never"
                        },
                        appVersionText = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        backendVersionText = backendVersionText,
                        sources = sources,
                        sourcesStatus = sourcesStatus,
                        disabledSourceIds = disabledSources,
                        onToggleSource = { source, enabled ->
                            lifecycleScope.launch {
                                settingsStore.setSourceEnabled(source.id, enabled)
                            }
                        },
                        onSelectBufferProfile = { profile ->
                            lifecycleScope.launch {
                                settingsStore.setBufferProfile(profile)
                            }
                        },
                        onToggleStartOnBoot = { enabled ->
                            lifecycleScope.launch {
                                settingsStore.setStartOnBoot(enabled)
                            }
                        },
                        onOpenDiagnostics = {
                            diagnostics = cache.getDiagnostics()
                            screen = Screen.DIAGNOSTICS
                        },
                        onBack = { screen = Screen.GUIDE }
                    )
                    Screen.MANAGE -> ManageChannelsScreen(
                        channels = manageList,
                        prefs = prefs,
                        displayName = { displayName(it) },
                        onToggleFavorite = { toggleFavorite(it) },
                        onToggleHidden = { toggleHidden(it) },
                        onRename = { channel, name -> renameChannel(channel, name) },
                        onMoveUp = { moveChannel(it, -1) },
                        onMoveDown = { moveChannel(it, 1) },
                        onBack = { screen = Screen.GUIDE }
                    )
                    Screen.DIAGNOSTICS -> DiagnosticsScreen(
                        entries = diagnostics,
                        onClear = {
                            cache.clearDiagnostics()
                            diagnostics = emptyList()
                        },
                        onBack = { screen = Screen.GUIDE }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // A relaunch (e.g. from a launcher) reuses this task; an explicit
        // stream URL extra starts that stream.
        intent.getStringExtra(EXTRA_STREAM_URL)?.let { url ->
            if (url.isNotEmpty()) {
                playerTitle = "Stream"
                engine.play(url)
                screen = Screen.PLAYER
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Restore the player after the onStop release (only if playback was
        // in progress when the app left the foreground). The stream's
        // headers are restored with the URL — without them a header-gated
        // stream would fail after a background/restore cycle.
        val url = playbackPrefs.getString(KEY_URL, null)
        if (url != null) {
            val position = playbackPrefs.getLong(KEY_POSITION, 0L)
            val wasPlaying = playbackPrefs.getBoolean(KEY_PLAYING, false)
            engine.restoreAfterStop(
                url,
                position,
                wasPlaying,
                playbackPrefs.getString(KEY_REFERRER, null),
                playbackPrefs.getString(KEY_USER_AGENT, null)
            )
        }
    }

    override fun onResume() {
        super.onResume()
        // Restore the UI screen saved in onPause.
        if (playbackPrefs.getString(KEY_SCREEN, SCREEN_HOME) == SCREEN_PLAYER &&
            playbackPrefs.getString(KEY_URL, null) != null
        ) {
            screen = Screen.PLAYER
        }
    }

    override fun onPause() {
        savePlaybackState()
        super.onPause()
    }

    override fun onStop() {
        savePlaybackState()
        // Release the player surface/decoder while in the background (§8.4):
        // no decoder is held while NorthStream is not visible.
        engine.releasePlayer()
        super.onStop()
    }

    override fun onDestroy() {
        engine.release()
        super.onDestroy()
    }

    // ------------------------------------------------------------ data fetch

    private fun refreshChannels() {
        lifecycleScope.launch {
            backendStatus = "Connecting to backend…"
            when (val result = apiClient.fetchChannels()) {
                is ApiResult.Ok -> {
                    cache.replaceChannels(result.value)
                    channels = result.value
                    reloadPrefs()
                    isCachedData = false
                    cacheAgeText = null
                    backendStatus = "Backend connected — ${result.value.size} channel(s)"
                    settingsStore.recordApiFetch("OK (${result.value.size} channels)")
                }
                is ApiResult.HttpError -> {
                    useCache("HTTP ${result.code}")
                    settingsStore.recordApiFetch("HTTP ${result.code}")
                }
                is ApiResult.Failure -> {
                    useCache(result.message)
                    settingsStore.recordApiFetch("Unavailable: ${result.message}")
                }
            }
            when (val result = apiClient.fetchSources()) {
                is ApiResult.Ok -> {
                    sources = result.value
                    sourcesStatus = if (result.value.isEmpty()) {
                        "No sources approved yet"
                    } else {
                        "${result.value.size} source(s)"
                    }
                }
                is ApiResult.HttpError -> {
                    sourcesStatus = "Sources unavailable (HTTP ${result.code})"
                }
                is ApiResult.Failure -> {
                    sourcesStatus = "Sources unavailable (${result.message})"
                }
            }
            when (val version = apiClient.fetchVersion()) {
                is ApiResult.Ok -> backendVersionText =
                    version.value.version_name ?: "unknown"
                else -> backendVersionText = "unavailable"
            }
            refreshGuide()
        }
    }

    /**
     * TV guide (Phase 5): fetch now-60min to now+360min right after the
     * channels load. On success the EPG cache is replaced; on failure the
     * cached guide is shown and labelled with its age. The guide endpoint
     * may not exist on the backend yet (404) — that is reported honestly
     * as "Guide unavailable", never faked.
     *
     * Fetched in batches of 250 channels: the full 7-hour window holds
     * ~11,500 programmes across the catalogue (measured 2026-11-30
     * against the live guides), over the API's 10,000-programme cap —
     * one unfiltered call would return truncated=true and drop the
     * late-alphabet channels. Batches stay well under the cap; the
     * cache is replaced once, only after every batch succeeds, so a
     * failed batch never leaves a half-filled guide behind.
     */
    private fun refreshGuide() {
        lifecycleScope.launch {
            val nowSec = System.currentTimeMillis() / 1_000
            val fromSec = nowSec - 3_600
            val toSec = nowSec + 6 * 3_600
            val merged = mutableListOf<GuideChannel>()
            for (batch in channels.map { it.id }.chunked(250)) {
                when (val result = apiClient.fetchGuide(fromSec, toSec, batch)) {
                    is ApiResult.Ok -> merged += result.value.channels
                    is ApiResult.HttpError -> {
                        useCachedGuide("HTTP ${result.code}")
                        return@launch
                    }
                    is ApiResult.Failure -> {
                        useCachedGuide(result.message)
                        return@launch
                    }
                }
            }
            cache.replaceGuide(merged)
            guide = merged
            guideStatus = null
        }
    }

    /** Backend guide unreachable: fall back to the on-device EPG cache. */
    private fun useCachedGuide(reason: String) {
        val nowMs = System.currentTimeMillis()
        val cached = cache.getGuide(null, nowMs - 3_600_000, nowMs + 6 * 3_600_000)
        guide = cached
        val guideTime = cache.getGuideTimeMs()
        guideStatus = if (cached.isNotEmpty() && guideTime > 0) {
            "Showing cached guide from ${formatAge(guideTime)}"
        } else {
            "Guide unavailable ($reason)"
        }
    }

    /** Backend unreachable: fall back to the on-device cache, labelled as such. */
    private fun useCache(reason: String) {
        val cached = cache.getCachedChannels()
        channels = cached
        reloadPrefs()
        val cacheTime = cache.getCacheTimeMs()
        isCachedData = cached.isNotEmpty()
        cacheAgeText = if (cacheTime > 0) formatAge(cacheTime) else null
        backendStatus = "Backend unavailable ($reason)"
    }

    private fun formatAge(cachedAtMs: Long): String {
        val minutes = (System.currentTimeMillis() - cachedAtMs) / 60_000
        return when {
            minutes < 1 -> "just now"
            minutes < 60 -> "$minutes min ago"
            minutes < 60 * 24 -> "${minutes / 60} h ago"
            else -> "${minutes / (60 * 24)} d ago"
        }
    }

    // ------------------------------------------------------- channel management

    /** Local display name (Phase 3 rename), falling back to the API name. */
    private fun displayName(channel: Channel): String =
        prefs[channel.id]?.displayName?.takeIf { it.isNotBlank() }
            ?: channel.name.ifEmpty { "Channel ${channel.id}" }

    private fun isFavorite(channel: Channel): Boolean =
        prefs[channel.id]?.favorite == true

    private fun isHidden(channel: Channel): Boolean =
        prefs[channel.id]?.hidden == true

    /** A channel shows on Home only if it has a stream from an enabled
     * source — or from no source at all (unattributed streams are not
     * hidden by a source toggle). */
    private fun isSourceAllowed(channel: Channel, disabled: Set<Int>): Boolean {
        if (disabled.isEmpty()) return true
        val streamSources = channel.streams.mapNotNull { it.source_id }
        if (streamSources.isEmpty()) return true
        return streamSources.any { it !in disabled }
    }

    /** Visible Home list: not hidden, source allowed, in the user's order. */
    private fun visibleChannels(
        all: List<Channel>,
        disabled: Set<Int>
    ): List<Channel> = all.withIndex()
        .filter { (_, channel) -> !isHidden(channel) && isSourceAllowed(channel, disabled) }
        .sortedBy { (index, channel) ->
            prefs[channel.id]?.sortOrder ?: (10_000 + index)
        }
        .map { it.value }

    /** Full catalogue in the user's order (Manage screen: hidden included). */
    private fun orderedChannels(all: List<Channel>): List<Channel> = all.withIndex()
        .sortedBy { (index, channel) ->
            prefs[channel.id]?.sortOrder ?: (10_000 + index)
        }
        .map { it.value }

    /** Category rows for Home, alphabetical, from each channel's first category. */
    private fun categoryGroups(visible: List<Channel>): List<CategoryGroup> =
        visible.groupBy { channel ->
            channel.categories?.firstOrNull()?.takeIf { it.isNotBlank() }
                ?.replaceFirstChar { it.uppercaseChar() } ?: "Other"
        }.map { (label, list) -> CategoryGroup(label, list) }
            .sortedBy { it.label }

    private fun reloadPrefs() {
        lifecycleScope.launch(Dispatchers.IO) {
            val loaded = cache.getChannelPrefs()
            withContext(Dispatchers.Main) { prefs = loaded }
        }
    }

    /** Pref writes go to the DB first, then the in-memory map — the UI
     * never shows a state the DB does not have. */
    private fun toggleFavorite(channel: Channel) {
        val next = !isFavorite(channel)
        lifecycleScope.launch(Dispatchers.IO) {
            cache.setFavorite(channel.id, next)
            withContext(Dispatchers.Main) {
                prefs = prefs + (channel.id to
                    (prefs[channel.id] ?: ChannelPrefs(channel.id))
                        .copy(favorite = next))
            }
        }
    }

    private fun toggleHidden(channel: Channel) {
        val next = !isHidden(channel)
        lifecycleScope.launch(Dispatchers.IO) {
            cache.setHidden(channel.id, next)
            withContext(Dispatchers.Main) {
                prefs = prefs + (channel.id to
                    (prefs[channel.id] ?: ChannelPrefs(channel.id))
                        .copy(hidden = next))
            }
        }
    }

    private fun renameChannel(channel: Channel, name: String?) {
        lifecycleScope.launch(Dispatchers.IO) {
            cache.setDisplayName(channel.id, name)
            withContext(Dispatchers.Main) {
                prefs = prefs + (channel.id to
                    (prefs[channel.id] ?: ChannelPrefs(channel.id))
                        .copy(displayName = name))
            }
        }
    }

    /** Move a channel one step in the Manage list (delta -1 = up, +1 = down). */
    private fun moveChannel(channel: Channel, delta: Int) {
        val ordered = orderedChannels(channels)
        val index = ordered.indexOfFirst { it.id == channel.id }
        val otherIndex = index + delta
        if (index < 0 || otherIndex < 0 || otherIndex > ordered.lastIndex) return
        val other = ordered[otherIndex]
        lifecycleScope.launch(Dispatchers.IO) {
            cache.swapSortOrder(channel.id, other.id)
            val loaded = cache.getChannelPrefs()
            withContext(Dispatchers.Main) { prefs = loaded }
        }
    }

    // -------------------------------------------------------- playback state

    private fun savePlaybackState() {
        val url = engine.currentStreamUrl
        if (url == null) {
            clearPlaybackState()
            return
        }
        playbackPrefs.edit()
            .putString(KEY_URL, url)
            .putString(KEY_REFERRER, engine.currentStreamReferrer)
            .putString(KEY_USER_AGENT, engine.currentStreamUserAgent)
            .putLong(KEY_POSITION, engine.currentPositionMs)
            .putBoolean(KEY_PLAYING, engine.isPlayingNow)
            .putString(
                KEY_SCREEN,
                if (screen == Screen.PLAYER) SCREEN_PLAYER else SCREEN_HOME
            )
            .apply()
    }

    private fun clearPlaybackState() {
        playbackPrefs.edit().clear().apply()
    }
}
