package ca.goattees.northstream.ui.phone

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ca.goattees.northstream.BuildConfig
import ca.goattees.northstream.R
import ca.goattees.northstream.data.AspectMode
import ca.goattees.northstream.data.ProBridge
import ca.goattees.northstream.data.hashPin
import ca.goattees.northstream.playback.BufferProfile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

private val dateTimeFormat = SimpleDateFormat("EEE MMM d, HH:mm", Locale.getDefault())

private fun formatDateTime(ms: Long): String = dateTimeFormat.format(Date(ms))

/** Shared top row for every settings sub-screen: back + title. */
@Composable
private fun PhoneSettingsTop(state: PhoneState, title: String) {
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        PhoneButton(text = "← Back", onClick = { state.screen = PhoneScreen.SETTINGS })
        Spacer(modifier = Modifier.width(12.dp))
        PhoneTitle(title)
    }
    Spacer(modifier = Modifier.height(16.dp))
}

@Composable
private fun PhoneSettingsScroll(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PhoneGoat.Background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        content()
    }
}

// ---------------------------------------------------------------------- hub

/**
 * Settings hub (v0.7.0, phone subset): Playback, TV Guide, Playlists,
 * Parental controls, Reminders, Backup & restore, Updates, About,
 * Diagnostics. What the phone does NOT have is listed at the bottom
 * instead of showing dead entries.
 */
@Composable
fun PhoneSettingsHub(state: PhoneState) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PhoneGoat.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        PhoneTitle("Settings")
        Spacer(modifier = Modifier.height(6.dp))
        PhoneStatus(state.backendStatus)
        Spacer(modifier = Modifier.height(16.dp))
        val entries = listOf(
            // Premium first when the Pro module is present (v0.8.0);
            // the free build has no Premium entry to tap.
            *if (ProBridge.hasPro) {
                arrayOf("Premium" to PhoneScreen.SET_PREMIUM)
            } else {
                emptyArray()
            },
            "Playback" to PhoneScreen.SET_PLAYBACK,
            "TV Guide" to PhoneScreen.SET_GUIDE,
            "Playlists" to PhoneScreen.PLAYLISTS,
            "Parental controls" to PhoneScreen.SET_PARENTAL,
            "Reminders" to PhoneScreen.REMINDERS,
            "Backup & restore" to PhoneScreen.SET_BACKUP,
            "Updates" to PhoneScreen.SET_UPDATES,
            "About" to PhoneScreen.SET_ABOUT,
            "Diagnostics" to PhoneScreen.SET_DIAGNOSTICS
        )
        for ((label, target) in entries) {
            PhoneButton(
                text = label,
                onClick = {
                    if (target == PhoneScreen.PLAYLISTS) {
                        state.playlistsReturnScreen = PhoneScreen.SETTINGS
                    }
                    state.screen = target
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        Spacer(modifier = Modifier.height(16.dp))
        PhoneSectionLabel("NOT ON THE PHONE")
        Spacer(modifier = Modifier.height(6.dp))
        PhoneBody(
            "Recording / DVR, MultiView and the VPN monitor are TV-only " +
                "and are not in the phone app. The Companion remote " +
                "control is TV-side only — this phone app is the full " +
                "North Streams player, not the remote.",
            fontSizeSp = 15,
            color = PhoneGoat.TextMuted
        )
    }
}

// ----------------------------------------------------------------- playback

@Composable
fun PhonePlaybackSettings(state: PhoneState) {
    val bufferProfile by state.settingsStore.bufferProfile
        .collectAsState(initial = BufferProfile.DEFAULT)
    val aspectMode by state.settingsStore.aspectMode
        .collectAsState(initial = AspectMode.DEFAULT)
    val playbackSpeed by state.settingsStore.playbackSpeed
        .collectAsState(initial = 1.0f)
    val decoderFallback by state.settingsStore.decoderFallback
        .collectAsState(initial = true)

    PhoneSettingsScroll {
        PhoneSettingsTop(state, "Playback")
        PhoneSectionLabel("BUFFER PROFILE (ANTI-FREEZE ENGINE)")
        Spacer(modifier = Modifier.height(8.dp))
        for (profile in BufferProfile.entries) {
            PhoneButton(
                text = (if (profile == bufferProfile) "● " else "") +
                    "${profile.label} — ${profile.minBufferMs / 1_000}s / " +
                    "${profile.maxBufferMs / 1_000}s buffer",
                red = profile == bufferProfile,
                onClick = {
                    state.scope.launch {
                        state.settingsStore.setBufferProfile(profile)
                    }
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        PhoneBody(
            "Balanced is the default. Stability holds more buffer for " +
                "unsteady connections; Low Latency holds less. The " +
                "engine applies the change to the stream now playing.",
            fontSizeSp = 14,
            color = PhoneGoat.TextMuted
        )
        Spacer(modifier = Modifier.height(16.dp))
        PhoneSectionLabel("ASPECT RATIO")
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (mode in AspectMode.entries) {
                PhoneButton(
                    text = (if (mode == aspectMode) "● " else "") + mode.label,
                    red = mode == aspectMode,
                    onClick = {
                        state.engine.setAspectMode(mode)
                        state.scope.launch {
                            state.settingsStore.setAspectMode(mode)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        PhoneSectionLabel("PLAYBACK SPEED")
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (speed in listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)) {
                PhoneButton(
                    text = (if (speed == playbackSpeed) "● " else "") +
                        if (speed == 1.0f) "1×" else "${speed}×",
                    red = speed == playbackSpeed,
                    onClick = {
                        state.engine.setPlaybackSpeed(speed)
                        state.scope.launch {
                            state.settingsStore.setPlaybackSpeed(speed)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        PhoneSectionLabel("DECODER FALLBACK")
        Spacer(modifier = Modifier.height(8.dp))
        PhoneButton(
            text = "Decoder fallback: " + if (decoderFallback) "On" else "Off",
            onClick = {
                state.scope.launch {
                    state.settingsStore.setDecoderFallback(!decoderFallback)
                }
            }
        )
        Spacer(modifier = Modifier.height(8.dp))
        PhoneBody(
            "When a hardware decoder fails, the player falls back to " +
                "another decoder instead of stopping. This is the only " +
                "decoder choice the player can honour — there is no " +
                "separate hardware/software decoder in this build.",
            fontSizeSp = 14,
            color = PhoneGoat.TextMuted
        )
    }
}

// -------------------------------------------------------------------- guide

@Composable
fun PhoneGuideSettings(state: PhoneState) {
    val hoursAhead by state.settingsStore.guideHoursAhead
        .collectAsState(initial = 6)

    PhoneSettingsScroll {
        PhoneSettingsTop(state, "TV Guide")
        PhoneSectionLabel("GUIDE HOURS AHEAD")
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (hours in listOf(6, 12, 24)) {
                PhoneButton(
                    text = (if (hours == hoursAhead) "● " else "") + "${hours}h",
                    red = hours == hoursAhead,
                    onClick = {
                        state.scope.launch {
                            state.settingsStore.setGuideHoursAhead(hours)
                        }
                        state.refreshGuide()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        PhoneBody(
            "How far ahead the guide fetches. The guide is fetched in " +
                "batches of 250 channels so no channels are dropped. " +
                "Playlist channels have no guide.",
            fontSizeSp = 14,
            color = PhoneGoat.TextMuted
        )
        Spacer(modifier = Modifier.height(16.dp))
        PhoneButton(text = "Refresh guide now", onClick = { state.refreshGuide() })
        state.guideStatus?.let {
            Spacer(modifier = Modifier.height(8.dp))
            PhoneStatus(it, warning = true)
        }
    }
}

// ----------------------------------------------------------------- parental

@Composable
fun PhoneParentalSettings(state: PhoneState) {
    val pinHash by state.settingsStore.parentalPinHash.collectAsState(initial = null)
    val lockedCategories by state.settingsStore.lockedCategories
        .collectAsState(initial = emptySet())
    val lockedChannelIds by state.settingsStore.lockedChannelIds
        .collectAsState(initial = emptySet())
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var pinMessage by remember { mutableStateOf<String?>(null) }

    val categories = remember(state.channels, state.playlistChannels) {
        (state.channels + state.playlistChannels)
            .flatMap { it.categories ?: emptyList() }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
    }

    PhoneSettingsScroll {
        PhoneSettingsTop(state, "Parental controls")
        PhoneBody(
            "A 4-digit PIN locks categories and individual channels. " +
                "The PIN is stored on this phone only, as a SHA-256 hash.",
            fontSizeSp = 15
        )
        Spacer(modifier = Modifier.height(16.dp))
        if (pinHash == null) {
            PhoneSectionLabel("SET A PIN")
            Spacer(modifier = Modifier.height(8.dp))
            PhoneTextField(
                value = newPin,
                onValueChange = { newPin = it.filter { c -> c.isDigit() }.take(4) },
                placeholder = "New 4-digit PIN",
                keyboardType = KeyboardType.NumberPassword,
                password = true
            )
            Spacer(modifier = Modifier.height(8.dp))
            PhoneTextField(
                value = confirmPin,
                onValueChange = { confirmPin = it.filter { c -> c.isDigit() }.take(4) },
                placeholder = "Confirm the PIN",
                keyboardType = KeyboardType.NumberPassword,
                password = true
            )
            Spacer(modifier = Modifier.height(8.dp))
            PhoneButton(
                text = "Set PIN",
                red = true,
                enabled = newPin.length == 4 && confirmPin.length == 4,
                onClick = {
                    if (newPin != confirmPin) {
                        pinError = "The two PINs do not match."
                    } else {
                        state.scope.launch {
                            state.settingsStore.setParentalPinHash(hashPin(newPin))
                        }
                        newPin = ""
                        confirmPin = ""
                        pinError = null
                        pinMessage = "PIN set."
                    }
                }
            )
        } else {
            PhoneSectionLabel("CHANGE OR REMOVE THE PIN")
            Spacer(modifier = Modifier.height(8.dp))
            PhoneTextField(
                value = currentPin,
                onValueChange = { currentPin = it.filter { c -> c.isDigit() }.take(4) },
                placeholder = "Current PIN",
                keyboardType = KeyboardType.NumberPassword,
                password = true
            )
            Spacer(modifier = Modifier.height(8.dp))
            PhoneTextField(
                value = newPin,
                onValueChange = { newPin = it.filter { c -> c.isDigit() }.take(4) },
                placeholder = "New 4-digit PIN",
                keyboardType = KeyboardType.NumberPassword,
                password = true
            )
            Spacer(modifier = Modifier.height(8.dp))
            PhoneTextField(
                value = confirmPin,
                onValueChange = { confirmPin = it.filter { c -> c.isDigit() }.take(4) },
                placeholder = "Confirm the new PIN",
                keyboardType = KeyboardType.NumberPassword,
                password = true
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row {
                PhoneButton(
                    text = "Change PIN",
                    red = true,
                    enabled = currentPin.length == 4 && newPin.length == 4 &&
                        confirmPin.length == 4,
                    onClick = {
                        if (!state.verifyPin(currentPin, pinHash)) {
                            pinError = "Current PIN is wrong."
                        } else if (newPin != confirmPin) {
                            pinError = "The two new PINs do not match."
                        } else {
                            state.scope.launch {
                                state.settingsStore.setParentalPinHash(hashPin(newPin))
                            }
                            currentPin = ""
                            newPin = ""
                            confirmPin = ""
                            pinError = null
                            pinMessage = "PIN changed."
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                PhoneButton(
                    text = "Remove PIN",
                    enabled = currentPin.length == 4,
                    onClick = {
                        if (!state.verifyPin(currentPin, pinHash)) {
                            pinError = "Current PIN is wrong."
                        } else {
                            state.scope.launch {
                                state.settingsStore.setParentalPinHash(null)
                                state.settingsStore.setLockedCategories(emptySet())
                                state.settingsStore.setLockedChannelIds(emptySet())
                            }
                            currentPin = ""
                            pinError = null
                            pinMessage = "PIN removed — all locks cleared."
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        pinError?.let {
            Spacer(modifier = Modifier.height(8.dp))
            PhoneStatus(it, warning = true)
        }
        pinMessage?.let {
            Spacer(modifier = Modifier.height(8.dp))
            PhoneStatus(it)
        }
        Spacer(modifier = Modifier.height(20.dp))
        PhoneSectionLabel("LOCKED CATEGORIES (${lockedCategories.size})")
        Spacer(modifier = Modifier.height(8.dp))
        if (pinHash == null) {
            PhoneBody(
                "Set a PIN first — categories can only be locked once a PIN exists.",
                fontSizeSp = 14,
                color = PhoneGoat.TextMuted
            )
        } else if (categories.isEmpty()) {
            PhoneBody(
                "No categories in the catalogue yet.",
                fontSizeSp = 14,
                color = PhoneGoat.TextMuted
            )
        } else {
            for (category in categories) {
                val locked = category in lockedCategories
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    PhoneBody(category, fontSizeSp = 15, modifier = Modifier.weight(1f))
                    PhoneButton(
                        text = if (locked) "Locked" else "Lock",
                        red = locked,
                        onClick = {
                            val next = lockedCategories.toMutableSet()
                            if (locked) next.remove(category) else next.add(category)
                            state.scope.launch {
                                state.settingsStore.setLockedCategories(next)
                            }
                        }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        PhoneSectionLabel("LOCKED CHANNELS (${lockedChannelIds.size})")
        Spacer(modifier = Modifier.height(8.dp))
        if (lockedChannelIds.isEmpty()) {
            PhoneBody(
                "No channels locked. Long-press a channel in Channels " +
                    "to lock it once a PIN is set.",
                fontSizeSp = 14,
                color = PhoneGoat.TextMuted
            )
        } else {
            val all = state.channels + state.playlistChannels
            for (id in lockedChannelIds) {
                val channel = all.firstOrNull { it.id == id }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    PhoneBody(
                        channel?.let { state.displayName(it) } ?: "Channel $id",
                        fontSizeSp = 15,
                        modifier = Modifier.weight(1f)
                    )
                    PhoneButton(
                        text = "Unlock",
                        onClick = {
                            val next = lockedChannelIds.toMutableSet()
                            next.remove(id)
                            state.scope.launch {
                                state.settingsStore.setLockedChannelIds(next)
                            }
                        }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- reminders

@Composable
fun PhoneRemindersScreen(state: PhoneState) {
    PhoneSettingsScroll {
        PhoneSettingsTop(state, "Reminders")
        PhoneBody(
            "Reminders alert while North Streams is open. If the app " +
                "was closed when a programme started, the reminder is " +
                "shown as missed the next time you open the app — " +
                "background delivery is best-effort and is never claimed " +
                "beyond what the phone actually did.",
            fontSizeSp = 15
        )
        Spacer(modifier = Modifier.height(16.dp))
        if (state.reminders.isEmpty()) {
            PhoneBody(
                "No reminders yet. Tap a programme in the Guide and " +
                    "choose “Set reminder”.",
                fontSizeSp = 15,
                color = PhoneGoat.TextMuted
            )
        }
        for (reminder in state.reminders) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PhoneGoat.CardShape)
                    .background(PhoneGoat.Surface)
                    .border(1.dp, PhoneGoat.Border, PhoneGoat.CardShape)
                    .padding(14.dp)
            ) {
                PhoneLine(reminder.programmeTitle, bold = true)
                PhoneBody(
                    "${reminder.channelName} · ${formatDateTime(reminder.startMs)}",
                    fontSizeSp = 14,
                    color = PhoneGoat.TextMuted
                )
                if (reminder.fired && !reminder.acknowledged) {
                    PhoneStatus("Started — missed while you were away.", warning = true)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhoneButton(
                        text = "Watch now",
                        red = true,
                        onClick = { state.watchReminder(reminder) },
                        modifier = Modifier.weight(1f)
                    )
                    PhoneButton(
                        text = "Cancel",
                        onClick = { state.cancelReminder(reminder) },
                        modifier = Modifier.weight(1f)
                    )
                    if (reminder.fired && !reminder.acknowledged) {
                        PhoneButton(
                            text = "Dismiss",
                            onClick = { state.acknowledgeReminder(reminder) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

// ------------------------------------------------------------------- backup

@Composable
fun PhoneBackupSettings(
    state: PhoneState,
    onExport: () -> Unit,
    onImport: () -> Unit
) {
    PhoneSettingsScroll {
        PhoneSettingsTop(state, "Backup & restore")
        PhoneBody(
            "One JSON file with your settings, favourites, channel " +
                "order, hidden channels, renames, disabled sources and " +
                "parental locks. The file is yours — nothing is uploaded.",
            fontSizeSp = 15
        )
        Spacer(modifier = Modifier.height(8.dp))
        PhoneBody(
            "Not in the backup: your parental PIN (a restored PIN you " +
                "forgot would lock you out) and your playlist logins " +
                "(passwords must never leave this phone in a file).",
            fontSizeSp = 14,
            color = PhoneGoat.TextMuted
        )
        Spacer(modifier = Modifier.height(16.dp))
        PhoneButton(
            text = "Export backup…",
            red = true,
            enabled = !state.backupBusy,
            onClick = {
                state.backupBusy = true
                onExport()
            }
        )
        Spacer(modifier = Modifier.height(8.dp))
        PhoneButton(
            text = "Restore from backup…",
            enabled = !state.backupBusy,
            onClick = {
                state.backupBusy = true
                onImport()
            }
        )
        state.backupStatus?.let {
            Spacer(modifier = Modifier.height(12.dp))
            PhoneStatus(it)
        }
    }
}

// ------------------------------------------------------------------ updates

@Composable
fun PhoneUpdatesSettings(state: PhoneState) {
    val context = LocalContext.current
    PhoneSettingsScroll {
        PhoneSettingsTop(state, "Updates")
        PhoneBody(
            "North Streams checks the update descriptor on " +
                "northstream.goat-tees.ca. A download is SHA-256-checked " +
                "against the descriptor AND signer-checked against the " +
                "installed app before install is offered.",
            fontSizeSp = 15
        )
        Spacer(modifier = Modifier.height(16.dp))
        PhoneStatus(state.updateCheckStatus)
        state.updateAvailable?.let { descriptor ->
            Spacer(modifier = Modifier.height(8.dp))
            PhoneBody(
                "Version ${descriptor.version ?: "?"} " +
                    "(code ${descriptor.versionCode ?: "?"})",
                fontSizeSp = 16
            )
            descriptor.changelog?.takeIf { it.isNotBlank() }?.let {
                Spacer(modifier = Modifier.height(6.dp))
                PhoneBody(it, fontSizeSp = 14, color = PhoneGoat.TextMuted)
            }
        }
        state.updateDownloadProgress?.let { progress ->
            Spacer(modifier = Modifier.height(8.dp))
            PhoneStatus("Download: $progress%")
        }
        state.updateDownloadStatus?.let {
            Spacer(modifier = Modifier.height(8.dp))
            PhoneStatus(it)
        }
        Spacer(modifier = Modifier.height(16.dp))
        PhoneButton(
            text = "Check for updates",
            red = true,
            enabled = !state.updateBusy,
            onClick = { state.checkForUpdates() }
        )
        if (state.updateAvailable != null) {
            Spacer(modifier = Modifier.height(8.dp))
            PhoneButton(
                text = "Download update",
                enabled = !state.updateBusy,
                onClick = { state.downloadUpdate() }
            )
        }
        if (state.updateInstallReady) {
            Spacer(modifier = Modifier.height(8.dp))
            PhoneButton(
                text = "Install update",
                red = true,
                onClick = {
                    state.installUpdateIntent()?.let { context.startActivity(it) }
                }
            )
        }
    }
}

// -------------------------------------------------------------------- about

@Composable
fun PhoneAboutSettings(state: PhoneState) {
    val context = LocalContext.current
    val logoBitmap = remember {
        runCatching {
            BitmapFactory.decodeResource(
                context.resources, R.drawable.north_streams_logo
            )
        }.getOrNull()
    }
    PhoneSettingsScroll {
        PhoneSettingsTop(state, "About")
        logoBitmap?.let { bitmap ->
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "North Streams logo",
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PhoneGoat.CardShape)
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
        PhoneTitle("North Streams")
        Spacer(modifier = Modifier.height(4.dp))
        PhoneBody(
            "by Triplejay Marketing Solutions, " +
                "a Goat-tees.ca open source project",
            fontSizeSp = 15
        )
        Spacer(modifier = Modifier.height(12.dp))
        PhoneBody("App version ${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})")
        PhoneBody("Backend version: ${state.backendVersionText}")
        PhoneBody(state.sourcesStatus)
        Spacer(modifier = Modifier.height(12.dp))
        PhoneBody(
            "Live TV from the free North Streams catalogue: Pluto TV, " +
                "Plex, Samsung TV Plus, Xumo Play and iptv-org — plus " +
                "playlists you add yourself. North Streams does not " +
                "carry Netflix, Hulu or Prime Video.",
            fontSizeSp = 15
        )
        Spacer(modifier = Modifier.height(12.dp))
        PhoneBody(
            "Movies & Series come from the Internet Archive " +
                "(public-domain feature films and classic TV).",
            fontSizeSp = 15
        )
    }
}

// -------------------------------------------------------------- diagnostics

@Composable
fun PhoneDiagnosticsSettings(state: PhoneState) {
    val apiLastResult by state.settingsStore.apiLastResult
        .collectAsState(initial = "Never fetched")
    val apiLastFetchMs by state.settingsStore.apiLastFetchMs
        .collectAsState(initial = 0L)
    LaunchedEffect(Unit) { state.loadDiagnostics() }

    PhoneSettingsScroll {
        PhoneSettingsTop(state, "Diagnostics")
        PhoneBody("Backend: ${state.backendStatus}")
        PhoneBody("Last API fetch: $apiLastResult" +
            if (apiLastFetchMs > 0) " (${state.formatAge(apiLastFetchMs)})" else "")
        PhoneBody("Channels: ${state.channels.size} catalogue + " +
            "${state.playlistChannels.size} playlist")
        PhoneBody("Guide channels: ${state.guide.size}")
        PhoneBody("Sources: ${state.sourcesStatus}")
        Spacer(modifier = Modifier.height(16.dp))
        PhoneSectionLabel("EVENT LOG (${state.diagnostics.size})")
        Spacer(modifier = Modifier.height(8.dp))
        if (state.diagnostics.isEmpty()) {
            PhoneBody(
                "No diagnostics recorded yet.",
                fontSizeSp = 14,
                color = PhoneGoat.TextMuted
            )
        }
        for (entry in state.diagnostics) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                PhoneBody(
                    "${formatDateTime(entry.ts)} · ${entry.type}",
                    fontSizeSp = 13,
                    color = PhoneGoat.TextMuted
                )
                PhoneBody(entry.message, fontSizeSp = 14)
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        PhoneButton(
            text = "Refresh",
            onClick = { state.loadDiagnostics() }
        )
    }
}
