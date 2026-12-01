package ca.goattees.northstream.companion.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.goattees.northstream.companion.CompanionState
import ca.goattees.northstream.companion.R
import ca.goattees.northstream.companion.data.Channel
import ca.goattees.northstream.companion.data.GuideChannel
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun timeText(unixSeconds: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(unixSeconds * 1000L))

private fun currentProgramme(
    guideChannel: GuideChannel,
    nowSeconds: Long
) = guideChannel.programmes.firstOrNull { it.start <= nowSeconds && it.stop > nowSeconds }

/** Shared screen shell: title + scrollable content + bottom padding
 * for the navigation bar. */
@Composable
private fun ScreenShell(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Goat.Background)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        ScreenTitle(title)
        Spacer(modifier = Modifier.height(12.dp))
        content()
    }
}

// ------------------------------------------------------------ pairing

@Composable
fun PairScreen(state: CompanionState) {
    var ip by remember { mutableStateOf(state.pairedIp ?: "") }
    var code by remember { mutableStateOf("") }
    // Keep the IP field in sync when pairing changes elsewhere.
    LaunchedEffect(state.pairedIp) { ip = state.pairedIp ?: ip }

    ScreenShell(title = "Pair with your TV") {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Image(
                    painter = painterResource(R.drawable.north_streams_logo),
                    contentDescription = "North Streams logo",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp),
                    contentScale = ContentScale.Fit
                )
            }
            item {
                BodyText(
                    "North Streams Remote controls the North Streams app " +
                        "on your TV. The phone and the TV must be on the " +
                        "same Wi-Fi network."
                )
            }
            if (state.pairedIp != null && state.pairedToken != null) {
                item {
                    BodyText("Paired with TV ${state.pairedIp}.")
                }
                item {
                    GoatButton(
                        text = "Unpair this phone",
                        onClick = { state.unpair() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    BodyText(
                        "To pair a different TV, unpair first, then " +
                            "enter the new TV's address and code below."
                    )
                }
            } else {
                item {
                    SectionLabel("TV address — shown in Settings → Companion on the TV")
                }
                item {
                    GoatTextField(
                        value = ip,
                        onValueChange = { ip = it },
                        placeholder = "e.g. 192.168.1.42",
                        keyboardType = KeyboardType.Number
                    )
                }
                item {
                    SectionLabel("6-digit code — generate it in Settings → Companion on the TV")
                }
                item {
                    GoatTextField(
                        value = code,
                        onValueChange = { code = it.filter { ch -> ch.isDigit() }.take(6) },
                        placeholder = "123456",
                        keyboardType = KeyboardType.NumberPassword,
                        onDone = { state.pair(ip, code) }
                    )
                }
                item {
                    GoatButton(
                        text = if (state.pairBusy) "Pairing…" else "Pair",
                        onClick = { state.pair(ip, code) },
                        enabled = !state.pairBusy,
                        red = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            if (state.pairNote != null) {
                item { StatusText(state.pairNote!!, warning = state.pairFailed) }
            }
            item {
                BodyText(
                    "The code works once only and expires after " +
                        "5 minutes — generate a fresh one on the TV if it " +
                        "runs out. The remote works only while North " +
                        "Streams is open on the TV; if the app is closed, " +
                        "the phone says so and cannot wake it."
                )
            }
            item {
                BodyText(
                    "by Triplejay Marketing Solutions, a Goat-tees.ca " +
                        "open source project"
                )
            }
        }
    }
}

// ------------------------------------------------------------ remote

@Composable
fun RemoteScreen(state: CompanionState) {
    // Keep the "now playing" line fresh while this screen is open.
    LaunchedEffect(Unit) {
        while (true) {
            state.refreshCurrent()
            delay(5_000)
        }
    }

    ScreenShell(title = "Remote") {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                if (state.pairedToken == null) {
                    StatusText(
                        "Not paired yet — pair your phone on the Pair " +
                            "tab first.",
                        warning = true
                    )
                } else if (state.current != null) {
                    val current = state.current!!
                    BodyText(
                        if (current.channelId != null) {
                            (if (current.playing) "▶ Playing: " else "❚❚ Paused: ") +
                                current.channelName
                        } else if (current.playing) {
                            "▶ Playing"
                        } else {
                            "Nothing playing on the TV right now."
                        }
                    )
                } else if (state.currentNote != null) {
                    StatusText(state.currentNote!!, warning = true)
                } else {
                    BodyText("Checking what the TV is playing…")
                }
            }
            item {
                // D-pad: Up / Left-OK-Right / Down.
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GoatButton(
                        text = "▲",
                        onClick = { state.sendCommand("dpad_up") },
                        modifier = Modifier.size(72.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoatButton(
                            text = "◀",
                            onClick = { state.sendCommand("dpad_left") },
                            modifier = Modifier.size(72.dp)
                        )
                        GoatButton(
                            text = "OK",
                            onClick = { state.sendCommand("ok") },
                            red = true,
                            modifier = Modifier.size(72.dp)
                        )
                        GoatButton(
                            text = "▶",
                            onClick = { state.sendCommand("dpad_right") },
                            modifier = Modifier.size(72.dp)
                        )
                    }
                    GoatButton(
                        text = "▼",
                        onClick = { state.sendCommand("dpad_down") },
                        modifier = Modifier.size(72.dp)
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GoatButton(
                        text = "Back",
                        onClick = { state.sendCommand("back") },
                        modifier = Modifier.weight(1f)
                    )
                    GoatButton(
                        text = "Home",
                        onClick = { state.sendCommand("home") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GoatButton(
                        text = "⏯ Play / Pause",
                        onClick = { state.sendCommand("play_pause") },
                        modifier = Modifier.weight(1f)
                    )
                    GoatButton(
                        text = "■ Stop",
                        onClick = { state.sendCommand("stop") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GoatButton(
                        text = "Vol −",
                        onClick = { state.sendCommand("volume_down") },
                        modifier = Modifier.weight(1f)
                    )
                    GoatButton(
                        text = "Mute",
                        onClick = { state.sendCommand("mute") },
                        modifier = Modifier.weight(1f)
                    )
                    GoatButton(
                        text = "Vol +",
                        onClick = { state.sendCommand("volume_up") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (state.commandNote != null) {
                item { StatusText(state.commandNote!!, warning = state.commandFailed) }
            }
            item {
                BodyText(
                    "Volume changes the TV's own volume. If a button " +
                        "does nothing, the TV may be on a screen where " +
                        "that key has no action — the TV answers " +
                        "honestly instead of pretending."
                )
            }
        }
    }
}

// ------------------------------------------------------------ channels

@Composable
fun ChannelsScreen(state: CompanionState) {
    var query by remember { mutableStateOf("") }
    var favouritesOnly by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (state.channels.isEmpty()) state.refreshChannels()
        state.refreshFavourites()
    }

    val favouriteIds = state.favourites.map { it.id }.toSet()
    val shown = state.channels.filter { channel ->
        (!favouritesOnly || channel.id in favouriteIds) &&
            (query.isBlank() ||
                channel.name.contains(query, ignoreCase = true) ||
                (channel.network?.contains(query, ignoreCase = true) == true) ||
                (channel.categories?.any { it.contains(query, ignoreCase = true) } == true))
    }

    ScreenShell(title = "Channels") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GoatTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search channels…"
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GoatButton(
                    text = if (favouritesOnly) "★ Favourites ✓" else "★ Favourites",
                    onClick = { favouritesOnly = !favouritesOnly },
                    modifier = Modifier.weight(1f)
                )
                GoatButton(
                    text = "Refresh",
                    onClick = { state.refreshChannels() },
                    modifier = Modifier.weight(1f)
                )
            }
            if (state.channelsStatus != null) {
                StatusText(state.channelsStatus!!, warning = true)
            }
            if (state.favouritesNote != null) {
                StatusText(state.favouritesNote!!)
            }
            if (state.playNote != null) {
                StatusText(state.playNote!!, warning = state.playFailed)
            }
            if (state.channelsBusy) {
                BodyText("Loading channels…")
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(shown, key = { it.id }) { channel ->
                    ChannelRow(
                        channel = channel,
                        favourite = channel.id in favouriteIds,
                        onPlay = { state.playChannel(channel) }
                    )
                }
                if (shown.isEmpty() && !state.channelsBusy) {
                    item {
                        BodyText(
                            if (state.channels.isEmpty()) {
                                "No channels yet — the catalogue is empty " +
                                    "or the backend could not be reached."
                            } else {
                                "No channels match that search."
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelRow(
    channel: Channel,
    favourite: Boolean,
    onPlay: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(Goat.CardShape)
            .background(Goat.Surface)
            .clickable(onClick = onPlay)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.weight(1f)) {
            androidx.compose.foundation.text.BasicText(
                text = (if (favourite) "★ " else "") + channel.name,
                style = androidx.compose.ui.text.TextStyle(
                    color = Goat.Text, fontSize = 17.sp
                )
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        androidx.compose.foundation.text.BasicText(
            text = "▶",
            style = androidx.compose.ui.text.TextStyle(
                color = Goat.Red, fontSize = 17.sp
            )
        )
    }
}

// ------------------------------------------------------------ guide

@Composable
fun GuideScreen(state: CompanionState) {
    LaunchedEffect(Unit) {
        if (state.channels.isEmpty()) state.refreshChannels()
        if (state.guide.isEmpty()) state.refreshGuide()
    }
    val nowSeconds = System.currentTimeMillis() / 1000L

    ScreenShell(title = "TV Guide") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GoatButton(
                text = "Refresh guide",
                onClick = { state.refreshGuide() },
                modifier = Modifier.fillMaxWidth()
            )
            if (state.guideStatus != null) {
                StatusText(state.guideStatus!!, warning = true)
            }
            if (state.playNote != null) {
                StatusText(state.playNote!!, warning = state.playFailed)
            }
            if (state.guideBusy) {
                BodyText("Loading guide…")
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.guide, key = { it.channel_id }) { guideChannel ->
                    val programme = currentProgramme(guideChannel, nowSeconds)
                    val next = guideChannel.programmes.firstOrNull {
                        it.start > nowSeconds
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(Goat.CardShape)
                            .background(Goat.Surface)
                            .clickable { state.playChannelById(guideChannel.channel_id) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        androidx.compose.foundation.text.BasicText(
                            text = guideChannel.name,
                            style = androidx.compose.ui.text.TextStyle(
                                color = Goat.Text, fontSize = 17.sp,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                            )
                        )
                        if (programme != null) {
                            androidx.compose.foundation.text.BasicText(
                                text = "Now: ${programme.title} " +
                                    "(${timeText(programme.start)}–${timeText(programme.stop)})",
                                style = androidx.compose.ui.text.TextStyle(
                                    color = Goat.TextSecondary, fontSize = 15.sp
                                )
                            )
                        } else {
                            androidx.compose.foundation.text.BasicText(
                                text = "No programme on now",
                                style = androidx.compose.ui.text.TextStyle(
                                    color = Goat.TextMuted, fontSize = 15.sp
                                )
                            )
                        }
                        if (next != null) {
                            androidx.compose.foundation.text.BasicText(
                                text = "Next: ${next.title} at ${timeText(next.start)}",
                                style = androidx.compose.ui.text.TextStyle(
                                    color = Goat.TextMuted, fontSize = 14.sp
                                )
                            )
                        }
                    }
                }
                if (state.guide.isEmpty() && !state.guideBusy) {
                    item {
                        BodyText(
                            "No guide data — the backend may be " +
                                "unreachable, or no channel in the " +
                                "catalogue has programme data right now. " +
                                "Tap a channel to play it on the TV."
                        )
                    }
                }
            }
            BodyText(
                "Tap a channel to play it on the TV. Only channels " +
                    "with guide data are listed here — the full list " +
                    "is on the Channels tab."
            )
        }
    }
}

// ------------------------------------------------------------ text entry

@Composable
fun TextScreen(state: CompanionState) {
    var text by remember { mutableStateOf("") }

    ScreenShell(title = "Type on the TV") {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                BodyText(
                    "Type with the phone keyboard — the text goes " +
                        "straight into the search box on the TV, so you " +
                        "don't have to spell it out with the remote."
                )
            }
            item {
                GoatTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = "Search text for the TV…",
                    onDone = { state.sendText(text) }
                )
            }
            item {
                GoatButton(
                    text = "Send to TV",
                    onClick = { state.sendText(text) },
                    red = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (state.textNote != null) {
                item { StatusText(state.textNote!!, warning = state.textFailed) }
            }
            item {
                BodyText(
                    "Sending opens the TV's search screen with your " +
                        "text already in it. The TV must be open and " +
                        "the phone paired — otherwise the TV answers " +
                        "with the reason."
                )
            }
        }
    }
}
