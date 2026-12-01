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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import ca.goattees.northstream.data.UserPlaylist
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Playlists (v0.4.0, TiviMate model): the user enters their own
 * playlist/login ON THE DEVICE.
 *
 * - M3U playlist URL: fetched and parsed on-device.
 * - Xtream Codes login: server URL + username + password.
 * - Stalker Portal (v0.5.0): portal URL + MAC address (username) +
 *   optional password. Handshake → token → channel list; the channel
 *   `cmd` is resolved to a temporary link at play time, never stored.
 *
 * Playlist channels appear on Home alongside the catalogue, marked
 * "Playlist · <name>". The playlist data STAYS ON THE DEVICE (local
 * SQLite) and is NEVER sent to the shared backend catalogue. This is
 * how a paid subscription is used in the app: the user enters their
 * own subscription's playlist or login here.
 *
 * Each playlist card also edits in place (v0.4.1): Rename (display
 * name only — the URL / login underneath is untouched), Move up /
 * Move down (the stored playlist order, persisted on-device), Refresh
 * and Remove. The order is the order playlists are listed everywhere
 * else (Home Services row, merged playlist channels).
 */
@Composable
fun PlaylistsScreen(
    playlists: List<UserPlaylist>,
    statusMessage: String?,
    busy: Boolean,
    onAddM3u: (name: String, url: String) -> Unit,
    onAddXtream: (name: String, server: String, username: String, password: String) -> Unit,
    onAddStalker: (name: String, portal: String, mac: String, password: String) -> Unit,
    onRefresh: (UserPlaylist) -> Unit,
    onRemove: (UserPlaylist) -> Unit,
    onRename: (UserPlaylist, String) -> Unit,
    onMoveUp: (UserPlaylist) -> Unit,
    onMoveDown: (UserPlaylist) -> Unit,
    onBack: () -> Unit
) {
    val timeFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    var mode by remember { mutableStateOf<String?>(null) } // "m3u" | "xtream" | "stalker" | null
    var name by remember { mutableStateOf("") }
    var m3uUrl by remember { mutableStateOf("") }
    var server by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var renamingId by remember { mutableStateOf<Int?>(null) }
    var renameText by remember { mutableStateOf("") }
    val firstFocus = remember { FocusRequester() }
    val renameFocus = remember { FocusRequester() }
    // Focus lands on "Add M3U playlist" on entry (v0.4.1: the guide's
    // "Add playlist" button opens this screen — the button carried the
    // requester but nothing ever requested focus on it).
    LaunchedEffect(Unit) {
        delay(50)
        firstFocus.requestFocus()
    }
    LaunchedEffect(renamingId) {
        if (renamingId != null) {
            delay(50)
            renameFocus.requestFocus()
        }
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
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Playlists",
                        style = MaterialTheme.typography.headlineLarge,
                        color = Goat.Text
                    )
                    Button(onClick = onBack) { Text("Back") }
                }
            }
            item {
                SettingsBody(
                    "Add your own playlist or subscription here. Channels " +
                        "from your playlists appear on Home next to the " +
                        "catalogue, marked as yours. Everything you enter " +
                        "stays on this TV — it is never sent to the North " +
                        "Streams backend or to anyone else."
                )
            }
            if (statusMessage != null) {
                item {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 18.sp,
                        color = Goat.TextSecondary
                    )
                }
            }
            if (playlists.isEmpty()) {
                item {
                    SettingsBody("No playlists added yet.")
                }
            } else {
                itemsIndexed(playlists, key = { _, playlist -> playlist.id }) { index, playlist ->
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
                                text = playlist.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontSize = 26.sp,
                                color = Goat.Text
                            )
                            val detail = buildList {
                                add(
                                    when (playlist.kind) {
                                        "xtream" -> "Xtream Codes login"
                                        "stalker" -> "Stalker Portal"
                                        else -> "M3U playlist"
                                    }
                                )
                                add("${playlist.channelCount} channel(s)")
                                if (playlist.lastRefreshMs > 0) {
                                    add("refreshed ${timeFormat.format(Date(playlist.lastRefreshMs))}")
                                }
                            }.joinToString(" · ")
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.bodyMedium,
                                fontSize = 18.sp,
                                color = Goat.TextMuted
                            )
                            playlist.lastError?.let { error ->
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Last refresh failed: $error",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontSize = 18.sp,
                                    color = Goat.Warning
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            if (renamingId == playlist.id) {
                                // Rename (v0.4.1): same text-field pattern
                                // as Manage channels — on-screen keyboard,
                                // pre-filled with the current name. Only
                                // the display name changes; the URL /
                                // server login underneath is untouched.
                                SettingsTextField(
                                    label = "Playlist name",
                                    value = renameText,
                                    onValueChange = { renameText = it },
                                    focusRequester = renameFocus
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Button(
                                        onClick = {
                                            onRename(playlist, renameText.trim())
                                            renamingId = null
                                        },
                                        enabled = !busy && renameText.isNotBlank()
                                    ) { Text("Save name", fontSize = 18.sp) }
                                    Button(onClick = { renamingId = null }) {
                                        Text("Cancel", fontSize = 18.sp)
                                    }
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Button(
                                        onClick = { onRefresh(playlist) },
                                        enabled = !busy
                                    ) { Text("Refresh", fontSize = 18.sp) }
                                    Button(
                                        onClick = { onRemove(playlist) },
                                        enabled = !busy
                                    ) { Text("Remove", fontSize = 18.sp) }
                                    Button(
                                        onClick = {
                                            renameText = playlist.name
                                            renamingId = playlist.id
                                        },
                                        enabled = !busy
                                    ) { Text("Rename", fontSize = 18.sp) }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Button(
                                        onClick = { onMoveUp(playlist) },
                                        enabled = !busy && index > 0
                                    ) { Text("Move up", fontSize = 18.sp) }
                                    Button(
                                        onClick = { onMoveDown(playlist) },
                                        enabled = !busy && index < playlists.lastIndex
                                    ) { Text("Move down", fontSize = 18.sp) }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { mode = "m3u" },
                        modifier = Modifier.focusRequester(firstFocus)
                    ) { Text("Add M3U playlist", fontSize = 18.sp) }
                    Button(onClick = { mode = "xtream" }) {
                        Text("Add Xtream Codes login", fontSize = 18.sp)
                    }
                    Button(onClick = { mode = "stalker" }) {
                        Text("Add Stalker Portal", fontSize = 18.sp)
                    }
                }
            }

            if (mode == "m3u") {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        SettingsTextField(
                            label = "Playlist name",
                            value = name,
                            onValueChange = { name = it },
                            placeholder = "e.g. My subscription"
                        )
                        SettingsTextField(
                            label = "M3U playlist URL",
                            value = m3uUrl,
                            onValueChange = { m3uUrl = it },
                            placeholder = "https://…/playlist.m3u"
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = {
                                    onAddM3u(name.trim(), m3uUrl.trim())
                                },
                                enabled = !busy && name.isNotBlank() && m3uUrl.isNotBlank()
                            ) { Text("Add playlist", fontSize = 18.sp) }
                            Button(onClick = { mode = null }) {
                                Text("Cancel", fontSize = 18.sp)
                            }
                        }
                    }
                }
            }

            if (mode == "xtream") {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        SettingsBody(
                            "Your Xtream Codes login is stored on this TV only " +
                                "and is used only to fetch your own channels from " +
                                "your own server. It is never logged and never " +
                                "leaves the device except to your server."
                        )
                        SettingsTextField(
                            label = "Name",
                            value = name,
                            onValueChange = { name = it },
                            placeholder = "e.g. My subscription"
                        )
                        SettingsTextField(
                            label = "Server URL",
                            value = server,
                            onValueChange = { server = it },
                            placeholder = "https://example.com:8080"
                        )
                        SettingsTextField(
                            label = "Username",
                            value = username,
                            onValueChange = { username = it }
                        )
                        SettingsTextField(
                            label = "Password",
                            value = password,
                            onValueChange = { password = it },
                            isPassword = true
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = {
                                    onAddXtream(
                                        name.trim(), server.trim(),
                                        username.trim(), password
                                    )
                                },
                                enabled = !busy && name.isNotBlank() &&
                                    server.isNotBlank() && username.isNotBlank() &&
                                    password.isNotEmpty()
                            ) { Text("Add login", fontSize = 18.sp) }
                            Button(onClick = { mode = null }) {
                                Text("Cancel", fontSize = 18.sp)
                            }
                        }
                    }
                }
            }
            if (mode == "stalker") {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        SettingsBody(
                            "Your Stalker Portal login is stored on this TV only " +
                                "and is used only to fetch your own channels from " +
                                "your own portal. The MAC address is how the " +
                                "portal knows your device — it is your username " +
                                "here. The password is only needed if your portal " +
                                "also asks for one. Nothing is ever logged and " +
                                "nothing leaves the device except to your portal."
                        )
                        SettingsTextField(
                            label = "Name",
                            value = name,
                            onValueChange = { name = it },
                            placeholder = "e.g. My subscription"
                        )
                        SettingsTextField(
                            label = "Portal URL",
                            value = server,
                            onValueChange = { server = it },
                            placeholder = "https://example.com:8080/c/"
                        )
                        SettingsTextField(
                            label = "MAC address",
                            value = username,
                            onValueChange = { username = it },
                            placeholder = "00:1A:79:XX:XX:XX"
                        )
                        SettingsTextField(
                            label = "Password (only if your portal asks for one)",
                            value = password,
                            onValueChange = { password = it },
                            isPassword = true
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = {
                                    onAddStalker(
                                        name.trim(), server.trim(),
                                        username.trim(), password
                                    )
                                },
                                enabled = !busy && name.isNotBlank() &&
                                    server.isNotBlank() && username.isNotBlank()
                            ) { Text("Add portal", fontSize = 18.sp) }
                            Button(onClick = { mode = null }) {
                                Text("Cancel", fontSize = 18.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
