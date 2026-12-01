package ca.goattees.northstream.ui.phone

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import ca.goattees.northstream.data.Channel
import ca.goattees.northstream.data.GuideProgramme
import ca.goattees.northstream.ui.friendlySourceName
import kotlinx.coroutines.launch

// ------------------------------------------------------------------ channels

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhoneChannelsTab(state: PhoneState) {
    val disabled by state.settingsStore.disabledSourceIds
        .collectAsState(initial = emptySet())
    val all = state.visibleChannels(state.channels + state.playlistChannels, disabled)
    val query = state.searchQuery.trim()
    val searched = if (query.isEmpty()) all
    else state.searchChannels(query, all)
    val filtered = searched.filter { channel ->
        (!state.favOnly || state.isFavorite(channel)) &&
            (state.selectedService == null || state.serviceMatches(channel, state.selectedService!!))
    }
    // Services row: the sources this catalogue actually carries, plus
    // the user's own playlists. Nothing else is ever named here.
    val services = remember(state.channels, state.playlistChannels) {
        val names = linkedSetOf<String>()
        for (channel in state.channels) {
            for (stream in channel.streams) {
                names += friendlySourceName(stream.source_name)
            }
        }
        for (channel in state.playlistChannels) {
            channel.playlistName?.let { names += it }
        }
        names.toList()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PhoneGoat.Background)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        PhoneTitle("North Streams")
        PhoneStatus(state.backendStatus + (state.cacheAgeText?.let { " · cached $it" } ?: ""))
        Spacer(modifier = Modifier.height(10.dp))
        PhoneTextField(
            value = state.searchQuery,
            onValueChange = { state.searchQuery = it },
            placeholder = "Search channels…"
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PhoneChip(
                label = "All",
                selected = !state.favOnly && state.selectedService == null,
                onClick = { state.favOnly = false; state.selectedService = null }
            )
            PhoneChip(
                label = "★ Favourites",
                selected = state.favOnly,
                onClick = { state.favOnly = true; state.selectedService = null }
            )
            for (service in services) {
                PhoneChip(
                    label = service,
                    selected = !state.favOnly && state.selectedService == service,
                    onClick = { state.favOnly = false; state.selectedService = service }
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PhoneBody("${filtered.size} channel(s)", fontSizeSp = 14)
            Spacer(modifier = Modifier.weight(1f))
            PhoneButton(text = "＋ Playlist", onClick = {
                state.playlistsReturnScreen = PhoneScreen.CHANNELS
                state.screen = PhoneScreen.PLAYLISTS
            })
            Spacer(modifier = Modifier.width(8.dp))
            PhoneButton(text = "Refresh", onClick = { state.refreshChannels() })
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (filtered.isEmpty()) {
            PhoneStatus(
                if (all.isEmpty()) "No channels yet — check the connection and refresh."
                else "Nothing matches — try a different search or filter."
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.id }) { channel ->
                val now = state.currentProgramme(channel.id)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PhoneGoat.CardShape)
                        .background(PhoneGoat.Surface)
                        .border(1.dp, PhoneGoat.Border, PhoneGoat.CardShape)
                        .combinedClickable(
                            onClick = { state.tryPlayChannel(channel) },
                            onLongClick = {
                                state.renameText = state.displayName(channel)
                                state.channelOptionsChannel = channel
                            }
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Column {
                        PhoneLine(
                            (if (state.isFavorite(channel)) "★ " else "") +
                                state.displayName(channel),
                            bold = true
                        )
                        val sub = listOfNotNull(
                            channel.network?.takeIf { it.isNotBlank() },
                            if (channel.isUserPlaylist) channel.playlistName
                            else channel.streams.firstOrNull()?.source_name
                                ?.let { friendlySourceName(it) }
                        ).joinToString(" · ")
                        if (sub.isNotEmpty()) {
                            PhoneBody(sub, fontSizeSp = 13, color = PhoneGoat.TextMuted)
                        }
                        if (now != null) {
                            PhoneBody(
                                "Now: ${now.title}",
                                fontSizeSp = 14,
                                color = PhoneGoat.TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }

    // Long-press channel options: the same full editing as the TV
    // (favourite, move within favourites, rename, hide, lock).
    val optionsChannel = state.channelOptionsChannel
    if (optionsChannel != null) {
        PhoneChannelOptionsDialog(state, optionsChannel)
    }
}

@Composable
private fun PhoneChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(PhoneGoat.ChipShape)
            .background(if (selected) PhoneGoat.Red else PhoneGoat.Surface)
            .border(
                1.dp,
                if (selected) PhoneGoat.Red else PhoneGoat.Border,
                PhoneGoat.ChipShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        PhoneBody(label, fontSizeSp = 14, color = PhoneGoat.Text)
    }
}

@Composable
private fun PhoneChannelOptionsDialog(state: PhoneState, channel: Channel) {
    val pinHash by state.settingsStore.parentalPinHash.collectAsState(initial = null)
    val lockedIds by state.settingsStore.lockedChannelIds.collectAsState(initial = emptySet())
    val isFav = state.isFavorite(channel)
    val isLocked = pinHash != null && channel.id in lockedIds
    var renaming by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PhoneGoat.Background.copy(alpha = 0.75f)),
        contentAlignment = Alignment.Center
    ) {
        PhoneDialogCard(onClose = { state.channelOptionsChannel = null }) {
            PhoneTitle(state.displayName(channel))
            Spacer(modifier = Modifier.height(12.dp))
            if (renaming) {
                PhoneTextField(
                    value = state.renameText,
                    onValueChange = { state.renameText = it },
                    placeholder = "Channel name"
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row {
                    PhoneButton(
                        text = "Save name",
                        red = true,
                        onClick = {
                            state.renameChannel(
                                channel,
                                state.renameText.trim().ifEmpty { null }
                            )
                            renaming = false
                            state.channelOptionsChannel = null
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    PhoneButton(
                        text = "Cancel",
                        onClick = { renaming = false },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhoneButton(
                        text = if (isFav) "☆ Remove from favourites" else "★ Add to favourites",
                        onClick = {
                            state.toggleFavorite(channel)
                            state.channelOptionsChannel = null
                        }
                    )
                    if (isFav) {
                        Row {
                            PhoneButton(
                                text = "↑ Move up",
                                onClick = {
                                    state.moveFavorite(channel, -1)
                                    state.channelOptionsChannel = null
                                },
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            PhoneButton(
                                text = "↓ Move down",
                                onClick = {
                                    state.moveFavorite(channel, 1)
                                    state.channelOptionsChannel = null
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    PhoneButton(text = "Rename…", onClick = { renaming = true })
                    PhoneButton(
                        text = if (state.isHidden(channel)) "Unhide channel" else "Hide channel",
                        onClick = {
                            state.toggleHidden(channel)
                            state.channelOptionsChannel = null
                        }
                    )
                    if (pinHash != null) {
                        PhoneButton(
                            text = if (isLocked) "Unlock channel (PIN)" else "Lock channel (PIN)",
                            onClick = {
                                val next = lockedIds.toMutableSet()
                                if (isLocked) next.remove(channel.id)
                                else next.add(channel.id)
                                state.scope.launch {
                                    state.settingsStore.setLockedChannelIds(next)
                                }
                                state.channelOptionsChannel = null
                            }
                        )
                    }
                    PhoneButton(
                        text = "Close",
                        onClick = { state.channelOptionsChannel = null }
                    )
                }
            }
        }
    }
}

// --------------------------------------------------------------------- guide

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhoneGuideTab(state: PhoneState) {
    val disabled by state.settingsStore.disabledSourceIds
        .collectAsState(initial = emptySet())
    val all = state.visibleChannels(state.channels + state.playlistChannels, disabled)
    val query = state.guideQuery.trim()
    val listed = if (query.isEmpty()) all
    else state.searchChannels(query, all)
    val nowSec = System.currentTimeMillis() / 1_000

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PhoneGoat.Background)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        PhoneTitle("TV Guide")
        state.guideStatus?.let { PhoneStatus(it, warning = true) }
        Spacer(modifier = Modifier.height(10.dp))
        PhoneTextField(
            value = state.guideQuery,
            onValueChange = { state.guideQuery = it },
            placeholder = "Search the guide…"
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PhoneBody("${listed.size} channel(s)", fontSizeSp = 14)
            Spacer(modifier = Modifier.weight(1f))
            PhoneButton(text = "Refresh guide", onClick = { state.refreshGuide() })
        }
        Spacer(modifier = Modifier.height(8.dp))
        PhoneStatus("Tap a channel to see its programmes. Tap a programme for options.")
        Spacer(modifier = Modifier.height(8.dp))
        if (listed.isEmpty()) {
            PhoneStatus("No guide yet — pull to refresh is not here; use Refresh guide above.")
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(listed, key = { it.id }) { channel ->
                val expanded = state.guideExpandedChannelId == channel.id
                val now = state.currentProgramme(channel.id)
                val next = state.nextProgramme(channel.id)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PhoneGoat.CardShape)
                        .background(PhoneGoat.Surface)
                        .border(1.dp, PhoneGoat.Border, PhoneGoat.CardShape)
                        .combinedClickable(
                            onClick = {
                                state.guideExpandedChannelId =
                                    if (expanded) null else channel.id
                            },
                            onLongClick = { state.tryPlayChannel(channel, PhoneScreen.GUIDE) }
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    PhoneLine(
                        (if (state.isFavorite(channel)) "★ " else "") +
                            state.displayName(channel),
                        bold = true
                    )
                    if (now != null) {
                        PhoneBody("Now: ${now.title}", fontSizeSp = 14)
                    }
                    if (next != null) {
                        PhoneBody(
                            "Next: ${next.title} (${formatClock(next.start)})",
                            fontSizeSp = 14,
                            color = PhoneGoat.TextMuted
                        )
                    }
                    if (now == null && next == null) {
                        PhoneBody(
                            if (channel.isUserPlaylist) "No guide for playlist channels."
                            else "No programmes in the guide window.",
                            fontSizeSp = 14,
                            color = PhoneGoat.TextMuted
                        )
                    }
                    if (expanded) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val programmes = state.programmesFor(channel.id)
                        if (programmes.isEmpty()) {
                            PhoneBody(
                                "No programmes for this channel in the guide window.",
                                fontSizeSp = 14,
                                color = PhoneGoat.TextMuted
                            )
                        }
                        for (programme in programmes) {
                            val isNow = programme.start <= nowSec && nowSec < programme.stop
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(PhoneGoat.FieldShape)
                                    .background(PhoneGoat.SurfaceMuted)
                                    .clickable {
                                        state.programmeDialog = channel to programme
                                    }
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PhoneBody(
                                    formatClock(programme.start),
                                    fontSizeSp = 13,
                                    color = if (isNow) PhoneGoat.Red else PhoneGoat.TextMuted
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    PhoneLine(
                                        (if (isNow) "NOW · " else "") + programme.title,
                                        fontSizeSp = 15
                                    )
                                    programme.description
                                        ?.takeIf { it.isNotBlank() }
                                        ?.let {
                                            PhoneBody(
                                                it,
                                                fontSizeSp = 13,
                                                color = PhoneGoat.TextMuted
                                            )
                                        }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        PhoneButton(
                            text = "Play ${state.displayName(channel)}",
                            red = true,
                            onClick = { state.tryPlayChannel(channel, PhoneScreen.GUIDE) }
                        )
                    }
                }
            }
        }
    }

    val dialog = state.programmeDialog
    if (dialog != null) {
        val (channel, programme) = dialog
        val hasCatchup = state.catchupOfferFor(channel, programme) != null
        val isFuture = programme.start * 1_000 > System.currentTimeMillis()
        val hasReminder = state.reminders.any {
            it.channelId == channel.id && it.startMs == programme.start * 1_000
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PhoneGoat.Background.copy(alpha = 0.75f)),
            contentAlignment = Alignment.Center
        ) {
            PhoneDialogCard(onClose = { state.programmeDialog = null }) {
                PhoneTitle(programme.title)
                Spacer(modifier = Modifier.height(6.dp))
                PhoneStatus(
                    "${state.displayName(channel)} · " +
                        formatProgrammeRange(programme.start, programme.stop)
                )
                programme.description?.takeIf { it.isNotBlank() }?.let {
                    Spacer(modifier = Modifier.height(8.dp))
                    PhoneBody(it, fontSizeSp = 15)
                }
                Spacer(modifier = Modifier.height(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhoneButton(
                        text = "▶ Play channel",
                        red = true,
                        onClick = {
                            state.programmeDialog = null
                            state.tryPlayChannel(channel, PhoneScreen.GUIDE)
                        }
                    )
                    if (hasCatchup) {
                        PhoneButton(
                            text = "Watch from start (catch-up)",
                            onClick = {
                                state.programmeDialog = null
                                state.playCatchup(channel, programme)
                            }
                        )
                    }
                    if (isFuture && !hasReminder) {
                        PhoneButton(
                            text = "Set reminder",
                            onClick = {
                                state.setReminder(channel, programme)
                                state.programmeDialog = null
                            }
                        )
                    }
                    if (hasReminder) {
                        PhoneBody(
                            "Reminder set for this programme.",
                            fontSizeSp = 14,
                            color = PhoneGoat.TextMuted
                        )
                    }
                    PhoneButton(
                        text = "Close",
                        onClick = { state.programmeDialog = null }
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ PIN gate

@Composable
fun PhonePinGate(state: PhoneState) {
    val pinHash by state.settingsStore.parentalPinHash.collectAsState(initial = null)
    var pin by remember { mutableStateOf("") }
    val channel = state.pendingChannel

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PhoneGoat.Background)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PhoneTitle("Parental PIN")
        Spacer(modifier = Modifier.height(8.dp))
        PhoneBody(
            "Enter the parental PIN to play " +
                (channel?.let { state.displayName(it) } ?: "this channel") + "."
        )
        Spacer(modifier = Modifier.height(20.dp))
        PhoneBody(
            "● ".repeat(pin.length) + "○ ".repeat(4 - pin.length),
            fontSizeSp = 28
        )
        state.pinGateError?.let {
            Spacer(modifier = Modifier.height(8.dp))
            PhoneStatus(it, warning = true)
        }
        Spacer(modifier = Modifier.height(20.dp))
        val digits = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "⌫")
        for (row in 0..3) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (col in 0..2) {
                    val digit = digits[row * 3 + col]
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(PhoneGoat.CardShape)
                            .background(PhoneGoat.Surface)
                            .border(1.dp, PhoneGoat.Border, PhoneGoat.CardShape)
                            .clickable {
                                when {
                                    digit == "⌫" -> pin = pin.dropLast(1)
                                    digit.isEmpty() -> Unit
                                    pin.length >= 4 -> Unit
                                    else -> {
                                        val next = pin + digit
                                        pin = next
                                        if (next.length == 4) {
                                            if (state.verifyPin(next, pinHash)) {
                                                val toPlay = channel
                                                state.pendingChannel = null
                                                state.pinGateError = null
                                                if (toPlay != null) {
                                                    state.playChannel(
                                                        toPlay, state.pinReturnScreen
                                                    )
                                                } else {
                                                    state.screen = state.pinReturnScreen
                                                }
                                            } else {
                                                pin = ""
                                                state.pinGateError = "Wrong PIN — try again."
                                            }
                                        }
                                    }
                                }
                            }
                            .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        PhoneBody(digit, fontSizeSp = 22)
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
        PhoneButton(
            text = "Cancel",
            onClick = {
                state.pendingChannel = null
                state.pinGateError = null
                state.screen = state.pinReturnScreen
            }
        )
    }
}
