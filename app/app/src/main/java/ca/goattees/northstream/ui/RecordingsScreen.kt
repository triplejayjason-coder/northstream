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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import ca.goattees.northstream.data.Recording
import ca.goattees.northstream.data.ScheduledRecording
import ca.goattees.northstream.data.SeriesSubscription
import ca.goattees.northstream.data.SettingsStore
import ca.goattees.northstream.data.formatBytes
import ca.goattees.northstream.data.formatRecordingDuration
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Recordings / DVR (v0.6.0): recorded programmes, scheduled
 * recordings, series subscriptions, and the recording settings.
 *
 * Honest limits, stated on the screen: only unencrypted HLS can be
 * recorded (encrypted streams are refused, never faked); a scheduled
 * recording only starts while North Streams is open — Fire TV
 * background limits mean the app cannot reliably start itself, so a
 * programme that passed entirely while the app was closed shows as
 * missed; a recording stops if the app leaves the foreground. Series
 * recording covers only the showings the guide knows about (the
 * fetched window); new showings are picked up when the guide
 * refreshes.
 */
@Composable
fun RecordingsScreen(
    recordings: List<Recording>,
    scheduled: List<ScheduledRecording>,
    subscriptions: List<SeriesSubscription>,
    storageLabel: String,
    storageFreeText: String,
    storageUsedText: String,
    recordingStorage: String,
    timeshiftEnabled: Boolean,
    timeshiftMinutes: Int,
    retentionDays: Int,
    maxRecordingMinutes: Int,
    cleanupStatus: String?,
    onPlayRecording: (Recording) -> Unit,
    onDeleteRecording: (Recording) -> Unit,
    onCancelScheduled: (ScheduledRecording) -> Unit,
    onCancelSubscription: (SeriesSubscription) -> Unit,
    onDeleteOld: () -> Unit,
    onSelectStorage: (String) -> Unit,
    onToggleTimeshift: (Boolean) -> Unit,
    onSelectTimeshiftMinutes: (Int) -> Unit,
    onSelectRetention: (Int) -> Unit,
    onSelectMaxMinutes: (Int) -> Unit,
    onBack: () -> Unit
) {
    val timeFormat = remember {
        SimpleDateFormat("EEE MMM d, HH:mm", Locale.getDefault())
    }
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Recordings",
                        style = MaterialTheme.typography.headlineLarge,
                        color = Goat.Text
                    )
                    Button(onClick = onBack) { Text("Back", fontSize = 18.sp) }
                }
            }
            item {
                SettingsBody(
                    "Recordings are the stream's own segments saved on " +
                        "this TV — nothing is transcoded and nothing leaves " +
                        "the device. Only live, unencrypted HLS streams can " +
                        "be recorded: encrypted streams are refused, and " +
                        "films and catch-up cannot be recorded. A scheduled " +
                        "recording starts only while North Streams is open; " +
                        "if the app was closed for the whole programme it " +
                        "shows as missed. A recording stops if the app " +
                        "leaves the foreground."
                )
            }
            item {
                SettingsSectionTitle("Recorded programmes")
            }
            if (recordings.isEmpty()) {
                item {
                    SettingsBody(
                        "No recordings yet. Press ● Record while watching a " +
                            "live channel, or long-press OK on a programme in " +
                            "the guide to record it."
                    )
                }
            } else {
                items(recordings, key = { it.id }) { recording ->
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
                                text = recording.programmeTitle ?: recording.channelName,
                                style = MaterialTheme.typography.titleMedium,
                                fontSize = 26.sp,
                                color = Goat.Text
                            )
                            val status = when (recording.status) {
                                "recording" -> "● Recording now"
                                "complete" -> "Recorded"
                                "stopped" -> "Stopped early"
                                "failed" -> "Failed"
                                else -> recording.status
                            }
                            Text(
                                text = "${recording.channelName}  ·  $status  ·  " +
                                    timeFormat.format(Date(recording.startedMs)) +
                                    if (recording.durationMs > 0) {
                                        "  ·  ${formatRecordingDuration(recording.durationMs)}"
                                    } else {
                                        ""
                                    } +
                                    if (recording.sizeBytes > 0) {
                                        "  ·  ${formatBytes(recording.sizeBytes)}"
                                    } else {
                                        ""
                                    },
                                style = MaterialTheme.typography.bodyMedium,
                                fontSize = 18.sp,
                                color = Goat.TextSecondary
                            )
                            recording.reason?.takeIf { it.isNotBlank() }?.let { reason ->
                                Text(
                                    text = reason,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontSize = 18.sp,
                                    color = Goat.TextMuted
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (recording.status != "recording" &&
                                    recording.status != "failed"
                                ) {
                                    Button(onClick = { onPlayRecording(recording) }) {
                                        Text("Play", fontSize = 18.sp)
                                    }
                                }
                                Button(onClick = { onDeleteRecording(recording) }) {
                                    Text("Delete", fontSize = 18.sp)
                                }
                            }
                        }
                    }
                }
            }
            item {
                SettingsSectionTitle("Scheduled recordings")
            }
            if (scheduled.isEmpty()) {
                item {
                    SettingsBody(
                        "Nothing scheduled. Long-press OK on a programme in " +
                            "the guide to record it."
                    )
                }
            } else {
                items(scheduled, key = { it.id }) { item ->
                    val status = when (item.status) {
                        "scheduled" -> "Scheduled"
                        "recording" -> "● Recording now"
                        "done" -> "Done"
                        "missed" -> "Missed — the app was closed"
                        "cancelled" -> "Cancelled"
                        "failed" -> "Failed"
                        else -> item.status
                    }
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
                                text = item.programmeTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontSize = 26.sp,
                                color = Goat.Text
                            )
                            Text(
                                text = "${item.channelName}  ·  $status  ·  " +
                                    timeFormat.format(Date(item.startMs)) +
                                    " – " +
                                    timeFormat.format(Date(item.stopMs)),
                                style = MaterialTheme.typography.bodyMedium,
                                fontSize = 18.sp,
                                color = Goat.TextSecondary
                            )
                            item.reason?.takeIf { it.isNotBlank() }?.let { reason ->
                                Text(
                                    text = reason,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontSize = 18.sp,
                                    color = Goat.TextMuted
                                )
                            }
                            if (item.status == "scheduled") {
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(onClick = { onCancelScheduled(item) }) {
                                    Text("Cancel", fontSize = 18.sp)
                                }
                            }
                        }
                    }
                }
            }
            item {
                SettingsSectionTitle("Series recordings")
            }
            if (subscriptions.isEmpty()) {
                item {
                    SettingsBody(
                        "No series set to record. Long-press OK on a " +
                            "programme in the guide and choose \"Record series\" " +
                            "to record every future showing of that title on " +
                            "that channel — only the showings the guide knows " +
                            "about are scheduled, and new ones are picked up " +
                            "when the guide refreshes."
                    )
                }
            } else {
                items(subscriptions, key = { it.id }) { sub ->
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
                                text = sub.titleDisplay,
                                style = MaterialTheme.typography.titleMedium,
                                fontSize = 26.sp,
                                color = Goat.Text
                            )
                            Text(
                                text = sub.channelName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontSize = 18.sp,
                                color = Goat.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(onClick = { onCancelSubscription(sub) }) {
                                Text("Stop recording this series", fontSize = 18.sp)
                            }
                        }
                    }
                }
            }
            item {
                SettingsSectionTitle("Storage")
            }
            item {
                SettingsBody("Recordings folder: $storageLabel")
            }
            item {
                SettingsBody(
                    "Free space: $storageFreeText  ·  Used by recordings: $storageUsedText"
                )
            }
            item {
                OptionRow(
                    label = "Recording storage",
                    options = listOf(
                        "Device storage (recommended)",
                        "App internal storage"
                    ),
                    selectedIndex = if (recordingStorage == SettingsStore.RECORDING_INTERNAL) 1 else 0,
                    onSelect = { index ->
                        onSelectStorage(
                            if (index == 1) SettingsStore.RECORDING_INTERNAL
                            else SettingsStore.RECORDING_EXTERNAL
                        )
                    }
                )
            }
            item {
                SettingsBody(
                    "Both locations are the app's own storage on this TV " +
                        "and need no permission. Recordings already made " +
                        "stay where they were recorded; the choice applies " +
                        "to new recordings."
                )
            }
            item {
                Button(onClick = onDeleteOld) {
                    Text("Delete old recordings now", fontSize = 18.sp)
                }
            }
            if (cleanupStatus != null) {
                item {
                    Text(
                        text = cleanupStatus,
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 18.sp,
                        color = Goat.TextSecondary
                    )
                }
            }
            item {
                OptionRow(
                    label = "Delete finished recordings older than",
                    options = listOf("7 days", "14 days", "30 days", "Never"),
                    selectedIndex = when (retentionDays) {
                        7 -> 0
                        14 -> 1
                        0 -> 3
                        else -> 2
                    },
                    onSelect = { index ->
                        onSelectRetention(listOf(7, 14, 30, 0)[index])
                    }
                )
            }
            item {
                OptionRow(
                    label = "Longest single recording",
                    options = listOf("1 hour", "2 hours", "4 hours"),
                    selectedIndex = when (maxRecordingMinutes) {
                        60 -> 0
                        240 -> 2
                        else -> 1
                    },
                    onSelect = { index ->
                        onSelectMaxMinutes(listOf(60, 120, 240)[index])
                    }
                )
            }
            item {
                SettingsSectionTitle("Pause live TV (time-shift)")
            }
            item {
                SettingsBody(
                    "While a live channel plays, the last few minutes are " +
                        "kept in a ring buffer on this TV. Pausing for " +
                        "longer than the live window lets you resume from " +
                        "the paused point instead of jumping to live. The " +
                        "buffer costs bandwidth (the stream is fetched " +
                        "twice while watching) and disk; it is deleted when " +
                        "playback stops. It works only for live, unencrypted " +
                        "HLS channels — the same rule as recording."
                )
            }
            item {
                ToggleRow(
                    label = "Pause live TV (time-shift)",
                    enabled = timeshiftEnabled,
                    onToggle = { onToggleTimeshift(!timeshiftEnabled) }
                )
            }
            if (timeshiftEnabled) {
                item {
                    OptionRow(
                        label = "Time-shift buffer",
                        options = listOf("15 minutes", "30 minutes", "60 minutes"),
                        selectedIndex = when (timeshiftMinutes) {
                            15 -> 0
                            60 -> 2
                            else -> 1
                        },
                        onSelect = { index ->
                            onSelectTimeshiftMinutes(listOf(15, 30, 60)[index])
                        }
                    )
                }
            }
            item {
                SettingsBody(
                    "Recording is a hardware-tested milestone: this build " +
                        "ships the feature, but it is only proven once it " +
                        "has been tried on the Hisense 55E6SF — storage, " +
                        "recording, scheduling, interruptions, storage " +
                        "management and playback of recordings."
                )
            }
        }
    }
}
