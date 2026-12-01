package ca.goattees.northstream

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import ca.goattees.northstream.data.ApiClient
import ca.goattees.northstream.data.ApiResult
import ca.goattees.northstream.data.ArchiveClient
import ca.goattees.northstream.data.ArchiveEpisode
import ca.goattees.northstream.data.ArchiveMovie
import ca.goattees.northstream.data.ArchiveSeriesGroup
import ca.goattees.northstream.data.AspectMode
import ca.goattees.northstream.data.BackupManager
import ca.goattees.northstream.data.Catchup
import ca.goattees.northstream.data.CatchupOffer
import ca.goattees.northstream.data.Channel
import ca.goattees.northstream.data.ChannelCache
import ca.goattees.northstream.data.ChannelPrefs
import ca.goattees.northstream.data.ClockFormat
import ca.goattees.northstream.data.CompanionServer
import ca.goattees.northstream.data.DiagnosticEntry
import ca.goattees.northstream.data.GuideChannel
import ca.goattees.northstream.data.GuideProgramme
import ca.goattees.northstream.data.HlsRecorder
import ca.goattees.northstream.data.PlaylistChannel
import ca.goattees.northstream.data.PlaylistStore
import ca.goattees.northstream.data.ProBridge
import ca.goattees.northstream.data.Recording
import ca.goattees.northstream.data.RecordingManager
import ca.goattees.northstream.data.Reminder
import ca.goattees.northstream.data.ReminderAlarms
import ca.goattees.northstream.data.ScheduledRecording
import ca.goattees.northstream.data.SeriesSubscription
import ca.goattees.northstream.data.SettingsStore
import ca.goattees.northstream.data.SourceInfo
import ca.goattees.northstream.data.StreamInfo
import ca.goattees.northstream.data.UpdateCheck
import ca.goattees.northstream.data.UpdateManager
import ca.goattees.northstream.data.UserPlaylist
import ca.goattees.northstream.data.VersionDescriptor
import ca.goattees.northstream.data.VodPosition
import ca.goattees.northstream.data.VpnMonitor
import ca.goattees.northstream.data.formatBytes
import ca.goattees.northstream.data.formatRecordingDuration
import ca.goattees.northstream.data.hashPin
import ca.goattees.northstream.playback.BufferProfile
import ca.goattees.northstream.playback.PlaybackEngine
import ca.goattees.northstream.proapi.ChannelPrefSync
import ca.goattees.northstream.proapi.FavouritesPayload
import ca.goattees.northstream.proapi.PlaylistSyncItem
import ca.goattees.northstream.proapi.PlaylistsPayload
import ca.goattees.northstream.proapi.SettingsSnapshot
import ca.goattees.northstream.proapi.SyncLocalData
import ca.goattees.northstream.proapi.SyncType
import ca.goattees.northstream.proapi.VodPositionSync
import ca.goattees.northstream.proapi.VodPositionsPayload
import ca.goattees.northstream.ui.AboutScreen
import ca.goattees.northstream.ui.AppearanceScreen
import ca.goattees.northstream.ui.BackupScreen
import ca.goattees.northstream.ui.CompanionScreen
import ca.goattees.northstream.ui.DiagnosticsScreen
import ca.goattees.northstream.ui.GuideScreen
import ca.goattees.northstream.ui.GuideSettingsScreen
import ca.goattees.northstream.ui.HomeScreen
import ca.goattees.northstream.ui.ManageChannelsScreen
import ca.goattees.northstream.ui.MultiViewScreen
import ca.goattees.northstream.ui.MultiViewSession
import ca.goattees.northstream.ui.ParentalScreen
import ca.goattees.northstream.ui.PinEntryScreen
import ca.goattees.northstream.ui.PlaybackSettingsScreen
import ca.goattees.northstream.ui.PlaylistsScreen
import ca.goattees.northstream.ui.PlayerScreen
import ca.goattees.northstream.ui.RecordingsScreen
import ca.goattees.northstream.ui.ReminderAlertDialog
import ca.goattees.northstream.ui.RemindersScreen
import ca.goattees.northstream.ui.SearchScreen
import ca.goattees.northstream.ui.VodScreen
import ca.goattees.northstream.ui.SettingsScreen
import ca.goattees.northstream.ui.SourcesScreen
import ca.goattees.northstream.ui.StartupScreen
import ca.goattees.northstream.ui.UpdatesScreen
import ca.goattees.northstream.ui.VpnScreen
import ca.goattees.northstream.ui.friendlySourceName
import androidx.media3.common.MimeTypes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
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
 *
 * v0.4.0 (TiviMate-style rebuild): settings hub with Appearance,
 * Playback, TV Guide, Playlists, Sources, Parental controls, VPN
 * monitor, Startup, Backup/restore, Updates and About; user playlists
 * (M3U + Xtream Codes, on-device only); Services row on Home; search;
 * player menu; experimental 2-stream MultiView behind a default-Off
 * setting. The single-stream playback path (PlaybackEngine, buffer
 * profiles, stream fallback, HLS mime-type fix) is untouched.
 *
 * v0.4.1: the guide's persistent top menu is gone, replaced by side
 * menus (Left: Playlists / Favourites; Right: every Settings section),
 * a smaller guide grid, a red "Add playlist" button in the guide title
 * row, a "Now:" line on channel-list cards, and in-context editing of
 * favourites (long-press channel options: favourite, move, rename)
 * and of playlists (rename / move up / down on the Playlists screen,
 * stored order in the v5 cache). Playlists opened from the guide
 * return to the guide; from the Settings hub they return to Settings.
 *
 * v0.5.0: 4-pane MultiView (2×2, experimental, unproven on hardware);
 * show reminders (on-device SQLite + AlarmManager best-effort, alert
 * while running); Stalker Portal playlists (handshake → token →
 * channel list, temporary links resolved at play time); honest
 * catch-up from provider data only (Xtream timeshift, Stalker
 * create_link, M3U catchup attributes — never invented); VOD movies
 * from the Internet Archive only, app-side (series deferred — no
 * clean season/episode structure in the Archive data). The MultiView
 * toggle is wired to Settings → Playback for the first time (it
 * existed as a setting in v0.4.0 but no screen ever called it).
 *
 * v0.6.0: Series for VOD (classic TV grouped ONLY where the
 * uploader-written title carries an explicit S01E03 / Season 1
 * Episode 3 / Ep03 marker — the Archive has no season/episode
 * metadata fields; ungrouped titles are shown as singles, plainly),
 * with continue-watching positions per film and episode; and
 * recording / DVR (manual record from the player, scheduled
 * recording from the guide, series recording within the guide
 * window, time-shift / pause-live-TV from a ring buffer, recordings
 * list with playback and cleanup). Only unencrypted HLS is recorded;
 * a recording starts only while the app is open and stops when it
 * leaves the foreground — both stated in the UI. This is a
 * hardware-tested milestone: it is NOT complete until the owner
 * proves it on the real Hisense 55E6SF.
 *
 * v0.6.1: Companion phone remote — a foreground-only TCP server on
 * port 8091 (Settings → Companion: 6-digit pairing code, TV address,
 * unpair) mapping phone commands onto the existing actions above;
 * the remote works only while the app is open, and the phone says so
 * when it is not.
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

    private enum class Screen {
        GUIDE, HOME, PLAYER, SETTINGS, DIAGNOSTICS, MANAGE, SEARCH, MULTIVIEW,
        VOD, REMINDERS, RECORDINGS,
        SET_APPEARANCE, SET_PLAYBACK, SET_GUIDE, SET_PLAYLISTS, SET_SOURCES,
        SET_PARENTAL, SET_VPN, SET_STARTUP, SET_BACKUP, SET_UPDATES, SET_ABOUT,
        SET_COMPANION, SET_PREMIUM,
        PIN_GATE
    }

    private lateinit var settingsStore: SettingsStore
    private lateinit var cache: ChannelCache
    private lateinit var playlistStore: PlaylistStore
    private lateinit var apiClient: ApiClient
    private lateinit var engine: PlaybackEngine
    private lateinit var playbackPrefs: SharedPreferences
    private lateinit var vpnMonitor: VpnMonitor
    private lateinit var updateManager: UpdateManager
    private lateinit var archiveClient: ArchiveClient
    private lateinit var recordingManager: RecordingManager
    private lateinit var companionServer: CompanionServer

    private var screen by mutableStateOf(Screen.GUIDE)
    private var channels by mutableStateOf<List<Channel>>(emptyList())
    private var playlistChannels by mutableStateOf<List<Channel>>(emptyList())
    private var userPlaylists by mutableStateOf<List<UserPlaylist>>(emptyList())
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

    // Services filter on Home (null = All).
    private var selectedService by mutableStateOf<String?>(null)

    // Search.
    private var searchQuery by mutableStateOf("")
    private var searchResults by mutableStateOf<List<Channel>>(emptyList())

    // Playlists screen state.
    private var playlistStatus by mutableStateOf<String?>(null)
    private var playlistBusy by mutableStateOf(false)

    // Where the Playlists screen was opened from: the guide (side-menu
    // "Playlists" or title-row "Add playlist") returns to the GUIDE;
    // the Settings hub returns to SETTINGS.
    private var playlistsOpenedFromGuide by mutableStateOf(false)

    // Parental PIN gate: the channel waiting for a correct PIN.
    private var pendingChannel by mutableStateOf<Channel?>(null)
    private var pinGateError by mutableStateOf<String?>(null)

    // Backup screen state.
    private var backupStatus by mutableStateOf<String?>(null)
    private var backupBusy by mutableStateOf(false)

    // Reminders (v0.5.0): on-device only. reminderAlert is the alert
    // currently on screen (null = none); reminderAlertWasAway marks an
    // alert for a programme that started while the app was closed.
    private var reminders by mutableStateOf<List<Reminder>>(emptyList())
    private var reminderAlert by mutableStateOf<Reminder?>(null)
    private var reminderAlertWasAway by mutableStateOf(false)
    private var appForeground by mutableStateOf(false)

    // Playlist channel lookup for catch-up (v0.5.0): playlist channel
    // by app channel id, and playlist by id. Rebuilt when playlists load.
    private var playlistChannelById by mutableStateOf<Map<Int, PlaylistChannel>>(emptyMap())
    private var playlistById by mutableStateOf<Map<Int, UserPlaylist>>(emptyMap())

    // VOD movies (v0.5.0, Internet Archive only, app-side).
    private var vodQuery by mutableStateOf("")
    private var vodMovies by mutableStateOf<List<ArchiveMovie>>(emptyList())
    private var vodStatus by mutableStateOf<String?>(null)
    private var vodBusy by mutableStateOf(false)
    private var vodLoaded by mutableStateOf(false)
    private var vodSelected by mutableStateOf<ArchiveMovie?>(null)
    private var vodPlayUrl by mutableStateOf<String?>(null)
    private var vodDetail by mutableStateOf<String?>(null)
    private var vodPoster by mutableStateOf<Bitmap?>(null)
    private var vodPosters by mutableStateOf<Map<String, Bitmap>>(emptyMap())

    // VOD series + continue-watching (v0.6.0).
    private var vodTab by mutableStateOf("movies")
    private var seriesQuery by mutableStateOf("")
    private var seriesGroups by mutableStateOf<List<ArchiveSeriesGroup>>(emptyList())
    private var seriesUngrouped by mutableStateOf<List<ArchiveMovie>>(emptyList())
    private var seriesStatus by mutableStateOf<String?>(null)
    private var seriesBusy by mutableStateOf(false)
    private var seriesLoaded by mutableStateOf(false)
    private var seriesTotalFound by mutableStateOf(0)
    private var seriesPartial by mutableStateOf(false)
    private var selectedSeries by mutableStateOf<ArchiveSeriesGroup?>(null)
    private var vodPositions by mutableStateOf<Map<String, VodPosition>>(emptyMap())
    private var vodSelectedResumeMs by mutableStateOf<Long?>(null)
    private var vodSelectedEpisodeLabel by mutableStateOf<String?>(null)
    /** The film / episode currently playing (null for anything else). */
    private var vodPlaying by mutableStateOf<ArchiveMovie?>(null)

    // Recording / DVR (v0.6.0).
    private var recordings by mutableStateOf<List<Recording>>(emptyList())
    private var scheduledRecordings by mutableStateOf<List<ScheduledRecording>>(emptyList())
    private var seriesSubscriptions by mutableStateOf<List<SeriesSubscription>>(emptyList())
    private var recordingStorageInfo by mutableStateOf<RecordingManager.StorageInfo?>(null)
    private var cleanupStatus by mutableStateOf<String?>(null)
    /** The manual recording started from the player, if any. */
    private var activeManualRecording by mutableStateOf<Recording?>(null)
    /** Player status line for recording (or its refusal reason). */
    private var recordingStatusText by mutableStateOf<String?>(null)
    /** The channel currently playing, when the player is on live TV. */
    private var currentPlayChannel by mutableStateOf<Channel?>(null)
    /** What the player is on: "channel" | "test" | "vod" | "catchup" | "recording". */
    private var currentPlayKind by mutableStateOf("channel")
    /** Time-shift buffer running for the channel being watched. */
    private var isTimeshifted by mutableStateOf(false)
    /** The player is on the local time-shift buffer (behind live). */
    private var playingTimeshiftLocal by mutableStateOf(false)
    /** Wall-clock ms when the live player was paused (time-shift). */
    private var pauseWallMs by mutableStateOf(0L)
    /** Live offset (ms behind live edge) at pause time, if known. */
    private var pauseLiveOffsetMs by mutableStateOf<Long?>(null)

    // Where the player returns to on Back (v0.5.0): the guide for
    // channels and catch-up, the Movies screen for VOD.
    private var playerReturnScreen by mutableStateOf(Screen.GUIDE)

    // Updates screen state.
    private var updateCheckStatus by mutableStateOf("Not checked yet")
    private var updateAvailable by mutableStateOf<VersionDescriptor?>(null)
    private var updateDownloadProgress by mutableStateOf<Int?>(null)
    private var updateDownloadStatus by mutableStateOf<String?>(null)
    private var updateInstallReady by mutableStateOf(false)
    private var updateBusy by mutableStateOf(false)
    private var updateFile: File? = null

    // Companion phone remote (v0.6.1): the server runs only while the
    // app is open (started in onStart, stopped in onStop). The pairing
    // code is shown in Settings → Companion; it is single-use and
    // expires after 5 minutes.
    private var companionCode by mutableStateOf<String?>(null)
    private var companionCodeExpiresMs by mutableStateOf(0L)
    private var companionTvIp by mutableStateOf<String?>(null)

    // SAF launchers for backup export / import.
    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let { exportBackupTo(it) } }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { importBackupFrom(it) } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settingsStore = SettingsStore(applicationContext)
        cache = ChannelCache(applicationContext)
        playlistStore = PlaylistStore(cache)
        apiClient = ApiClient()
        engine = PlaybackEngine(applicationContext, cache, BufferProfile.DEFAULT)
        playbackPrefs = getSharedPreferences(PREFS_PLAYBACK, MODE_PRIVATE)
        vpnMonitor = VpnMonitor(applicationContext)
        updateManager = UpdateManager(applicationContext)
        archiveClient = ArchiveClient()
        recordingManager = RecordingManager(
            applicationContext, cache, settingsStore
        )
        // Companion phone remote (v0.6.1): the server is started in
        // onStart and stopped in onStop — foreground-only, never a
        // background service. Every command maps onto an existing
        // internal action here (key injection, play/pause, playChannel,
        // search); nothing about playback is re-implemented.
        companionServer = CompanionServer(settingsStore, object : CompanionServer.Handler {
            override suspend fun injectKey(keyCode: Int): CompanionServer.Outcome {
                withContext(Dispatchers.Main) {
                    val now = SystemClock.uptimeMillis()
                    dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
                    dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
                }
                return CompanionServer.Outcome.ok()
            }

            override suspend fun pressBack(): CompanionServer.Outcome =
                withContext(Dispatchers.Main) { companionBack() }

            override suspend fun goHome(): CompanionServer.Outcome =
                withContext(Dispatchers.Main) { companionGoHome() }

            override suspend fun togglePlayPause(): CompanionServer.Outcome =
                withContext(Dispatchers.Main) {
                    if (engine.currentStreamUrl == null) {
                        CompanionServer.Outcome.fail("Nothing is playing.")
                    } else {
                        togglePlayPause()
                        CompanionServer.Outcome.ok()
                    }
                }

            override suspend fun stopPlayback(): CompanionServer.Outcome =
                withContext(Dispatchers.Main) {
                    if (engine.currentStreamUrl == null) {
                        CompanionServer.Outcome.fail("Nothing is playing.")
                    } else {
                        exitPlayer()
                        CompanionServer.Outcome.ok()
                    }
                }

            override suspend fun volumeUp(): CompanionServer.Outcome {
                adjustTvVolume(AudioManager.ADJUST_RAISE)
                return CompanionServer.Outcome.ok()
            }

            override suspend fun volumeDown(): CompanionServer.Outcome {
                adjustTvVolume(AudioManager.ADJUST_LOWER)
                return CompanionServer.Outcome.ok()
            }

            override suspend fun toggleMute(): CompanionServer.Outcome {
                adjustTvVolume(AudioManager.ADJUST_MUTE)
                return CompanionServer.Outcome.ok()
            }

            override suspend fun playChannel(channelId: Int): CompanionServer.Outcome =
                companionPlayChannel(channelId)

            override suspend fun setSearchText(text: String): CompanionServer.Outcome =
                withContext(Dispatchers.Main) { companionSetSearchText(text) }

            override suspend fun currentChannel(): CompanionServer.Outcome =
                withContext(Dispatchers.Main) { companionCurrentChannel() }

            override suspend fun favourites(): CompanionServer.Outcome =
                companionFavourites()
        })
        recordingManager.onRecordingEvent = { recordingId, event ->
            lifecycleScope.launch(Dispatchers.Main) {
                when (event) {
                    is HlsRecorder.Event.Progress -> {
                        if (activeManualRecording?.id == recordingId) {
                            recordingStatusText = "● Recording " +
                                "${formatRecordingDuration(event.durationMs)} · " +
                                formatBytes(event.bytes)
                        }
                    }
                    is HlsRecorder.Event.Ended -> {
                        if (activeManualRecording?.id == recordingId) {
                            activeManualRecording = null
                            recordingStatusText = if (event.segments > 0) {
                                "Recording saved — see Recordings."
                            } else {
                                "Recording failed: ${event.reason}"
                            }
                        }
                        loadRecordings()
                    }
                }
            }
        }

        // Keep the engine on the persisted buffer profile + decoder fallback.
        lifecycleScope.launch {
            settingsStore.bufferProfile.collect { profile ->
                engine.applyBufferProfile(profile)
            }
        }
        lifecycleScope.launch {
            settingsStore.decoderFallback.collect { enabled ->
                engine.applyDecoderFallback(enabled)
            }
        }
        vpnMonitor.start()
        loadPlaylists()
        loadReminders()
        loadRecordings()
        loadVodPositions()
        refreshChannels()
        checkForUpdatesQuietly()

        // Premium (v0.8.0, open-core): load the Pro module when it is
        // on the classpath (release builds), else the free fallback.
        // The startup sync then downloads newer server data and
        // uploads local changes — only when a licence is stored.
        ProBridge.init(applicationContext, tvSyncLocalData)
        lifecycleScope.launch {
            ProBridge.current.initialize()
            ProBridge.current.startupSync()
        }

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
                val clockFormat by settingsStore.clockFormat
                    .collectAsState(initial = ClockFormat.DEFAULT)
                val accent by settingsStore.accent
                    .collectAsState(initial = SettingsStore.ACCENT_RED)
                val aspectMode by settingsStore.aspectMode
                    .collectAsState(initial = AspectMode.DEFAULT)
                val playbackSpeed by settingsStore.playbackSpeed
                    .collectAsState(initial = 1.0f)
                val decoderFallback by settingsStore.decoderFallback
                    .collectAsState(initial = true)
                val guideHoursAhead by settingsStore.guideHoursAhead
                    .collectAsState(initial = 6)
                val multiViewEnabled by settingsStore.multiViewEnabled
                    .collectAsState(initial = false)
                val multiViewLayout by settingsStore.multiViewLayout
                    .collectAsState(initial = 2)
                val pinHash by settingsStore.parentalPinHash
                    .collectAsState(initial = null)
                val lockedCategories by settingsStore.lockedCategories
                    .collectAsState(initial = emptySet())
                val lockedChannelIds by settingsStore.lockedChannelIds
                    .collectAsState(initial = emptySet())
                val recentSearches by settingsStore.recentSearches
                    .collectAsState(initial = emptyList())
                val recordingStorage by settingsStore.recordingStorage
                    .collectAsState(initial = SettingsStore.RECORDING_EXTERNAL)
                val timeshiftEnabled by settingsStore.timeshiftEnabled
                    .collectAsState(initial = true)
                val timeshiftMinutes by settingsStore.timeshiftMinutes
                    .collectAsState(initial = 30)
                val retentionDays by settingsStore.recordingRetentionDays
                    .collectAsState(initial = 30)
                val maxRecordingMinutes by settingsStore.maxRecordingMinutes
                    .collectAsState(initial = 120)
                val companionToken by settingsStore.companionToken
                    .collectAsState(initial = null)
                val vpnDetail by vpnMonitor.detail.collectAsState()

                val allChannels = channels + playlistChannels
                val serviceFiltered = if (selectedService == null) {
                    allChannels
                } else {
                    allChannels.filter { channel ->
                        serviceMatches(channel, selectedService!!)
                    }
                }
                val visibleChannels = visibleChannels(serviceFiltered, disabledSources)
                val favoriteChannels = visibleChannels.filter { isFavorite(it) }
                val groups = categoryGroups(visibleChannels)
                val manageList = orderedChannels(allChannels)
                val services = allChannels.mapNotNull { channel ->
                    if (channel.isUserPlaylist) channel.playlistName
                    else channel.firstStream?.source_name?.let { friendlySourceName(it) }
                }.distinct().sorted()
                val categories = allChannels.flatMap { it.categories ?: emptyList() }
                    .map { it.trim() }.filter { it.isNotEmpty() }.distinct().sorted()

                // Reminder check (v0.5.0): every 15 s while the app is
                // running, fire due reminders. The alert only shows
                // while the app is in the foreground — a due reminder
                // that arrives while backgrounded stays fired-but-
                // unacknowledged and is picked up on the next resume.
                // The same tick polls scheduled recordings (v0.6.0):
                // a due recording starts only while the app is in the
                // foreground; the sweep marks missed ones either way.
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    while (true) {
                        delay(15_000)
                        checkDueReminders()
                        pollScheduledRecordings()
                    }
                }

                when (screen) {
                    Screen.GUIDE -> GuideScreen(
                        channels = visibleChannels,
                        guide = guide,
                        displayName = { displayName(it) },
                        isFavorite = { isFavorite(it) },
                        guideStatus = guideStatus,
                        clockFormat = clockFormat,
                        onPlayChannel = { tryPlayChannel(it) },
                        onOpenChannelList = { screen = Screen.HOME },
                        onOpenSettings = { screen = Screen.SETTINGS },
                        onOpenDiagnostics = {
                            diagnostics = cache.getDiagnostics()
                            screen = Screen.DIAGNOSTICS
                        },
                        onManageChannels = { screen = Screen.MANAGE },
                        onOpenPlaylists = {
                            playlistsOpenedFromGuide = true
                            screen = Screen.SET_PLAYLISTS
                        },
                        onOpenSettingsSection = { id ->
                            screen = screenForSettingsSection(id)
                        },
                        onAddPlaylist = {
                            playlistsOpenedFromGuide = true
                            screen = Screen.SET_PLAYLISTS
                        },
                        favorites = favoriteChannels,
                        onToggleFavorite = { toggleFavorite(it) },
                        onMoveFavoriteUp = { moveFavorite(it, -1) },
                        onMoveFavoriteDown = { moveFavorite(it, 1) },
                        onRenameChannel = { channel, name ->
                            renameChannel(channel, name)
                        },
                        onSetReminder = { channel, programme ->
                            setReminder(channel, programme)
                        },
                        onWatchFromStart = { channel, programme ->
                            playCatchup(channel, programme)
                        },
                        catchupAvailable = { channel, programme ->
                            catchupOfferFor(channel, programme) != null
                        },
                        hasReminder = { channel, programme ->
                            reminders.any {
                                it.channelId == channel.id &&
                                    it.startMs == programme.start * 1_000
                            }
                        },
                        onRecordProgramme = { channel, programme ->
                            recordProgramme(channel, programme)
                        },
                        onRecordSeries = { channel, programme ->
                            recordSeries(channel, programme)
                        },
                        hasScheduledRecording = { channel, programme ->
                            scheduledRecordings.any {
                                it.channelId == channel.id &&
                                    it.startMs == programme.start * 1_000 &&
                                    (it.status == "scheduled" || it.status == "recording")
                            }
                        },
                        hasSeriesSubscription = { channel, programme ->
                            seriesSubscriptions.any {
                                it.channelId == channel.id &&
                                    it.titleKey == recordingManager.normalizeTitle(programme.title)
                            }
                        }
                    )
                    Screen.HOME -> HomeScreen(
                        channels = visibleChannels,
                        favorites = favoriteChannels,
                        groups = groups,
                        displayName = { displayName(it) },
                        nowProgrammeTitle = { channel ->
                            val nowSec = System.currentTimeMillis() / 1_000
                            guide.firstOrNull { it.channel_id == channel.id }
                                ?.programmes
                                ?.firstOrNull {
                                    it.start <= nowSec && nowSec < it.stop
                                }?.title
                        },
                        isFavorite = { isFavorite(it) },
                        onToggleFavorite = { toggleFavorite(it) },
                        onMoveFavoriteUp = { moveFavorite(it, -1) },
                        onMoveFavoriteDown = { moveFavorite(it, 1) },
                        onRenameChannel = { channel, name ->
                            renameChannel(channel, name)
                        },
                        backendStatus = backendStatus,
                        isCachedData = isCachedData,
                        cacheAgeText = cacheAgeText,
                        services = services,
                        selectedService = selectedService,
                        onSelectService = { selectedService = it },
                        vpnLabel = vpnDetail.status.label,
                        clockFormat = clockFormat,
                        multiViewEnabled = multiViewEnabled,
                        onPlayTestStream = {
                            playerTitle = "Test Stream"
                            currentPlayChannel = null
                            currentPlayKind = "test"
                            vodPlaying = null
                            recordingStatusText = null
                            engine.play(PlaybackEngine.TEST_STREAM_URL, label = "Test Stream")
                            applyPlaybackSettings(aspectMode, playbackSpeed)
                            screen = Screen.PLAYER
                        },
                        onPlayChannel = { tryPlayChannel(it) },
                        onOpenSettings = { screen = Screen.SETTINGS },
                        onOpenDiagnostics = {
                            diagnostics = cache.getDiagnostics()
                            screen = Screen.DIAGNOSTICS
                        },
                        onManageChannels = { screen = Screen.MANAGE },
                        onOpenGuide = { screen = Screen.GUIDE },
                        onOpenSearch = { screen = Screen.SEARCH },
                        onOpenMovies = {
                            vodTab = "movies"
                            if (!vodLoaded) loadVodMovies("")
                            loadVodPositions()
                            screen = Screen.VOD
                        },
                        onOpenSeries = {
                            vodTab = "series"
                            if (!seriesLoaded) loadSeries("")
                            loadVodPositions()
                            screen = Screen.VOD
                        },
                        onOpenRecordings = {
                            loadRecordings()
                            screen = Screen.RECORDINGS
                        },
                        onOpenMultiView = { screen = Screen.MULTIVIEW }
                    )
                    Screen.PLAYER -> PlayerScreen(
                        engine = engine,
                        title = playerTitle,
                        aspectMode = aspectMode,
                        playbackSpeed = playbackSpeed,
                        onAspectSelected = { mode ->
                            lifecycleScope.launch { settingsStore.setAspectMode(mode) }
                        },
                        onSpeedSelected = { speed ->
                            lifecycleScope.launch { settingsStore.setPlaybackSpeed(speed) }
                        },
                        onBack = { exitPlayer() },
                        canRecord = currentPlayKind == "channel" ||
                            currentPlayKind == "test",
                        isRecording = activeManualRecording != null,
                        recordingStatus = recordingStatusText,
                        onToggleRecord = { toggleRecord() },
                        isTimeshifted = playingTimeshiftLocal,
                        onGoLive = if (playingTimeshiftLocal) {
                            { goLive() }
                        } else {
                            null
                        },
                        onTogglePlayPause = { togglePlayPause() }
                    )
                    Screen.VOD -> VodScreen(
                        movies = vodMovies,
                        query = vodQuery,
                        statusMessage = vodStatus,
                        busy = vodBusy,
                        selectedMovie = vodSelected,
                        selectedPlayUrl = vodPlayUrl,
                        selectedPoster = vodPoster,
                        selectedDetail = vodDetail,
                        posters = vodPosters,
                        onRequestPoster = { identifier -> requestVodPoster(identifier) },
                        onQueryChange = { vodQuery = it },
                        onSearch = { loadVodMovies(vodQuery) },
                        onSelectMovie = { movie ->
                            vodSelectedEpisodeLabel = null
                            selectVodMovie(movie)
                        },
                        onPlayMovie = { playVodMovie(fromStart = false) },
                        onBack = { screen = Screen.GUIDE },
                        tab = vodTab,
                        onTabChange = { next ->
                            vodTab = next
                            if (next == "series" && !seriesLoaded) {
                                loadSeries(seriesQuery)
                            }
                            if (next == "movies" && !vodLoaded) {
                                loadVodMovies(vodQuery)
                            }
                        },
                        seriesQuery = seriesQuery,
                        onSeriesQueryChange = { seriesQuery = it },
                        onSeriesSearch = { loadSeries(seriesQuery) },
                        seriesGroups = seriesGroups,
                        seriesUngrouped = seriesUngrouped,
                        seriesStatus = seriesStatus,
                        seriesBusy = seriesBusy,
                        seriesTotalFound = seriesTotalFound,
                        seriesPartial = seriesPartial,
                        selectedSeries = selectedSeries,
                        onSelectSeries = { group ->
                            selectedSeries = group
                            // A series selection hides the title detail
                            // card until an episode is tapped.
                            vodSelected = null
                            vodSelectedEpisodeLabel = null
                        },
                        vodPositions = vodPositions,
                        selectedResumeMs = vodSelectedResumeMs,
                        selectedEpisodeLabel = vodSelectedEpisodeLabel,
                        onPlayFromStart = { playVodMovie(fromStart = true) },
                        onSelectEpisode = { episode -> selectVodEpisode(episode) }
                    )
                    Screen.RECORDINGS -> RecordingsScreen(
                        recordings = recordings,
                        scheduled = scheduledRecordings,
                        subscriptions = seriesSubscriptions,
                        storageLabel = recordingStorageInfo?.rootLabel ?: "…",
                        storageFreeText = recordingStorageInfo?.let {
                            formatBytes(it.freeBytes)
                        } ?: "…",
                        storageUsedText = recordingStorageInfo?.let {
                            formatBytes(it.usedByRecordingsBytes)
                        } ?: "…",
                        recordingStorage = recordingStorage,
                        timeshiftEnabled = timeshiftEnabled,
                        timeshiftMinutes = timeshiftMinutes,
                        retentionDays = retentionDays,
                        maxRecordingMinutes = maxRecordingMinutes,
                        cleanupStatus = cleanupStatus,
                        onPlayRecording = { recording -> playRecording(recording) },
                        onDeleteRecording = { recording ->
                            lifecycleScope.launch(Dispatchers.IO) {
                                recordingManager.deleteRecording(recording)
                                loadRecordings()
                            }
                        },
                        onCancelScheduled = { sched ->
                            lifecycleScope.launch(Dispatchers.IO) {
                                recordingManager.cancelScheduled(sched)
                                loadRecordings()
                            }
                        },
                        onCancelSubscription = { sub ->
                            lifecycleScope.launch(Dispatchers.IO) {
                                recordingManager.cancelSubscription(sub)
                                loadRecordings()
                            }
                        },
                        onDeleteOld = { deleteOldRecordings() },
                        onSelectStorage = { location ->
                            lifecycleScope.launch {
                                settingsStore.setRecordingStorage(location)
                            }
                        },
                        onToggleTimeshift = { enabled ->
                            lifecycleScope.launch {
                                settingsStore.setTimeshiftEnabled(enabled)
                            }
                        },
                        onSelectTimeshiftMinutes = { minutes ->
                            lifecycleScope.launch {
                                settingsStore.setTimeshiftMinutes(minutes)
                            }
                        },
                        onSelectRetention = { days ->
                            lifecycleScope.launch {
                                settingsStore.setRecordingRetentionDays(days)
                            }
                        },
                        onSelectMaxMinutes = { minutes ->
                            lifecycleScope.launch {
                                settingsStore.setMaxRecordingMinutes(minutes)
                            }
                        },
                        onBack = { screen = Screen.GUIDE }
                    )
                    Screen.REMINDERS -> RemindersScreen(
                        reminders = reminders,
                        channelExists = { channelId ->
                            (channels + playlistChannels).any { it.id == channelId }
                        },
                        onCancel = { reminder -> cancelReminder(reminder) },
                        onDismissMissed = { reminder ->
                            acknowledgeReminder(reminder)
                        },
                        onWatchNow = { reminder -> watchReminder(reminder) },
                        onBack = { screen = Screen.GUIDE }
                    )
                    Screen.MULTIVIEW -> MultiViewScreen(
                        channels = visibleChannels,
                        paneCount = multiViewLayout,
                        displayName = { displayName(it) },
                        cache = cache,
                        resolveStreams = { channel, done ->
                            resolveChannelStreams(channel, done)
                        },
                        onBack = { screen = Screen.GUIDE }
                    )
                    Screen.SEARCH -> SearchScreen(
                        query = searchQuery,
                        onQueryChange = { query ->
                            searchQuery = query
                            searchResults = searchChannels(query, visibleChannels)
                        },
                        results = searchResults,
                        searched = searchQuery.isNotBlank(),
                        recentSearches = recentSearches,
                        displayName = { displayName(it) },
                        onPlayChannel = { channel ->
                            lifecycleScope.launch {
                                settingsStore.addRecentSearch(searchQuery)
                            }
                            tryPlayChannel(channel)
                        },
                        onSelectRecent = { recent ->
                            searchQuery = recent
                            searchResults = searchChannels(recent, visibleChannels)
                        },
                        onClearRecent = {
                            lifecycleScope.launch { settingsStore.clearRecentSearches() }
                        },
                        onBack = { screen = Screen.GUIDE }
                    )
                    Screen.PIN_GATE -> {
                        val gated = pendingChannel
                        if (gated != null) {
                            PinEntryScreen(
                                title = "Locked channel",
                                subtitle = "Enter the parental PIN to play " +
                                    "${displayName(gated)}.",
                                errorText = pinGateError,
                                onPinEntered = { pin ->
                                    if (pinHash != null && hashPin(pin) == pinHash) {
                                        pinGateError = null
                                        pendingChannel = null
                                        playChannel(gated)
                                    } else {
                                        pinGateError = "Wrong PIN — try again."
                                    }
                                },
                                onCancel = {
                                    pendingChannel = null
                                    pinGateError = null
                                    screen = Screen.GUIDE
                                }
                            )
                        } else {
                            androidx.compose.runtime.LaunchedEffect(Unit) {
                                screen = Screen.GUIDE
                            }
                        }
                    }
                    Screen.SETTINGS -> SettingsScreen(
                        onOpenSection = { id ->
                            playlistsOpenedFromGuide = false
                            screen = screenForSettingsSection(id)
                        },
                        onBack = { screen = Screen.GUIDE },
                        includePremium = ProBridge.hasPro
                    )
                    Screen.SET_APPEARANCE -> AppearanceScreen(
                        clockFormat = clockFormat,
                        accent = accent,
                        onSelectClockFormat = { format ->
                            lifecycleScope.launch { settingsStore.setClockFormat(format) }
                        },
                        onSelectAccent = { id ->
                            lifecycleScope.launch { settingsStore.setAccent(id) }
                        },
                        onBack = { screen = Screen.SETTINGS }
                    )
                    Screen.SET_PLAYBACK -> PlaybackSettingsScreen(
                        aspectMode = aspectMode,
                        playbackSpeed = playbackSpeed,
                        bufferProfile = bufferProfile,
                        decoderFallback = decoderFallback,
                        multiViewEnabled = multiViewEnabled,
                        multiViewLayout = multiViewLayout,
                        onSelectAspectMode = { mode ->
                            lifecycleScope.launch { settingsStore.setAspectMode(mode) }
                        },
                        onSelectSpeed = { speed ->
                            lifecycleScope.launch { settingsStore.setPlaybackSpeed(speed) }
                        },
                        onSelectBufferProfile = { profile ->
                            lifecycleScope.launch { settingsStore.setBufferProfile(profile) }
                        },
                        onToggleDecoderFallback = { enabled ->
                            lifecycleScope.launch { settingsStore.setDecoderFallback(enabled) }
                        },
                        onToggleMultiView = { enabled ->
                            lifecycleScope.launch { settingsStore.setMultiViewEnabled(enabled) }
                        },
                        onSelectMultiViewLayout = { panes ->
                            lifecycleScope.launch { settingsStore.setMultiViewLayout(panes) }
                        },
                        onBack = { screen = Screen.SETTINGS }
                    )
                    Screen.SET_GUIDE -> GuideSettingsScreen(
                        guideHoursAhead = guideHoursAhead,
                        guideStatus = guideStatus,
                        onSelectHoursAhead = { hours ->
                            lifecycleScope.launch { settingsStore.setGuideHoursAhead(hours) }
                        },
                        onRefreshGuide = {
                            refreshGuide()
                        },
                        onBack = { screen = Screen.SETTINGS }
                    )
                    Screen.SET_PLAYLISTS -> PlaylistsScreen(
                        playlists = userPlaylists,
                        statusMessage = playlistStatus,
                        busy = playlistBusy,
                        onAddM3u = { name, url -> addM3uPlaylist(name, url) },
                        onAddXtream = { name, server, user, pass ->
                            addXtreamPlaylist(name, server, user, pass)
                        },
                        onAddStalker = { name, portal, mac, pass ->
                            addStalkerPlaylist(name, portal, mac, pass)
                        },
                        onRefresh = { playlist -> refreshPlaylist(playlist) },
                        onRemove = { playlist -> removePlaylist(playlist) },
                        onRename = { playlist, name ->
                            renamePlaylist(playlist, name)
                        },
                        onMoveUp = { playlist -> movePlaylist(playlist, -1) },
                        onMoveDown = { playlist -> movePlaylist(playlist, 1) },
                        onBack = {
                            screen = if (playlistsOpenedFromGuide) {
                                Screen.GUIDE
                            } else {
                                Screen.SETTINGS
                            }
                            playlistsOpenedFromGuide = false
                        }
                    )
                    Screen.SET_SOURCES -> SourcesScreen(
                        sources = sources,
                        sourcesStatus = sourcesStatus,
                        disabledSourceIds = disabledSources,
                        onToggleSource = { source, enabled ->
                            lifecycleScope.launch {
                                settingsStore.setSourceEnabled(source.id, enabled)
                            }
                        },
                        onBack = { screen = Screen.SETTINGS }
                    )
                    Screen.SET_PARENTAL -> ParentalScreen(
                        pinHash = pinHash,
                        lockedCategories = lockedCategories,
                        categories = categories,
                        lockedChannelCount = lockedChannelIds.size,
                        onSetPinHash = { hash ->
                            lifecycleScope.launch { settingsStore.setParentalPinHash(hash) }
                        },
                        onRemovePin = {
                            lifecycleScope.launch {
                                settingsStore.setParentalPinHash(null)
                            }
                        },
                        onToggleCategory = { category ->
                            lifecycleScope.launch {
                                val current = lockedCategories.toMutableSet()
                                if (category in current) current.remove(category)
                                else current.add(category)
                                settingsStore.setLockedCategories(current)
                            }
                        },
                        onBack = { screen = Screen.SETTINGS }
                    )
                    Screen.SET_VPN -> VpnScreen(
                        detail = vpnDetail,
                        onRefresh = { vpnMonitor.refresh() },
                        onBack = { screen = Screen.SETTINGS }
                    )
                    Screen.SET_STARTUP -> StartupScreen(
                        startOnBoot = startOnBoot,
                        onToggleStartOnBoot = { enabled ->
                            lifecycleScope.launch {
                                settingsStore.setStartOnBoot(enabled)
                            }
                        },
                        onBack = { screen = Screen.SETTINGS }
                    )
                    Screen.SET_BACKUP -> BackupScreen(
                        statusMessage = backupStatus,
                        busy = backupBusy,
                        onExport = {
                            backupBusy = true
                            backupStatus = null
                            exportBackupLauncher.launch("north-streams-backup.json")
                        },
                        onImport = {
                            backupBusy = true
                            backupStatus = null
                            importBackupLauncher.launch(arrayOf("application/json", "text/plain"))
                        },
                        onBack = { screen = Screen.SETTINGS }
                    )
                    Screen.SET_UPDATES -> UpdatesScreen(
                        appVersionText = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        checkStatus = updateCheckStatus,
                        available = updateAvailable,
                        downloadProgress = updateDownloadProgress,
                        downloadStatus = updateDownloadStatus,
                        installReady = updateInstallReady,
                        busy = updateBusy,
                        onCheck = { checkForUpdates() },
                        onDownload = { downloadUpdate() },
                        onInstall = {
                            updateFile?.let { file ->
                                startActivity(updateManager.installIntent(file))
                            }
                        },
                        onBack = { screen = Screen.SETTINGS }
                    )
                    Screen.SET_ABOUT -> AboutScreen(
                        appVersionText = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        backendVersionText = backendVersionText,
                        apiLastResult = apiLastResult,
                        apiLastFetchText = if (apiLastFetchMs > 0) {
                            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                                .format(Date(apiLastFetchMs))
                        } else {
                            "never"
                        },
                        onBack = { screen = Screen.SETTINGS }
                    )
                    Screen.SET_COMPANION -> {
                        // Drop a code the server no longer honours
                        // (used or expired) so the screen never shows a
                        // dead code, and refresh the TV's address.
                        androidx.compose.runtime.LaunchedEffect(Unit) {
                            if (companionCode != null &&
                                companionServer.currentCode() == null
                            ) {
                                companionCode = null
                                companionCodeExpiresMs = 0L
                            }
                            companionTvIp = localWifiIpAddress()
                        }
                        CompanionScreen(
                            tvIp = companionTvIp,
                            serverRunning = companionServer.running,
                            serverError = companionServer.startError,
                            pairingCode = companionCode,
                            codeValidUntilText =
                                if (companionCode != null && companionCodeExpiresMs > 0) {
                                    SimpleDateFormat(
                                        "HH:mm", Locale.getDefault()
                                    ).format(Date(companionCodeExpiresMs))
                                } else {
                                    null
                                },
                            paired = companionToken != null,
                            onGenerateCode = {
                                val (code, expiresMs) = companionServer.generateCode()
                                companionCode = code
                                companionCodeExpiresMs = expiresMs
                            },
                            onUnpair = {
                                lifecycleScope.launch {
                                    settingsStore.setCompanionToken(null)
                                }
                            },
                            onBack = { screen = Screen.SETTINGS }
                        )
                    }
                    Screen.SET_PREMIUM -> {
                        // Premium screen lives in the private :pro
                        // module; the entry is only shown when it is
                        // present, so this branch never runs on the
                        // free build (the fallback renders a plain
                        // "not included" note instead of crashing).
                        ProBridge.current.PremiumScreen(
                            onBack = { screen = Screen.SETTINGS }
                        )
                    }
                    Screen.MANAGE -> ManageChannelsScreen(
                        channels = manageList,
                        prefs = prefs,
                        lockedChannelIds = lockedChannelIds,
                        displayName = { displayName(it) },
                        onToggleFavorite = { toggleFavorite(it) },
                        onToggleHidden = { toggleHidden(it) },
                        onToggleLocked = { channel ->
                            lifecycleScope.launch {
                                val current = lockedChannelIds.toMutableSet()
                                if (channel.id in current) current.remove(channel.id)
                                else current.add(channel.id)
                                settingsStore.setLockedChannelIds(current)
                            }
                        },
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

                // Reminder alert overlay (v0.5.0): sits above whichever
                // screen is showing. Dismissing acknowledges it.
                val alert = reminderAlert
                if (alert != null) {
                    ReminderAlertDialog(
                        reminder = alert,
                        wasAway = reminderAlertWasAway,
                        onWatchNow = { watchReminder(alert) },
                        onDismiss = {
                            reminderAlert = null
                            acknowledgeReminder(alert)
                        }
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
        // Companion remote (v0.6.1): the server runs only while the app
        // is open. Refresh the TV's address for the Companion screen.
        companionServer.start()
        companionTvIp = localWifiIpAddress()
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
        appForeground = true
        vpnMonitor.refresh()
        // A reminder that fired while the app was closed shows once,
        // the first time the app comes back.
        checkAwayReminders()
        // Restore the UI screen saved in onPause.
        if (playbackPrefs.getString(KEY_SCREEN, SCREEN_HOME) == SCREEN_PLAYER &&
            playbackPrefs.getString(KEY_URL, null) != null
        ) {
            screen = Screen.PLAYER
        }
    }

    override fun onPause() {
        appForeground = false
        saveVodPosition()
        savePlaybackState()
        super.onPause()
    }

    override fun onStop() {
        savePlaybackState()
        // Companion remote (v0.6.1): stop listening when the app leaves
        // the foreground — a closed app means the phone cannot connect.
        companionServer.stop()
        // Recording stops when the app leaves the foreground (v0.6.0):
        // the capture is finalized with what was recorded, and the row
        // says the app went to the background. The experimental
        // MultiView engines are stopped too.
        recordingManager.stopAll("App went to background — recording stopped")
        isTimeshifted = false
        playingTimeshiftLocal = false
        MultiViewSession.engines.forEach { it.stop() }
        engine.releasePlayer()
        super.onStop()
    }

    override fun onDestroy() {
        vpnMonitor.stop()
        recordingManager.release()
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
     * TV guide (Phase 5): fetch now-60min to now+<guide hours> right after
     * the channels load. On success the EPG cache is replaced; on failure
     * the cached guide is shown and labelled with its age. The guide
     * endpoint may not exist on the backend yet (404) — that is reported
     * honestly as "Guide unavailable", never faked.
     *
     * Fetched in batches of 250 channels: the full 7-hour window holds
     * ~11,500 programmes across the catalogue (measured 2026-11-30
     * against the live guides), over the API's 10,000-programme cap —
     * one unfiltered call would return truncated=true and drop the
     * late-alphabet channels. Batches stay well under the cap; the
     * cache is replaced once, only after every batch succeeds, so a
     * failed batch never leaves a half-filled guide behind. Only
     * catalogue channels are fetched (playlist channels have no guide).
     */
    private fun refreshGuide() {
        lifecycleScope.launch {
            val hoursAhead = runCatching {
                settingsStore.guideHoursAhead.first()
            }.getOrDefault(6)
            val nowSec = System.currentTimeMillis() / 1_000
            val fromSec = nowSec - 3_600
            val toSec = nowSec + hoursAhead * 3_600L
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
            // Series recording (v0.6.0): schedule every future showing
            // of a subscribed title that this guide refresh now knows
            // about. Showings beyond the guide window are picked up at
            // the next refresh.
            lifecycleScope.launch(Dispatchers.IO) {
                val created = recordingManager.applySeriesSubscriptions(
                    merged, System.currentTimeMillis()
                )
                if (created > 0) loadRecordings()
            }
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

    // ------------------------------------------------------------ playlists

    /** Load user playlists + their channels from on-device storage. */
    private fun loadPlaylists() {
        lifecycleScope.launch(Dispatchers.IO) {
            val playlists = cache.getPlaylists()
            val channels = playlistStore.allPlaylistChannels()
            // Catch-up lookup (v0.5.0): playlist channel by app channel
            // id, and playlist by id — so the guide can tell, without a
            // DB hit per programme, whether a channel has provider
            // catch-up data.
            val byChannel = mutableMapOf<Int, PlaylistChannel>()
            val allStored = cache.getAllPlaylistChannels()
            for (playlist in playlists) {
                val stored = allStored[playlist.id] ?: continue
                stored.forEachIndexed { index, pc ->
                    byChannel[PlaylistStore.playlistChannelId(playlist.id, index)] = pc
                }
            }
            withContext(Dispatchers.Main) {
                userPlaylists = playlists
                playlistChannels = channels
                playlistChannelById = byChannel
                playlistById = playlists.associateBy { it.id }
            }
        }
    }

    private fun addM3uPlaylist(name: String, url: String) {
        playlistBusy = true
        playlistStatus = "Fetching playlist…"
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val parsed = playlistStore.fetchM3u(url)
                val id = cache.addPlaylist(name, "m3u", url, null, null)
                cache.replacePlaylistChannels(id.toInt(), parsed)
                cache.updatePlaylistMeta(
                    id.toInt(), parsed.size, System.currentTimeMillis(), null
                )
                withContext(Dispatchers.Main) {
                    playlistStatus = "Added \"$name\" — ${parsed.size} channel(s)"
                    playlistBusy = false
                    loadPlaylists()
                    localDataChanged("playlists")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    playlistStatus = "Could not add playlist: " +
                        (e.message ?: e.javaClass.simpleName)
                    playlistBusy = false
                }
            }
        }
    }

    private fun addXtreamPlaylist(
        name: String,
        server: String,
        username: String,
        password: String
    ) {
        playlistBusy = true
        playlistStatus = "Signing in to your server…"
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val parsed = playlistStore.fetchXtream(server, username, password)
                val id = cache.addPlaylist(name, "xtream", server, username, password)
                cache.replacePlaylistChannels(id.toInt(), parsed)
                cache.updatePlaylistMeta(
                    id.toInt(), parsed.size, System.currentTimeMillis(), null
                )
                withContext(Dispatchers.Main) {
                    playlistStatus = "Added \"$name\" — ${parsed.size} channel(s)"
                    playlistBusy = false
                    loadPlaylists()
                    localDataChanged("playlists")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    playlistStatus = "Could not add login: " +
                        (e.message ?: e.javaClass.simpleName)
                    playlistBusy = false
                }
            }
        }
    }

    private fun addStalkerPlaylist(
        name: String,
        portal: String,
        mac: String,
        password: String
    ) {
        playlistBusy = true
        playlistStatus = "Signing in to your portal…"
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val parsed = playlistStore.fetchStalker(portal, mac, password)
                val id = cache.addPlaylist(name, "stalker", portal, mac, password)
                cache.replacePlaylistChannels(id.toInt(), parsed)
                cache.updatePlaylistMeta(
                    id.toInt(), parsed.size, System.currentTimeMillis(), null
                )
                withContext(Dispatchers.Main) {
                    playlistStatus = "Added \"$name\" — ${parsed.size} channel(s)"
                    playlistBusy = false
                    loadPlaylists()
                    localDataChanged("playlists")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    playlistStatus = "Could not add portal: " +
                        (e.message ?: e.javaClass.simpleName)
                    playlistBusy = false
                }
            }
        }
    }

    private fun refreshPlaylist(playlist: UserPlaylist) {
        playlistBusy = true
        playlistStatus = "Refreshing \"${playlist.name}\"…"
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val parsed = when (playlist.kind) {
                    "xtream" -> {
                        val password = cache.getPlaylistPassword(playlist.id)
                            ?: throw IllegalStateException(
                                "Stored login is missing — remove and re-add this playlist"
                            )
                        playlistStore.fetchXtream(
                            playlist.url, playlist.username ?: "", password
                        )
                    }
                    "stalker" -> {
                        val password = cache.getPlaylistPassword(playlist.id)
                            ?: ""
                        playlistStore.fetchStalker(
                            playlist.url, playlist.username ?: "", password
                        )
                    }
                    else -> playlistStore.fetchM3u(playlist.url)
                }
                cache.replacePlaylistChannels(playlist.id, parsed)
                cache.updatePlaylistMeta(
                    playlist.id, parsed.size, System.currentTimeMillis(), null
                )
                withContext(Dispatchers.Main) {
                    playlistStatus = "Refreshed \"${playlist.name}\" — ${parsed.size} channel(s)"
                    playlistBusy = false
                    loadPlaylists()
                }
            } catch (e: Exception) {
                cache.updatePlaylistMeta(
                    playlist.id, playlist.channelCount,
                    playlist.lastRefreshMs,
                    e.message ?: e.javaClass.simpleName
                )
                withContext(Dispatchers.Main) {
                    playlistStatus = "Refresh failed: " +
                        (e.message ?: e.javaClass.simpleName)
                    playlistBusy = false
                    loadPlaylists()
                }
            }
        }
    }

    // ------------------------------------------- Stalker link resolution

    /**
     * Resolve a Stalker channel's temporary link and play it (live, or
     * archive when `seriesStartSec` is set). The link is used at once
     * and never stored. On failure the guide status says why — the
     * player is not opened with nothing to play.
     */
    private fun resolveAndPlayStalker(
        channel: Channel,
        cmd: String,
        seriesStartSec: Long?,
        title: String? = null
    ) {
        val playlistId = PlaylistStore.playlistIdOfChannel(channel.id)
        val playlist = playlistId?.let { playlistById[it] }
        if (playlist == null || playlist.kind != "stalker") {
            guideStatus = "Could not play ${displayName(channel)}: portal login not found"
            return
        }
        playerTitle = title ?: displayName(channel)
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val password = cache.getPlaylistPassword(playlist.id) ?: ""
                val url = playlistStore.resolveStalkerLink(
                    playlist.url, playlist.username ?: "", password,
                    cmd, seriesStartSec
                )
                withContext(Dispatchers.Main) {
                    playerReturnScreen = Screen.GUIDE
                    currentPlayChannel = channel
                    // A Stalker archive link (seriesStartSec set) is
                    // catch-up, not live TV: no Record button, no
                    // time-shift buffer for it.
                    currentPlayKind = if (seriesStartSec != null) "catchup" else "channel"
                    vodPlaying = null
                    recordingStatusText = null
                    engine.play(url, label = playerTitle)
                    lifecycleScope.launch {
                        val aspect = runCatching {
                            settingsStore.aspectMode.first()
                        }.getOrDefault(AspectMode.DEFAULT)
                        val speed = runCatching {
                            settingsStore.playbackSpeed.first()
                        }.getOrDefault(1.0f)
                        applyPlaybackSettings(aspect, speed)
                    }
                    screen = Screen.PLAYER
                    if (seriesStartSec == null) {
                        startTimeshiftForCurrentChannel()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    guideStatus = "Could not play ${displayName(channel)}: " +
                        (e.message ?: e.javaClass.simpleName)
                }
            }
        }
    }

    /**
     * Resolve a channel's streams for MultiView (v0.5.0): Stalker
     * channels resolve their temporary link first; everything else
     * passes through unchanged. The callback always runs on the main
     * thread; an empty list means the portal gave no link.
     */
    private fun resolveChannelStreams(
        channel: Channel,
        done: (List<StreamInfo>) -> Unit
    ) {
        val streams = channel.streams.filter { it.url.isNotEmpty() }
        val first = streams.firstOrNull()
        if (first == null || !first.url.startsWith("stalker:")) {
            done(streams)
            return
        }
        val playlistId = PlaylistStore.playlistIdOfChannel(channel.id)
        val playlist = playlistId?.let { playlistById[it] }
        if (playlist == null || playlist.kind != "stalker") {
            done(emptyList())
            return
        }
        lifecycleScope.launch(Dispatchers.IO) {
            val resolved = try {
                val password = cache.getPlaylistPassword(playlist.id) ?: ""
                val url = playlistStore.resolveStalkerLink(
                    playlist.url, playlist.username ?: "", password,
                    first.url.removePrefix("stalker:"), null
                )
                listOf(StreamInfo(url = url, source_name = playlist.name))
            } catch (e: Exception) {
                emptyList()
            }
            withContext(Dispatchers.Main) { done(resolved) }
        }
    }

    // ------------------------------------------------------------ catch-up

    /** The catch-up offer for one programme, or null when the provider
     * declared no archive for this channel. Catalogue channels never
     * have one — the shared backend carries no catch-up data. */
    private fun catchupOfferFor(
        channel: Channel,
        programme: GuideProgramme
    ): CatchupOffer? {
        val pc = playlistChannelById[channel.id] ?: return null
        val playlistId = PlaylistStore.playlistIdOfChannel(channel.id)
        val playlist = playlistId?.let { playlistById[it] }
        return Catchup.offerFor(
            pc, playlist, programme.start, programme.stop,
            System.currentTimeMillis() / 1_000
        )
    }

    /** Play a programme from its start, using the provider's own
     * archive. The URL form comes from the provider's data only —
     * nothing is fabricated (see Catchup). */
    private fun playCatchup(channel: Channel, programme: GuideProgramme) {
        val offer = catchupOfferFor(channel, programme) ?: return
        playerTitle = "${programme.title} (from start)"
        when (offer) {
            is CatchupOffer.Url -> {
                playerReturnScreen = Screen.GUIDE
                currentPlayChannel = null
                currentPlayKind = "catchup"
                vodPlaying = null
                recordingStatusText = null
                // Extensionless HLS keeps the v0.2.1 default; a null
                // mime type here means "HLS" (see Catchup + engine).
                engine.playUrl(
                    offer.url,
                    offer.mimeType ?: MimeTypes.APPLICATION_M3U8,
                    label = playerTitle
                )
                applyCatchupPlaybackSettings()
                screen = Screen.PLAYER
            }
            is CatchupOffer.Xtream -> {
                val playlist = playlistById[offer.playlistId] ?: return
                lifecycleScope.launch(Dispatchers.IO) {
                    try {
                        val password = cache.getPlaylistPassword(playlist.id)
                            ?: throw IllegalStateException(
                                "Stored login is missing — remove and re-add this playlist"
                            )
                        val url = Catchup.xtreamTimeshiftUrl(
                            playlist.url, playlist.username ?: "", password,
                            offer.streamId, offer.startSec, offer.stopSec
                        )
                        withContext(Dispatchers.Main) {
                            playerReturnScreen = Screen.GUIDE
                            currentPlayChannel = null
                            currentPlayKind = "catchup"
                            vodPlaying = null
                            recordingStatusText = null
                            engine.playUrl(
                                url, MimeTypes.APPLICATION_M3U8, label = playerTitle
                            )
                            applyCatchupPlaybackSettings()
                            screen = Screen.PLAYER
                        }
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            guideStatus = "Catch-up failed for ${programme.title}: " +
                                (e.message ?: e.javaClass.simpleName)
                        }
                    }
                }
            }
            is CatchupOffer.Stalker -> {
                val playlistChannel = playlistChannelById[channel.id]
                val cmd = playlistChannel?.stalkerCmd ?: return
                resolveAndPlayStalker(channel, cmd, offer.startSec, playerTitle)
            }
        }
    }

    private fun applyCatchupPlaybackSettings() {
        lifecycleScope.launch {
            val aspect = runCatching {
                settingsStore.aspectMode.first()
            }.getOrDefault(AspectMode.DEFAULT)
            val speed = runCatching {
                settingsStore.playbackSpeed.first()
            }.getOrDefault(1.0f)
            applyPlaybackSettings(aspect, speed)
        }
    }

    // ------------------------------------------------------------ reminders

    /** Load reminders from on-device storage. */
    private fun loadReminders() {
        lifecycleScope.launch(Dispatchers.IO) {
            val loaded = cache.getReminders()
            withContext(Dispatchers.Main) { reminders = loaded }
        }
    }

    /** Set a reminder for a future programme (from the guide dialog). */
    private fun setReminder(channel: Channel, programme: GuideProgramme) {
        lifecycleScope.launch(Dispatchers.IO) {
            val id = cache.addReminder(
                channel.id,
                displayName(channel),
                programme.title,
                programme.start * 1_000,
                programme.stop * 1_000
            )
            val reminder = cache.getReminder(id.toInt())
            if (reminder != null) {
                ReminderAlarms.schedule(applicationContext, reminder)
            }
            val loaded = cache.getReminders()
            withContext(Dispatchers.Main) {
                reminders = loaded
                guideStatus = "Reminder set for \"${programme.title}\""
            }
        }
    }

    /** Cancel a reminder (and its alarm). */
    private fun cancelReminder(reminder: Reminder) {
        lifecycleScope.launch(Dispatchers.IO) {
            cache.deleteReminder(reminder.id)
            ReminderAlarms.cancel(applicationContext, reminder.id)
            val loaded = cache.getReminders()
            withContext(Dispatchers.Main) { reminders = loaded }
        }
    }

    /** Mark a fired reminder as seen. */
    private fun acknowledgeReminder(reminder: Reminder) {
        lifecycleScope.launch(Dispatchers.IO) {
            cache.acknowledgeReminder(reminder.id)
            val loaded = cache.getReminders()
            withContext(Dispatchers.Main) { reminders = loaded }
        }
    }

    /** Poll (v0.5.0): fire due reminders. Only shows the alert while
     * the app is in the foreground — a due reminder that arrives while
     * backgrounded stays fired-but-unacknowledged for the next resume. */
    private fun checkDueReminders() {
        lifecycleScope.launch(Dispatchers.IO) {
            val due = cache.getDueReminders(System.currentTimeMillis())
            if (due.isEmpty()) return@launch
            for (reminder in due) {
                cache.markReminderFired(reminder.id)
            }
            val loaded = cache.getReminders()
            withContext(Dispatchers.Main) {
                reminders = loaded
                if (appForeground && reminderAlert == null) {
                    reminderAlert = due.first()
                    reminderAlertWasAway = false
                }
            }
        }
    }

    /** On resume: surface one reminder that fired while away. */
    private fun checkAwayReminders() {
        lifecycleScope.launch(Dispatchers.IO) {
            val missed = cache.getUnacknowledgedFired()
            if (missed.isEmpty()) return@launch
            withContext(Dispatchers.Main) {
                if (reminderAlert == null) {
                    reminderAlert = missed.first()
                    reminderAlertWasAway = true
                }
            }
        }
    }

    /** Play a reminder's channel live (from the alert or the list). */
    private fun watchReminder(reminder: Reminder) {
        reminderAlert = null
        acknowledgeReminder(reminder)
        val channel = (channels + playlistChannels)
            .firstOrNull { it.id == reminder.channelId }
        if (channel != null) {
            tryPlayChannel(channel)
        } else {
            guideStatus = "That channel is no longer available"
            screen = Screen.GUIDE
        }
    }

    // ------------------------------------------------------------------ VOD

    /** Browse (blank query) or search the Archive feature films. */
    private fun loadVodMovies(query: String) {
        vodBusy = true
        vodStatus = "Loading films…"
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val movies = archiveClient.searchMovies(query)
                withContext(Dispatchers.Main) {
                    vodMovies = movies
                    vodBusy = false
                    vodLoaded = true
                    vodStatus = if (movies.isEmpty()) {
                        "No films found — try a different search."
                    } else {
                        "${movies.size} film(s) — ${ArchiveClient.SOURCE_LABEL}"
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    vodBusy = false
                    vodStatus = "Could not load films: " +
                        (e.message ?: e.javaClass.simpleName)
                }
            }
        }
    }

    /** Load one film's details (poster + playable file). */
    private fun selectVodMovie(movie: ArchiveMovie) {
        vodSelected = movie
        vodPlayUrl = null
        vodDetail = "Loading…"
        vodPoster = vodPosters[movie.identifier]
        // Continue-watching (v0.6.0): the saved position, if any.
        vodSelectedResumeMs = vodPositions[movie.identifier]?.positionMs
        lifecycleScope.launch(Dispatchers.IO) {
            val poster = archiveClient.fetchPoster(movie.identifier)
            val file = archiveClient.playableFile(movie.identifier)
            withContext(Dispatchers.Main) {
                if (poster != null) {
                    vodPosters = vodPosters + (movie.identifier to poster)
                    if (vodSelected?.identifier == movie.identifier) {
                        vodPoster = poster
                    }
                }
                if (file != null) {
                    vodPlayUrl = file.directUrl(movie.identifier)
                    vodDetail = "MP4 · ${file.format ?: "unknown format"}"
                } else {
                    vodPlayUrl = null
                    vodDetail = "This film has no playable MP4 on the Archive."
                }
            }
        }
    }

    /** Load one episode's details (same as a film, plus its label). */
    private fun selectVodEpisode(episode: ArchiveEpisode) {
        vodSelectedEpisodeLabel = "${episode.label} · ${episode.episodeTitle}"
        selectVodMovie(episode.movie)
    }

    /** Play the selected film / episode, resuming unless asked to start over. */
    private fun playVodMovie(fromStart: Boolean) {
        val movie = vodSelected ?: return
        val url = vodPlayUrl ?: return
        val resumeMs = if (fromStart) 0L else (vodSelectedResumeMs ?: 0L)
        playerTitle = movie.title
        playerReturnScreen = Screen.VOD
        currentPlayChannel = null
        currentPlayKind = "vod"
        vodPlaying = movie
        recordingStatusText = null
        engine.playUrl(url, MimeTypes.VIDEO_MP4, label = movie.title, startPositionMs = resumeMs)
        applyCatchupPlaybackSettings()
        screen = Screen.PLAYER
    }

    /** Save where VOD playback stopped (film or episode). A position
     * under 10 s is not kept; within 30 s of the end the title counts
     * as finished and the position is cleared. */
    private fun saveVodPosition() {
        val movie = vodPlaying ?: return
        val pos = engine.currentPositionMs
        val dur = engine.currentDurationMs
        if (pos < 10_000L) return
        lifecycleScope.launch(Dispatchers.IO) {
            if (dur > 0 && pos > dur - 30_000L) {
                cache.clearVodPosition(movie.identifier)
            } else {
                cache.saveVodPosition(movie.identifier, pos, dur)
            }
            val loaded = cache.getVodPositions()
            withContext(Dispatchers.Main) {
                vodPositions = loaded
                localDataChanged("vod_positions")
            }
        }
    }

    /** Load all saved VOD positions (for the resume labels). */
    private fun loadVodPositions() {
        lifecycleScope.launch(Dispatchers.IO) {
            val loaded = cache.getVodPositions()
            withContext(Dispatchers.Main) { vodPositions = loaded }
        }
    }

    /** Browse (blank query) or search the Archive classic TV series. */
    private fun loadSeries(query: String) {
        seriesBusy = true
        seriesStatus = "Loading series…"
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val result = archiveClient.searchSeries(query)
                withContext(Dispatchers.Main) {
                    seriesGroups = result.groups
                    seriesUngrouped = result.ungrouped
                    seriesTotalFound = result.totalFound
                    seriesPartial = result.partial
                    seriesBusy = false
                    seriesLoaded = true
                    seriesStatus = if (result.groups.isEmpty() &&
                        result.ungrouped.isEmpty()
                    ) {
                        "No series found — try a different search."
                    } else {
                        "${result.groups.size} series · " +
                            "${result.ungrouped.size} single title(s) — " +
                            ArchiveClient.SERIES_SOURCE_LABEL
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    seriesBusy = false
                    seriesStatus = "Could not load series: " +
                        (e.message ?: e.javaClass.simpleName)
                }
            }
        }
    }

    /** Fetch one film's poster thumbnail (row or details). */
    private fun requestVodPoster(identifier: String) {
        if (vodPosters.containsKey(identifier)) return
        lifecycleScope.launch(Dispatchers.IO) {
            val poster = archiveClient.fetchPoster(identifier) ?: return@launch
            withContext(Dispatchers.Main) {
                vodPosters = vodPosters + (identifier to poster)
            }
        }
    }

    // ------------------------------------------------------- recording / DVR

    /** Reload the recordings lists + storage info (Recordings screen). */
    private fun loadRecordings() {
        lifecycleScope.launch(Dispatchers.IO) {
            val recs = cache.getRecordings()
            val sched = cache.getScheduledRecordings()
            val subs = cache.getSeriesSubscriptions()
            val info = recordingManager.storageInfo()
            withContext(Dispatchers.Main) {
                recordings = recs
                scheduledRecordings = sched
                seriesSubscriptions = subs
                recordingStorageInfo = info
            }
        }
    }

    /** The current channel's playable URL + headers for recording /
     * time-shift. Stalker channels resolve their temporary link first
     * (never stored). Null when there is nothing to record. */
    private suspend fun resolveChannelUrlForRecording(
        channel: Channel
    ): Triple<String, String?, String?>? {
        val streams = channel.streams.filter { it.url.isNotEmpty() }
        val first = streams.firstOrNull() ?: return null
        if (!first.url.startsWith("stalker:")) {
            return Triple(first.url, first.referrer, first.user_agent)
        }
        val playlistId = PlaylistStore.playlistIdOfChannel(channel.id)
        val playlist = playlistId?.let { playlistById[it] } ?: return null
        if (playlist.kind != "stalker") return null
        val password = cache.getPlaylistPassword(playlist.id) ?: ""
        val url = runCatching {
            playlistStore.resolveStalkerLink(
                playlist.url, playlist.username ?: "", password,
                first.url.removePrefix("stalker:"), null
            )
        }.getOrNull() ?: return null
        return Triple(url, null, null)
    }

    /** Player Record button: stop the running manual recording, or
     * start one for the channel (or test stream) now playing. The
     * recording itself probes the stream and refuses encrypted /
     * non-HLS streams honestly — the refusal lands in the status
     * line, never as a fake recording. */
    private fun toggleRecord() {
        val recording = activeManualRecording
        if (recording != null) {
            recordingManager.stopRecording(recording.id, "Stopped", complete = true)
            activeManualRecording = null
            recordingStatusText = "Recording stopped — saved to Recordings."
            loadRecordings()
            return
        }
        val channel = currentPlayChannel
        val kind = currentPlayKind
        lifecycleScope.launch(Dispatchers.IO) {
            val resolved: Triple<String, String?, String?>? = when {
                channel != null -> resolveChannelUrlForRecording(channel)
                kind == "test" -> Triple(PlaybackEngine.TEST_STREAM_URL, null, null)
                else -> null
            }
            if (resolved == null) {
                withContext(Dispatchers.Main) {
                    recordingStatusText = "Could not record: no stream to record"
                }
                return@launch
            }
            val channelId = channel?.id ?: -1
            val channelName = channel?.let { displayName(it) } ?: "Test Stream"
            when (val result = recordingManager.startRecording(
                channelId, channelName, playerTitle,
                resolved.first, resolved.second, resolved.third,
                0L, null
            )) {
                is RecordingManager.StartResult.Started -> withContext(Dispatchers.Main) {
                    activeManualRecording = result.recording
                    recordingStatusText =
                        "● Recording ${result.recording.channelName}…"
                    loadRecordings()
                }
                is RecordingManager.StartResult.Refused -> withContext(Dispatchers.Main) {
                    recordingStatusText = "Cannot record: ${result.reason}"
                }
            }
        }
    }

    /**
     * Play/Pause with pause-live-TV (v0.6.0). Pausing a live channel
     * with a running time-shift buffer remembers the wall-clock time
     * and the live offset; resuming after more than 60 s — past the
     * player's own live window — switches to the local buffer at the
     * paused point instead of jumping to live. Short pauses stay on
     * the proven live path. When the paused point has already been
     * pruned from the ring, the player resumes live and says so.
     */
    private fun togglePlayPause() {
        if (engine.isPlayingNow) {
            if (isTimeshifted) {
                pauseWallMs = System.currentTimeMillis()
                pauseLiveOffsetMs = engine.currentLiveOffsetMs
            }
            engine.pause()
        } else {
            val pausedFor =
                if (pauseWallMs > 0) System.currentTimeMillis() - pauseWallMs else 0L
            pauseWallMs = 0L
            if (isTimeshifted && pausedFor > 60_000L) {
                val offset = (pauseLiveOffsetMs ?: 0L) + pausedFor
                val duration = recordingManager.timeshiftDurationMs()
                val file = recordingManager.timeshiftFile()
                val target = duration - offset
                if (file != null && target > 5_000L && target < duration) {
                    playingTimeshiftLocal = true
                    engine.playLocalHls(file, label = playerTitle, startPositionMs = target)
                    return
                }
                recordingStatusText = "The paused point is no longer in " +
                    "the time-shift buffer — back to live."
            }
            engine.resume()
        }
    }

    /** Leave the time-shift buffer and return to the live edge. */
    private fun goLive() {
        val channel = currentPlayChannel ?: return
        playingTimeshiftLocal = false
        playChannel(channel)
    }

    /** Foreground poll (15 s tick): sweep expired/missed scheduled
     * recordings, and start the ones that are due — only while the app
     * is in the foreground. A programme whose whole slot passed while
     * the app was closed is marked missed by the sweep. */
    private fun pollScheduledRecordings() {
        lifecycleScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            recordingManager.sweep(now)
            if (!appForeground) {
                loadRecordings()
                return@launch
            }
            for (sched in cache.getDueScheduledRecordings(now)) {
                val channel = (channels + playlistChannels)
                    .firstOrNull { it.id == sched.channelId }
                if (channel == null) {
                    cache.markScheduledRecording(
                        sched.id, "failed",
                        "That channel is no longer available"
                    )
                    continue
                }
                val resolved = resolveChannelUrlForRecording(channel)
                if (resolved == null) {
                    cache.markScheduledRecording(
                        sched.id, "failed", "That channel has no stream to record"
                    )
                    continue
                }
                when (val result = recordingManager.startRecording(
                    channel.id, displayName(channel), sched.programmeTitle,
                    resolved.first, resolved.second, resolved.third,
                    sched.stopMs, sched.id
                )) {
                    is RecordingManager.StartResult.Started -> { /* linked by the manager */ }
                    is RecordingManager.StartResult.Refused -> {
                        cache.markScheduledRecording(
                            sched.id, "failed", result.reason
                        )
                    }
                }
            }
            loadRecordings()
        }
    }

    /** Record one programme from the guide: start now when it is live
     * (auto-stop at its end), schedule it when it is in the future. */
    private fun recordProgramme(channel: Channel, programme: GuideProgramme) {
        val nowSec = System.currentTimeMillis() / 1_000
        if (programme.start <= nowSec && nowSec < programme.stop) {
            lifecycleScope.launch(Dispatchers.IO) {
                val resolved = resolveChannelUrlForRecording(channel)
                if (resolved == null) {
                    withContext(Dispatchers.Main) {
                        guideStatus = "Could not record \"${programme.title}\": " +
                            "no stream to record"
                    }
                    return@launch
                }
                when (val result = recordingManager.startRecording(
                    channel.id, displayName(channel), programme.title,
                    resolved.first, resolved.second, resolved.third,
                    programme.stop * 1_000, null
                )) {
                    is RecordingManager.StartResult.Started -> withContext(Dispatchers.Main) {
                        if (currentPlayChannel?.id == channel.id) {
                            activeManualRecording = result.recording
                        }
                        guideStatus = "Recording \"${programme.title}\" — " +
                            "see Recordings."
                        loadRecordings()
                    }
                    is RecordingManager.StartResult.Refused -> withContext(Dispatchers.Main) {
                        guideStatus = "Cannot record \"${programme.title}\": " +
                            result.reason
                    }
                }
            }
        } else {
            lifecycleScope.launch(Dispatchers.IO) {
                val id = cache.addScheduledRecording(
                    channel.id, displayName(channel), programme.title,
                    programme.start * 1_000, programme.stop * 1_000, null
                )
                withContext(Dispatchers.Main) {
                    guideStatus = if (id > 0) {
                        "Recording scheduled for \"${programme.title}\""
                    } else {
                        "A recording is already scheduled for \"${programme.title}\""
                    }
                    loadRecordings()
                }
            }
        }
    }

    /** Record a series from the guide: subscribe, then schedule every
     * showing of this title the current guide knows about. */
    private fun recordSeries(channel: Channel, programme: GuideProgramme) {
        lifecycleScope.launch(Dispatchers.IO) {
            val subscribed = recordingManager.subscribeSeries(
                channel.id, displayName(channel), programme.title
            )
            val created = if (subscribed) {
                recordingManager.applySeriesSubscriptions(
                    guide, System.currentTimeMillis()
                )
            } else {
                0
            }
            withContext(Dispatchers.Main) {
                guideStatus = if (subscribed) {
                    "Series recording on for \"${programme.title}\" — " +
                        "$created showing(s) scheduled from the guide."
                } else {
                    "Series recording was already on for \"${programme.title}\"."
                }
                loadRecordings()
            }
        }
    }

    /** Play a finished recording (local HLS playlist). */
    private fun playRecording(recording: Recording) {
        val file = File(recording.fileDir, recording.playlistName)
        if (!file.exists()) {
            // The files are gone (deleted outside the app) — drop the
            // row rather than offering a dead entry.
            lifecycleScope.launch(Dispatchers.IO) {
                cache.deleteRecording(recording.id)
                loadRecordings()
            }
            return
        }
        playerTitle = recording.programmeTitle ?: recording.channelName
        playerReturnScreen = Screen.RECORDINGS
        currentPlayChannel = null
        currentPlayKind = "recording"
        vodPlaying = null
        recordingStatusText = null
        engine.playLocalHls(file, label = playerTitle)
        screen = Screen.PLAYER
    }

    /** Delete finished recordings older than the retention setting. */
    private fun deleteOldRecordings() {
        lifecycleScope.launch(Dispatchers.IO) {
            val deleted = recordingManager.deleteOldRecordings()
            withContext(Dispatchers.Main) {
                cleanupStatus = if (deleted == 0) {
                    "No recordings were old enough to delete."
                } else {
                    "Deleted $deleted old recording(s)."
                }
                loadRecordings()
            }
        }
    }

    private fun removePlaylist(playlist: UserPlaylist) {
        lifecycleScope.launch(Dispatchers.IO) {
            cache.deletePlaylist(playlist.id)
            withContext(Dispatchers.Main) {
                playlistStatus = "Removed \"${playlist.name}\""
                loadPlaylists()
                localDataChanged("playlists")
            }
        }
    }

    /** Rename a playlist's display name (the URL / login underneath is
     * untouched). The rename is written to on-device SQLite first, then
     * the playlists reload — the new name shows on the playlist card,
     * the Home Services chip and the "Playlist · <name>" subtitles,
     * and survives a restart. */
    private fun renamePlaylist(playlist: UserPlaylist, name: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            cache.renamePlaylist(playlist.id, name)
            withContext(Dispatchers.Main) {
                playlistStatus = "Renamed to \"$name\""
                loadPlaylists()
                localDataChanged("playlists")
            }
        }
    }

    /** Move a playlist one step in the stored playlist order (delta -1 =
     * up, +1 = down): swap sort_order with the neighbouring playlist.
     * getPlaylists() returns sort_order ASC, so the list, the Home
     * Services row and the merged playlist-channel order all follow the
     * move immediately, and it survives a restart. */
    private fun movePlaylist(playlist: UserPlaylist, delta: Int) {
        val index = userPlaylists.indexOfFirst { it.id == playlist.id }
        val otherIndex = index + delta
        if (index < 0 || otherIndex < 0 || otherIndex > userPlaylists.lastIndex) return
        val other = userPlaylists[otherIndex]
        lifecycleScope.launch(Dispatchers.IO) {
            cache.swapPlaylistOrder(playlist.id, other.id)
            withContext(Dispatchers.Main) {
                loadPlaylists()
                localDataChanged("playlists")
            }
        }
    }

    // ------------------------------------------------------- backup / restore

    private fun exportBackupTo(uri: Uri) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val snapshot = settingsStore.snapshotSettings()
                val text = BackupManager.buildBackup(snapshot, prefs)
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(text.toByteArray(Charsets.UTF_8))
                } ?: throw IllegalStateException("Could not open the chosen file")
                withContext(Dispatchers.Main) {
                    backupBusy = false
                    backupStatus = "Backup exported."
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    backupBusy = false
                    backupStatus = "Export failed: ${e.message ?: e.javaClass.simpleName}"
                }
            }
        }
    }

    private fun importBackupFrom(uri: Uri) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val text = contentResolver.openInputStream(uri)?.use { input ->
                    input.readBytes().toString(Charsets.UTF_8)
                } ?: throw IllegalStateException("Could not open the chosen file")
                val parsed = BackupManager.parseBackup(text).getOrThrow()
                parsed.settings?.let { settingsStore.restoreSettings(it) }
                cache.replaceChannelPrefs(
                    parsed.channelPrefs.map {
                        ChannelPrefs(
                            channelId = it.channelId,
                            favorite = it.favorite,
                            hidden = it.hidden,
                            displayName = it.displayName,
                            sortOrder = it.sortOrder
                        )
                    }
                )
                withContext(Dispatchers.Main) {
                    backupBusy = false
                    backupStatus = "Backup restored — ${parsed.channelPrefs.size} " +
                        "channel setting(s) applied. Your PIN and playlists were " +
                        "not part of the backup."
                    reloadPrefs()
                    localDataChanged("favourites")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    backupBusy = false
                    backupStatus = "Import failed: ${e.message ?: e.javaClass.simpleName}"
                }
            }
        }
    }

    // ------------------------------------------------------------- updates

    /** Quiet check on launch: the Updates screen shows the result. */
    private fun checkForUpdatesQuietly() {
        lifecycleScope.launch {
            when (val check = updateManager.checkForUpdate(BuildConfig.VERSION_CODE)) {
                is UpdateCheck.Unavailable -> {
                    updateCheckStatus = "Couldn't check for updates (${check.reason})"
                    updateAvailable = null
                }
                is UpdateCheck.UpToDate -> {
                    updateCheckStatus = "You are up to date " +
                        "(${check.descriptor.version ?: "unknown version"})"
                    updateAvailable = null
                }
                is UpdateCheck.Available -> {
                    updateCheckStatus = "An update is available"
                    updateAvailable = check.descriptor
                }
            }
        }
    }

    private fun checkForUpdates() {
        updateBusy = true
        updateCheckStatus = "Checking for updates…"
        updateAvailable = null
        updateDownloadStatus = null
        updateInstallReady = false
        lifecycleScope.launch {
            when (val check = updateManager.checkForUpdate(BuildConfig.VERSION_CODE)) {
                is UpdateCheck.Unavailable -> {
                    updateCheckStatus = "Couldn't check for updates (${check.reason})"
                    updateAvailable = null
                }
                is UpdateCheck.UpToDate -> {
                    updateCheckStatus = "You are up to date " +
                        "(${check.descriptor.version ?: "unknown version"})"
                    updateAvailable = null
                }
                is UpdateCheck.Available -> {
                    updateCheckStatus = "An update is available"
                    updateAvailable = check.descriptor
                }
            }
            updateBusy = false
        }
    }

    private fun downloadUpdate() {
        val descriptor = updateAvailable ?: return
        updateBusy = true
        updateDownloadProgress = 0
        updateDownloadStatus = null
        updateInstallReady = false
        lifecycleScope.launch {
            when (val result = updateManager.downloadAndValidate(descriptor) { progress ->
                updateDownloadProgress = progress
            }) {
                is ca.goattees.northstream.data.DownloadResult.Ready -> {
                    updateFile = result.file
                    updateDownloadProgress = 100
                    updateDownloadStatus = "Download verified — ready to install."
                    updateInstallReady = true
                }
                is ca.goattees.northstream.data.DownloadResult.Failed -> {
                    updateDownloadProgress = null
                    updateDownloadStatus = result.reason
                    updateInstallReady = false
                }
            }
            updateBusy = false
        }
    }

    // ------------------------------------------------------- channel management

    /** Settings section id → screen, shared by the Settings hub and the
     * guide's right side menu (same mapping, one place). */
    private fun screenForSettingsSection(id: String): Screen = when (id) {
        "appearance" -> Screen.SET_APPEARANCE
        "playback" -> Screen.SET_PLAYBACK
        "guide" -> Screen.SET_GUIDE
        "reminders" -> Screen.REMINDERS
        "recordings" -> Screen.RECORDINGS
        "playlists" -> Screen.SET_PLAYLISTS
        "channels" -> Screen.MANAGE
        "sources" -> Screen.SET_SOURCES
        "parental" -> Screen.SET_PARENTAL
        "vpn" -> Screen.SET_VPN
        "startup" -> Screen.SET_STARTUP
        "backup" -> Screen.SET_BACKUP
        "updates" -> Screen.SET_UPDATES
        "about" -> Screen.SET_ABOUT
        "companion" -> Screen.SET_COMPANION
        "premium" -> Screen.SET_PREMIUM
        "diagnostics" -> Screen.DIAGNOSTICS
        else -> Screen.SETTINGS
    }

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
     * hidden by a source toggle). Playlist channels are never hidden
     * by a source toggle (they are the user's own). */
    private fun isSourceAllowed(channel: Channel, disabled: Set<Int>): Boolean {
        if (disabled.isEmpty()) return true
        if (channel.isUserPlaylist) return true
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
    private fun categoryGroups(visible: List<Channel>): List<ca.goattees.northstream.ui.CategoryGroup> =
        visible.groupBy { channel ->
            channel.categories?.firstOrNull()?.takeIf { it.isNotBlank() }
                ?.replaceFirstChar { it.uppercaseChar() } ?: "Other"
        }.map { (label, list) -> ca.goattees.northstream.ui.CategoryGroup(label, list) }
            .sortedBy { it.label }

    /** True when the channel belongs to the Services filter label. */
    private fun serviceMatches(channel: Channel, service: String): Boolean =
        if (channel.isUserPlaylist) {
            channel.playlistName == service
        } else {
            channel.streams.any { friendlySourceName(it.source_name) == service }
        }

    /** Search across name, category and network (case-insensitive). */
    private fun searchChannels(query: String, pool: List<Channel>): List<Channel> {
        val needle = query.trim().lowercase(Locale.getDefault())
        if (needle.isEmpty()) return emptyList()
        return pool.filter { channel ->
            displayName(channel).lowercase(Locale.getDefault()).contains(needle) ||
                channel.name.lowercase(Locale.getDefault()).contains(needle) ||
                (channel.network?.lowercase(Locale.getDefault())?.contains(needle) == true) ||
                (channel.categories?.any {
                    it.lowercase(Locale.getDefault()).contains(needle)
                } == true)
        }
    }

    private fun reloadPrefs() {
        lifecycleScope.launch(Dispatchers.IO) {
            val loaded = cache.getChannelPrefs()
            withContext(Dispatchers.Main) { prefs = loaded }
        }
    }

    // ------------------------------------------------------ cloud sync (v0.8.0)

    /** Mark one syncable data type as locally changed, and ask the Pro
     * provider to upload it (debounced; a no-op without a licence). */
    private fun localDataChanged(type: String) {
        lifecycleScope.launch { settingsStore.markSyncDirty(type) }
        ProBridge.requestSync()
    }

    /** The Pro provider's window into this activity's local data.
     * Applies are last-write-wins at the provider level (only newer
     * server data reaches here) and always DB-first. Playlist
     * matching is by (kind, url): credentials and channel rows are
     * never replaced by sync — only name/order change, and an
     * Xtream/Stalker playlist restored from the server waits for the
     * owner to sign in again on this device before its channels come
     * back. */
    private val tvSyncLocalData = object : SyncLocalData {
        override suspend fun readFavourites(): FavouritesPayload =
            withContext(Dispatchers.IO) {
                FavouritesPayload(
                    cache.getChannelPrefs().values.map {
                        ChannelPrefSync(
                            it.channelId, it.favorite, it.hidden,
                            it.displayName, it.sortOrder
                        )
                    }
                )
            }

        override suspend fun applyFavourites(payload: FavouritesPayload) {
            withContext(Dispatchers.IO) {
                cache.replaceChannelPrefs(
                    payload.prefs.map {
                        ChannelPrefs(
                            channelId = it.channel_id,
                            favorite = it.favorite,
                            hidden = it.hidden,
                            displayName = it.display_name,
                            sortOrder = it.sort_order
                        )
                    }
                )
            }
            reloadPrefs()
        }

        override suspend fun readPlaylists(): PlaylistsPayload =
            withContext(Dispatchers.IO) {
                PlaylistsPayload(
                    cache.getPlaylists().map {
                        PlaylistSyncItem(it.name, it.kind, it.url, it.sortOrder)
                    }
                )
            }

        override suspend fun applyPlaylists(payload: PlaylistsPayload) {
            withContext(Dispatchers.IO) {
                val local = cache.getPlaylists()
                val serverKeys = payload.playlists.map { it.kind to it.url }.toSet()
                for (p in local) {
                    if ((p.kind to p.url) !in serverKeys) {
                        cache.deletePlaylist(p.id)
                    }
                }
                for (item in payload.playlists) {
                    val match = cache.getPlaylists().firstOrNull {
                        it.kind == item.kind && it.url == item.url
                    }
                    if (match != null) {
                        if (match.name != item.name) {
                            cache.renamePlaylist(match.id, item.name)
                        }
                        if (match.sortOrder != item.sort_order) {
                            cache.setPlaylistOrder(match.id, item.sort_order)
                        }
                    } else {
                        val id = cache.addPlaylist(
                            item.name, item.kind, item.url, null, null
                        )
                        if (item.kind == "m3u") {
                            withContext(Dispatchers.Main) {
                                refreshPlaylist(
                                    UserPlaylist(
                                        id.toInt(), item.name, item.kind, item.url
                                    )
                                )
                            }
                        } else {
                            cache.updatePlaylistMeta(
                                id.toInt(), 0, System.currentTimeMillis(),
                                "Sign in again on this device to restore channels."
                            )
                        }
                    }
                }
            }
            withContext(Dispatchers.Main) { loadPlaylists() }
        }

        override suspend fun readSettings(): SettingsSnapshot =
            settingsStore.snapshotSettings()

        override suspend fun applySettings(snapshot: SettingsSnapshot) {
            // markDirty=false: this copy came DOWN from the server;
            // stamping it dirty would bounce it straight back up.
            settingsStore.restoreSettings(snapshot, markDirty = false)
        }

        override suspend fun readVodPositions(): VodPositionsPayload =
            withContext(Dispatchers.IO) {
                VodPositionsPayload(
                    cache.getVodPositions().values.map {
                        VodPositionSync(it.identifier, it.positionMs, it.durationMs, it.updatedMs)
                    }
                )
            }

        override suspend fun applyVodPositions(payload: VodPositionsPayload) {
            withContext(Dispatchers.IO) {
                cache.replaceVodPositions(
                    payload.positions.map {
                        VodPosition(
                            it.identifier, it.position_ms, it.duration_ms,
                            System.currentTimeMillis()
                        )
                    }
                )
            }
            loadVodPositions()
        }

        override suspend fun localUpdatedAt(type: SyncType): Long =
            settingsStore.syncDirtyMs(type.id)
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
                localDataChanged("favourites")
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
                localDataChanged("favourites")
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
                localDataChanged("favourites")
            }
        }
    }

    /** Move a channel one step in the Manage list (delta -1 = up, +1 = down). */
    private fun moveChannel(channel: Channel, delta: Int) {
        val ordered = orderedChannels(channels + playlistChannels)
        val index = ordered.indexOfFirst { it.id == channel.id }
        val otherIndex = index + delta
        if (index < 0 || otherIndex < 0 || otherIndex > ordered.lastIndex) return
        val other = ordered[otherIndex]
        lifecycleScope.launch(Dispatchers.IO) {
            cache.swapSortOrder(channel.id, other.id)
            val loaded = cache.getChannelPrefs()
            withContext(Dispatchers.Main) {
                prefs = loaded
                localDataChanged("favourites")
            }
        }
    }

    /** Move a favourite one step WITHIN the favourites order (delta -1 =
     * up, +1 = down). The favourites order is the stored channel sort
     * order, so this swaps sort_order with the nearest favourite
     * neighbour — not with the neighbour in the full list, which might
     * not be a favourite and would leave the row visibly unchanged.
     * Both neighbours are favourites, so both have pref rows and the
     * swap always applies; the row and the guide's Favourites view
     * recompute from prefs, so the move shows immediately and survives
     * a restart (SQLite, like every other pref write here). */
    private fun moveFavorite(channel: Channel, delta: Int) {
        lifecycleScope.launch {
            val disabled = runCatching {
                settingsStore.disabledSourceIds.first()
            }.getOrDefault(emptySet())
            val favs = visibleChannels(channels + playlistChannels, disabled)
                .filter { isFavorite(it) }
            val index = favs.indexOfFirst { it.id == channel.id }
            val otherIndex = index + delta
            if (index < 0 || otherIndex < 0 || otherIndex > favs.lastIndex) return@launch
            val other = favs[otherIndex]
            lifecycleScope.launch(Dispatchers.IO) {
                cache.swapSortOrder(channel.id, other.id)
                val loaded = cache.getChannelPrefs()
                withContext(Dispatchers.Main) {
                    prefs = loaded
                    localDataChanged("favourites")
                }
            }
        }
    }

    // -------------------------------------------------------- playback state

    /** Play a channel, honouring the parental PIN lock. */
    private fun tryPlayChannel(channel: Channel) {
        lifecycleScope.launch {
            val pin = runCatching {
                settingsStore.parentalPinHash.first()
            }.getOrNull()
            if (pin == null) {
                playChannel(channel)
                return@launch
            }
            val lockedCats = runCatching {
                settingsStore.lockedCategories.first()
            }.getOrDefault(emptySet())
            val lockedIds = runCatching {
                settingsStore.lockedChannelIds.first()
            }.getOrDefault(emptySet())
            val channelLocked = channel.id in lockedIds ||
                (channel.categories?.any { it.trim() in lockedCats } == true)
            if (!channelLocked) {
                playChannel(channel)
            } else {
                pendingChannel = channel
                pinGateError = null
                screen = Screen.PIN_GATE
            }
        }
    }

    private fun playChannel(channel: Channel) {
        val streams = channel.streams.filter { it.url.isNotEmpty() }
        if (streams.isEmpty()) return
        // Stalker channels carry no stored URL — the portal only hands
        // out temporary links, resolved here at play time.
        val first = streams.first()
        if (first.url.startsWith("stalker:")) {
            resolveAndPlayStalker(channel, first.url.removePrefix("stalker:"), null)
            return
        }
        playerTitle = displayName(channel)
        playerReturnScreen = Screen.GUIDE
        currentPlayChannel = channel
        currentPlayKind = "channel"
        vodPlaying = null
        recordingStatusText = null
        engine.playChannel(streams, label = displayName(channel))
        lifecycleScope.launch {
            val aspect = runCatching {
                settingsStore.aspectMode.first()
            }.getOrDefault(AspectMode.DEFAULT)
            val speed = runCatching {
                settingsStore.playbackSpeed.first()
            }.getOrDefault(1.0f)
            applyPlaybackSettings(aspect, speed)
        }
        screen = Screen.PLAYER
        startTimeshiftForCurrentChannel()
    }

    /** Leave the player: stop playback and return where it started.
     * Shared by the player's own Back and the companion remote's
     * stop / back / home commands — one path, not two. */
    private fun exitPlayer() {
        saveVodPosition()
        recordingManager.stopTimeshift()
        isTimeshifted = false
        playingTimeshiftLocal = false
        pauseWallMs = 0L
        engine.stop()
        clearPlaybackState()
        vodPlaying = null
        screen = playerReturnScreen
    }

    // ------------------------------------------- companion phone remote

    /** The TV's Wi-Fi IPv4 address for the Companion screen (first
     * non-loopback IPv4 interface), or null when it cannot be found. */
    private fun localWifiIpAddress(): String? = try {
        NetworkInterface.getNetworkInterfaces().toList()
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { !it.isLoopbackAddress && it is Inet4Address }
            ?.hostAddress
    } catch (e: Exception) {
        null
    }

    /** Device volume (Fire TV volume) for the remote's volume keys.
     * Mute toggles via ADJUST_MUTE. */
    private fun adjustTvVolume(direction: Int) {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(
            AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI
        )
    }

    /** Remote "back": leave the player, step out of a settings page,
     * or go home. Already on the home screen is an honest failure,
     * not a silent no-op. */
    private fun companionBack(): CompanionServer.Outcome {
        return when (screen) {
            Screen.PLAYER -> {
                exitPlayer()
                CompanionServer.Outcome.ok()
            }
            Screen.SET_APPEARANCE, Screen.SET_PLAYBACK, Screen.SET_GUIDE,
            Screen.SET_PLAYLISTS, Screen.SET_SOURCES, Screen.SET_PARENTAL,
            Screen.SET_VPN, Screen.SET_STARTUP, Screen.SET_BACKUP,
            Screen.SET_UPDATES, Screen.SET_ABOUT, Screen.SET_COMPANION,
            Screen.DIAGNOSTICS -> {
                screen = Screen.SETTINGS
                CompanionServer.Outcome.ok()
            }
            Screen.GUIDE ->
                CompanionServer.Outcome.fail("Already on the home screen.")
            else -> {
                screen = Screen.GUIDE
                CompanionServer.Outcome.ok()
            }
        }
    }

    /** Remote "home": stop playback if playing, then the guide. */
    private fun companionGoHome(): CompanionServer.Outcome {
        if (screen == Screen.PLAYER) exitPlayer() else screen = Screen.GUIDE
        return CompanionServer.Outcome.ok()
    }

    /** Remote play_channel: the same channel lookup and parental-PIN
     * gate as a tap on the TV — a locked channel fails honestly
     * instead of opening the PIN screen the phone cannot answer. */
    private suspend fun companionPlayChannel(channelId: Int): CompanionServer.Outcome {
        val channel = (channels + playlistChannels)
            .firstOrNull { it.id == channelId }
            ?: return CompanionServer.Outcome.fail(
                "No channel with id $channelId on this TV."
            )
        val pin = runCatching { settingsStore.parentalPinHash.first() }.getOrNull()
        if (pin != null) {
            val lockedCats = runCatching {
                settingsStore.lockedCategories.first()
            }.getOrDefault(emptySet())
            val lockedIds = runCatching {
                settingsStore.lockedChannelIds.first()
            }.getOrDefault(emptySet())
            val locked = channel.id in lockedIds ||
                (channel.categories?.any { it.trim() in lockedCats } == true)
            if (locked) {
                return CompanionServer.Outcome.fail(
                    "That channel is locked by the parental PIN."
                )
            }
        }
        withContext(Dispatchers.Main) { playChannel(channel) }
        return CompanionServer.Outcome.ok()
    }

    /** Remote set_search_text: fills the TV's search field with the
     * phone's typed text and opens the search screen. */
    private suspend fun companionSetSearchText(text: String): CompanionServer.Outcome {
        val clean = text.trim()
        if (clean.isEmpty()) {
            return CompanionServer.Outcome.fail("Empty search text.")
        }
        val disabled = runCatching {
            settingsStore.disabledSourceIds.first()
        }.getOrDefault(emptySet())
        searchQuery = clean
        searchResults = searchChannels(
            clean, visibleChannels(channels + playlistChannels, disabled)
        )
        screen = Screen.SEARCH
        return CompanionServer.Outcome.ok()
    }

    /** Remote current_channel query: what is playing right now. */
    private fun companionCurrentChannel(): CompanionServer.Outcome {
        val channel = currentPlayChannel
        val data = buildMap<String, kotlinx.serialization.json.JsonElement> {
            put("playing", JsonPrimitive(engine.isPlayingNow))
            if (channel != null) put("channelId", JsonPrimitive(channel.id))
            put(
                "channelName",
                JsonPrimitive(channel?.let { displayName(it) } ?: playerTitle)
            )
            put("kind", JsonPrimitive(currentPlayKind))
        }
        return CompanionServer.Outcome.ok(data)
    }

    /** Remote favourites query: the TV's favourite channels, with the
     * local display names the TV itself shows. */
    private suspend fun companionFavourites(): CompanionServer.Outcome {
        val favIds = withContext(Dispatchers.IO) {
            cache.getChannelPrefs().filter { it.value.favorite }.keys
        }
        val array = buildJsonArray {
            (channels + playlistChannels)
                .filter { it.id in favIds }
                .forEach { channel ->
                    add(
                        kotlinx.serialization.json.buildJsonObject {
                            put("id", channel.id)
                            put("name", displayName(channel))
                        }
                    )
                }
        }
        return CompanionServer.Outcome.ok(mapOf("favourites" to array))
    }

    /** Start the time-shift ring buffer for the channel now playing
     * (best-effort: an encrypted / non-HLS stream simply gets no
     * buffer, and pausing stays a plain pause). */
    private fun startTimeshiftForCurrentChannel() {
        val channel = currentPlayChannel ?: return
        lifecycleScope.launch(Dispatchers.IO) {
            val url = engine.currentStreamUrl ?: return@launch
            val ok = recordingManager.startTimeshift(
                channel.id, url,
                engine.currentStreamReferrer, engine.currentStreamUserAgent
            )
            withContext(Dispatchers.Main) { isTimeshifted = ok }
        }
    }

    /** Apply the persisted aspect mode + playback speed to the engine. */
    private fun applyPlaybackSettings(aspect: AspectMode, speed: Float) {
        engine.setAspectMode(aspect)
        engine.setPlaybackSpeed(speed)
    }

    private fun savePlaybackState() {
        // Local playback (a recording or the time-shift buffer) is
        // never saved/restored — the Recordings screen is its entry
        // point, and the buffer is gone after onStop anyway.
        if (engine.isLocalPlayback) {
            clearPlaybackState()
            return
        }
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
