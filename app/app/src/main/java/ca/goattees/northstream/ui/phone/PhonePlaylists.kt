package ca.goattees.northstream.ui.phone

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ca.goattees.northstream.data.UserPlaylist

/**
 * User playlists (v0.7.0, TiviMate model — same as the TV): the user
 * enters an M3U URL or an Xtream Codes / Stalker Portal login ON THIS
 * PHONE. Playlists are stored on-device only and are NEVER sent to
 * the shared backend catalogue. Credentials are never logged and are
 * excluded from backup exports (see Settings → Backup & restore).
 */
@Composable
fun PhonePlaylistsScreen(state: PhoneState) {
    var showM3u by remember { mutableStateOf(false) }
    var showXtream by remember { mutableStateOf(false) }
    var showStalker by remember { mutableStateOf(false) }
    var m3uName by remember { mutableStateOf("") }
    var m3uUrl by remember { mutableStateOf("") }
    var xtreamName by remember { mutableStateOf("") }
    var xtreamServer by remember { mutableStateOf("") }
    var xtreamUser by remember { mutableStateOf("") }
    var xtreamPass by remember { mutableStateOf("") }
    var stalkerName by remember { mutableStateOf("") }
    var stalkerPortal by remember { mutableStateOf("") }
    var stalkerMac by remember { mutableStateOf("") }
    var stalkerPass by remember { mutableStateOf("") }
    var renamingId by remember { mutableStateOf<Int?>(null) }
    var renameValue by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PhoneGoat.Background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        PhoneTitle("Your playlists")
        Spacer(modifier = Modifier.height(6.dp))
        PhoneBody(
            "Playlists you add live on this phone only — they are never " +
                "sent to the shared North Streams catalogue.",
            fontSizeSp = 15
        )
        state.playlistStatus?.let {
            Spacer(modifier = Modifier.height(8.dp))
            PhoneStatus(it, warning = state.playlistBusy)
        }
        Spacer(modifier = Modifier.height(16.dp))

        PhoneSectionLabel("ADD A PLAYLIST")
        Spacer(modifier = Modifier.height(8.dp))
        PhoneButton(
            text = if (showM3u) "▾ M3U playlist (URL)" else "▸ M3U playlist (URL)",
            onClick = { showM3u = !showM3u; showXtream = false; showStalker = false }
        )
        if (showM3u) {
            Spacer(modifier = Modifier.height(8.dp))
            PhoneTextField(
                value = m3uName,
                onValueChange = { m3uName = it },
                placeholder = "Name (e.g. My IPTV)"
            )
            Spacer(modifier = Modifier.height(8.dp))
            PhoneTextField(
                value = m3uUrl,
                onValueChange = { m3uUrl = it },
                placeholder = "Playlist URL (https://…/playlist.m3u)",
                keyboardType = KeyboardType.Uri
            )
            Spacer(modifier = Modifier.height(8.dp))
            PhoneButton(
                text = "Add M3U playlist",
                red = true,
                enabled = !state.playlistBusy &&
                    m3uName.isNotBlank() && m3uUrl.isNotBlank(),
                onClick = {
                    state.addM3uPlaylist(m3uName.trim(), m3uUrl.trim())
                    m3uName = ""
                    m3uUrl = ""
                    showM3u = false
                }
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        PhoneButton(
            text = if (showXtream) "▾ Xtream Codes login" else "▸ Xtream Codes login",
            onClick = { showXtream = !showXtream; showM3u = false; showStalker = false }
        )
        if (showXtream) {
            Spacer(modifier = Modifier.height(8.dp))
            PhoneTextField(
                value = xtreamName,
                onValueChange = { xtreamName = it },
                placeholder = "Name (e.g. My Xtream)"
            )
            Spacer(modifier = Modifier.height(8.dp))
            PhoneTextField(
                value = xtreamServer,
                onValueChange = { xtreamServer = it },
                placeholder = "Server URL (https://…)",
                keyboardType = KeyboardType.Uri
            )
            Spacer(modifier = Modifier.height(8.dp))
            PhoneTextField(
                value = xtreamUser,
                onValueChange = { xtreamUser = it },
                placeholder = "Username"
            )
            Spacer(modifier = Modifier.height(8.dp))
            PhoneTextField(
                value = xtreamPass,
                onValueChange = { xtreamPass = it },
                placeholder = "Password",
                password = true
            )
            Spacer(modifier = Modifier.height(8.dp))
            PhoneButton(
                text = "Add Xtream login",
                red = true,
                enabled = !state.playlistBusy &&
                    xtreamName.isNotBlank() && xtreamServer.isNotBlank() &&
                    xtreamUser.isNotBlank() && xtreamPass.isNotBlank(),
                onClick = {
                    state.addXtreamPlaylist(
                        xtreamName.trim(), xtreamServer.trim(),
                        xtreamUser.trim(), xtreamPass
                    )
                    xtreamName = ""
                    xtreamServer = ""
                    xtreamUser = ""
                    xtreamPass = ""
                    showXtream = false
                }
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        PhoneButton(
            text = if (showStalker) "▾ Stalker Portal login" else "▸ Stalker Portal login",
            onClick = { showStalker = !showStalker; showM3u = false; showXtream = false }
        )
        if (showStalker) {
            Spacer(modifier = Modifier.height(8.dp))
            PhoneTextField(
                value = stalkerName,
                onValueChange = { stalkerName = it },
                placeholder = "Name (e.g. My Portal)"
            )
            Spacer(modifier = Modifier.height(8.dp))
            PhoneTextField(
                value = stalkerPortal,
                onValueChange = { stalkerPortal = it },
                placeholder = "Portal URL (https://…)",
                keyboardType = KeyboardType.Uri
            )
            Spacer(modifier = Modifier.height(8.dp))
            PhoneTextField(
                value = stalkerMac,
                onValueChange = { stalkerMac = it },
                placeholder = "MAC address / username"
            )
            Spacer(modifier = Modifier.height(8.dp))
            PhoneTextField(
                value = stalkerPass,
                onValueChange = { stalkerPass = it },
                placeholder = "Password (if your portal needs one)",
                password = true
            )
            Spacer(modifier = Modifier.height(8.dp))
            PhoneButton(
                text = "Add Stalker portal",
                red = true,
                enabled = !state.playlistBusy &&
                    stalkerName.isNotBlank() && stalkerPortal.isNotBlank() &&
                    stalkerMac.isNotBlank(),
                onClick = {
                    state.addStalkerPlaylist(
                        stalkerName.trim(), stalkerPortal.trim(),
                        stalkerMac.trim(), stalkerPass
                    )
                    stalkerName = ""
                    stalkerPortal = ""
                    stalkerMac = ""
                    stalkerPass = ""
                    showStalker = false
                }
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
        PhoneSectionLabel("YOUR PLAYLISTS (${state.userPlaylists.size})")
        Spacer(modifier = Modifier.height(8.dp))
        if (state.userPlaylists.isEmpty()) {
            PhoneBody(
                "No playlists yet. Add one above — its channels appear " +
                    "in Channels and in the Guide's channel list.",
                fontSizeSp = 15,
                color = PhoneGoat.TextMuted
            )
        }
        for (playlist in state.userPlaylists) {
            PlaylistCard(
                state = state,
                playlist = playlist,
                renaming = renamingId == playlist.id,
                renameValue = renameValue,
                onRenameValue = { renameValue = it },
                onRenameStart = {
                    renamingId = playlist.id
                    renameValue = playlist.name
                },
                onRenameDone = {
                    if (renameValue.isNotBlank()) {
                        state.renamePlaylist(playlist, renameValue.trim())
                    }
                    renamingId = null
                },
                onRenameCancel = { renamingId = null }
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
        Spacer(modifier = Modifier.height(8.dp))
        PhoneButton(text = "← Back", onClick = { state.screen = state.playlistsReturnScreen })
    }
}

@Composable
private fun PlaylistCard(
    state: PhoneState,
    playlist: UserPlaylist,
    renaming: Boolean,
    renameValue: String,
    onRenameValue: (String) -> Unit,
    onRenameStart: () -> Unit,
    onRenameDone: () -> Unit,
    onRenameCancel: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PhoneGoat.CardShape)
            .background(PhoneGoat.Surface)
            .border(1.dp, PhoneGoat.Border, PhoneGoat.CardShape)
            .padding(14.dp)
    ) {
        if (renaming) {
            PhoneTextField(
                value = renameValue,
                onValueChange = onRenameValue,
                placeholder = "Playlist name"
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row {
                PhoneButton(
                    text = "Save",
                    red = true,
                    onClick = onRenameDone,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                PhoneButton(
                    text = "Cancel",
                    onClick = onRenameCancel,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            PhoneLine(playlist.name, bold = true)
            PhoneBody(
                "${playlist.kind.uppercase()} · ${playlist.channelCount} channel(s)",
                fontSizeSp = 14,
                color = PhoneGoat.TextMuted
            )
            playlist.lastError?.takeIf { it.isNotBlank() }?.let {
                PhoneStatus("Last error: $it", warning = true)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PhoneButton(
                    text = "Refresh",
                    enabled = !state.playlistBusy,
                    onClick = { state.refreshPlaylist(playlist) },
                    modifier = Modifier.weight(1f)
                )
                PhoneButton(
                    text = "Rename",
                    onClick = onRenameStart,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PhoneButton(
                    text = "↑ Up",
                    onClick = { state.movePlaylist(playlist, -1) },
                    modifier = Modifier.weight(1f)
                )
                PhoneButton(
                    text = "↓ Down",
                    onClick = { state.movePlaylist(playlist, 1) },
                    modifier = Modifier.weight(1f)
                )
                PhoneButton(
                    text = "Remove",
                    onClick = { state.deletePlaylist(playlist) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
