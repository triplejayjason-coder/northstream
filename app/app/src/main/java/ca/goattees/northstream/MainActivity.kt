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
import ca.goattees.northstream.data.DiagnosticEntry
import ca.goattees.northstream.data.SettingsStore
import ca.goattees.northstream.playback.BufferProfile
import ca.goattees.northstream.playback.PlaybackEngine
import ca.goattees.northstream.ui.DiagnosticsScreen
import ca.goattees.northstream.ui.HomeScreen
import ca.goattees.northstream.ui.PlayerScreen
import ca.goattees.northstream.ui.SettingsScreen
import kotlinx.coroutines.launch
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
        private const val KEY_POSITION = "position_ms"
        private const val KEY_PLAYING = "was_playing"
        private const val KEY_SCREEN = "screen"
        private const val SCREEN_PLAYER = "player"
        private const val SCREEN_HOME = "home"
    }

    private enum class Screen { HOME, PLAYER, SETTINGS, DIAGNOSTICS }

    private lateinit var settingsStore: SettingsStore
    private lateinit var cache: ChannelCache
    private lateinit var apiClient: ApiClient
    private lateinit var engine: PlaybackEngine
    private lateinit var playbackPrefs: SharedPreferences

    private var screen by mutableStateOf(Screen.HOME)
    private var channels by mutableStateOf<List<Channel>>(emptyList())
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

                when (screen) {
                    Screen.HOME -> HomeScreen(
                        channels = channels,
                        backendStatus = backendStatus,
                        isCachedData = isCachedData,
                        cacheAgeText = cacheAgeText,
                        onPlayTestStream = {
                            playerTitle = "Test Stream"
                            engine.play(PlaybackEngine.TEST_STREAM_URL)
                            screen = Screen.PLAYER
                        },
                        onPlayChannel = { channel ->
                            val url = channel.stream_url
                            if (!url.isNullOrEmpty()) {
                                playerTitle = channel.name.ifEmpty { channel.id }
                                engine.play(url)
                                screen = Screen.PLAYER
                            }
                        },
                        onOpenSettings = { screen = Screen.SETTINGS },
                        onOpenDiagnostics = {
                            diagnostics = cache.getDiagnostics()
                            screen = Screen.DIAGNOSTICS
                        }
                    )
                    Screen.PLAYER -> PlayerScreen(
                        engine = engine,
                        title = playerTitle,
                        onBack = {
                            engine.stop()
                            clearPlaybackState()
                            screen = Screen.HOME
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
                        onBack = { screen = Screen.HOME }
                    )
                    Screen.DIAGNOSTICS -> DiagnosticsScreen(
                        entries = diagnostics,
                        onClear = {
                            cache.clearDiagnostics()
                            diagnostics = emptyList()
                        },
                        onBack = { screen = Screen.HOME }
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
        // in progress when the app left the foreground).
        val url = playbackPrefs.getString(KEY_URL, null)
        if (url != null) {
            val position = playbackPrefs.getLong(KEY_POSITION, 0L)
            val wasPlaying = playbackPrefs.getBoolean(KEY_PLAYING, false)
            engine.restoreAfterStop(url, position, wasPlaying)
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
            when (val version = apiClient.fetchVersion()) {
                is ApiResult.Ok -> backendVersionText =
                    version.value.version_name ?: "unknown"
                else -> backendVersionText = "unavailable"
            }
        }
    }

    /** Backend unreachable: fall back to the on-device cache, labelled as such. */
    private fun useCache(reason: String) {
        val cached = cache.getCachedChannels()
        channels = cached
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

    // -------------------------------------------------------- playback state

    private fun savePlaybackState() {
        val url = engine.currentStreamUrl
        if (url == null) {
            clearPlaybackState()
            return
        }
        playbackPrefs.edit()
            .putString(KEY_URL, url)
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
