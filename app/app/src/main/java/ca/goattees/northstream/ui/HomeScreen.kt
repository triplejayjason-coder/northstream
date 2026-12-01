package ca.goattees.northstream.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import ca.goattees.northstream.R
import ca.goattees.northstream.data.Channel
import ca.goattees.northstream.data.ClockFormat
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One channel row on Home: a category and its channels, in user order. */
data class CategoryGroup(val label: String, val channels: List<Channel>)

/**
 * Home screen (v0.4.0, TiviMate-style rebuild) — 10-foot UI, D-pad
 * navigation throughout, GOAT colours, rounded cards.
 *
 * - Header: North Streams logo + name, the branding credit line, the
 *   clock and the VPN status.
 * - Services row: All + the services NorthStream actually carries
 *   (Pluto TV, Plex, Samsung TV Plus, Xumo Play, iptv-org) + any
 *   playlist the user added himself. Tapping one filters the lists
 *   below. No other service is ever named here.
 * - Favorites row first (only when the user has favorites).
 * - Then one section per category, channels in the user's order.
 * - Playlist channels are marked "Playlist · <name>" in the subtitle.
 * - Each channel card shows "Now: <programme title>" under the name
 *   when the guide has a current programme for that channel.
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
    nowProgrammeTitle: (Channel) -> String?,
    isFavorite: (Channel) -> Boolean,
    onToggleFavorite: (Channel) -> Unit,
    onMoveFavoriteUp: (Channel) -> Unit,
    onMoveFavoriteDown: (Channel) -> Unit,
    onRenameChannel: (Channel, String?) -> Unit,
    backendStatus: String,
    isCachedData: Boolean,
    cacheAgeText: String?,
    services: List<String>,
    selectedService: String?,
    onSelectService: (String?) -> Unit,
    vpnLabel: String,
    clockFormat: ClockFormat,
    multiViewEnabled: Boolean,
    onPlayTestStream: () -> Unit,
    onPlayChannel: (Channel) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onManageChannels: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenMovies: () -> Unit,
    onOpenSeries: () -> Unit,
    onOpenRecordings: () -> Unit,
    onOpenMultiView: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { firstFocus.requestFocus() }

    // Channel options dialog (long-press OK on a card): the same
    // favourites / move / rename controls as Manage channels, in
    // context. optionsFocusKey remembers which card opened it so focus
    // returns there when the dialog closes.
    var optionsChannel by remember { mutableStateOf<Channel?>(null) }
    var optionsFocusKey by remember { mutableStateOf<String?>(null) }
    val cardFocusers = remember { mutableMapOf<String, FocusRequester>() }
    fun cardFocuser(key: String): FocusRequester =
        cardFocusers.getOrPut(key) { FocusRequester() }
    LaunchedEffect(optionsChannel) {
        if (optionsChannel == null && optionsFocusKey != null) {
            delay(50)
            cardFocuser(optionsFocusKey!!).requestFocus()
        }
    }
    BackHandler(enabled = optionsChannel != null, onBack = {
        optionsChannel = null
    })

    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            nowMs = System.currentTimeMillis()
        }
    }
    val timeFormat = remember(clockFormat) {
        SimpleDateFormat(
            if (clockFormat == ClockFormat.HOUR_12) "h:mm a" else "HH:mm",
            Locale.getDefault()
        )
    }
    val context = LocalContext.current
    val logoBitmap = remember {
        runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.north_streams_logo)
        }.getOrNull()
    }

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
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (logoBitmap != null) {
                        Image(
                            bitmap = logoBitmap.asImageBitmap(),
                            contentDescription = "North Streams logo",
                            modifier = Modifier
                                .width(300.dp)
                                .height(169.dp)
                        )
                        Spacer(modifier = Modifier.width(24.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "North Streams",
                            style = MaterialTheme.typography.headlineLarge,
                            fontSize = 44.sp,
                            color = Goat.Text
                        )
                        Text(
                            text = "by Triplejay Marketing Solutions, a Goat-tees.ca open source project",
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 18.sp,
                            color = Goat.TextMuted
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = backendStatus,
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 18.sp,
                            color = Goat.TextMuted
                        )
                        if (isCachedData && cacheAgeText != null) {
                            Text(
                                text = "Showing cached data from $cacheAgeText",
                                style = MaterialTheme.typography.bodyMedium,
                                fontSize = 18.sp,
                                color = Goat.Warning
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = timeFormat.format(Date(nowMs)),
                            style = MaterialTheme.typography.titleLarge,
                            fontSize = 32.sp,
                            color = Goat.Text
                        )
                        Text(
                            text = vpnLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 18.sp,
                            color = Goat.TextMuted
                        )
                    }
                }
            }

            // Services row: filter the lists below by source.
            item {
                Text(
                    text = "Services",
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 28.sp,
                    color = Goat.Text
                )
            }
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ServiceChip(
                        label = "All",
                        selected = selectedService == null,
                        onClick = { onSelectService(null) }
                    )
                    services.forEach { service ->
                        ServiceChip(
                            label = service,
                            selected = selectedService == service,
                            onClick = { onSelectService(service) }
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Button(
                        onClick = onOpenGuide,
                        modifier = Modifier.focusRequester(firstFocus)
                    ) { Text("TV guide", fontSize = 18.sp) }
                    Button(onClick = onOpenSearch) { Text("Search", fontSize = 18.sp) }
                    Button(onClick = onOpenMovies) { Text("Movies", fontSize = 18.sp) }
                    Button(onClick = onOpenSeries) { Text("Series", fontSize = 18.sp) }
                    Button(onClick = onOpenRecordings) { Text("Recordings", fontSize = 18.sp) }
                    Button(onClick = onOpenSettings) { Text("Settings", fontSize = 18.sp) }
                    Button(onClick = onOpenDiagnostics) { Text("Diagnostics", fontSize = 18.sp) }
                    Button(onClick = onManageChannels) { Text("Manage channels", fontSize = 18.sp) }
                    if (multiViewEnabled) {
                        Button(onClick = onOpenMultiView) { Text("MultiView (experimental)", fontSize = 18.sp) }
                    }
                }
            }

            item {
                Text(
                    text = "Tip: long-press OK on any channel for options — " +
                        "favourites, move, rename.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 18.sp,
                    color = Goat.TextMuted
                )
            }

            item {
                Text(
                    text = "Test Stream",
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 28.sp,
                    color = Goat.Text
                )
            }
            item {
                Card(
                    onClick = onPlayTestStream,
                    shape = Goat.CardShape,
                    colors = CardDefaults.colors(
                        containerColor = Goat.Surface,
                        contentColor = Goat.Text
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "Mux player-test HLS",
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 26.sp,
                            color = Goat.Text
                        )
                        Text(
                            text = "Public multi-variant test stream — exercises adaptive bitrate",
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 18.sp,
                            color = Goat.TextSecondary
                        )
                    }
                }
            }

            if (favorites.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Favorites",
                        style = MaterialTheme.typography.titleLarge,
                        fontSize = 28.sp,
                        color = Goat.Text
                    )
                }
                favorites.forEach { channel ->
                    item(key = "fav-${channel.id}") {
                        ChannelCard(
                            channel = channel,
                            displayName = displayName(channel),
                            nowTitle = nowProgrammeTitle(channel),
                            focusRequester = cardFocuser("fav-${channel.id}"),
                            onLongPress = {
                                optionsFocusKey = "fav-${channel.id}"
                                optionsChannel = channel
                            },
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
                        color = Goat.Text
                    )
                    Text(
                        text = if (selectedService != null) {
                            "No channels from $selectedService"
                        } else {
                            "No channels yet — the catalogue is empty"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        fontSize = 18.sp,
                        color = Goat.TextMuted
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
                            color = Goat.Text
                        )
                    }
                    group.channels.forEach { channel ->
                        item(key = "ch-${channel.id}") {
                            ChannelCard(
                                channel = channel,
                                displayName = displayName(channel),
                                nowTitle = nowProgrammeTitle(channel),
                                focusRequester = cardFocuser("ch-${channel.id}"),
                                onLongPress = {
                                    optionsFocusKey = "ch-${channel.id}"
                                    optionsChannel = channel
                                },
                                onClick = { onPlayChannel(channel) }
                            )
                        }
                    }
                }
            }
        }

        // Channel options dialog (long-press OK on a card): favourites,
        // move within the favourites order, rename. Same controls as
        // Manage channels, in context.
        val dialogChannel = optionsChannel
        if (dialogChannel != null) {
            val favIdx = favorites.indexOfFirst { it.id == dialogChannel.id }
            ChannelOptionsDialog(
                channel = dialogChannel,
                displayName = displayName(dialogChannel),
                isFavorite = favIdx >= 0,
                favIndex = favIdx,
                favCount = favorites.size,
                onToggleFavorite = { onToggleFavorite(dialogChannel) },
                onMoveUp = { onMoveFavoriteUp(dialogChannel) },
                onMoveDown = { onMoveFavoriteDown(dialogChannel) },
                onRename = { name -> onRenameChannel(dialogChannel, name) },
                onDismiss = { optionsChannel = null }
            )
        }
    }
}

@Composable
private fun ServiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.colors(
            containerColor = if (selected) Goat.Red else Goat.Surface,
            contentColor = Goat.Text
        ),
        modifier = Modifier.border(
            width = 1.dp,
            color = if (selected) Goat.Red else Goat.Border,
            shape = Goat.ChipShape
        )
    ) {
        Text(label, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ChannelCard(
    channel: Channel,
    displayName: String,
    nowTitle: String?,
    focusRequester: FocusRequester,
    onLongPress: () -> Unit,
    onClick: () -> Unit
) {
    val subtitle = buildList {
        if (channel.isUserPlaylist) {
            add("Playlist · ${channel.playlistName ?: "My playlist"}")
        } else {
            channel.country?.takeIf { it.isNotEmpty() }?.let { add(it) }
            channel.firstStream?.source_name
                ?.takeIf { it.isNotEmpty() }
                ?.let { add(friendlySourceName(it)) }
        }
        channel.access_class
            ?.takeIf { it.isNotEmpty() && it != "free" }
            ?.let { add(it.replaceFirstChar { c -> c.uppercaseChar() }) }
    }.joinToString(" · ")
    Card(
        onClick = onClick,
        shape = Goat.CardShape,
        colors = CardDefaults.colors(
            containerColor = Goat.Surface,
            contentColor = Goat.Text
        ),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onLongPressEnter(onLongPress)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.titleMedium,
                fontSize = 26.sp,
                color = Goat.Text
            )
            // Current programme from the guide data (nothing extra when
            // there is no current programme — no placeholder, no invented
            // text). The guide tile already shows Now/Next; this is the
            // same "Now" line for the channel list.
            if (nowTitle != null) {
                Text(
                    text = "Now: $nowTitle",
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 18.sp,
                    color = Goat.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 18.sp,
                    color = Goat.TextSecondary
                )
            }
        }
    }
}
