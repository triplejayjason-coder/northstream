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
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import ca.goattees.northstream.data.Channel

/**
 * Home screen — 10-foot UI, D-pad navigation throughout.
 *
 * Honest states only: the channel list shows "No channels yet — the
 * catalogue is empty" when the API returns none, and cached data is
 * labelled as cached with its age. No faked channels, no mock data
 * presented as real.
 */
@Composable
fun HomeScreen(
    channels: List<Channel>,
    backendStatus: String,
    isCachedData: Boolean,
    cacheAgeText: String?,
    onPlayTestStream: () -> Unit,
    onPlayChannel: (Channel) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDiagnostics: () -> Unit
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
                    Button(onClick = onOpenSettings) { Text("Settings") }
                    Button(onClick = onOpenDiagnostics) { Text("Diagnostics") }
                }
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Channels",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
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
                items(channels) { channel ->
                    Card(
                        onClick = { onPlayChannel(channel) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                text = channel.name.ifEmpty { channel.id },
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            if (!channel.country.isNullOrEmpty()) {
                                Text(
                                    text = channel.country,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFFCCCCCC)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
