package ca.goattees.northstream.companion.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.font.FontWeight

/**
 * GOAT look for the phone app (black, red, white — same palette as
 * the TV app). There is no Material3 in the offline dependency
 * closure, so every control here is built from foundation/ui
 * primitives: rounded boxes with click handling, BasicTextField for
 * input. Nothing is faked as a Material component.
 */
object Goat {
    val Red = Color(0xFFE30613)
    val Background = Color(0xFF0A0A0A)
    val Surface = Color(0xFF1A1A1A)
    val SurfaceMuted = Color(0xFF141414)
    val Border = Color(0xFF333333)
    val Text = Color.White
    val TextSecondary = Color(0xFFE0E0E0)
    val TextMuted = Color(0xFFCCCCCC)
    val TextDim = Color(0xFFB0B0B0)
    val Warning = Color(0xFFFFC107)

    val CardShape = RoundedCornerShape(16.dp)
    val FieldShape = RoundedCornerShape(12.dp)
    val ChipShape = RoundedCornerShape(24.dp)
}

@Composable
fun GoatButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    red: Boolean = false,
    fontSizeSp: Int = 17
) {
    Box(
        modifier = modifier
            .clip(Goat.CardShape)
            .background(if (red) Goat.Red else Goat.Surface)
            .then(
                if (!red) Modifier.border(1.dp, Goat.Border, Goat.CardShape)
                else Modifier
            )
            .clickable(enabled = enabled, onClick = onClick)
            .defaultMinSize(minHeight = 52.dp)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.foundation.text.BasicText(
            text = text,
            style = TextStyle(
                color = if (enabled) Goat.Text else Goat.TextDim,
                fontSize = fontSizeSp.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        )
    }
}

@Composable
fun GoatTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    onDone: (() -> Unit)? = null
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .clip(Goat.FieldShape)
            .background(Goat.Surface)
            .border(1.dp, Goat.Border, Goat.FieldShape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        textStyle = TextStyle(color = Goat.Text, fontSize = 17.sp),
        cursorBrush = SolidColor(Goat.Red),
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        keyboardActions = KeyboardActions(
            onDone = { onDone?.invoke() }
        ),
        decorationBox = { innerTextField ->
            Box {
                if (value.isEmpty()) {
                    androidx.compose.foundation.text.BasicText(
                        text = placeholder,
                        style = TextStyle(color = Goat.TextDim, fontSize = 17.sp)
                    )
                }
                innerTextField()
            }
        }
    )
}

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    androidx.compose.foundation.text.BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = Goat.Text,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold
        )
    )
}

@Composable
fun BodyText(text: String, modifier: Modifier = Modifier) {
    androidx.compose.foundation.text.BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(color = Goat.TextSecondary, fontSize = 16.sp)
    )
}

@Composable
fun StatusText(text: String, modifier: Modifier = Modifier, warning: Boolean = false) {
    androidx.compose.foundation.text.BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = if (warning) Goat.Warning else Goat.TextMuted,
            fontSize = 15.sp
        )
    )
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    androidx.compose.foundation.text.BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = Goat.TextMuted,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
    )
}
