package ca.goattees.northstream.ui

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import ca.goattees.northstream.data.Channel

/** One channel row on Home: a category and its channels, in user order. */
data class CategoryGroup(val label: String, val channels: List<Channel>)

/**
 * Home screen — 10-foot UI, D-pad navigation throughout.
 *
 * - Favorites row first (only when the user has favorites).
 * - Then one row per category, channels in the user's order.
 * - Each card shows the local display name, country and the source the
 *   stream comes from.
 *
 * Honest states only: the channel list shows "No channels yet — the
 * catalogue is empty" when the API returns none, and cached data is
 * labelled as cached with its age. No faked channels, no mock data
 * presented as real.
 */
@Composable
fun HomeScreen(
    channels: List<Channel>,
    favorites: List<Channel>,
    groups: List<CategoryGroup>,
    displayName: (Channel) -> String,
    backendStatus: String,
    isCachedData: Boolean,
    cacheAgeText: String?,
    onPlayTestStream: () -> Unit,
    onPlayChannel: (Channel) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onManageChannels: () -> Unit,
    onOpenGuide: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { firstFocus.requestFocus() }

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
                Text(
                    text = "NorthStream",
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White
                )
            }
            item {
                Text(
                    text = "Live TV",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFFE30613)
                )
            }
            item {
                Text(
                    text = backendStatus,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFCCCCCC)
                )
                if (isCachedData && cacheAgeText != null) {
                    Text(
                        text = "Showing cached data from $cacheAgeText",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFFFC107)
                    )
                }
            }

            item {
                Text(
                    text = "Test Stream",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
            }
            item {
                Card(
                    onClick = onPlayTestStream,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(firstFocus)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "Mux player-test HLS",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Text(
                            text = "Public multi-variant test stream — exercises adaptive bitrate",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFCCCCCC)
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Button(onClick = onOpenGuide) { Text("TV guide") }
                    Button(onClick = onOpenSettings) { Text("Settings") }
                    Button(onClick = onOpenDiagnostics) { Text("Diagnostics") }
                    Button(onClick = onManageChannels) { Text("Manage channels") }
                }
            }

            if (favorites.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Favorites",
                        style = MaterialTheme.typography.titleLarge,
                        fontSize = 28.sp,
                        color = Color.White
                    )
                }
                favorites.forEach { channel ->
                    item(key = "fav-${channel.id}") {
                        ChannelCard(
                            channel = channel,
                            displayName = displayName(channel),
                            onClick = { onPlayChannel(channel) }
                        )
                    }
                }
            }

            if (channels.isEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Channels",
                        style = MaterialTheme.typography.titleLarge,
                        fontSize = 28.sp,
                        color = Color.White
                    )
                    Text(
                        text = "No channels yet — the catalogue is empty",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color(0xFFCCCCCC)
                    )
                }
            } else {
                groups.forEach { group ->
                    item(key = "group-${group.label}") {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "${group.label} (${group.channels.size})",
                            style = MaterialTheme.typography.titleLarge,
                            fontSize = 28.sp,
                            color = Color.White
                        )
                    }
                    group.channels.forEach { channel ->
                        item(key = "ch-${channel.id}") {
                            ChannelCard(
                                channel = channel,
                                displayName = displayName(channel),
                                onClick = { onPlayChannel(channel) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelCard(
    channel: Channel,
    displayName: String,
    onClick: () -> Unit
) {
    val subtitle = listOfNotNull(
        channel.country?.takeIf { it.isNotEmpty() },
        channel.firstStream?.source_name?.takeIf { it.isNotEmpty() }
    ).joinToString(" · ")
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.titleMedium,
                fontSize = 26.sp,
                color = Color.White
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 18.sp,
                    color = Color(0xFFE0E0E0)
                )
            }
        }
    }
}
