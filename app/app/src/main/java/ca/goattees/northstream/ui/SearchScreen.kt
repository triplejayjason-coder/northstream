package ca.goattees.northstream.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import ca.goattees.northstream.data.Channel

/**
 * Search (Phase 4): search channels by name, category or network.
 * Recent searches are kept on-device only (last 10). Locked channels
 * still need their PIN before they play.
 */
@Composable
fun SearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    results: List<Channel>,
    searched: Boolean,
    recentSearches: List<String>,
    displayName: (Channel) -> String,
    onPlayChannel: (Channel) -> Unit,
    onSelectRecent: (String) -> Unit,
    onClearRecent: () -> Unit,
    onBack: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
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
                Text(
                    text = "Search channels",
                    style = MaterialTheme.typography.headlineLarge,
                    color = Goat.Text
                )
            }
            item {
                SettingsTextField(
                    label = "Channel name",
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = "Type a channel name…",
                    focusRequester = firstFocus
                )
            }
            item {
                Button(onClick = onBack) { Text("Back", fontSize = 18.sp) }
            }

            if (searched && query.isNotBlank()) {
                item {
                    Text(
                        text = if (results.isEmpty()) {
                            "No channels match \"$query\""
                        } else {
                            "${results.size} channel(s) matching \"$query\""
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 22.sp,
                        color = Goat.Text
                    )
                }
                items(results, key = { it.id }) { channel ->
                    val subtitle = buildList {
                        if (channel.isUserPlaylist) {
                            add("Playlist · ${channel.playlistName ?: "My playlist"}")
                        } else {
                            channel.country?.takeIf { it.isNotEmpty() }?.let { add(it) }
                            channel.firstStream?.source_name
                                ?.takeIf { it.isNotEmpty() }
                                ?.let { add(friendlySourceName(it)) }
                        }
                    }.joinToString(" · ")
                    Button(onClick = { onPlayChannel(channel) }) {
                        Column {
                            Text(displayName(channel), fontSize = 20.sp)
                            if (subtitle.isNotEmpty()) {
                                Text(subtitle, fontSize = 16.sp)
                            }
                        }
                    }
                }
            }

            if (recentSearches.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Recent searches",
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 22.sp,
                        color = Goat.Text
                    )
                }
                items(recentSearches) { recent ->
                    Button(onClick = { onSelectRecent(recent) }) {
                        Text(recent, fontSize = 18.sp)
                    }
                }
                item {
                    Button(onClick = onClearRecent) {
                        Text("Clear recent searches", fontSize = 18.sp)
                    }
                }
            }
        }
    }
}
