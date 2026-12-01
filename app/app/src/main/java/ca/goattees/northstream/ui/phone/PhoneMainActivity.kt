package ca.goattees.northstream.ui.phone

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import ca.goattees.northstream.BuildConfig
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
import ca.goattees.northstream.data.ProBridge
import ca.goattees.northstream.proapi.ChannelPrefSync
import ca.goattees.northstream.proapi.FavouritesPayload
import ca.goattees.northstream.proapi.PlaylistSyncItem
import ca.goattees.northstream.proapi.PlaylistsPayload
import ca.goattees.northstream.proapi.SettingsSnapshot
import ca.goattees.northstream.proapi.SyncLocalData
import ca.goattees.northstream.proapi.SyncType
import ca.goattees.northstream.proapi.VodPositionSync
import ca.goattees.northstream.proapi.VodPositionsPayload
import ca.goattees.northstream.data.DiagnosticEntry
import ca.goattees.northstream.data.DownloadResult
import ca.goattees.northstream.data.GuideChannel
import ca.goattees.northstream.data.GuideProgramme
import ca.goattees.northstream.data.PlaylistChannel
import ca.goattees.northstream.data.PlaylistStore
import ca.goattees.northstream.data.Reminder
import ca.goattees.northstream.data.ReminderAlarms
import ca.goattees.northstream.data.SettingsStore
import ca.goattees.northstream.data.SourceInfo
import ca.goattees.northstream.data.StreamInfo
import ca.goattees.northstream.data.UpdateCheck
import ca.goattees.northstream.data.UpdateManager
import ca.goattees.northstream.data.UserPlaylist
import ca.goattees.northstream.data.VodPosition
import ca.goattees.northstream.data.hashPin
import ca.goattees.northstream.playback.BufferProfile
import ca.goattees.northstream.playback.PlaybackEngine
import ca.goattees.northstream.ui.friendlySourceName
import androidx.media3.common.MimeTypes
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Phone screens (v0.7.0). The bottom tabs are Channels / Guide /
 * Movies / Settings; the player, the PIN gate and the settings
 * sub-screens replace the tab content. Back always steps out one
 * level — it never quits the app from a sub-screen.
 */
enum class PhoneScreen {
    CHANNELS, GUIDE, VOD, SETTINGS, PLAYER,
    PLAYLISTS, REMINDERS,
    SET_PLAYBACK, SET_GUIDE, SET_PARENTAL, SET_BACKUP, SET_UPDATES,
    SET_ABOUT, SET_DIAGNOSTICS, SET_PREMIUM, PIN_GATE
}

/**
 * All phone state + logic, in one place so the tab screens (separate
 * files) each take a single `state` parameter. Every data/playback
 * call reuses the TV layer directly — ApiClient, ChannelCache,
 * PlaylistStore, ArchiveClient, Catchup, SettingsStore, BackupManager,
 * UpdateManager, ReminderAlarms, PlaybackEngine — same package, no
 * duplication, no refactor of those files.
 *
 * NOT in the phone app (v0.7.0, stated in Settings → About and in
 * the ledger): recording/DVR, MultiView, the Companion server
 * (TV-side only — this activity never starts it), VPN monitor.
 */
class PhoneState(val context: Context, val scope: CoroutineScope) {

    val apiClient = ApiClient()
    val cache = ChannelCache(context.applicationContext)
    val playlistStore = PlaylistStore(cache)
    val settingsStore = SettingsStore(context.applicationContext)
    val archiveClient = ArchiveClient()
    val updateManager = UpdateManager(context.applicationContext)
    val engine = PlaybackEngine(context.applicationContext, cache, BufferProfile.DEFAULT)

    private val playbackPrefs: SharedPreferences =
        context.getSharedPreferences("phone_playback", Context.MODE_PRIVATE)

    var screen by mutableStateOf(PhoneScreen.CHANNELS)
    var channels by mutableStateOf<List<Channel>>(emptyList())
    var playlistChannels by mutableStateOf<List<Channel>>(emptyList())
    var userPlaylists by mutableStateOf<List<UserPlaylist>>(emptyList())
    var guide by mutableStateOf<List<GuideChannel>>(emptyList())
    var guideStatus by mutableStateOf<String?>(null)
    var sources by mutableStateOf<List<SourceInfo>>(emptyList())
    var sourcesStatus by mutableStateOf("Sources not fetched yet")
    var prefs by mutableStateOf<Map<Int, ChannelPrefs>>(emptyMap())
    var backendStatus by mutableStateOf("Connecting to backend…")
    var isCachedData by mutableStateOf(false)
    var cacheAgeText by mutableStateOf<String?>(null)
    var backendVersionText by mutableStateOf("unknown")
    var diagnostics by mutableStateOf<List<DiagnosticEntry>>(emptyList())

    var playerTitle by mutableStateOf("North Streams")
    var playerReturnScreen by mutableStateOf(PhoneScreen.CHANNELS)
    var currentPlayChannel by mutableStateOf<Channel?>(null)
    var currentPlayKind by mutableStateOf("channel")
    var vodPlaying by mutableStateOf<ArchiveMovie?>(null)

    // Channels tab.
    var searchQuery by mutableStateOf("")
    var selectedService by mutableStateOf<String?>(null)
    var favOnly by mutableStateOf(false)
    var channelOptionsChannel by mutableStateOf<Channel?>(null)
    var renameText by mutableStateOf("")

    // Guide tab.
    var guideQuery by mutableStateOf("")
    var guideExpandedChannelId by mutableStateOf<Int?>(null)
    var programmeDialog by mutableStateOf<Pair<Channel, GuideProgramme>?>(null)

    // PIN gate.
    var pendingChannel by mutableStateOf<Channel?>(null)
    var pinGateError by mutableStateOf<String?>(null)
    var pinReturnScreen by mutableStateOf(PhoneScreen.CHANNELS)

    // Playlists screen.
    var playlistStatus by mutableStateOf<String?>(null)
    var playlistBusy by mutableStateOf(false)
    var playlistsReturnScreen by mutableStateOf(PhoneScreen.CHANNELS)

    // Reminders.
    var reminders by mutableStateOf<List<Reminder>>(emptyList())
    var reminderAlert by mutableStateOf<Reminder?>(null)
    var reminderAlertWasAway by mutableStateOf(false)
    var appForeground by mutableStateOf(false)

    // Playlist channel lookup (catch-up + Stalker resolution).
    var playlistChannelById by mutableStateOf<Map<Int, PlaylistChannel>>(emptyMap())
    var playlistById by mutableStateOf<Map<Int, UserPlaylist>>(emptyMap())

    // VOD.
    var vodTab by mutableStateOf("movies")
    var vodQuery by mutableStateOf("")
    var vodMovies by mutableStateOf<List<ArchiveMovie>>(emptyList())
    var vodStatus by mutableStateOf<String?>(null)
    var vodBusy by mutableStateOf(false)
    var vodLoaded by mutableStateOf(false)
    var vodSelected by mutableStateOf<ArchiveMovie?>(null)
    var vodPlayUrl by mutableStateOf<String?>(null)
    var vodDetail by mutableStateOf<String?>(null)
    var vodPoster by mutableStateOf<android.graphics.Bitmap?>(null)
    var vodPosters by mutableStateOf<Map<String, android.graphics.Bitmap>>(emptyMap())
    var seriesQuery by mutableStateOf("")
    var seriesGroups by mutableStateOf<List<ArchiveSeriesGroup>>(emptyList())
    var seriesUngrouped by mutableStateOf<List<ArchiveMovie>>(emptyList())
    var seriesStatus by mutableStateOf<String?>(null)
    var seriesBusy by mutableStateOf(false)
    var seriesLoaded by mutableStateOf(false)
    var seriesTotalFound by mutableStateOf(0)
    var seriesPartial by mutableStateOf(false)
    var selectedSeries by mutableStateOf<ArchiveSeriesGroup?>(null)
    var vodPositions by mutableStateOf<Map<String, VodPosition>>(emptyMap())
    var vodSelectedResumeMs by mutableStateOf<Long?>(null)
    var vodSelectedEpisodeLabel by mutableStateOf<String?>(null)

    // Backup.
    var backupStatus by mutableStateOf<String?>(null)
    var backupBusy by mutableStateOf(false)

    // Updates.
    var updateCheckStatus by mutableStateOf("Not checked yet")
    var updateAvailable by mutableStateOf<ca.goattees.northstream.data.VersionDescriptor?>(null)
    var updateDownloadProgress by mutableStateOf<Int?>(null)
    var updateDownloadStatus by mutableStateOf<String?>(null)
    var updateInstallReady by mutableStateOf(false)
    var updateBusy by mutableStateOf(false)
    var updateFile: File? = null

    fun start() {
        scope.launch {
            settingsStore.bufferProfile.collect { profile ->
                engine.applyBufferProfile(profile)
            }
        }
        scope.launch {
            settingsStore.decoderFallback.collect { enabled ->
                engine.applyDecoderFallback(enabled)
            }
        }
        // Reminder checker (v0.5.0, same 15 s foreground poll as the
        // TV): fires due reminders as an in-app alert while the app
        // is open. Background delivery is best-effort via the alarm
        // (ReminderAlarms) and is labelled so in Settings → Reminders.
        scope.launch {
            while (isActive) {
                delay(15_000L)
                checkDueReminders()
            }
        }
        loadPlaylists()
        loadReminders()
        loadVodPositions()
        refreshChannels()
        checkForUpdatesQuietly()
    }

    // ------------------------------------------------------------ data fetch

    fun refreshChannels() {
        scope.launch {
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
     * TV guide: fetch now-60min to now+<guide hours> right after the
     * channels load, in batches of 250 channels (same as the TV —
     * the full window holds ~11,500 programmes, over the API's
     * 10,000-programme cap). Only catalogue channels are fetched
     * (playlist channels have no guide).
     */
    fun refreshGuide() {
        scope.launch {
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
        }
    }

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

    private fun useCache(reason: String) {
        val cached = cache.getCachedChannels()
        channels = cached
        reloadPrefs()
        val cacheTime = cache.getCacheTimeMs()
        isCachedData = cached.isNotEmpty()
        cacheAgeText = if (cacheTime > 0) formatAge(cacheTime) else null
        backendStatus = "Backend unavailable ($reason)"
    }

    fun formatAge(cachedAtMs: Long): String {
        val minutes = (System.currentTimeMillis() - cachedAtMs) / 60_000
        return when {
            minutes < 1 -> "just now"
            minutes < 60 -> "$minutes min ago"
            minutes < 60 * 24 -> "${minutes / 60} h ago"
            else -> "${minutes / (60 * 24)} d ago"
        }
    }

    fun loadDiagnostics() {
        scope.launch(Dispatchers.IO) {
            val loaded = cache.getDiagnostics()
            withContext(Dispatchers.Main) { diagnostics = loaded }
        }
    }

    // ------------------------------------------------------------ playlists

    fun loadPlaylists() {
        scope.launch(Dispatchers.IO) {
            val playlists = cache.getPlaylists()
            val chans = playlistStore.allPlaylistChannels()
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
                playlistChannels = chans
                playlistChannelById = byChannel
                playlistById = playlists.associateBy { it.id }
            }
        }
    }

    fun addM3uPlaylist(name: String, url: String) {
        playlistBusy = true
        playlistStatus = "Fetching playlist…"
        scope.launch(Dispatchers.IO) {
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

    fun addXtreamPlaylist(name: String, server: String, username: String, password: String) {
        playlistBusy = true
        playlistStatus = "Signing in to your server…"
        scope.launch(Dispatchers.IO) {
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

    fun addStalkerPlaylist(name: String, portal: String, mac: String, password: String) {
        playlistBusy = true
        playlistStatus = "Signing in to your portal…"
        scope.launch(Dispatchers.IO) {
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

    fun refreshPlaylist(playlist: UserPlaylist) {
        playlistBusy = true
        playlistStatus = "Refreshing \"${playlist.name}\"…"
        scope.launch(Dispatchers.IO) {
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
                        val password = cache.getPlaylistPassword(playlist.id) ?: ""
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

    fun deletePlaylist(playlist: UserPlaylist) {
        scope.launch(Dispatchers.IO) {
            cache.deletePlaylist(playlist.id)
            withContext(Dispatchers.Main) {
                playlistStatus = "Removed \"${playlist.name}\""
                loadPlaylists()
                localDataChanged("playlists")
            }
        }
    }

    fun renamePlaylist(playlist: UserPlaylist, name: String) {
        scope.launch(Dispatchers.IO) {
            cache.renamePlaylist(playlist.id, name)
            withContext(Dispatchers.Main) {
                loadPlaylists()
                localDataChanged("playlists")
            }
        }
    }

    fun movePlaylist(playlist: UserPlaylist, delta: Int) {
        val index = userPlaylists.indexOfFirst { it.id == playlist.id }
        val otherIndex = index + delta
        if (index < 0 || otherIndex < 0 || otherIndex > userPlaylists.lastIndex) return
        val other = userPlaylists[otherIndex]
        scope.launch(Dispatchers.IO) {
            cache.swapPlaylistOrder(playlist.id, other.id)
            withContext(Dispatchers.Main) {
                loadPlaylists()
                localDataChanged("playlists")
            }
        }
    }

    // ------------------------------------------------------------ playback

    /** Play a channel, honouring the parental PIN lock. */
    fun tryPlayChannel(channel: Channel, returnScreen: PhoneScreen = screen) {
        scope.launch {
            val pin = runCatching {
                settingsStore.parentalPinHash.first()
            }.getOrNull()
            if (pin == null) {
                playChannel(channel, returnScreen)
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
                playChannel(channel, returnScreen)
            } else {
                pendingChannel = channel
                pinGateError = null
                pinReturnScreen = returnScreen
                screen = PhoneScreen.PIN_GATE
            }
        }
    }

    fun playChannel(channel: Channel, returnScreen: PhoneScreen = screen) {
        val streams = channel.streams.filter { it.url.isNotEmpty() }
        if (streams.isEmpty()) return
        // Stalker channels carry no stored URL — the portal only hands
        // out temporary links, resolved here at play time.
        val first = streams.first()
        if (first.url.startsWith("stalker:")) {
            resolveAndPlayStalker(channel, first.url.removePrefix("stalker:"), null, returnScreen)
            return
        }
        playerTitle = displayName(channel)
        playerReturnScreen = returnScreen
        currentPlayChannel = channel
        currentPlayKind = "channel"
        vodPlaying = null
        engine.playChannel(streams, label = displayName(channel))
        applyPlaybackSettings()
        screen = PhoneScreen.PLAYER
    }

    /**
     * Resolve a Stalker channel's temporary link and play it (live, or
     * archive when `seriesStartSec` is set). The link is used at once
     * and never stored.
     */
    fun resolveAndPlayStalker(
        channel: Channel,
        cmd: String,
        seriesStartSec: Long?,
        returnScreen: PhoneScreen = screen,
        title: String? = null
    ) {
        val playlistId = PlaylistStore.playlistIdOfChannel(channel.id)
        val playlist = playlistId?.let { playlistById[it] }
        if (playlist == null || playlist.kind != "stalker") {
            guideStatus = "Could not play ${displayName(channel)}: portal login not found"
            return
        }
        playerTitle = title ?: displayName(channel)
        scope.launch(Dispatchers.IO) {
            try {
                val password = cache.getPlaylistPassword(playlist.id) ?: ""
                val url = playlistStore.resolveStalkerLink(
                    playlist.url, playlist.username ?: "", password,
                    cmd, seriesStartSec
                )
                withContext(Dispatchers.Main) {
                    playerReturnScreen = returnScreen
                    currentPlayChannel = channel
                    currentPlayKind = if (seriesStartSec != null) "catchup" else "channel"
                    vodPlaying = null
                    engine.play(url, label = playerTitle)
                    applyPlaybackSettings()
                    screen = PhoneScreen.PLAYER
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    guideStatus = "Could not play ${displayName(channel)}: " +
                        (e.message ?: e.javaClass.simpleName)
                }
            }
        }
    }

    /** The catch-up offer for one programme, or null when the provider
     * declared no archive for this channel. Catalogue channels never
     * have one — the shared backend carries no catch-up data. */
    fun catchupOfferFor(channel: Channel, programme: GuideProgramme): CatchupOffer? {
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
    fun playCatchup(channel: Channel, programme: GuideProgramme) {
        val offer = catchupOfferFor(channel, programme) ?: return
        playerTitle = "${programme.title} (from start)"
        when (offer) {
            is CatchupOffer.Url -> {
                playerReturnScreen = PhoneScreen.GUIDE
                currentPlayChannel = null
                currentPlayKind = "catchup"
                vodPlaying = null
                engine.playUrl(
                    offer.url,
                    offer.mimeType ?: MimeTypes.APPLICATION_M3U8,
                    label = playerTitle
                )
                applyPlaybackSettings()
                screen = PhoneScreen.PLAYER
            }
            is CatchupOffer.Xtream -> {
                val playlist = playlistById[offer.playlistId] ?: return
                scope.launch(Dispatchers.IO) {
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
                            playerReturnScreen = PhoneScreen.GUIDE
                            currentPlayChannel = null
                            currentPlayKind = "catchup"
                            vodPlaying = null
                            engine.playUrl(
                                url, MimeTypes.APPLICATION_M3U8, label = playerTitle
                            )
                            applyPlaybackSettings()
                            screen = PhoneScreen.PLAYER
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
                resolveAndPlayStalker(channel, cmd, offer.startSec, PhoneScreen.GUIDE, playerTitle)
            }
        }
    }

    private fun applyPlaybackSettings() {
        scope.launch {
            val aspect = runCatching {
                settingsStore.aspectMode.first()
            }.getOrDefault(AspectMode.DEFAULT)
            val speed = runCatching {
                settingsStore.playbackSpeed.first()
            }.getOrDefault(1.0f)
            engine.setAspectMode(aspect)
            engine.setPlaybackSpeed(speed)
        }
    }

    /** Leave the player: stop playback and return where it started. */
    fun exitPlayer() {
        saveVodPosition()
        engine.stop()
        clearPlaybackState()
        vodPlaying = null
        screen = playerReturnScreen
    }

    fun savePlaybackState() {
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
            .putString("url", url)
            .putString("referrer", engine.currentStreamReferrer)
            .putString("user_agent", engine.currentStreamUserAgent)
            .putLong("position", engine.currentPositionMs)
            .putBoolean("playing", engine.isPlayingNow)
            .putString(
                "screen",
                if (screen == PhoneScreen.PLAYER) "player" else "home"
            )
            .apply()
    }

    fun clearPlaybackState() {
        playbackPrefs.edit().clear().apply()
    }

    fun restorePlaybackState() {
        val url = playbackPrefs.getString("url", null) ?: return
        engine.restoreAfterStop(
            url,
            playbackPrefs.getLong("position", 0L),
            playbackPrefs.getBoolean("playing", false),
            playbackPrefs.getString("referrer", null),
            playbackPrefs.getString("user_agent", null)
        )
        if (playbackPrefs.getString("screen", "home") == "player") {
            screen = PhoneScreen.PLAYER
        }
    }

    // ------------------------------------------------------------ reminders

    fun loadReminders() {
        scope.launch(Dispatchers.IO) {
            val loaded = cache.getReminders()
            withContext(Dispatchers.Main) { reminders = loaded }
        }
    }

    fun setReminder(channel: Channel, programme: GuideProgramme) {
        scope.launch(Dispatchers.IO) {
            val id = cache.addReminder(
                channel.id,
                displayName(channel),
                programme.title,
                programme.start * 1_000,
                programme.stop * 1_000
            )
            val reminder = cache.getReminder(id.toInt())
            if (reminder != null) {
                ReminderAlarms.schedule(context.applicationContext, reminder)
            }
            val loaded = cache.getReminders()
            withContext(Dispatchers.Main) {
                reminders = loaded
                guideStatus = "Reminder set for \"${programme.title}\""
            }
        }
    }

    fun cancelReminder(reminder: Reminder) {
        scope.launch(Dispatchers.IO) {
            cache.deleteReminder(reminder.id)
            ReminderAlarms.cancel(context.applicationContext, reminder.id)
            val loaded = cache.getReminders()
            withContext(Dispatchers.Main) { reminders = loaded }
        }
    }

    fun acknowledgeReminder(reminder: Reminder) {
        scope.launch(Dispatchers.IO) {
            cache.acknowledgeReminder(reminder.id)
            val loaded = cache.getReminders()
            withContext(Dispatchers.Main) { reminders = loaded }
        }
    }

    /** Foreground poll: fire due reminders. Only shows the alert while
     * the app is in the foreground — a due reminder that arrives while
     * backgrounded stays fired-but-unacknowledged for the next resume. */
    fun checkDueReminders() {
        scope.launch(Dispatchers.IO) {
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
    fun checkAwayReminders() {
        scope.launch(Dispatchers.IO) {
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
    fun watchReminder(reminder: Reminder) {
        reminderAlert = null
        acknowledgeReminder(reminder)
        val channel = (channels + playlistChannels)
            .firstOrNull { it.id == reminder.channelId }
        if (channel != null) {
            tryPlayChannel(channel)
        } else {
            guideStatus = "That channel is no longer available"
            screen = PhoneScreen.GUIDE
        }
    }

    // ------------------------------------------------------------------ VOD

    fun loadVodMovies(query: String) {
        vodBusy = true
        vodStatus = "Loading films…"
        scope.launch(Dispatchers.IO) {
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

    fun selectVodMovie(movie: ArchiveMovie) {
        vodSelected = movie
        vodPlayUrl = null
        vodDetail = "Loading…"
        vodPoster = vodPosters[movie.identifier]
        vodSelectedResumeMs = vodPositions[movie.identifier]?.positionMs
        scope.launch(Dispatchers.IO) {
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

    fun selectVodEpisode(episode: ArchiveEpisode) {
        vodSelectedEpisodeLabel = "${episode.label} · ${episode.episodeTitle}"
        selectVodMovie(episode.movie)
    }

    /** Play the selected film / episode, resuming unless asked to start over. */
    fun playVodMovie(fromStart: Boolean) {
        val movie = vodSelected ?: return
        val url = vodPlayUrl ?: return
        val resumeMs = if (fromStart) 0L else (vodSelectedResumeMs ?: 0L)
        playerTitle = movie.title
        playerReturnScreen = PhoneScreen.VOD
        currentPlayChannel = null
        currentPlayKind = "vod"
        vodPlaying = movie
        engine.playUrl(url, MimeTypes.VIDEO_MP4, label = movie.title, startPositionMs = resumeMs)
        applyPlaybackSettings()
        screen = PhoneScreen.PLAYER
    }

    /** Save where VOD playback stopped. A position under 10 s is not
     * kept; within 30 s of the end the title counts as finished. */
    fun saveVodPosition() {
        val movie = vodPlaying ?: return
        val pos = engine.currentPositionMs
        val dur = engine.currentDurationMs
        if (pos < 10_000L) return
        scope.launch(Dispatchers.IO) {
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

    fun loadVodPositions() {
        scope.launch(Dispatchers.IO) {
            val loaded = cache.getVodPositions()
            withContext(Dispatchers.Main) { vodPositions = loaded }
        }
    }

    fun loadSeries(query: String) {
        seriesBusy = true
        seriesStatus = "Loading series…"
        scope.launch(Dispatchers.IO) {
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

    fun requestVodPoster(identifier: String) {
        if (vodPosters.containsKey(identifier)) return
        scope.launch(Dispatchers.IO) {
            val poster = archiveClient.fetchPoster(identifier) ?: return@launch
            withContext(Dispatchers.Main) {
                vodPosters = vodPosters + (identifier to poster)
            }
        }
    }

    // ------------------------------------------------------------- updates

    fun checkForUpdatesQuietly() {
        scope.launch {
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

    fun checkForUpdates() {
        updateBusy = true
        updateCheckStatus = "Checking for updates…"
        updateAvailable = null
        updateDownloadStatus = null
        updateInstallReady = false
        scope.launch {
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

    fun downloadUpdate() {
        val descriptor = updateAvailable ?: return
        updateBusy = true
        updateDownloadProgress = 0
        updateDownloadStatus = null
        updateInstallReady = false
        scope.launch {
            when (val result = updateManager.downloadAndValidate(descriptor) { progress ->
                updateDownloadProgress = progress
            }) {
                is DownloadResult.Ready -> {
                    updateFile = result.file
                    updateDownloadProgress = 100
                    updateDownloadStatus = "Download verified — ready to install."
                    updateInstallReady = true
                }
                is DownloadResult.Failed -> {
                    updateDownloadProgress = null
                    updateDownloadStatus = result.reason
                    updateInstallReady = false
                }
            }
            updateBusy = false
        }
    }

    fun installUpdateIntent(): Intent? {
        val file = updateFile ?: return null
        return updateManager.installIntent(file)
    }

    // -------------------------------------------------------------- backup

    fun exportBackupTo(uri: Uri) {
        scope.launch(Dispatchers.IO) {
            try {
                val snapshot = settingsStore.snapshotSettings()
                val text = BackupManager.buildBackup(snapshot, prefs)
                context.contentResolver.openOutputStream(uri)?.use { out ->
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

    fun importBackupFrom(uri: Uri) {
        scope.launch(Dispatchers.IO) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.use { input ->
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

    // ------------------------------------------------------- channel prefs

    fun displayName(channel: Channel): String =
        prefs[channel.id]?.displayName?.takeIf { it.isNotBlank() }
            ?: channel.name.ifEmpty { "Channel ${channel.id}" }

    fun isFavorite(channel: Channel): Boolean =
        prefs[channel.id]?.favorite == true

    fun isHidden(channel: Channel): Boolean =
        prefs[channel.id]?.hidden == true

    fun isLocked(channel: Channel, pinHash: String?, lockedCats: Set<String>, lockedIds: Set<Int>): Boolean {
        if (pinHash == null) return false
        return channel.id in lockedIds ||
            (channel.categories?.any { it.trim() in lockedCats } == true)
    }

    /** Visible list: not hidden, source allowed, in the user's order. */
    fun visibleChannels(all: List<Channel>, disabled: Set<Int>): List<Channel> =
        all.withIndex()
            .filter { (_, channel) -> !isHidden(channel) && isSourceAllowed(channel, disabled) }
            .sortedBy { (index, channel) ->
                prefs[channel.id]?.sortOrder ?: (10_000 + index)
            }
            .map { it.value }

    private fun isSourceAllowed(channel: Channel, disabled: Set<Int>): Boolean {
        if (disabled.isEmpty()) return true
        if (channel.isUserPlaylist) return true
        val streamSources = channel.streams.mapNotNull { it.source_id }
        if (streamSources.isEmpty()) return true
        return streamSources.any { it !in disabled }
    }

    /** Full list in the user's order (hidden included). */
    fun orderedChannels(all: List<Channel>): List<Channel> = all.withIndex()
        .sortedBy { (index, channel) ->
            prefs[channel.id]?.sortOrder ?: (10_000 + index)
        }
        .map { it.value }

    fun serviceMatches(channel: Channel, service: String): Boolean =
        if (channel.isUserPlaylist) {
            channel.playlistName == service
        } else {
            channel.streams.any { friendlySourceName(it.source_name) == service }
        }

    /** Search across name, category and network (case-insensitive). */
    fun searchChannels(query: String, pool: List<Channel>): List<Channel> {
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

    /** Programmes for one channel, now first. */
    fun programmesFor(channelId: Int): List<GuideProgramme> =
        guide.firstOrNull { it.channel_id == channelId }?.programmes ?: emptyList()

    fun currentProgramme(channelId: Int): GuideProgramme? {
        val nowSec = System.currentTimeMillis() / 1_000
        return programmesFor(channelId).firstOrNull { it.start <= nowSec && nowSec < it.stop }
    }

    fun nextProgramme(channelId: Int): GuideProgramme? {
        val nowSec = System.currentTimeMillis() / 1_000
        return programmesFor(channelId).firstOrNull { it.start > nowSec }
    }

    private fun reloadPrefs() {
        scope.launch(Dispatchers.IO) {
            val loaded = cache.getChannelPrefs()
            withContext(Dispatchers.Main) { prefs = loaded }
        }
    }

    // ------------------------------------------------------ cloud sync (v0.8.0)

    /** Mark one syncable data type as locally changed, and ask the Pro
     * provider to upload it (debounced; a no-op without a licence). */
    private fun localDataChanged(type: String) {
        scope.launch { settingsStore.markSyncDirty(type) }
        ProBridge.requestSync()
    }

    /** The Pro provider's window into this phone's local data — the
     * same contract as the TV adapter in MainActivity (DB-first,
     * playlists matched by (kind, url), credentials never replaced
     * by sync, Xtream/Stalker rows wait for a fresh sign-in). */
    val phoneSyncLocalData = object : SyncLocalData {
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
            // markDirty=false: this copy came DOWN from the server.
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

    /** Pref writes go to the DB first, then the in-memory map. */
    fun toggleFavorite(channel: Channel) {
        val next = !isFavorite(channel)
        scope.launch(Dispatchers.IO) {
            cache.setFavorite(channel.id, next)
            withContext(Dispatchers.Main) {
                prefs = prefs + (channel.id to
                    (prefs[channel.id] ?: ChannelPrefs(channel.id))
                        .copy(favorite = next))
                localDataChanged("favourites")
            }
        }
    }

    fun toggleHidden(channel: Channel) {
        val next = !isHidden(channel)
        scope.launch(Dispatchers.IO) {
            cache.setHidden(channel.id, next)
            withContext(Dispatchers.Main) {
                prefs = prefs + (channel.id to
                    (prefs[channel.id] ?: ChannelPrefs(channel.id))
                        .copy(hidden = next))
                localDataChanged("favourites")
            }
        }
    }

    fun renameChannel(channel: Channel, name: String?) {
        scope.launch(Dispatchers.IO) {
            cache.setDisplayName(channel.id, name)
            withContext(Dispatchers.Main) {
                prefs = prefs + (channel.id to
                    (prefs[channel.id] ?: ChannelPrefs(channel.id))
                        .copy(displayName = name))
                localDataChanged("favourites")
            }
        }
    }

    /** Move a channel one step in the full list (delta -1 = up, +1 = down). */
    fun moveChannel(channel: Channel, delta: Int) {
        val ordered = orderedChannels(channels + playlistChannels)
        val index = ordered.indexOfFirst { it.id == channel.id }
        val otherIndex = index + delta
        if (index < 0 || otherIndex < 0 || otherIndex > ordered.lastIndex) return
        val other = ordered[otherIndex]
        scope.launch(Dispatchers.IO) {
            cache.swapSortOrder(channel.id, other.id)
            val loaded = cache.getChannelPrefs()
            withContext(Dispatchers.Main) {
                prefs = loaded
                localDataChanged("favourites")
            }
        }
    }

    /** Move a favourite one step WITHIN the favourites order — swaps
     * sort_order with the nearest favourite neighbour, so the move is
     * always visible (same rule as the TV). */
    fun moveFavorite(channel: Channel, delta: Int) {
        scope.launch {
            val disabled = runCatching {
                settingsStore.disabledSourceIds.first()
            }.getOrDefault(emptySet())
            val favs = visibleChannels(channels + playlistChannels, disabled)
                .filter { isFavorite(it) }
            val index = favs.indexOfFirst { it.id == channel.id }
            val otherIndex = index + delta
            if (index < 0 || otherIndex < 0 || otherIndex > favs.lastIndex) return@launch
            val other = favs[otherIndex]
            scope.launch(Dispatchers.IO) {
                cache.swapSortOrder(channel.id, other.id)
                val loaded = cache.getChannelPrefs()
                withContext(Dispatchers.Main) {
                    prefs = loaded
                    localDataChanged("favourites")
                }
            }
        }
    }

    fun verifyPin(pin: String, pinHash: String?): Boolean =
        pinHash != null && hashPin(pin) == pinHash
}

// =================================================================== activity

class PhoneMainActivity : ComponentActivity() {

    private lateinit var state: PhoneState

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let {
            state.backupBusy = true
            state.exportBackupTo(it)
        }
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            state.backupBusy = true
            state.importBackupFrom(it)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        state = PhoneState(applicationContext, lifecycleScope)
        state.start()
        // Premium (v0.8.0, open-core): same Pro provider as the TV —
        // the phone shares this device's licence and sync state.
        ProBridge.init(applicationContext, state.phoneSyncLocalData)
        lifecycleScope.launch {
            ProBridge.current.initialize()
            ProBridge.current.startupSync()
        }
        setContent { PhoneRoot(state, exportBackupLauncher, importBackupLauncher) }
    }

    override fun onStart() {
        super.onStart()
        // Restore the player after the onStop release (only if
        // playback was in progress when the app left the foreground).
        // Same path as the TV MainActivity.
        state.restorePlaybackState()
    }

    override fun onResume() {
        super.onResume()
        state.appForeground = true
        state.checkAwayReminders()
    }

    override fun onPause() {
        state.appForeground = false
        state.saveVodPosition()
        state.savePlaybackState()
        super.onPause()
    }

    override fun onStop() {
        state.savePlaybackState()
        // The player is released when the app leaves the foreground
        // (same as the TV); onStart restores it from the saved state.
        state.engine.releasePlayer()
        super.onStop()
    }

    override fun onDestroy() {
        state.engine.release()
        super.onDestroy()
    }
}

/** Root navigation: tabs, sub-screens, player, PIN gate, reminder alert. */
@Composable
private fun PhoneRoot(
    state: PhoneState,
    exportBackupLauncher: androidx.activity.result.ActivityResultLauncher<String>,
    importBackupLauncher: androidx.activity.result.ActivityResultLauncher<Array<String>>
) {
    val screen = state.screen

    // Back steps out one level. On a tab there is nothing to step
    // out of, so the handler is disabled there and the system Back
    // (backgrounding the app) works as usual.
    val onTab = screen == PhoneScreen.CHANNELS || screen == PhoneScreen.GUIDE ||
        screen == PhoneScreen.VOD || screen == PhoneScreen.SETTINGS
    BackHandler(enabled = !onTab) {
        when (screen) {
            PhoneScreen.PLAYER -> state.exitPlayer()
            PhoneScreen.PIN_GATE -> {
                state.pendingChannel = null
                state.screen = state.pinReturnScreen
            }
            PhoneScreen.PLAYLISTS -> state.screen = state.playlistsReturnScreen
            PhoneScreen.REMINDERS -> state.screen = PhoneScreen.SETTINGS
            PhoneScreen.SET_PLAYBACK, PhoneScreen.SET_GUIDE,
            PhoneScreen.SET_PARENTAL, PhoneScreen.SET_BACKUP,
            PhoneScreen.SET_UPDATES, PhoneScreen.SET_ABOUT,
            PhoneScreen.SET_DIAGNOSTICS,
            PhoneScreen.SET_PREMIUM -> state.screen = PhoneScreen.SETTINGS
            else -> Unit
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PhoneGoat.Background)
    ) {
        when (screen) {
            PhoneScreen.PLAYER -> PhonePlayer(state)
            PhoneScreen.PIN_GATE -> PhonePinGate(state)
            PhoneScreen.PLAYLISTS -> PhonePlaylistsScreen(state)
            PhoneScreen.REMINDERS -> PhoneRemindersScreen(state)
            PhoneScreen.SET_PLAYBACK -> PhonePlaybackSettings(state)
            PhoneScreen.SET_GUIDE -> PhoneGuideSettings(state)
            PhoneScreen.SET_PARENTAL -> PhoneParentalSettings(state)
            PhoneScreen.SET_BACKUP -> PhoneBackupSettings(
                state,
                onExport = { exportBackupLauncher.launch("north-streams-backup.json") },
                onImport = { importBackupLauncher.launch(arrayOf("application/json")) }
            )
            PhoneScreen.SET_UPDATES -> PhoneUpdatesSettings(state)
            PhoneScreen.SET_ABOUT -> PhoneAboutSettings(state)
            PhoneScreen.SET_DIAGNOSTICS -> PhoneDiagnosticsSettings(state)
            // Premium screen lives in the private :pro module; the
            // entry is only shown when it is present, so this branch
            // never runs on the free build (the fallback renders a
            // plain "not included" note instead of crashing).
            PhoneScreen.SET_PREMIUM -> ProBridge.current.PhonePremiumSection()
            PhoneScreen.CHANNELS, PhoneScreen.GUIDE,
            PhoneScreen.VOD, PhoneScreen.SETTINGS -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        when (screen) {
                            PhoneScreen.CHANNELS -> PhoneChannelsTab(state)
                            PhoneScreen.GUIDE -> PhoneGuideTab(state)
                            PhoneScreen.VOD -> PhoneVodTab(state)
                            else -> PhoneSettingsHub(state)
                        }
                    }
                    PhoneBottomNav(state)
                }
            }
        }

        // Reminder alert overlay (in-app, while the app is open).
        val alert = state.reminderAlert
        if (alert != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PhoneGoat.Background.copy(alpha = 0.75f)),
                contentAlignment = Alignment.Center
            ) {
                PhoneDialogCard(onClose = {
                    state.acknowledgeReminder(alert)
                    state.reminderAlert = null
                }) {
                    PhoneTitle("Reminder")
                    Spacer(modifier = Modifier.height(8.dp))
                    PhoneBody(
                        if (state.reminderAlertWasAway) {
                            "\"${alert.programmeTitle}\" on ${alert.channelName} " +
                                "started while you were away."
                        } else {
                            "\"${alert.programmeTitle}\" on ${alert.channelName} " +
                                "is starting now."
                        }
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row {
                        PhoneButton(
                            text = "Watch now",
                            onClick = { state.watchReminder(alert) },
                            red = true,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        PhoneButton(
                            text = "Dismiss",
                            onClick = {
                                state.acknowledgeReminder(alert)
                                state.reminderAlert = null
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneBottomNav(state: PhoneState) {
    val items = listOf(
        "Channels" to PhoneScreen.CHANNELS,
        "Guide" to PhoneScreen.GUIDE,
        "Movies" to PhoneScreen.VOD,
        "Settings" to PhoneScreen.SETTINGS
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(PhoneGoat.SurfaceMuted)
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        for ((label, target) in items) {
            val selected = state.screen == target
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(PhoneGoat.ChipShape)
                    .background(if (selected) PhoneGoat.Red else PhoneGoat.Surface)
                    .border(
                        1.dp,
                        if (selected) PhoneGoat.Red else PhoneGoat.Border,
                        PhoneGoat.ChipShape
                    )
                    .clickable { state.screen = target }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.foundation.text.BasicText(
                    text = label,
                    style = androidx.compose.ui.text.TextStyle(
                        color = PhoneGoat.Text,
                        fontSize = 15.sp,
                        fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Bold
                        else androidx.compose.ui.text.font.FontWeight.Normal
                    )
                )
            }
        }
    }
}
