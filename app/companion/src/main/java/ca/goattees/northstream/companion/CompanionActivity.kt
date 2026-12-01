package ca.goattees.northstream.companion

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import ca.goattees.northstream.companion.data.ApiResult
import ca.goattees.northstream.companion.data.Channel
import ca.goattees.northstream.companion.data.CompanionApi
import ca.goattees.northstream.companion.data.CompanionStore
import ca.goattees.northstream.companion.data.GuideChannel
import ca.goattees.northstream.companion.data.TvClient
import ca.goattees.northstream.companion.ui.ChannelsScreen
import ca.goattees.northstream.companion.ui.Goat
import ca.goattees.northstream.companion.ui.GuideScreen
import ca.goattees.northstream.companion.ui.PairScreen
import ca.goattees.northstream.companion.ui.RemoteScreen
import ca.goattees.northstream.companion.ui.TextScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * North Streams Remote — the Companion phone app (v1.0.0).
 *
 * Touch UI (phone), NOT leanback, NOT a TV app. Five tabs: Pair,
 * Remote, Channels, Guide, Type. The phone fetches the channel
 * catalogue and the guide from the same backend API as the TV; the
 * socket to the TV (port 8091) carries only commands and
 * current-state queries.
 *
 * Honest limits, stated in the UI wherever they bite: the remote
 * works only while North Streams is open on the TV. If the app is
 * closed, the phone says "North Streams isn't open on the TV" —
 * it never pretends to connect.
 */
class CompanionActivity : ComponentActivity() {

    private lateinit var state: CompanionState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        state = CompanionState(
            scope = lifecycleScope,
            store = CompanionStore(applicationContext),
            api = CompanionApi(),
            tvClient = TvClient()
        )
        lifecycleScope.launch {
            state.restorePairing()
            state.refreshChannels()
        }
        setContent {
            CompanionApp(state)
        }
    }
}

private enum class Tab(val label: String) {
    PAIR("Pair"),
    REMOTE("Remote"),
    CHANNELS("Channels"),
    GUIDE("Guide"),
    TEXT("Type")
}

@Composable
private fun CompanionApp(state: CompanionState) {
    var tab by androidx.compose.runtime.remember { mutableStateOf(Tab.PAIR) }
    // Land on the Remote tab when already paired; otherwise Pair.
    androidx.compose.runtime.LaunchedEffect(state.pairedToken) {
        if (state.pairedToken != null) tab = Tab.REMOTE
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Goat.Background)
    ) {
        Box(modifier = Modifier.weight(1f)) {
            when (tab) {
                Tab.PAIR -> PairScreen(state)
                Tab.REMOTE -> RemoteScreen(state)
                Tab.CHANNELS -> ChannelsScreen(state)
                Tab.GUIDE -> GuideScreen(state)
                Tab.TEXT -> TextScreen(state)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Goat.Surface)
                .padding(vertical = 4.dp)
        ) {
            Tab.entries.forEach { entry ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { tab = entry }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.foundation.text.BasicText(
                        text = entry.label,
                        style = TextStyle(
                            color = if (entry == tab) Goat.Red else Goat.Text,
                            fontSize = 15.sp,
                            fontWeight = if (entry == tab) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center
                        )
                    )
                }
            }
        }
    }
}

/** All mutable UI state + the actions the screens call. One place,
 * so the screens stay dumb. Every TV call reports its honest result
 * into a note field the screen shows — failures are never silent. */
class CompanionState(
    private val scope: CoroutineScope,
    private val store: CompanionStore,
    private val api: CompanionApi,
    private val tvClient: TvClient
) {
    var pairedIp by mutableStateOf<String?>(null)
        private set
    var pairedToken by mutableStateOf<String?>(null)
        private set

    var channels by mutableStateOf<List<Channel>>(emptyList())
        private set
    var channelsStatus by mutableStateOf<String?>(null)
        private set
    var channelsBusy by mutableStateOf(false)
        private set

    var guide by mutableStateOf<List<GuideChannel>>(emptyList())
        private set
    var guideStatus by mutableStateOf<String?>(null)
        private set
    var guideBusy by mutableStateOf(false)
        private set

    var favourites by mutableStateOf<List<TvClient.Favourite>>(emptyList())
        private set
    var favouritesNote by mutableStateOf<String?>(null)
        private set

    var current by mutableStateOf<TvClient.CurrentChannel?>(null)
        private set
    var currentNote by mutableStateOf<String?>(null)
        private set

    var commandNote by mutableStateOf<String?>(null)
        private set
    var commandFailed by mutableStateOf(false)
        private set

    var playNote by mutableStateOf<String?>(null)
        private set
    var playFailed by mutableStateOf(false)
        private set

    var textNote by mutableStateOf<String?>(null)
        private set
    var textFailed by mutableStateOf(false)
        private set

    var pairNote by mutableStateOf<String?>(null)
        private set
    var pairFailed by mutableStateOf(false)
        private set
    var pairBusy by mutableStateOf(false)
        private set

    suspend fun restorePairing() {
        pairedIp = store.tvIp()
        pairedToken = store.token()
    }

    /** Pair with the TV's 6-digit code. On success the token is
     * stored on this phone and the Remote tab becomes usable. */
    fun pair(ip: String, code: String) {
        val cleanIp = ip.trim()
        val cleanCode = code.trim()
        if (cleanIp.isEmpty()) {
            pairFailed = true
            pairNote = "Enter the TV's address — it is shown in " +
                "Settings → Companion on the TV."
            return
        }
        if (cleanCode.length != 6 || !cleanCode.all { it.isDigit() }) {
            pairFailed = true
            pairNote = "Enter the 6-digit code the TV is showing."
            return
        }
        pairBusy = true
        pairNote = null
        scope.launch {
            val (token, error) = tvClient.pair(cleanIp, cleanCode)
            pairBusy = false
            if (token != null) {
                store.savePairing(cleanIp, token)
                pairedIp = cleanIp
                pairedToken = token
                pairFailed = false
                pairNote = "Paired with TV $cleanIp — the Remote tab is ready."
                refreshFavourites()
                refreshCurrent()
            } else {
                pairFailed = true
                pairNote = error ?: "Pairing failed."
            }
        }
    }

    /** Unpair: revoke on the TV (best effort), then clear this
     * phone's stored token and address. */
    fun unpair() {
        val ip = pairedIp
        val token = pairedToken
        scope.launch {
            if (ip != null && token != null) {
                tvClient.unpair(ip, token)
            }
            store.clearPairing()
            pairedIp = null
            pairedToken = null
            favourites = emptyList()
            current = null
            pairFailed = false
            pairNote = "Unpaired. Pair again with a fresh code from " +
                "Settings → Companion on the TV."
        }
    }

    fun refreshChannels() {
        channelsBusy = true
        channelsStatus = null
        scope.launch {
            when (val result = api.fetchChannels()) {
                is ApiResult.Ok -> {
                    channels = result.value
                    channelsStatus = null
                }
                is ApiResult.HttpError -> {
                    channelsStatus = "Backend answered HTTP ${result.code} — " +
                        "the catalogue could not be loaded."
                }
                is ApiResult.Failure -> {
                    channelsStatus = "Backend unavailable: ${result.message}"
                }
            }
            channelsBusy = false
        }
    }

    /** Guide for the whole catalogue, now − 1 h to now + 6 h. */
    fun refreshGuide() {
        scope.launch {
            if (channels.isEmpty()) {
                when (val result = api.fetchChannels()) {
                    is ApiResult.Ok -> channels = result.value
                    else -> {
                        guideStatus = "Load the channel list first — " +
                            "the backend could not be reached."
                        return@launch
                    }
                }
            }
            guideBusy = true
            guideStatus = null
            val now = System.currentTimeMillis() / 1000L
            when (val result = api.fetchGuide(
                fromUnix = now - 3600L,
                toUnix = now + 6 * 3600L,
                channelIds = channels.map { it.id }
            )) {
                is ApiResult.Ok -> {
                    guide = result.value.channels
                    guideStatus = null
                }
                is ApiResult.HttpError -> {
                    guideStatus = "Backend answered HTTP ${result.code} — " +
                        "the guide could not be loaded."
                }
                is ApiResult.Failure -> {
                    guideStatus = "Backend unavailable: ${result.message}"
                }
            }
            guideBusy = false
        }
    }

    fun refreshFavourites() {
        val ip = pairedIp
        val token = pairedToken
        if (ip == null || token == null) {
            favouritesNote = "Pair your phone to see the TV's favourites."
            return
        }
        scope.launch {
            val (list, error) = tvClient.favourites(ip, token)
            favourites = list
            favouritesNote = error
        }
    }

    fun refreshCurrent() {
        val ip = pairedIp
        val token = pairedToken
        if (ip == null || token == null) {
            current = null
            currentNote = null
            return
        }
        scope.launch {
            val (value, error) = tvClient.currentChannel(ip, token)
            current = value
            currentNote = error
        }
    }

    /** Send one remote command (D-pad, OK, Back, Home, play/pause,
     * stop, volume). The TV's answer — ok or its honest reason — is
     * shown on the Remote tab. */
    fun sendCommand(command: String) {
        val ip = pairedIp
        val token = pairedToken
        if (ip == null || token == null) {
            commandFailed = true
            commandNote = "Not paired yet — pair your phone on the Pair tab first."
            return
        }
        scope.launch {
            when (val result = tvClient.command(ip, token, command)) {
                is TvClient.Result.Ok -> {
                    commandFailed = false
                    commandNote = null
                }
                is TvClient.Result.Fail -> {
                    commandFailed = true
                    commandNote = result.message
                }
            }
            refreshCurrent()
        }
    }

    fun playChannel(channel: Channel) = playChannelById(channel.id, channel.name)

    fun playChannelById(channelId: Int, channelName: String? = null) {
        val ip = pairedIp
        val token = pairedToken
        if (ip == null || token == null) {
            playFailed = true
            playNote = "Not paired yet — pair your phone on the Pair tab first."
            return
        }
        scope.launch {
            when (val result = tvClient.playChannel(ip, token, channelId)) {
                is TvClient.Result.Ok -> {
                    playFailed = false
                    playNote = "Playing ${channelName ?: "channel $channelId"} on the TV."
                }
                is TvClient.Result.Fail -> {
                    playFailed = true
                    playNote = result.message
                }
            }
            refreshCurrent()
        }
    }

    /** Send typed text to the TV's search field. */
    fun sendText(text: String) {
        val ip = pairedIp
        val token = pairedToken
        if (ip == null || token == null) {
            textFailed = true
            textNote = "Not paired yet — pair your phone on the Pair tab first."
            return
        }
        if (text.isBlank()) {
            textFailed = true
            textNote = "Type something first."
            return
        }
        scope.launch {
            when (val result = tvClient.setSearchText(ip, token, text)) {
                is TvClient.Result.Ok -> {
                    textFailed = false
                    textNote = "Sent — the TV's search screen now shows \"$text\"."
                }
                is TvClient.Result.Fail -> {
                    textFailed = true
                    textNote = result.message
                }
            }
        }
    }
}
