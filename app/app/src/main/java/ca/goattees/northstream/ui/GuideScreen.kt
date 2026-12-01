package ca.goattees.northstream.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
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
 * D-pad: up/down moves channel focus; left/right moves programme focus
 * (and scrolls time when reaching the edge); OK on a programme plays
 * that channel. One Up from anywhere in the grid reaches the persistent
 * top menu (Channel list, Settings, Diagnostics, Manage channels);
 * Up from the top menu reaches the Favourites toggle; Down from the
 * top menu returns to the same channel row; Down from Favourites
 * returns to the top menu. Down past the last channel reaches the
 * bottom buttons, which repeat the same four actions. With an empty
 * catalogue the top menu is the initial focus and Up/Down cycles it
 * with the bottom buttons, so the menu is never unreachable.
 * Focus is always kept visible: the list and the time scroll follow it.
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
    onManageChannels: () -> Unit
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
    var topIdx by remember { mutableStateOf(0) }
    var focusReady by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val timeScroll = rememberScrollState()
    val favFocus = remember { FocusRequester() }
    val topFocusers = remember { List(4) { FocusRequester() } }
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
    // With an empty catalogue nothing in the grid is focusable, so the
    // persistent top menu takes initial focus instead (topIdx 0).
    LaunchedEffect(rows, guide) {
        if (!focusReady) {
            if (rows.isNotEmpty()) {
                focusedChannel = 0
                focusedProgIdx = nowProgrammeIndex(rows[0])
                focusZone = FocusZone.GRID
            } else {
                focusZone = FocusZone.TOP
                topIdx = 0
            }
            focusReady = true
        }
    }
    // Keep indices in range when the list or the guide changes.
    LaunchedEffect(rows) {
        if (rows.isEmpty()) {
            // Nothing in the grid is focusable: park focus on the top
            // menu so the menu stays reachable (same as initial focus).
            if (focusZone == FocusZone.GRID) {
                focusZone = FocusZone.TOP
                topIdx = 0
            }
            return@LaunchedEffect
        }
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
    // TOP / FAV / BOTTOM are always composed, so they route even when
    // the grid is empty; GRID needs rows.
    LaunchedEffect(focusedChannel, focusedProgIdx, focusZone, bottomIdx, topIdx, focusReady) {
        if (!focusReady) return@LaunchedEffect
        when (focusZone) {
            FocusZone.TOP -> topFocusers[topIdx].requestFocus()
            FocusZone.FAV -> favFocus.requestFocus()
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

    fun playFocusedProgramme() {
        if (rows.isEmpty()) return
        onPlayChannel(rows[focusedChannel])
    }

    fun moveChannel(delta: Int) {
        if (rows.isEmpty()) return
        val next = focusedChannel + delta
        when {
            next < 0 -> focusZone = FocusZone.TOP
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

    // Edge-scroll nudges are applied in a LaunchedEffect below because
    // ScrollState.scrollTo is suspend.
    var timeScrollNudge by remember { mutableStateOf(0) }

    fun moveProgramme(delta: Int) {
        if (rows.isEmpty()) return
        val progs = windowProgrammes(rows[focusedChannel])
        if (progs.isEmpty()) return
        val next = focusedProgIdx + delta
        val stepPx = with(density) { (30 * DP_PER_MINUTE).dp.toPx().toInt() }
        when {
            next < 0 -> timeScrollNudge = -stepPx
            next > progs.lastIndex -> timeScrollNudge = stepPx
            else -> focusedProgIdx = next
        }
    }

    LaunchedEffect(timeScrollNudge) {
        if (timeScrollNudge != 0) {
            timeScroll.scrollTo(
                (timeScroll.value + timeScrollNudge).coerceAtLeast(0)
            )
            timeScrollNudge = 0
        }
    }

    BackHandler(onBack = onOpenChannelList)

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
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionUp -> {
                        when (focusZone) {
                            // One Up from anywhere in the grid reaches the
                            // top menu; Up from the top menu reaches
                            // Favourites. With an empty grid the menu cycles
                            // with the bottom buttons.
                            FocusZone.GRID -> focusZone = FocusZone.TOP
                            FocusZone.TOP ->
                                focusZone = if (rows.isEmpty()) FocusZone.BOTTOM
                                else FocusZone.FAV
                            FocusZone.BOTTOM ->
                                focusZone = if (rows.isEmpty()) FocusZone.TOP
                                else FocusZone.GRID
                            FocusZone.FAV -> { /* already at the top */ }
                        }
                        true
                    }
                    Key.DirectionDown -> {
                        when (focusZone) {
                            FocusZone.GRID -> moveChannel(1)
                            FocusZone.FAV -> focusZone = FocusZone.TOP
                            FocusZone.TOP ->
                                focusZone = if (rows.isEmpty()) FocusZone.BOTTOM
                                else FocusZone.GRID
                            FocusZone.BOTTOM ->
                                if (rows.isEmpty()) focusZone = FocusZone.TOP
                                // else already at the bottom
                        }
                        true
                    }
                    Key.DirectionLeft -> {
                        when (focusZone) {
                            FocusZone.GRID -> moveProgramme(-1)
                            FocusZone.TOP ->
                                if (topIdx > 0) topIdx--
                            FocusZone.BOTTOM ->
                                if (bottomIdx > 0) bottomIdx--
                            FocusZone.FAV -> { /* nothing to the left */ }
                        }
                        true
                    }
                    Key.DirectionRight -> {
                        when (focusZone) {
                            FocusZone.GRID -> moveProgramme(1)
                            FocusZone.TOP ->
                                if (topIdx < bottomLabels.lastIndex) topIdx++
                            FocusZone.BOTTOM ->
                                if (bottomIdx < bottomLabels.lastIndex) bottomIdx++
                            FocusZone.FAV -> { /* nothing to the right */ }
                        }
                        true
                    }
                    Key.Enter, Key.NumPadEnter -> {
                        when (focusZone) {
                            FocusZone.GRID -> playFocusedProgramme()
                            FocusZone.FAV -> favOnly = !favOnly
                            FocusZone.TOP -> bottomActions[topIdx]()
                            FocusZone.BOTTOM -> bottomActions[bottomIdx]()
                        }
                        true
                    }
                    else -> false
                }
            }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: title + guide status.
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

            // Persistent top menu (v0.4.1): the same four actions as the
            // bottom bar, always visible directly under the title bar so
            // Settings is one D-pad Up from anywhere in the grid. The
            // bottom bar is unchanged and still repeats these actions.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Goat.SurfaceMuted)
                    .border(1.dp, Goat.Border)
                    .padding(horizontal = 48.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                bottomLabels.forEachIndexed { idx, label ->
                    Button(
                        onClick = { bottomActions[idx]() },
                        modifier = Modifier
                            .focusRequester(topFocusers[idx])
                            .onFocusChanged { state ->
                                if (state.isFocused) {
                                    topIdx = idx
                                    focusZone = FocusZone.TOP
                                }
                            }
                    ) { Text(label, fontSize = 18.sp) }
                    if (idx < bottomLabels.lastIndex) {
                        Spacer(modifier = Modifier.width(16.dp))
                    }
                }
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
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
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
                                            fontSize = 26.sp,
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
                                                    fontSize = 20.sp,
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
    }
}

private enum class FocusZone { GRID, FAV, TOP, BOTTOM }

private const val DP_PER_MINUTE = 3f
private const val WINDOW_BEFORE_MIN = 60
private const val WINDOW_AFTER_MIN = 360
private const val ROW_HEIGHT = 104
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
