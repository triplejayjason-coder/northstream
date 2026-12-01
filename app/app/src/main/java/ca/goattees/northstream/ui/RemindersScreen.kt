package ca.goattees.northstream.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import ca.goattees.northstream.data.Reminder
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * In-app reminder alert (v0.5.0): shown while the app is running when
 * a reminder's start time arrives, or once on opening when a reminder
 * fired while the app was closed (then it says so). D-pad navigable,
 * Back dismisses. "Watch now" plays the channel live.
 */
@Composable
fun ReminderAlertDialog(
    reminder: Reminder,
    wasAway: Boolean,
    onWatchNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val watchFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(50)
        watchFocus.requestFocus()
    }
    BackHandler(onBack = onDismiss)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(640.dp)
                .background(Goat.SurfaceMuted, shape = RoundedCornerShape(16.dp))
                .border(1.dp, Goat.Border, shape = RoundedCornerShape(16.dp))
                .padding(horizontal = 24.dp, vertical = 24.dp)
        ) {
            Column {
                Text(
                    text = if (wasAway) "Reminder — started while you were away"
                    else "Reminder — starting now",
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 28.sp,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = reminder.programmeTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 24.sp,
                    color = Color.White
                )
                Text(
                    text = reminder.channelName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 20.sp,
                    color = Color(0xFFE0E0E0)
                )
                Spacer(modifier = Modifier.height(24.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = onWatchNow,
                        modifier = Modifier.focusRequester(watchFocus)
                    ) { Text("Watch now", fontSize = 18.sp) }
                    Button(onClick = onDismiss) { Text("Dismiss", fontSize = 18.sp) }
                }
            }
        }
    }
}

/**
 * Show reminders (v0.5.0): the list and management screen. Reminders
 * are set from a guide programme (long-press OK on the programme) and
 * stored on-device only.
 *
 * Honest delivery, stated on the screen: the app alerts while it is
 * running. If the app is closed at the start time, Fire TV background
 * limits mean the alert may be delayed or may not fire at all — the
 * reminder then shows here as missed. A reboot clears pending alarms
 * until the app runs again (they are re-scheduled at boot).
 */
@Composable
fun RemindersScreen(
    reminders: List<Reminder>,
    channelExists: (Int) -> Boolean,
    onCancel: (Reminder) -> Unit,
    onDismissMissed: (Reminder) -> Unit,
    onWatchNow: (Reminder) -> Unit,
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
                        text = "Reminders",
                        style = MaterialTheme.typography.headlineLarge,
                        color = Goat.Text
                    )
                    Button(onClick = onBack) { Text("Back", fontSize = 18.sp) }
                }
            }
            item {
                SettingsBody(
                    "Reminders alert while North Streams is running. If the " +
                        "app is closed when a programme starts, Fire TV may " +
                        "delay the alert or not deliver it — the reminder " +
                        "then shows here as missed. Restarting the TV clears " +
                        "pending alerts until the app runs again. Set a " +
                        "reminder from the guide: long-press OK on a programme."
                )
            }
            if (reminders.isEmpty()) {
                item {
                    SettingsBody("No reminders set yet.")
                }
            } else {
                items(reminders, key = { it.id }) { reminder ->
                    val now = System.currentTimeMillis()
                    val started = reminder.startMs <= now
                    val missed = reminder.fired && !reminder.acknowledged && started
                    val status = when {
                        missed -> "Missed — started at " +
                            timeFormat.format(Date(reminder.startMs))
                        reminder.fired -> "Started at " +
                            timeFormat.format(Date(reminder.startMs))
                        started -> "Starting now"
                        else -> "Starts ${timeFormat.format(Date(reminder.startMs))}"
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
                                text = reminder.programmeTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontSize = 26.sp,
                                color = Goat.Text
                            )
                            Text(
                                text = "${reminder.channelName}  ·  $status",
                                style = MaterialTheme.typography.bodyMedium,
                                fontSize = 18.sp,
                                color = Goat.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (!reminder.fired && !started) {
                                    Button(onClick = { onCancel(reminder) }) {
                                        Text("Cancel reminder", fontSize = 18.sp)
                                    }
                                }
                                if (missed) {
                                    Button(onClick = { onDismissMissed(reminder) }) {
                                        Text("Dismiss", fontSize = 18.sp)
                                    }
                                }
                                if (started && channelExists(reminder.channelId)) {
                                    Button(onClick = { onWatchNow(reminder) }) {
                                        Text("Watch now", fontSize = 18.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
