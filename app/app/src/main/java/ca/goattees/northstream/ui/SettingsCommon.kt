package ca.goattees.northstream.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

/** Section heading used across every settings screen. */
@Composable
fun SettingsSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        fontSize = 28.sp,
        color = Goat.Text
    )
}

/** Explanatory body text under a setting. */
@Composable
fun SettingsBody(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        fontSize = 18.sp,
        color = Goat.TextMuted
    )
}

/** A labelled row of option buttons (the D-pad-friendly "setting row"). */
@Composable
fun OptionRow(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    firstFocus: FocusRequester? = null
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontSize = 22.sp,
            color = Goat.Text
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            options.forEachIndexed { index, option ->
                Button(
                    onClick = { onSelect(index) },
                    modifier = if (index == 0 && firstFocus != null) {
                        Modifier.focusRequester(firstFocus)
                    } else {
                        Modifier
                    }
                ) {
                    Text(
                        if (index == selectedIndex) "● $option" else option,
                        fontSize = 18.sp
                    )
                }
            }
        }
    }
}

/** A single on/off toggle button. */
@Composable
fun ToggleRow(
    label: String,
    enabled: Boolean,
    onToggle: () -> Unit,
    firstFocus: FocusRequester? = null
) {
    Button(
        onClick = onToggle,
        modifier = firstFocus?.let { Modifier.focusRequester(it) } ?: Modifier
    ) {
        Text(
            "$label: ${if (enabled) "On" else "Off"}",
            fontSize = 18.sp
        )
    }
}

/** A labelled text field (on-screen keyboard on the TV). */
@Composable
fun SettingsTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    isPassword: Boolean = false,
    focusRequester: FocusRequester? = null
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontSize = 22.sp,
            color = Goat.Text
        )
        Spacer(modifier = Modifier.height(8.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            visualTransformation = if (isPassword) {
                PasswordVisualTransformation()
            } else {
                VisualTransformation.None
            },
            cursorBrush = SolidColor(Goat.Text),
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = Goat.Text,
                fontSize = 20.sp
            ),
            modifier = (focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                .fillMaxWidth()
                .border(1.dp, Goat.Border, Goat.FieldShape)
                .padding(16.dp),
            decorationBox = { inner ->
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            color = Goat.TextDim,
                            fontSize = 20.sp
                        )
                    )
                }
                inner()
            }
        )
    }
}
