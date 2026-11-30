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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import ca.goattees.northstream.data.DiagnosticEntry
import ca.goattees.northstream.data.SourceInfo
import ca.goattees.northstream.playback.BufferProfile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Settings screen (DataStore-backed):
 * - Playback: buffer profile (Balanced / Stability / Low Latency).
 * - Startup: "Start NorthStream automatically at device startup"
 *   (default Off; Phase 6 feature, foundation only here).
 * - Sources (Phase 3): enabled/approved sources from the backend, each
 *   switchable on or off. Disabling a source hides its channels from
 *   Home; it deletes nothing, and a stream still needs its own approval
 *   before it can play.
 * - API status: last fetch result + time.
 * - Diagnostics viewer entry point.
 */
@Composable
fun SettingsScreen(
    bufferProfile: BufferProfile,
    startOnBoot: Boolean,
    apiLastResult: String,
    apiLastFetchText: String,
    appVersionText: String,
    backendVersionText: String,
    sources: List<SourceInfo>,
    sourcesStatus: String,
    disabledSourceIds: Set<Int>,
    onToggleSource: (SourceInfo, Boolean) -> Unit,
    onSelectBufferProfile: (BufferProfile) -> Unit,
    onToggleStartOnBoot: (Boolean) -> Unit,
    onOpenDiagnostics: () -> Unit,
    onBack: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    BackHandler(onBack = onBack)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0A))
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
                        color = Color.White
                    )
                    Button(onClick = onBack) { Text("Back") }
                }
            }

            item {
                Text(
                    text = "Playback — buffer profile",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
                Text(
                    text = "Balanced is the default. Stability uses larger buffers and is " +
                        "applied only if the device can sustain it, otherwise it falls " +
                        "back to Balanced.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFCCCCCC)
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    BufferProfile.entries.forEachIndexed { index, profile ->
                        Button(
                            onClick = { onSelectBufferProfile(profile) },
                            modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier
                        ) {
                            Text(
                                if (profile == bufferProfile) "● ${profile.label}" else profile.label
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Startup",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
                Text(
                    text = "Start NorthStream automatically at device startup. " +
                        "Fire TV OS may restrict automatic startup for third-party apps; " +
                        "if it does not start, open NorthStream from your launcher.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFCCCCCC)
                )
            }
            item {
                Button(onClick = { onToggleStartOnBoot(!startOnBoot) }) {
                    Text(if (startOnBoot) "Start on boot: On" else "Start on boot: Off")
                }
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Backend API",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
                Text(
                    text = "Last fetch: $apiLastResult ($apiLastFetchText)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFCCCCCC)
                )
                Text(
                    text = "Backend version: $backendVersionText",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFCCCCCC)
                )
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Sources",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
                Text(
                    text = "Only sources that are enabled and approved on the backend " +
                        "are listed. Switching one off hides its channels from Home. " +
                        "It deletes nothing, and a stream still needs its own " +
                        "approval before it can play.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFCCCCCC)
                )
            }
            if (sources.isEmpty()) {
                item {
                    Text(
                        text = sourcesStatus,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFCCCCCC)
                    )
                }
            } else {
                items(sources) { source ->
                    val enabled = source.id !in disabledSourceIds
                    Card(onClick = {}) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                text = source.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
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
                                    color = Color(0xFFCCCCCC)
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(onClick = { onToggleSource(source, !enabled) }) {
                                Text(if (enabled) "Enabled — tap to disable" else "Disabled — tap to enable")
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Diagnostics",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
            }
            item {
                Button(onClick = onOpenDiagnostics) { Text("View diagnostics log") }
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "NorthStream $appVersionText",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF888888)
                )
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
            append("NorthStream diagnostics log — ${entries.size} entries, newest first\n\n")
            entries.forEach { entry ->
                append("${timeFormat.format(Date(entry.ts))}  ·  ${entry.type}\n${entry.message}\n\n")
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "NorthStream diagnostics log")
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
            .background(Color(0xFF0A0A0A))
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
                    color = Color.White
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
                color = Color(0xFFE0E0E0)
            )
            if (shareFailed) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "No app on this TV can share text — use photos of this screen instead.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 18.sp,
                    color = Color(0xFFE0E0E0)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            if (entries.isEmpty()) {
                Text(
                    text = "No diagnostics yet — play the test stream to generate entries.",
                    style = MaterialTheme.typography.bodyLarge,
                    fontSize = 18.sp,
                    color = Color(0xFFE0E0E0)
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(entries) { entry ->
                        Card(
                            onClick = {},
                            colors = CardDefaults.colors(
                                containerColor = Color(0xFF1A1A1A),
                                contentColor = Color.White
                            )
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "${timeFormat.format(Date(entry.ts))}  ·  ${entry.type}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontSize = 22.sp,
                                    color = Color.White
                                )
                                Text(
                                    text = entry.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontSize = 18.sp,
                                    color = Color(0xFFE0E0E0)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
