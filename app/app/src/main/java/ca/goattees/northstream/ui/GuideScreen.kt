package ca.goattees.northstream.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import ca.goattees.northstream.data.ProBridge
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import ca.goattees.northstream.data.Channel
import ca.goattees.northstream.data.ClockFormat
import ca.goattees.northstream.data.GuideChannel
import ca.goattees.northstream.data.GuideProgramme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * TV guide (Phase 5) — TiviMate-style home screen, 10-foot UI, D-pad
 * throughout. Left column: channel list with a text tile (initials —
 * there is no image loader in the offline closure, so no logos are
 * fetched) plus now/next titles. Right: time header (30-minute slots)
 * and programme grid rows aligned to the channel list; each programme
 * card's width is proportional to its duration. A red now-line marks
 * the current time.
 *
 * Time window: now-60min to now+360min. Scale: [DP_PER_MINUTE] dp per
 * minute (3dp/min, so the whole 7-hour window is 1260dp wide).
 *
 * D-pad: up/down moves channel focus; left/right moves programme focus.
 * At the first programme of a channel, Left opens the left side menu
 * (Playlists, Favourites); at the last programme, Right opens the
 * right side menu (every Settings section). A channel with no
 * programmes opens the left menu on Left and the right menu on Right.
 * Up from the first channel reaches the Favourites toggle; down past
 * the last channel reaches the bottom buttons. In a side menu Up/Down
 * moves between items, Enter activates, Back (or pressing back toward
 * the guide) closes it and returns focus to the exact grid position.
 * OK on a programme plays that channel. Long-press OK on a channel
 * tile or a programme opens the channel options dialog (add/remove
 * favourite, move up/down within the favourites order, rename) — the
 * same controls Manage channels has, in context. Long-pressing a
 * PROGRAMME also offers its programme actions (v0.5.0): set a reminder
 * for a future programme, and "Watch from start" where the provider
 * reports catch-up for that channel. The title row holds
 * a red "Add playlist" button (Up from the Favourites toggle) that
 * opens the Playlists screen; the removed top menu bar does not return.
 * The grid rows are ~10%
 * smaller than v0.4.0 (92dp rows, 24sp channel names, 18sp programme
 * titles) while the title bar, Favourites/time header and bottom bar
 * keep their sizes. Focus is always kept visible: the list and the
 * time scroll follow it.
 *
 * Honest states only: "No guide data yet" when cache and API are both
 * empty; a cached-guide age line when offline; a "Guide unavailable"
 * line when the fetch fails. No programmes are ever invented.
 */
@Composable
fun GuideScreen(
    channels: List<Channel>,
    guide: List<GuideChannel>,
    displayName: (Channel) -> String,
    isFavorite: (Channel) -> Boolean,
    guideStatus: String?,
    clockFormat: ClockFormat,
    onPlayChannel: (Channel) -> Unit,
    onOpenChannelList: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onManageChannels: () -> Unit,
    onOpenPlaylists: () -> Unit,
    onOpenSettingsSection: (String) -> Unit,
    onAddPlaylist: () -> Unit,
    favorites: List<Channel>,
    onToggleFavorite: (Channel) -> Unit,
    onMoveFavoriteUp: (Channel) -> Unit,
    onMoveFavoriteDown: (Channel) -> Unit,
    onRenameChannel: (Channel, String?) -> Unit,
    /** v0.5.0: programme actions from the long-press options dialog. */
    onSetReminder: (Channel, GuideProgramme) -> Unit = { _, _ -> },
    onWatchFromStart: (Channel, GuideProgramme) -> Unit = { _, _ -> },
    /** True when this channel+programme has provider catch-up data. */
    catchupAvailable: (Channel, GuideProgramme) -> Boolean = { _, _ -> false },
    /** True when a reminder is already set for this programme. */
    hasReminder: (Channel, GuideProgramme) -> Boolean = { _, _ -> false },
    /** v0.6.0: recording actions from the long-press options dialog. */
    onRecordProgramme: (Channel, GuideProgramme) -> Unit = { _, _ -> },
    onRecordSeries: (Channel, GuideProgramme) -> Unit = { _, _ -> },
    /** True when a recording is already scheduled for this programme. */
    hasScheduledRecording: (Channel, GuideProgramme) -> Boolean = { _, _ -> false },
    /** True when this programme's title is already series-recorded on this channel. */
    hasSeriesSubscription: (Channel, GuideProgramme) -> Boolean = { _, _ -> false }
) {
    val timeFormat = remember(clockFormat) {
        SimpleDateFormat(
            if (clockFormat == ClockFormat.HOUR_12) "h:mm a" else "HH:mm",
            Locale.getDefault()
        )
    }
    val density = LocalDensity.current

    // Clock that ticks so the now-line and now/next titles stay current.
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            nowMs = System.currentTimeMillis()
        }
    }

    val windowStartMs = nowMs - WINDOW_BEFORE_MIN * 60_000L
    val windowEndMs = nowMs + WINDOW_AFTER_MIN * 60_000L
    val totalWidthDp: Dp =
        ((WINDOW_BEFORE_MIN + WINDOW_AFTER_MIN) * DP_PER_MINUTE).dp

    val guideById = remember(guide) { guide.associateBy { it.channel_id } }

    /** Programmes of one channel clipped to the visible window, start ASC. */
    fun windowProgrammes(channel: Channel): List<GuideProgramme> =
        (guideById[channel.id]?.programmes ?: emptyList())
            .filter { it.stop * 1_000 > windowStartMs && it.start * 1_000 < windowEndMs }
            .sortedBy { it.start }

    /** Index of the now-playing programme, else the first upcoming one. */
    fun nowProgrammeIndex(channel: Channel): Int {
        val progs = windowProgrammes(channel)
        val nowIdx = progs.indexOfFirst { it.start * 1_000 <= nowMs && nowMs < it.stop * 1_000 }
        if (nowIdx >= 0) return nowIdx
        val nextIdx = progs.indexOfFirst { it.stop * 1_000 > nowMs }
        return if (nextIdx >= 0) nextIdx else 0
    }

    var favOnly by remember { mutableStateOf(false) }
    val rows = remember(channels, favOnly, isFavorite) {
        if (favOnly) channels.filter { isFavorite(it) } else channels
    }

    var focusedChannel by remember { mutableStateOf(0) }
    var focusedProgIdx by remember { mutableStateOf(0) }
    var focusZone by remember { mutableStateOf(FocusZone.GRID) }
    var bottomIdx by remember { mutableStateOf(0) }
    var leftMenuIdx by remember { mutableStateOf(0) }
    var rightMenuIdx by remember { mutableStateOf(0) }
    var focusReady by remember { mutableStateOf(false) }
    // Channel options dialog (long-press OK): null when closed.
    var optionsChannel by remember { mutableStateOf<Channel?>(null) }
    // The programme the dialog was opened from (null when opened from
    // a channel tile — then there are no programme actions).
    var optionsProgramme by remember { mutableStateOf<GuideProgramme?>(null) }

    val listState = rememberLazyListState()
    val drawerListState = rememberLazyListState()
    val timeScroll = rememberScrollState()
    val favFocus = remember { FocusRequester() }
    val addPlaylistFocus = remember { FocusRequester() }
    val leftFocusers = remember { List(2) { FocusRequester() } }
    // Right-drawer sections (v0.8.0): the same list the Settings hub
    // shows, Premium included when the Pro module is present. Computed
    // once — the focus list below is sized from it.
    val drawerSections = remember { settingsSections(ProBridge.hasPro) }
    val rightFocusers = remember { List(drawerSections.size) { FocusRequester() } }
    val bottomFocusers = remember { List(4) { FocusRequester() } }
    val progFocusers = remember { mutableMapOf<Pair<Int, Int>, FocusRequester>() }
    val channelFocusers = remember { mutableMapOf<Int, FocusRequester>() }
    fun progFocuser(ch: Int, prog: Int): FocusRequester =
        progFocusers.getOrPut(ch to prog) { FocusRequester() }
    fun channelFocuser(ch: Int): FocusRequester =
        channelFocusers.getOrPut(ch) { FocusRequester() }

    val bottomActions = remember(
        onOpenChannelList, onOpenSettings, onOpenDiagnostics, onManageChannels
    ) {
        listOf(onOpenChannelList, onOpenSettings, onOpenDiagnostics, onManageChannels)
    }
    val bottomLabels = listOf("Channel list", "Settings", "Diagnostics", "Manage channels")

    // Initial focus: the now-playing programme of the first visible channel.
    LaunchedEffect(rows, guide) {
        if (!focusReady && rows.isNotEmpty()) {
            focusedChannel = 0
            focusedProgIdx = nowProgrammeIndex(rows[0])
            focusZone = FocusZone.GRID
            focusReady = true
        }
    }
    // Keep indices in range when the list or the guide changes.
    LaunchedEffect(rows) {
        if (rows.isEmpty()) return@LaunchedEffect
        if (focusedChannel > rows.lastIndex) focusedChannel = rows.lastIndex
        val progs = windowProgrammes(rows[focusedChannel])
        if (progs.isEmpty()) {
            focusedProgIdx = 0
        } else if (focusedProgIdx > progs.lastIndex) {
            focusedProgIdx = progs.lastIndex
        }
    }

    // Keep the focused item visible: scroll the list and the time axis,
    // then move real Compose focus to it so the focus ring shows.
    // The side menus are overlays composed only while open, so focus is
    // requested after a short delay that lets them attach; GRID needs rows.
    LaunchedEffect(focusedChannel, focusedProgIdx, focusZone, bottomIdx, leftMenuIdx, rightMenuIdx, focusReady, optionsChannel) {
        if (!focusReady) return@LaunchedEffect
        // While the channel options dialog is open it owns focus; when
        // it closes this re-runs and focus returns to the grid position.
        if (optionsChannel != null) return@LaunchedEffect
        when (focusZone) {
            FocusZone.LEFT_MENU -> {
                delay(50)
                leftFocusers[leftMenuIdx].requestFocus()
            }
            FocusZone.RIGHT_MENU -> {
                // Item 0 is the title, so a section sits at index+1.
                drawerListState.scrollToItem((rightMenuIdx + 1).coerceAtLeast(0))
                delay(50)
                rightFocusers[rightMenuIdx].requestFocus()
            }
            FocusZone.FAV -> favFocus.requestFocus()
            FocusZone.ADD_PLAYLIST -> addPlaylistFocus.requestFocus()
            FocusZone.BOTTOM -> bottomFocusers[bottomIdx].requestFocus()
            FocusZone.GRID -> {
                if (rows.isEmpty()) return@LaunchedEffect
                listState.scrollToItem(focusedChannel)
                val progs = windowProgrammes(rows[focusedChannel])
                if (progs.isNotEmpty()) {
                    val prog = progs[focusedProgIdx.coerceIn(0, progs.lastIndex)]
                    val startOffsetPx = with(density) {
                        ((prog.start * 1_000 - windowStartMs) / 60_000f * DP_PER_MINUTE).dp.toPx()
                    }
                    val marginPx = with(density) { 90.dp.toPx() }
                    timeScroll.scrollTo(
                        (startOffsetPx - marginPx).toInt().coerceAtLeast(0)
                    )
                    // Let the scrolled-to row compose before focusing it —
                    // requestFocus on a not-yet-attached requester is a no-op.
                    delay(50)
                    progFocuser(focusedChannel, focusedProgIdx).requestFocus()
                } else {
                    // Channel with no guide data: focus its channel row.
                    delay(50)
                    channelFocuser(focusedChannel).requestFocus()
                }
            }
        }
    }

    fun moveChannel(delta: Int) {
        if (rows.isEmpty()) return
        val next = focusedChannel + delta
        when {
            next < 0 -> focusZone = FocusZone.FAV
            next > rows.lastIndex -> {
                focusZone = FocusZone.BOTTOM
                bottomIdx = 0
            }
            else -> {
                focusedChannel = next
                focusedProgIdx = nowProgrammeIndex(rows[next])
            }
        }
    }

    /** Left edge of the guide opens the left menu, right edge the right
     * menu: the guide window is fixed at now-60min, so there is nothing
     * before the first programme to scroll to. The drawer never touches
     * focusedChannel / focusedProgIdx, so closing it returns to the
     * exact grid position. */
    fun openLeftMenu() {
        leftMenuIdx = 0
        focusZone = FocusZone.LEFT_MENU
    }

    fun openRightMenu() {
        rightMenuIdx = 0
        focusZone = FocusZone.RIGHT_MENU
    }

    fun closeDrawer() {
        focusZone = FocusZone.GRID
    }

    fun moveProgramme(delta: Int) {
        if (rows.isEmpty()) return
        val progs = windowProgrammes(rows[focusedChannel])
        if (progs.isEmpty()) {
            // Focus is on the channel card: Left opens the left menu,
            // Right opens the right menu.
            if (delta < 0) openLeftMenu() else openRightMenu()
            return
        }
        val next = focusedProgIdx + delta
        when {
            next < 0 -> openLeftMenu()
            next > progs.lastIndex -> openRightMenu()
            else -> focusedProgIdx = next
        }
    }

    fun activateLeftMenuItem(idx: Int) {
        when (idx) {
            0 -> onOpenPlaylists()
            else -> {
                favOnly = !favOnly
                closeDrawer()
            }
        }
    }

    fun activateRightMenuItem(idx: Int) {
        onOpenSettingsSection(drawerSections[idx].id)
    }

    BackHandler(onBack = {
        when {
            optionsChannel != null -> {
                optionsChannel = null
                optionsProgramme = null
            }
            focusZone == FocusZone.LEFT_MENU || focusZone == FocusZone.RIGHT_MENU -> {
                closeDrawer()
            }
            else -> onOpenChannelList()
        }
    })

    val nowOffsetDp: Dp =
        ((nowMs - windowStartMs) / 60_000f * DP_PER_MINUTE).dp
    val focusedProgramme: GuideProgramme? = rows.getOrNull(focusedChannel)
        ?.let { windowProgrammes(it).getOrNull(focusedProgIdx) }
    val focusedChannelObj: Channel? = rows.getOrNull(focusedChannel)
    val hasAnyGuide = guide.any { it.programmes.isNotEmpty() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0A))
            .onPreviewKeyEvent { event ->
                // While the channel options dialog is open it handles its
                // own keys; nothing here may consume them.
                if (optionsChannel != null) return@onPreviewKeyEvent false
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionUp -> {
                        when (focusZone) {
                            FocusZone.GRID -> moveChannel(-1)
                            FocusZone.BOTTOM -> focusZone = FocusZone.GRID
                            FocusZone.FAV -> focusZone = FocusZone.ADD_PLAYLIST
                            FocusZone.ADD_PLAYLIST -> { /* already at the top */ }
                            FocusZone.LEFT_MENU ->
                                if (leftMenuIdx > 0) leftMenuIdx--
                            FocusZone.RIGHT_MENU ->
                                if (rightMenuIdx > 0) rightMenuIdx--
                        }
                        true
                    }
                    Key.DirectionDown -> {
                        when (focusZone) {
                            FocusZone.GRID -> moveChannel(1)
                            FocusZone.FAV -> focusZone = FocusZone.GRID
                            FocusZone.ADD_PLAYLIST -> focusZone = FocusZone.FAV
                            FocusZone.BOTTOM -> { /* already at the bottom */ }
                            FocusZone.LEFT_MENU ->
                                if (leftMenuIdx < 1) leftMenuIdx++
                            FocusZone.RIGHT_MENU ->
                                if (rightMenuIdx < drawerSections.lastIndex) rightMenuIdx++
                        }
                        true
                    }
                    Key.DirectionLeft -> {
                        when (focusZone) {
                            FocusZone.GRID -> moveProgramme(-1)
                            FocusZone.RIGHT_MENU -> closeDrawer()
                            FocusZone.LEFT_MENU -> { /* away from the guide */ }
                            FocusZone.BOTTOM ->
                                if (bottomIdx > 0) bottomIdx--
                            FocusZone.FAV -> { /* nothing to the left */ }
                            FocusZone.ADD_PLAYLIST -> { /* nothing to the left */ }
                        }
                        true
                    }
                    Key.DirectionRight -> {
                        when (focusZone) {
                            FocusZone.GRID -> moveProgramme(1)
                            FocusZone.LEFT_MENU -> closeDrawer()
                            FocusZone.RIGHT_MENU -> { /* away from the guide */ }
                            FocusZone.BOTTOM ->
                                if (bottomIdx < bottomLabels.lastIndex) bottomIdx++
                            FocusZone.FAV -> { /* nothing to the right */ }
                            FocusZone.ADD_PLAYLIST -> { /* nothing to the right */ }
                        }
                        true
                    }
                    Key.Enter, Key.NumPadEnter -> {
                        // In the grid Enter belongs to the focused card:
                        // a short press plays (the card's onClick), a
                        // long press opens the channel options dialog
                        // (onLongPressEnter on the card). Anywhere else
                        // Enter activates the focused zone item here.
                        if (focusZone == FocusZone.GRID) return@onPreviewKeyEvent false
                        when (focusZone) {
                            FocusZone.GRID -> { /* handled by the focused card */ }
                            FocusZone.FAV -> favOnly = !favOnly
                            FocusZone.ADD_PLAYLIST -> onAddPlaylist()
                            FocusZone.LEFT_MENU -> activateLeftMenuItem(leftMenuIdx)
                            FocusZone.RIGHT_MENU -> activateRightMenuItem(rightMenuIdx)
                            FocusZone.BOTTOM -> bottomActions[bottomIdx]()
                        }
                        true
                    }
                    else -> false
                }
            }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: title + Add playlist button + guide status. The
            // button is a single red entry point to the Playlists screen
            // (M3U / Xtream add forms live there) — NOT a return of the
            // removed top menu bar. Reached with Up from the Favourites
            // toggle; Down returns to Favourites.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 48.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "North Streams — TV Guide",
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White
                )
                Spacer(modifier = Modifier.weight(1f))
                Button(
                    onClick = onAddPlaylist,
                    colors = ButtonDefaults.colors(
                        containerColor = Goat.Red,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .focusRequester(addPlaylistFocus)
                        .onFocusChanged { state ->
                            if (state.isFocused) focusZone = FocusZone.ADD_PLAYLIST
                        }
                ) { Text("Add playlist", fontSize = 18.sp) }
                Spacer(modifier = Modifier.width(24.dp))
                Text(
                    text = when {
                        !hasAnyGuide -> "No guide data yet"
                        guideStatus != null -> guideStatus
                        else -> "Guide up to date"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 18.sp,
                    color = if (!hasAnyGuide || guideStatus?.startsWith("Guide unavailable") == true) {
                        Color(0xFFFFC107)
                    } else {
                        Color(0xFFCCCCCC)
                    }
                )
            }

            // Fixed header row: Favourites toggle (left) + time slots (right).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 48.dp)
                    .height(64.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(CHANNEL_COLUMN_WEIGHT)) {
                    Button(
                        onClick = { favOnly = !favOnly },
                        modifier = Modifier.focusRequester(favFocus)
                    ) {
                        Text(
                            if (favOnly) "★ Favourites only" else "☆ Favourites",
                            fontSize = 18.sp
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f - CHANNEL_COLUMN_WEIGHT)
                        .horizontalScroll(timeScroll)
                ) {
                    Row(modifier = Modifier.width(totalWidthDp)) {
                        var slotMs = windowStartMs - (windowStartMs % (30 * 60_000L))
                        while (slotMs < windowEndMs) {
                            Box(
                                modifier = Modifier.width((30 * DP_PER_MINUTE).dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = timeFormat.format(Date(slotMs)),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontSize = 18.sp,
                                    color = Color(0xFFE0E0E0)
                                )
                            }
                            slotMs += 30 * 60_000L
                        }
                    }
                }
            }

            // Channel rows: left cell + programme grid row, vertically
            // scrolling together so rows stay aligned.
            if (rows.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 48.dp, vertical = 24.dp),
                    contentAlignment = Alignment.TopStart
                ) {
                    Text(
                        text = if (favOnly) {
                            "No favourite channels"
                        } else if (channels.isEmpty()) {
                            "No channels yet — the catalogue is empty"
                        } else {
                            "No guide data yet"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        fontSize = 18.sp,
                        color = Color(0xFFCCCCCC)
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 48.dp)
                ) {
                    itemsIndexed(rows, key = { _, channel -> channel.id }) { chIdx, channel ->
                        val progs = windowProgrammes(channel)
                        val nowProg = progs.firstOrNull {
                            it.start * 1_000 <= nowMs && nowMs < it.stop * 1_000
                        }
                        val nextProg = progs.firstOrNull { it.start * 1_000 > nowMs }
                        val isFocusedChannel =
                            focusZone == FocusZone.GRID && chIdx == focusedChannel
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(ROW_HEIGHT.dp)
                                .padding(vertical = 4.dp)
                        ) {
                            // Left: initials tile + name + now/next.
                            Card(
                                onClick = { onPlayChannel(channel) },
                                shape = Goat.CardShape,
                                colors = CardDefaults.colors(
                                    containerColor = if (isFocusedChannel) {
                                        Color(0xFF2A2A2A)
                                    } else {
                                        Color(0xFF1A1A1A)
                                    },
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(CHANNEL_COLUMN_WEIGHT)
                                    .fillMaxHeight()
                                    .focusRequester(channelFocuser(chIdx))
                                    .onLongPressEnter { optionsChannel = channel; optionsProgramme = null }
                                    .onFocusChanged { state ->
                                        if (state.isFocused && focusedChannel != chIdx) {
                                            focusedChannel = chIdx
                                            focusedProgIdx = nowProgrammeIndex(channel)
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .background(
                                                tileColor(displayName(channel)),
                                                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = initials(displayName(channel)),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontSize = 26.sp,
                                            color = Color.White
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = displayName(channel),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontSize = 24.sp,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = when {
                                                nowProg != null ->
                                                    "Now: ${nowProg.title}"
                                                nextProg != null ->
                                                    "Next: ${nextProg.title}"
                                                progs.isEmpty() ->
                                                    "No guide data"
                                                else -> ""
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontSize = 18.sp,
                                            color = Color(0xFFE0E0E0),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (nowProg != null && nextProg != null) {
                                            Text(
                                                text = "Next: ${nextProg.title}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontSize = 18.sp,
                                                color = Color(0xFFB0B0B0),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            // Right: programme grid row for this channel.
                            Box(
                                modifier = Modifier
                                    .weight(1f - CHANNEL_COLUMN_WEIGHT)
                                    .fillMaxHeight()
                                    .horizontalScroll(timeScroll)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(totalWidthDp)
                                        .fillMaxHeight()
                                ) {
                                    // Red now-line, drawn in every row so it
                                    // reads as one vertical line.
                                    Box(
                                        modifier = Modifier
                                            .offset(x = nowOffsetDp)
                                            .width(3.dp)
                                            .fillMaxHeight()
                                            .background(Color(0xFFE30613))
                                    )
                                    progs.forEachIndexed { progIdx, prog ->
                                        val startDp: Dp =
                                            ((prog.start * 1_000 - windowStartMs) / 60_000f * DP_PER_MINUTE).dp
                                        val durationMin =
                                            ((prog.stop - prog.start) / 60f)
                                                .coerceAtLeast(1f)
                                        val widthDp: Dp =
                                            (durationMin * DP_PER_MINUTE).dp
                                                .coerceAtLeast(48.dp)
                                        val isNow =
                                            prog.start * 1_000 <= nowMs && nowMs < prog.stop * 1_000
                                        val isFocusedProg =
                                            isFocusedChannel && progIdx == focusedProgIdx
                                        Card(
                                            onClick = { onPlayChannel(channel) },
                                            shape = Goat.CardShape,
                                            colors = CardDefaults.colors(
                                                containerColor = when {
                                                    isFocusedProg -> Color(0xFF3A3A3A)
                                                    isNow -> Color(0xFF3A1A1A)
                                                    else -> Color(0xFF1E1E1E)
                                                },
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier
                                                .offset(x = startDp)
                                                .width(widthDp)
                                                .fillMaxHeight()
                                                .padding(2.dp)
                                                .focusRequester(progFocuser(chIdx, progIdx))
                                                .onLongPressEnter { optionsChannel = channel; optionsProgramme = prog }
                                                .onFocusChanged { state ->
                                                    if (state.isFocused &&
                                                        (focusedChannel != chIdx || focusedProgIdx != progIdx)
                                                    ) {
                                                        focusedChannel = chIdx
                                                        focusedProgIdx = progIdx
                                                        focusZone = FocusZone.GRID
                                                    }
                                                }
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(8.dp),
                                                contentAlignment = Alignment.TopStart
                                            ) {
                                                Text(
                                                    text = prog.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontSize = 18.sp,
                                                    color = Color.White,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom info bar: focused programme details + navigation.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF141414))
                    .border(1.dp, Color(0xFF333333))
                    .padding(horizontal = 48.dp, vertical = 16.dp)
            ) {
                if (focusedProgramme != null && focusedChannelObj != null) {
                    Text(
                        text = focusedProgramme.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 26.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${displayName(focusedChannelObj)}  ·  " +
                            "${timeFormat.format(Date(focusedProgramme.start * 1_000))} – " +
                            timeFormat.format(Date(focusedProgramme.stop * 1_000)),
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 18.sp,
                        color = Color(0xFFE0E0E0)
                    )
                    focusedProgramme.description
                        ?.takeIf { it.isNotBlank() }?.let { desc ->
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.bodyMedium,
                                fontSize = 18.sp,
                                color = Color(0xFFCCCCCC),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    // Programme actions hint (v0.5.0): what long-press OK
                    // on this programme can do. Catch-up is offered only
                    // where the provider reports it; a reminder only for
                    // a programme that has not started yet. Recording
                    // (v0.6.0) is offered for every programme — the
                    // recording itself refuses encrypted / non-HLS
                    // streams honestly when it starts.
                    // (The outer if already established that both are
                    // non-null; prog is just the short name for it.)
                    val prog = focusedProgramme
                    val nowSec = nowMs / 1_000
                    val hint = when {
                        hasReminder(focusedChannelObj, prog) ->
                            "Reminder set for this programme."
                        prog.start <= nowSec &&
                            catchupAvailable(focusedChannelObj, prog) ->
                            "Catch-up available — long-press OK for " +
                                "\"Watch from start\"."
                        prog.start > nowSec ->
                            "Long-press OK on this programme to set a " +
                                "reminder or record it."
                        else ->
                            "Long-press OK on this programme to record it."
                    }
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 18.sp,
                        color = Color(0xFFE0E0E0)
                    )
                } else if (focusedChannelObj != null) {
                    Text(
                        text = displayName(focusedChannelObj),
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 26.sp,
                        color = Color.White
                    )
                    Text(
                        text = "No guide data for this channel",
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 18.sp,
                        color = Color(0xFFCCCCCC)
                    )
                } else {
                    Text(
                        text = "No guide data yet",
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 18.sp,
                        color = Color(0xFFCCCCCC)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row {
                    bottomLabels.forEachIndexed { idx, label ->
                        Button(
                            onClick = { bottomActions[idx]() },
                            modifier = Modifier
                                .focusRequester(bottomFocusers[idx])
                                .onFocusChanged { state ->
                                    if (state.isFocused) {
                                        bottomIdx = idx
                                        focusZone = FocusZone.BOTTOM
                                    }
                                }
                        ) { Text(label, fontSize = 18.sp) }
                        if (idx < bottomLabels.lastIndex) {
                            Spacer(modifier = Modifier.width(16.dp))
                        }
                    }
                }
            }
        }

        // Side menus (v0.4.1): overlays over the guide — a dim scrim plus
        // a full-height panel anchored to the left / right edge. Two items
        // on the left, the Settings sections on the right (a scrolling
        // list since v0.5.0, when the section count reached 14).
        // Opening one never touches focusedChannel / focusedProgIdx, so
        // closing returns to the exact grid position.
        if (focusZone == FocusZone.LEFT_MENU || focusZone == FocusZone.RIGHT_MENU) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x99000000))
            )
            val isLeft = focusZone == FocusZone.LEFT_MENU
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(380.dp)
                    .align(if (isLeft) Alignment.CenterStart else Alignment.CenterEnd)
                    .background(Goat.SurfaceMuted)
                    .border(1.dp, Goat.Border)
                    .padding(horizontal = 24.dp, vertical = 24.dp)
            ) {
                // The right drawer lists every Settings section (14 in
                // v0.5.0) — a LazyColumn so the focused section scrolls
                // into view and the last ones stay reachable on the TV's
                // output resolution.
                LazyColumn(
                    state = drawerListState,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Text(
                            text = if (isLeft) "Menu" else "Settings",
                            style = MaterialTheme.typography.titleLarge,
                            fontSize = 28.sp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    if (isLeft) {
                        val leftLabels = listOf(
                            "Playlists",
                            if (favOnly) "★ Favourites only" else "☆ Favourites"
                        )
                        items(leftLabels.size) { idx ->
                            Button(
                                onClick = { activateLeftMenuItem(idx) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(leftFocusers[idx])
                                    .onFocusChanged { state ->
                                        if (state.isFocused) {
                                            leftMenuIdx = idx
                                            focusZone = FocusZone.LEFT_MENU
                                        }
                                    }
                            ) { Text(leftLabels[idx], fontSize = 18.sp) }
                        }
                    } else {
                        items(drawerSections.size) { idx ->
                            Button(
                                onClick = { activateRightMenuItem(idx) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(rightFocusers[idx])
                                    .onFocusChanged { state ->
                                        if (state.isFocused) {
                                            rightMenuIdx = idx
                                            focusZone = FocusZone.RIGHT_MENU
                                        }
                                    }
                            ) { Text(drawerSections[idx].title, fontSize = 18.sp) }
                        }
                    }
                }
            }
        }

        // Channel options dialog (long-press OK on a channel tile or
        // programme): favourites, reorder, rename — the same controls
        // Manage channels has, in context. Rendered last so it sits
        // above the guide and any side menu. When opened from a
        // programme it also offers that programme's actions (reminder /
        // watch from start, v0.5.0).
        val dialogChannel = optionsChannel
        val dialogProgramme = optionsProgramme
        if (dialogChannel != null) {
            val favIdx = favorites.indexOfFirst { it.id == dialogChannel.id }
            val prog = dialogProgramme
            val nowSec = nowMs / 1_000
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
                onDismiss = {
                    optionsChannel = null
                    optionsProgramme = null
                },
                programmeTitle = prog?.title,
                programmeTimeText = prog?.let {
                    "${timeFormat.format(Date(it.start * 1_000))} – " +
                        timeFormat.format(Date(it.stop * 1_000))
                },
                canSetReminder = prog != null && prog.start > nowSec,
                hasReminder = prog != null &&
                    hasReminder(dialogChannel, prog),
                canWatchFromStart = prog != null && prog.start <= nowSec &&
                    catchupAvailable(dialogChannel, prog),
                onSetReminder = prog?.let {
                    { onSetReminder(dialogChannel, it) }
                },
                onWatchFromStart = prog?.let {
                    { onWatchFromStart(dialogChannel, it) }
                },
                canRecordProgramme = prog != null,
                programmeIsLive = prog != null &&
                    prog.start <= nowSec && nowSec < prog.stop,
                hasScheduledRecording = prog != null &&
                    hasScheduledRecording(dialogChannel, prog),
                canRecordSeries = prog != null,
                hasSeriesSubscription = prog != null &&
                    hasSeriesSubscription(dialogChannel, prog),
                onRecordProgramme = prog?.let {
                    { onRecordProgramme(dialogChannel, it) }
                },
                onRecordSeries = prog?.let {
                    { onRecordSeries(dialogChannel, it) }
                }
            )
        }
    }
}

private enum class FocusZone { GRID, FAV, LEFT_MENU, RIGHT_MENU, BOTTOM, ADD_PLAYLIST }

private const val DP_PER_MINUTE = 3f
private const val WINDOW_BEFORE_MIN = 60
private const val WINDOW_AFTER_MIN = 360
private const val ROW_HEIGHT = 92
private const val CHANNEL_COLUMN_WEIGHT = 0.28f

/** Initials tile text: first letters of the first two words, upper-cased. */
private fun initials(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        words.isEmpty() -> "?"
        words.size == 1 -> words[0].take(2).uppercase(Locale.getDefault())
        else -> (words[0].take(1) + words[1].take(1)).uppercase(Locale.getDefault())
    }
}

/** Deterministic tile colour from the channel name (no image loader). */
private fun tileColor(name: String): Color {
    val palette = listOf(
        Color(0xFF8E24AA), Color(0xFF1565C0), Color(0xFF00695C),
        Color(0xFFEF6C00), Color(0xFFC62828), Color(0xFF2E7D32),
        Color(0xFF5D4037), Color(0xFF455A64)
    )
    val idx = (name.hashCode() and Int.MAX_VALUE) % palette.size
    return palette[idx]
}
