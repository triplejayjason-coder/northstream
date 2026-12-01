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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import ca.goattees.northstream.data.Channel
import ca.goattees.northstream.data.ChannelPrefs

/**
 * Manage channels (Phase 3) — the whole catalogue in the user's order,
 * hidden channels included and marked. Per channel:
 * - Favorite: adds/removes it from the Favorites row on Home.
 * - Hide / Unhide: hidden channels leave Home (they stay here).
 * - Rename: a local display name (the API name is shown again when the
 *   rename is cleared). The text field uses the on-screen keyboard.
 * - Move up / Move down: swaps the channel with its neighbour in this
 *   list; the order is stored and Home follows it.
 * Nothing here deletes anything or touches the backend — it is all local.
 */
@Composable
fun ManageChannelsScreen(
    channels: List<Channel>,
    prefs: Map<Int, ChannelPrefs>,
    lockedChannelIds: Set<Int>,
    displayName: (Channel) -> String,
    onToggleFavorite: (Channel) -> Unit,
    onToggleHidden: (Channel) -> Unit,
    onToggleLocked: (Channel) -> Unit,
    onRename: (Channel, String?) -> Unit,
    onMoveUp: (Channel) -> Unit,
    onMoveDown: (Channel) -> Unit,
    onBack: () -> Unit
) {
    var renamingId by remember { mutableStateOf<Int?>(null) }
    var renameText by remember { mutableStateOf("") }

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
                        text = "Manage channels",
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color.White
                    )
                    Button(onClick = onBack) { Text("Back") }
                }
            }
            item {
                Text(
                    text = "Favorites, hiding, renaming, locking and order are stored " +
                        "on this device only. Hidden channels stay here so they " +
                        "can be brought back; nothing is deleted. A locked " +
                        "channel asks for the parental PIN before it plays.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFCCCCCC)
                )
            }

            if (channels.isEmpty()) {
                item {
                    Text(
                        text = "No channels yet — the catalogue is empty",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color(0xFFCCCCCC)
                    )
                }
            } else {
                itemsIndexed(channels, key = { _, channel -> channel.id }) { index, channel ->
                    val pref = prefs[channel.id]
                    val isFavorite = pref?.favorite == true
                    val isHidden = pref?.hidden == true
                    val isLocked = channel.id in lockedChannelIds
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
                                text = displayName(channel),
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            val status = buildList {
                                if (channel.name != displayName(channel)) {
                                    add("API name: ${channel.name}")
                                }
                                if (isFavorite) add("Favorite")
                                if (isHidden) add("Hidden from Home")
                                if (isLocked) add("Locked (PIN)")
                                if (channel.isUserPlaylist) {
                                    add("Playlist · ${channel.playlistName ?: "My playlist"}")
                                }
                                channel.country?.takeIf { it.isNotEmpty() }?.let { add(it) }
                                channel.firstStream?.source_name
                                    ?.takeIf { it.isNotEmpty() }?.let { add(friendlySourceName(it)) }
                            }.joinToString(" · ")
                            if (status.isNotEmpty()) {
                                Text(
                                    text = status,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFFCCCCCC)
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            if (renamingId == channel.id) {
                                BasicTextField(
                                    value = renameText,
                                    onValueChange = { renameText = it },
                                    singleLine = true,
                                    cursorBrush = SolidColor(Color.White),
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        color = Color.White
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, Color(0xFF6EC1E4))
                                        .padding(12.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Button(onClick = {
                                        onRename(channel, renameText.trim().ifEmpty { null })
                                        renamingId = null
                                    }) { Text("Save name") }
                                    Button(onClick = { renamingId = null }) { Text("Cancel") }
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Button(onClick = { onToggleFavorite(channel) }) {
                                        Text(if (isFavorite) "★ Favorite" else "☆ Favorite")
                                    }
                                    Button(onClick = { onToggleHidden(channel) }) {
                                        Text(if (isHidden) "Unhide" else "Hide")
                                    }
                                    Button(onClick = { onToggleLocked(channel) }) {
                                        Text(if (isLocked) "● Locked" else "○ Lock")
                                    }
                                    Button(onClick = {
                                        renameText = displayName(channel)
                                        renamingId = channel.id
                                    }) { Text("Rename") }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Button(
                                        onClick = { onMoveUp(channel) },
                                        enabled = index > 0
                                    ) { Text("Move up") }
                                    Button(
                                        onClick = { onMoveDown(channel) },
                                        enabled = index < channels.lastIndex
                                    ) { Text("Move down") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
