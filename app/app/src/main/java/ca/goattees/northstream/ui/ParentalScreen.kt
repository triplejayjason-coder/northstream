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
import androidx.compose.runtime.Composable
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
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import ca.goattees.northstream.data.hashPin

/**
 * On-screen PIN pad (v0.4.0). The Fire TV remote has no number keys,
 * so the PIN is entered with D-pad navigation over on-screen digit
 * buttons. The PIN is 4 digits, stored as a SHA-256 hash on-device
 * only (plan §14), never sent anywhere. A forgotten PIN resets by
 * clearing app data.
 */
@Composable
fun PinEntryScreen(
    title: String,
    subtitle: String,
    errorText: String? = null,
    onPinEntered: (String) -> Unit,
    onCancel: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    val firstFocus = remember { FocusRequester() }
    BackHandler(onBack = onCancel)

    fun press(digit: String) {
        if (pin.length >= 4) return
        val next = pin + digit
        pin = next
        if (next.length == 4) {
            onPinEntered(next)
            pin = ""
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Goat.Background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 48.dp, vertical = 36.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                color = Goat.Text
            )
            SettingsBody(subtitle)
            Text(
                text = "● ".repeat(pin.length) + "○ ".repeat(4 - pin.length),
                style = MaterialTheme.typography.headlineLarge,
                fontSize = 40.sp,
                color = Goat.Text
            )
            if (errorText != null) {
                Text(
                    text = errorText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 18.sp,
                    color = Goat.Warning
                )
            }
            val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
            rows.forEachIndexed { rowIdx, digits ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    digits.forEachIndexed { colIdx, digit ->
                        Button(
                            onClick = { press(digit) },
                            modifier = if (rowIdx == 0 && colIdx == 0) {
                                Modifier.focusRequester(firstFocus)
                            } else {
                                Modifier
                            }
                        ) { Text(digit, fontSize = 28.sp) }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(onClick = { press("0") }) { Text("0", fontSize = 28.sp) }
                Button(onClick = { pin = "" }) { Text("Clear", fontSize = 18.sp) }
                Button(onClick = onCancel) { Text("Cancel", fontSize = 18.sp) }
            }
        }
    }
}

private enum class PinFlow { NONE, SET_FIRST, SET_CONFIRM, CHANGE_CURRENT, CHANGE_FIRST, CHANGE_CONFIRM, REMOVE_CONFIRM }

/**
 * Parental controls (v0.4.0): a 4-digit PIN locks categories and
 * individual channels. Locked content asks for the PIN before it
 * plays. Individual channels are locked/unlocked from Manage
 * channels; categories are locked here.
 */
@Composable
fun ParentalScreen(
    pinHash: String?,
    lockedCategories: Set<String>,
    categories: List<String>,
    lockedChannelCount: Int,
    onSetPinHash: (String) -> Unit,
    onRemovePin: () -> Unit,
    onToggleCategory: (String) -> Unit,
    onBack: () -> Unit
) {
    var flow by remember { mutableStateOf(PinFlow.NONE) }
    var pendingPin by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    fun verify(pin: String): Boolean =
        pinHash != null && hashPin(pin) == pinHash

    when (flow) {
        PinFlow.SET_FIRST -> PinEntryScreen(
            title = "Set parental PIN",
            subtitle = "Choose a 4-digit PIN. It is stored on this TV only.",
            errorText = pinError,
            onPinEntered = { pin ->
                pendingPin = pin
                flow = PinFlow.SET_CONFIRM
            },
            onCancel = { flow = PinFlow.NONE }
        )
        PinFlow.SET_CONFIRM -> PinEntryScreen(
            title = "Confirm parental PIN",
            subtitle = "Enter the same 4-digit PIN again.",
            errorText = pinError,
            onPinEntered = { pin ->
                if (pin == pendingPin) {
                    onSetPinHash(hashPin(pin))
                    pendingPin = ""
                    flow = PinFlow.NONE
                } else {
                    pendingPin = ""
                    flow = PinFlow.SET_FIRST
                    pinError = "PINs did not match — try again."
                }
            },
            onCancel = { flow = PinFlow.NONE }
        )
        PinFlow.CHANGE_CURRENT -> PinEntryScreen(
            title = "Current PIN",
            subtitle = "Enter your current parental PIN.",
            errorText = pinError,
            onPinEntered = { pin ->
                if (verify(pin)) {
                    flow = PinFlow.CHANGE_FIRST
                    pinError = null
                } else {
                    pinError = "Wrong PIN — try again."
                }
            },
            onCancel = { flow = PinFlow.NONE }
        )
        PinFlow.CHANGE_FIRST -> PinEntryScreen(
            title = "New parental PIN",
            subtitle = "Choose a new 4-digit PIN.",
            errorText = pinError,
            onPinEntered = { pin ->
                pendingPin = pin
                flow = PinFlow.CHANGE_CONFIRM
            },
            onCancel = { flow = PinFlow.NONE }
        )
        PinFlow.CHANGE_CONFIRM -> PinEntryScreen(
            title = "Confirm new PIN",
            subtitle = "Enter the new 4-digit PIN again.",
            errorText = pinError,
            onPinEntered = { pin ->
                if (pin == pendingPin) {
                    onSetPinHash(hashPin(pin))
                    pendingPin = ""
                    flow = PinFlow.NONE
                } else {
                    pendingPin = ""
                    flow = PinFlow.CHANGE_FIRST
                    pinError = "PINs did not match — try again."
                }
            },
            onCancel = { flow = PinFlow.NONE }
        )
        PinFlow.REMOVE_CONFIRM -> PinEntryScreen(
            title = "Remove parental PIN",
            subtitle = "Enter your current PIN to remove parental controls.",
            errorText = pinError,
            onPinEntered = { pin ->
                if (verify(pin)) {
                    onRemovePin()
                    flow = PinFlow.NONE
                    pinError = null
                } else {
                    pinError = "Wrong PIN — try again."
                }
            },
            onCancel = { flow = PinFlow.NONE }
        )
        PinFlow.NONE -> {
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
                                text = "Parental controls",
                                style = MaterialTheme.typography.headlineLarge,
                                color = Goat.Text
                            )
                            Button(onClick = onBack) { Text("Back") }
                        }
                    }
                    item {
                        SettingsBody(
                            "A 4-digit PIN locks categories and channels. Locked " +
                                "content asks for the PIN before it plays. The PIN " +
                                "is stored on this TV only, never sent anywhere. " +
                                "If you forget it, clearing the app's data removes it."
                        )
                    }
                    if (pinError != null) {
                        item {
                            Text(
                                text = pinError!!,
                                style = MaterialTheme.typography.bodyMedium,
                                fontSize = 18.sp,
                                color = Goat.Warning
                            )
                        }
                    }
                    item {
                        Text(
                            text = if (pinHash == null) "No PIN set" else "PIN is set",
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 22.sp,
                            color = Goat.Text
                        )
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (pinHash == null) {
                                Button(onClick = { flow = PinFlow.SET_FIRST }) {
                                    Text("Set PIN", fontSize = 18.sp)
                                }
                            } else {
                                Button(onClick = { flow = PinFlow.CHANGE_CURRENT }) {
                                    Text("Change PIN", fontSize = 18.sp)
                                }
                                Button(onClick = { flow = PinFlow.REMOVE_CONFIRM }) {
                                    Text("Remove PIN", fontSize = 18.sp)
                                }
                            }
                        }
                    }
                    if (pinHash != null) {
                        item {
                            Text(
                                text = "Locked categories",
                                style = MaterialTheme.typography.titleMedium,
                                fontSize = 22.sp,
                                color = Goat.Text
                            )
                            SettingsBody(
                                "Every channel in a locked category asks for the " +
                                    "PIN before it plays. Individual channels are " +
                                    "locked from Manage channels " +
                                    "($lockedChannelCount channel(s) locked)."
                            )
                        }
                        if (categories.isEmpty()) {
                            item { SettingsBody("No categories in the catalogue yet.") }
                        } else {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    categories.forEach { category ->
                                        val locked = category in lockedCategories
                                        Button(onClick = { onToggleCategory(category) }) {
                                            Text(
                                                if (locked) "● $category — locked" else "○ $category",
                                                fontSize = 18.sp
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
    }
}
