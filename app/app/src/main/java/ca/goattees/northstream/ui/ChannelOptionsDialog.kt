package ca.goattees.northstream.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.composed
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import ca.goattees.northstream.data.Channel
import kotlinx.coroutines.delay

/** Hold time that counts as a long-press of OK (centre) on the remote. */
private const val LONG_PRESS_MS = 500L

/**
 * Long-press OK (centre) on a focused channel card: fires [onLongPress]
 * once the key has been held [LONG_PRESS_MS] ms, and suppresses the
 * short-press click. A short press passes through untouched, so the
 * card's own onClick still runs. Works whether or not the remote
 * delivers key-repeat events while held: repeats fire it early, and
 * the key-up path catches a hold with no repeats.
 *
 * Attach to the card's Modifier. tv-material3 1.0.0's Card has no
 * onLongClick parameter, so this key-based detection is the way in.
 */
fun Modifier.onLongPressEnter(onLongPress: () -> Unit): Modifier = composed {
    var downMs by remember { mutableStateOf(0L) }
    var fired by remember { mutableStateOf(false) }
    onPreviewKeyEvent { event ->
        when (event.key) {
            Key.Enter, Key.NumPadEnter -> when (event.type) {
                KeyEventType.KeyDown -> {
                    if (event.nativeKeyEvent.repeatCount == 0) {
                        downMs = System.currentTimeMillis()
                        fired = false
                        // Do not consume: the card's press must start so a
                        // short press still clicks on key-up.
                        false
                    } else {
                        if (!fired &&
                            System.currentTimeMillis() - downMs >= LONG_PRESS_MS
                        ) {
                            fired = true
                            onLongPress()
                        }
                        true
                    }
                }
                KeyEventType.KeyUp -> {
                    when {
                        fired -> {
                            fired = false
                            true // swallow the click after a long-press
                        }
                        downMs > 0 &&
                            System.currentTimeMillis() - downMs >= LONG_PRESS_MS -> {
                            onLongPress()
                            true
                        }
                        else -> false // short press: let the click through
                    }
                }
                else -> false
            }
            else -> false
        }
    }
}

/**
 * Channel options dialog (v0.4.1) — the fast in-context path to the same
 * controls Manage channels already has, opened by long-pressing OK on a
 * focused channel (guide tile or programme, channel list, favourites
 * row). Plainly labelled, D-pad navigable with a clear focus ring,
 * closed with Back (or the Close button). It stays open after each
 * action so favourites can be rearranged in one visit.
 *
 * - Favourites toggle (label reflects the current state).
 * - Move up / Move down: reorder within the favourites order, enabled
 *   only while the channel is a favourite and a neighbour exists in
 *   that direction. The order is the stored channel sort order, so it
 *   persists on-device and shows in the favourites row and the guide's
 *   Favourites view immediately.
 * - Rename: the same rename field Manage channels uses (on-screen
 *   keyboard), pre-filled with the current display name; saving an
 *   empty name clears it and the API name shows again.
 *
 * Programme actions (v0.5.0, only when the dialog was opened from a
 * guide programme): "Set reminder" for a future programme, and "Watch
 * from start" where the provider reports catch-up for this channel.
 * Both are offered only when the data says they apply — no catch-up
 * data means no watch-from-start item at all.
 *
 * Recording actions (v0.6.0, same condition): "Record this programme"
 * (starts now for a live programme, schedules a future one) and
 * "Record series" (every future showing of this title on this
 * channel, within the guide). Both are offered only for live TV
 * channels; the recording itself refuses encrypted or non-HLS streams
 * honestly when it starts.
 *
 * Every action writes through MainActivity's existing plumbing
 * (toggleFavorite / moveFavorite / renameChannel), which writes the
 * on-device cache first — nothing here is held only in memory, so
 * renames, reorders and removals survive an app restart.
 */
private data class DialogMenuItem(
    val id: String,
    val label: String,
    val enabled: Boolean,
    val action: () -> Unit
)

@Composable
fun ChannelOptionsDialog(
    channel: Channel,
    displayName: String,
    isFavorite: Boolean,
    favIndex: Int,
    favCount: Int,
    onToggleFavorite: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRename: (String?) -> Unit,
    onDismiss: () -> Unit,
    programmeTitle: String? = null,
    programmeTimeText: String? = null,
    canSetReminder: Boolean = false,
    hasReminder: Boolean = false,
    canWatchFromStart: Boolean = false,
    onSetReminder: (() -> Unit)? = null,
    onWatchFromStart: (() -> Unit)? = null,
    // Recording (v0.6.0): only when opened from a guide programme.
    canRecordProgramme: Boolean = false,
    programmeIsLive: Boolean = false,
    hasScheduledRecording: Boolean = false,
    canRecordSeries: Boolean = false,
    hasSeriesSubscription: Boolean = false,
    onRecordProgramme: (() -> Unit)? = null,
    onRecordSeries: (() -> Unit)? = null
) {
    val canMoveUp = isFavorite && favIndex > 0
    val canMoveDown = isFavorite && favIndex >= 0 && favIndex < favCount - 1
    // Menu items, in order: favourite toggle, move up, move down,
    // rename, then the programme actions (when they apply), then Close.
    // The programme items sit after Rename so the fixed positions of
    // the channel actions never move.
    val menuItems = remember(
        isFavorite, canMoveUp, canMoveDown, canSetReminder, hasReminder,
        canWatchFromStart, programmeTitle, canRecordProgramme,
        programmeIsLive, hasScheduledRecording, canRecordSeries,
        hasSeriesSubscription
    ) {
        buildList {
            add(
                DialogMenuItem(
                    id = "fav",
                    label = if (isFavorite) "☆ Remove from favourites"
                    else "★ Add to favourites",
                    enabled = true,
                    action = onToggleFavorite
                )
            )
            add(
                DialogMenuItem(
                    id = "up", label = "Move up", enabled = canMoveUp,
                    action = onMoveUp
                )
            )
            add(
                DialogMenuItem(
                    id = "down", label = "Move down", enabled = canMoveDown,
                    action = onMoveDown
                )
            )
            add(
                DialogMenuItem(
                    id = "rename", label = "Rename", enabled = true,
                    action = {}
                )
            )
            if (canSetReminder) {
                add(
                    DialogMenuItem(
                        id = "reminder",
                        label = if (hasReminder) {
                            "Reminder set for this programme"
                        } else {
                            "Set reminder for this programme"
                        },
                        enabled = !hasReminder,
                        action = { onSetReminder?.invoke() }
                    )
                )
            }
            if (canWatchFromStart) {
                add(
                    DialogMenuItem(
                        id = "watch",
                        label = "Watch from start (catch-up)",
                        enabled = true,
                        action = { onWatchFromStart?.invoke() }
                    )
                )
            }
            if (canRecordProgramme) {
                add(
                    DialogMenuItem(
                        id = "record",
                        label = if (hasScheduledRecording) {
                            "Recording scheduled ✓"
                        } else if (programmeIsLive) {
                            "● Record now (stops at programme end)"
                        } else {
                            "Record this programme"
                        },
                        enabled = !hasScheduledRecording,
                        action = { onRecordProgramme?.invoke() }
                    )
                )
            }
            if (canRecordSeries) {
                add(
                    DialogMenuItem(
                        id = "record-series",
                        label = if (hasSeriesSubscription) {
                            "Series recording on ✓"
                        } else {
                            "Record series — every showing"
                        },
                        enabled = !hasSeriesSubscription,
                        action = { onRecordSeries?.invoke() }
                    )
                )
            }
            add(
                DialogMenuItem(
                    id = "close", label = "Close", enabled = true,
                    action = onDismiss
                )
            )
        }
    }
    val menuEnabled = menuItems.map { it.enabled }
    val renameIndex = menuItems.indexOfFirst { it.id == "rename" }

    var selectedIdx by remember { mutableStateOf(0) }
    var renaming by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf(displayName) }
    val menuFocusers = remember(menuItems.size) {
        List(menuItems.size) { FocusRequester() }
    }
    val renameFocusers = remember { List(3) { FocusRequester() } }

    // Keep the selection on an enabled item when the favourite state or
    // the favourites order changes under the open dialog (e.g. the
    // channel was just removed from favourites, disabling Move up/down).
    LaunchedEffect(isFavorite, favIndex, favCount, menuItems.size) {
        if (!renaming && !menuEnabled[selectedIdx.coerceIn(0, menuEnabled.lastIndex)]) {
            selectedIdx = menuEnabled.indexOfFirst { it }
        }
    }
    // Move real Compose focus to the selected item so the focus ring shows.
    LaunchedEffect(selectedIdx, renaming) {
        delay(50)
        if (renaming) {
            renameFocusers[selectedIdx.coerceIn(0, 2)].requestFocus()
        } else {
            menuFocusers[selectedIdx.coerceIn(0, menuFocusers.lastIndex)]
                .requestFocus()
        }
    }

    fun stepSelection(dir: Int) {
        if (renaming) {
            val next = (selectedIdx + dir).coerceIn(0, 2)
            selectedIdx = next
            return
        }
        var next = selectedIdx + dir
        while (next in menuEnabled.indices && !menuEnabled[next]) next += dir
        if (next in menuEnabled.indices) selectedIdx = next
    }

    fun activateSelected() {
        if (renaming) {
            when (selectedIdx) {
                0 -> { /* text field: Enter opens the keyboard, not save */ }
                1 -> {
                    onRename(renameText.trim().ifEmpty { null })
                    renaming = false
                    selectedIdx = renameIndex
                }
                2 -> {
                    renaming = false
                    selectedIdx = renameIndex
                }
            }
            return
        }
        val item = menuItems.getOrNull(selectedIdx) ?: return
        if (!item.enabled) return
        when (item.id) {
            "rename" -> {
                renameText = displayName
                renaming = true
                selectedIdx = 0
            }
            else -> item.action()
        }
    }

    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                // While the rename field is focused, let its keys through:
                // Enter opens the on-screen keyboard and Left/Right move
                // the cursor. Up from the field is swallowed so focus can
                // never escape the dialog to the guide behind the scrim;
                // Down moves to Save by the normal focus system.
                val fieldFocused = renaming && selectedIdx == 0
                when (event.key) {
                    // Swallow every other D-pad key: focus must never
                    // escape the dialog to the guide or list behind it.
                    Key.DirectionUp -> {
                        if (fieldFocused) true
                        else {
                            stepSelection(-1)
                            true
                        }
                    }
                    Key.DirectionDown -> {
                        if (fieldFocused) false
                        else {
                            stepSelection(1)
                            true
                        }
                    }
                    Key.DirectionLeft, Key.DirectionRight ->
                        if (fieldFocused) false else true
                    Key.Enter, Key.NumPadEnter -> {
                        if (fieldFocused) false
                        else {
                            activateSelected()
                            true
                        }
                    }
                    else -> false
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(640.dp)
                .background(Goat.SurfaceMuted, shape = RoundedCornerShape(16.dp))
                .border(1.dp, Goat.Border, shape = RoundedCornerShape(16.dp))
                .padding(horizontal = 24.dp, vertical = 24.dp)
        ) {
            Column {
                Text(
                    text = "Channel options",
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 28.sp,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 22.sp,
                    color = Color(0xFFE0E0E0)
                )
                if (programmeTitle != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = programmeTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 20.sp,
                        color = Color.White
                    )
                    if (programmeTimeText != null) {
                        Text(
                            text = programmeTimeText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 18.sp,
                            color = Color(0xFFCCCCCC)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
                if (renaming) {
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
                            .focusRequester(renameFocusers[0])
                            .onFocusChanged { state ->
                                if (state.isFocused) selectedIdx = 0
                            }
                            .border(1.dp, Color(0xFF6EC1E4))
                            .padding(12.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = {
                            onRename(renameText.trim().ifEmpty { null })
                            renaming = false
                            selectedIdx = renameIndex
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(renameFocusers[1])
                            .onFocusChanged { state ->
                                if (state.isFocused) selectedIdx = 1
                            }
                    ) { Text("Save name", fontSize = 18.sp) }
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            renaming = false
                            selectedIdx = renameIndex
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(renameFocusers[2])
                            .onFocusChanged { state ->
                                if (state.isFocused) selectedIdx = 2
                            }
                    ) { Text("Cancel", fontSize = 18.sp) }
                } else {
                    menuItems.forEachIndexed { idx, item ->
                        Button(
                            onClick = {
                                if (!item.enabled) return@Button
                                if (item.id == "rename") {
                                    renameText = displayName
                                    renaming = true
                                    selectedIdx = 0
                                } else {
                                    item.action()
                                }
                            },
                            enabled = item.enabled,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(menuFocusers[idx])
                                .onFocusChanged { state ->
                                    if (state.isFocused) selectedIdx = idx
                                }
                        ) { Text(item.label, fontSize = 18.sp) }
                        if (idx < menuItems.lastIndex) {
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                }
            }
        }
    }
}
