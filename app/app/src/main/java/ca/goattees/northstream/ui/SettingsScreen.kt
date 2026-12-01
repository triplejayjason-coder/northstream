package ca.goattees.northstream.ui

import android.content.ActivityNotFoundException
import android.content.Intent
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import ca.goattees.northstream.data.DiagnosticEntry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One entry in the settings hub list. */
data class SettingsSection(val id: String, val title: String, val summary: String)

/** Premium section (v0.8.0): shown only when the Pro module is present. */
val PREMIUM_SECTION = SettingsSection(
    "premium", "Premium", "Licence, cloud sync and upgrade"
)

/** All settings sections (v0.4.0, TiviMate-style). Recording arrived in
 * v0.6.0 (its own section below); catch-up and VOD arrived in v0.5.0
 * (catch-up from the guide, VOD from the Movies / Series screens on
 * Home); reminders live in their own section below. */
val SETTINGS_SECTIONS = listOf(
    SettingsSection("appearance", "Appearance", "Theme, accent and clock format"),
    SettingsSection("playback", "Playback", "Audio and subtitles, aspect ratio, speed, buffer profile, decoder fallback, MultiView"),
    SettingsSection("guide", "TV Guide", "Guide options and refresh, catch-up note"),
    SettingsSection("reminders", "Reminders", "Programme reminders — alerts while the app is running"),
    SettingsSection("recordings", "Recordings", "Recorded programmes, scheduled and series recordings, storage and time-shift"),
    SettingsSection("companion", "Companion", "Phone remote — pair your phone to control North Streams"),
    SettingsSection("playlists", "Playlists", "Your own playlists and subscriptions, on this device only"),
    SettingsSection("channels", "Channel management", "Favorites, hiding, renaming, order and locks"),
    SettingsSection("sources", "Sources", "Which services' channels are shown"),
    SettingsSection("parental", "Parental controls", "PIN lock for channels and categories"),
    SettingsSection("vpn", "VPN & network", "VPN connection status (status only)"),
    SettingsSection("startup", "Startup", "Start North Streams automatically at device startup"),
    SettingsSection("backup", "Backup & restore", "Save settings and favorites to one file, restore them back"),
    SettingsSection("updates", "Updates", "Check for, download and install app updates"),
    SettingsSection("about", "About", "Version and credits"),
    SettingsSection("diagnostics", "Diagnostics", "Playback stability log")
)

/**
 * The sections a screen actually shows. Premium sits second (right
 * after Appearance) when the Pro module is present, and is absent
 * entirely from the free build — the free app has no Premium entry
 * to tap. Both the Settings hub and the guide's right drawer use
 * this one function so they can never disagree.
 */
fun settingsSections(includePremium: Boolean): List<SettingsSection> =
    if (includePremium) {
        listOf(SETTINGS_SECTIONS.first(), PREMIUM_SECTION) + SETTINGS_SECTIONS.drop(1)
    } else {
        SETTINGS_SECTIONS
    }

/**
 * Settings hub (v0.4.0): a TiviMate-style section list. Each row opens
 * its own screen; the hub itself holds no settings.
 */
@Composable
fun SettingsScreen(
    onOpenSection: (String) -> Unit,
    onBack: () -> Unit,
    includePremium: Boolean = false
) {
    val firstFocus = remember { FocusRequester() }
    BackHandler(onBack = onBack)
    val sections = remember(includePremium) { settingsSections(includePremium) }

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
                        text = "Settings",
                        style = MaterialTheme.typography.headlineLarge,
                        color = Goat.Text
                    )
                    Button(onClick = onBack) { Text("Back") }
                }
            }
            items(sections) { section ->
                Card(
                    onClick = { onOpenSection(section.id) },
                    shape = Goat.CardShape,
                    colors = CardDefaults.colors(
                        containerColor = Goat.Surface,
                        contentColor = Goat.Text
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (section == sections.first()) {
                                Modifier.focusRequester(firstFocus)
                            } else {
                                Modifier
                            }
                        )
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = section.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 26.sp,
                            color = Goat.Text
                        )
                        Text(
                            text = section.summary,
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 18.sp,
                            color = Goat.TextSecondary
                        )
                    }
                }
            }
        }
    }
}

/** Diagnostics viewer: bounded on-device log (§8.1), newest first. */
@Composable
fun DiagnosticsScreen(
    entries: List<DiagnosticEntry>,
    onClear: () -> Unit,
    onBack: () -> Unit
) {
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val context = LocalContext.current
    var shareFailed by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)

    fun shareLog() {
        val text = buildString {
            append("North Streams diagnostics log — ${entries.size} entries, newest first\n\n")
            entries.forEach { entry ->
                append("${timeFormat.format(Date(entry.ts))}  ·  ${entry.type}\n${entry.message}\n\n")
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "North Streams diagnostics log")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        try {
            context.startActivity(Intent.createChooser(intent, "Share diagnostics log"))
            shareFailed = false
        } catch (e: ActivityNotFoundException) {
            shareFailed = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Goat.Background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 48.dp, vertical = 36.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Diagnostics",
                    style = MaterialTheme.typography.headlineLarge,
                    color = Goat.Text
                )
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Button(onClick = ::shareLog) { Text("Share log") }
                    Button(onClick = onClear) { Text("Clear log") }
                    Button(onClick = onBack) { Text("Back") }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Playback stability log — rebuffers, load errors, track changes, " +
                    "retries and recovery actions. Kept on-device only, max ~200 entries.",
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 18.sp,
                color = Goat.TextSecondary
            )
            if (shareFailed) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "No app on this TV can share text — use photos of this screen instead.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 18.sp,
                    color = Goat.TextSecondary
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            if (entries.isEmpty()) {
                Text(
                    text = "No diagnostics yet — play the test stream to generate entries.",
                    style = MaterialTheme.typography.bodyLarge,
                    fontSize = 18.sp,
                    color = Goat.TextSecondary
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(entries) { entry ->
                        Card(
                            onClick = {},
                            shape = Goat.CardShape,
                            colors = CardDefaults.colors(
                                containerColor = Goat.Surface,
                                contentColor = Goat.Text
                            )
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "${timeFormat.format(Date(entry.ts))}  ·  ${entry.type}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontSize = 22.sp,
                                    color = Goat.Text
                                )
                                Text(
                                    text = entry.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontSize = 18.sp,
                                    color = Goat.TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
