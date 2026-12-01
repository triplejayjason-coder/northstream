package ca.goattees.northstream.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import ca.goattees.northstream.data.AspectMode
import ca.goattees.northstream.data.ClockFormat
import ca.goattees.northstream.data.SettingsStore
import ca.goattees.northstream.data.SourceInfo
import ca.goattees.northstream.playback.BufferProfile

@Composable
private fun SettingsPage(
    title: String,
    onBack: () -> Unit,
    content: @androidx.compose.runtime.Composable () -> Unit
) {
    BackHandler(onBack = onBack)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Goat.Background)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 48.dp, vertical = 36.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineLarge,
                        color = Goat.Text
                    )
                    Button(onClick = onBack) { Text("Back") }
                }
            }
            item { content() }
        }
    }
}

/** Appearance: GOAT dark theme (fixed — black, red, white), accent
 * choice and clock/date format. */
@Composable
fun AppearanceScreen(
    clockFormat: ClockFormat,
    accent: String,
    onSelectClockFormat: (ClockFormat) -> Unit,
    onSelectAccent: (String) -> Unit,
    onBack: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    SettingsPage(title = "Appearance", onBack = onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            SettingsBody(
                "North Streams uses the GOAT dark theme — black, red and " +
                    "white. The theme itself is fixed; the accent colour and " +
                    "the clock format below are yours to choose."
            )
            OptionRow(
                label = "Accent colour",
                options = listOf("GOAT red", "White"),
                selectedIndex = if (accent == SettingsStore.ACCENT_WHITE) 1 else 0,
                onSelect = { index ->
                    onSelectAccent(
                        if (index == 1) SettingsStore.ACCENT_WHITE
                        else SettingsStore.ACCENT_RED
                    )
                },
                firstFocus = firstFocus
            )
            OptionRow(
                label = "Clock format",
                options = ClockFormat.entries.map { it.label },
                selectedIndex = ClockFormat.entries.indexOf(clockFormat),
                onSelect = { index -> onSelectClockFormat(ClockFormat.entries[index]) }
            )
            SettingsBody(
                "The clock format is used for the header clock and for " +
                    "programme times in the TV guide."
            )
        }
    }
}

private val SPEED_OPTIONS = listOf("0.5×", "0.75×", "1× (normal)", "1.25×", "1.5×", "2×")
private val SPEED_VALUES = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

/** Playback settings: aspect ratio, playback speed, buffer profile,
 * decoder fallback and the experimental MultiView probe. Audio/subtitle
 * track selection lives in the player menu, because it depends on what
 * the stream being played provides. */
@Composable
fun PlaybackSettingsScreen(
    aspectMode: AspectMode,
    playbackSpeed: Float,
    bufferProfile: BufferProfile,
    decoderFallback: Boolean,
    multiViewEnabled: Boolean,
    multiViewLayout: Int,
    onSelectAspectMode: (AspectMode) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectBufferProfile: (BufferProfile) -> Unit,
    onToggleDecoderFallback: (Boolean) -> Unit,
    onToggleMultiView: (Boolean) -> Unit,
    onSelectMultiViewLayout: (Int) -> Unit,
    onBack: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    SettingsPage(title = "Playback", onBack = onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            OptionRow(
                label = "Aspect ratio",
                options = AspectMode.entries.map { it.label },
                selectedIndex = AspectMode.entries.indexOf(aspectMode),
                onSelect = { index -> onSelectAspectMode(AspectMode.entries[index]) },
                firstFocus = firstFocus
            )
            SettingsBody(
                "Fit shows the whole picture. Fill crops the picture to " +
                    "fill the screen."
            )
            OptionRow(
                label = "Playback speed",
                options = SPEED_OPTIONS,
                selectedIndex = SPEED_VALUES.indexOfFirst { it == playbackSpeed }
                    .takeIf { it >= 0 } ?: 2,
                onSelect = { index -> onSelectSpeed(SPEED_VALUES[index]) }
            )
            SettingsBody(
                "Speed applies when you start the next channel. Live " +
                    "streams may stay at normal speed — that is the " +
                    "player's behaviour, not a setting the app can force."
            )
            Text(
                text = "Buffer profile",
                style = MaterialTheme.typography.titleMedium,
                fontSize = 22.sp,
                color = Goat.Text
            )
            SettingsBody(
                "Balanced is the default. Stability uses larger buffers and is " +
                    "applied only if the device can sustain it, otherwise it falls " +
                    "back to Balanced. Low Latency uses small buffers and only " +
                    "helps where the stream supports it."
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BufferProfile.entries.forEach { profile ->
                    Button(onClick = { onSelectBufferProfile(profile) }) {
                        Text(
                            if (profile == bufferProfile) "● ${profile.label}" else profile.label,
                            fontSize = 18.sp
                        )
                    }
                }
            }
            Text(
                text = "Decoding",
                style = MaterialTheme.typography.titleMedium,
                fontSize = 22.sp,
                color = Goat.Text
            )
            SettingsBody(
                "Hardware decoding is used whenever the device offers it. " +
                    "Decoder fallback lets the player try a software decoder " +
                    "when hardware decoding fails, instead of stopping with " +
                    "an error. This is the only decode preference the player " +
                    "can actually honour in this build."
            )
            ToggleRow(
                label = "Decoder fallback (software when hardware fails)",
                enabled = decoderFallback,
                onToggle = { onToggleDecoderFallback(!decoderFallback) }
            )
            SettingsBody(
                "Audio and subtitle tracks are chosen in the player menu " +
                    "while a channel is playing — they depend on what that " +
                    "stream provides."
            )
            Text(
                text = "MultiView (experimental)",
                style = MaterialTheme.typography.titleMedium,
                fontSize = 22.sp,
                color = Goat.Text
            )
            SettingsBody(
                "Watch two or four streams at once, each with its own " +
                    "player. Only the pane with audio focus has sound. " +
                    "This is an experimental probe — the single-stream " +
                    "player is untouched, and the probe engines are " +
                    "stopped when the app leaves the foreground."
            )
            ToggleRow(
                label = "MultiView",
                enabled = multiViewEnabled,
                onToggle = { onToggleMultiView(!multiViewEnabled) }
            )
            if (multiViewEnabled) {
                OptionRow(
                    label = "MultiView layout",
                    options = listOf("2 panes (side by side)", "4 panes (2×2 grid)"),
                    selectedIndex = if (multiViewLayout == 4) 1 else 0,
                    onSelect = { index ->
                        onSelectMultiViewLayout(if (index == 1) 4 else 2)
                    }
                )
                SettingsBody(
                    "Four panes is unproven on the Fire TV hardware — the " +
                        "plan calls four streams a stretch. If playback " +
                        "stutters with four panes, switch back to two or " +
                        "turn MultiView off."
                )
            }
        }
    }
}

/** TV Guide settings: how far ahead the guide is fetched, and refresh. */
@Composable
fun GuideSettingsScreen(
    guideHoursAhead: Int,
    guideStatus: String?,
    onSelectHoursAhead: (Int) -> Unit,
    onRefreshGuide: () -> Unit,
    onBack: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    SettingsPage(title = "TV Guide", onBack = onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            SettingsBody(
                "The guide is fetched from the North Streams backend in " +
                    "batches of 250 channels, so a large catalogue never " +
                    "overflows the guide service. Programme times are stored " +
                    "in UTC and shown in the TV's local time."
            )
            OptionRow(
                label = "Guide hours ahead",
                options = listOf("6 hours", "12 hours", "24 hours"),
                selectedIndex = when (guideHoursAhead) {
                    12 -> 1
                    24 -> 2
                    else -> 0
                },
                onSelect = { index ->
                    onSelectHoursAhead(listOf(6, 12, 24)[index])
                },
                firstFocus = firstFocus
            )
            if (guideStatus != null) {
                SettingsBody(guideStatus)
            }
            Button(onClick = onRefreshGuide) {
                Text("Refresh guide now", fontSize = 18.sp)
            }
            SettingsBody(
                "Some channels have no guide data — the guide only covers " +
                    "channels the backend has programme data for. A channel " +
                    "with no guide data still plays; its row simply shows " +
                    "\"No guide data\"."
            )
            SettingsBody(
                "Catch-up shows only for providers that keep past " +
                    "programmes: your own Xtream, Stalker and M3U playlists " +
                    "where the provider reports an archive. The shared " +
                    "catalogue has no catch-up data, so no catch-up option " +
                    "appears for it. Long-press OK on a programme in the " +
                    "guide to watch it from the start where catch-up is " +
                    "available, or to set a reminder for a future programme."
            )
        }
    }
}

/** Sources: enabled/approved backend sources, each switchable on or off. */
@Composable
fun SourcesScreen(
    sources: List<SourceInfo>,
    sourcesStatus: String,
    disabledSourceIds: Set<Int>,
    onToggleSource: (SourceInfo, Boolean) -> Unit,
    onBack: () -> Unit
) {
    SettingsPage(title = "Sources", onBack = onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            SettingsBody(
                "Only sources that are enabled and approved on the backend " +
                    "are listed. Switching one off hides its channels from " +
                    "Home. It deletes nothing, and a stream still needs its " +
                    "own approval before it can play. North Streams carries " +
                    "Pluto TV, Plex, Samsung TV Plus, Xumo Play and iptv-org " +
                    "— plus playlists you add yourself under Playlists."
            )
            if (sources.isEmpty()) {
                SettingsBody(sourcesStatus)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    sources.forEach { source ->
                        val enabled = source.id !in disabledSourceIds
                        Card(
                            onClick = {},
                            shape = Goat.CardShape,
                            colors = CardDefaults.colors(
                                containerColor = Goat.Surface,
                                contentColor = Goat.Text
                            )
                        ) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Text(
                                    text = friendlySourceName(source.name),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontSize = 26.sp,
                                    color = Goat.Text
                                )
                                val detail = buildList {
                                    if (source.type.isNotEmpty()) add(source.type)
                                    source.attribution
                                        ?.takeIf { it.isNotEmpty() }?.let { add(it) }
                                }.joinToString(" · ")
                                if (detail.isNotEmpty()) {
                                    Text(
                                        text = detail,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontSize = 18.sp,
                                        color = Goat.TextMuted
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(onClick = { onToggleSource(source, !enabled) }) {
                                    Text(
                                        if (enabled) "Enabled — tap to disable" else "Disabled — tap to enable",
                                        fontSize = 18.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Startup behavior (§8.3): default Off, BootReceiver already exists. */
@Composable
fun StartupScreen(
    startOnBoot: Boolean,
    onToggleStartOnBoot: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    SettingsPage(title = "Startup", onBack = onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            SettingsBody(
                "Start North Streams automatically at device startup. " +
                    "This only launches the app — North Streams never " +
                    "becomes your home screen and never replaces your launcher."
            )
            SettingsBody(
                "Fire TV OS may restrict automatic startup for third-party " +
                    "apps. If North Streams does not start on its own, open " +
                    "it from your launcher — that is the fallback, and the " +
                    "app does not retry aggressively or interfere with " +
                    "system startup."
            )
            ToggleRow(
                label = "Start on boot",
                enabled = startOnBoot,
                onToggle = { onToggleStartOnBoot(!startOnBoot) },
                firstFocus = firstFocus
            )
            SettingsBody(
                "This setting is kept when the app updates. It is lost " +
                    "only if the app is uninstalled."
            )
        }
    }
}

/** Companion phone remote (v0.6.1): pairing code + TV address + honest
 * limits. The remote works only while North Streams is open on the TV
 * — the server starts when the app opens and stops when it closes, so
 * a closed app means the phone cannot connect, and the phone says so. */
@Composable
fun CompanionScreen(
    tvIp: String?,
    serverRunning: Boolean,
    serverError: String?,
    pairingCode: String?,
    codeValidUntilText: String?,
    paired: Boolean,
    onGenerateCode: () -> Unit,
    onUnpair: () -> Unit,
    onBack: () -> Unit
) {
    SettingsPage(title = "Companion", onBack = onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            SettingsBody(
                "Control North Streams from your phone with the " +
                    "\"North Streams Remote\" app. The phone and the TV " +
                    "must be on the same Wi-Fi network."
            )
            SettingsBody(
                "TV address: ${tvIp ?: "not known — check the TV is on Wi-Fi"}"
            )
            SettingsBody(
                if (serverRunning) {
                    "Remote server: running on port 8091 — the phone can " +
                        "connect while North Streams is open."
                } else if (serverError != null) {
                    "Remote server: could not start ($serverError). " +
                        "The phone cannot connect until this is fixed."
                } else {
                    "Remote server: not running."
                }
            )
            if (pairingCode != null) {
                Text(
                    text = pairingCode,
                    style = MaterialTheme.typography.headlineLarge,
                    fontSize = 64.sp,
                    color = Goat.Text
                )
                SettingsBody(
                    "Enter this code in the phone app, with the TV " +
                        "address above. The code works once only" +
                        (if (codeValidUntilText != null) " and expires at $codeValidUntilText" else "") +
                        ". Generating a new code cancels this one."
                )
            } else {
                SettingsBody(
                    "No pairing code on screen. Generate one, then enter " +
                        "it in the phone app within 5 minutes."
                )
            }
            Button(onClick = onGenerateCode) {
                Text(
                    if (pairingCode != null) "Generate a new code" else "Generate pairing code",
                    fontSize = 18.sp
                )
            }
            SettingsBody(
                if (paired) {
                    "A phone is paired with this TV. Unpairing stops " +
                        "that phone controlling the TV until it pairs again " +
                        "with a fresh code."
                } else {
                    "No phone is paired with this TV."
                }
            )
            if (paired) {
                Button(onClick = onUnpair) {
                    Text("Unpair phone", fontSize = 18.sp)
                }
            }
            SettingsBody(
                "Honest limits: the remote works only while North " +
                    "Streams is open on the TV. If the app is closed, " +
                    "the phone says \"North Streams isn't open on the " +
                    "TV\" and cannot wake it. The phone fetches the " +
                    "channel list and guide from the same backend as " +
                    "the TV; the remote link itself only carries " +
                    "commands and the current channel."
            )
        }
    }
}

/** About: branding credit, version, no fake links. */
@Composable
fun AboutScreen(
    appVersionText: String,
    backendVersionText: String,
    apiLastResult: String,
    apiLastFetchText: String,
    onBack: () -> Unit
) {
    SettingsPage(title = "About", onBack = onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            Text(
                text = "North Streams",
                style = MaterialTheme.typography.headlineLarge,
                color = Goat.Text
            )
            SettingsBody(
                "by Triplejay Marketing Solutions, a Goat-tees.ca open source project"
            )
            SettingsBody("App version: $appVersionText")
            SettingsBody("Backend version: $backendVersionText")
            SettingsBody("Last catalogue fetch: $apiLastResult ($apiLastFetchText)")
            SettingsBody(
                "North Streams is a standalone Android TV app for free, " +
                    "legally accessible live TV. It carries Pluto TV, Plex, " +
                    "Samsung TV Plus, Xumo Play and iptv-org, plus playlists " +
                    "you add yourself. It does not carry Netflix, Hulu, " +
                    "Prime Video or any other subscription service."
            )
            SettingsBody(
                "Reference device: Hisense 55E6SF Fire TV (Fire OS 14). " +
                    "Streams are shown only where their source has a " +
                    "documented authorization basis."
            )
        }
    }
}
