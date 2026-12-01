package ca.goattees.northstream.ui.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Phone UI primitives (v0.7.0). Same constraint as the Companion
 * module: there is NO Material3 in the offline dependency closure, so
 * every control here is built from foundation/ui primitives — rounded
 * boxes with click handling, BasicTextField for input. Nothing is
 * faked as a Material component. The palette is the GOAT black/red/
 * white of the TV app (see ui/GoatTheme.kt); this is a separate
 * object only because the TV one carries tv-material3 CardShape
 * types the phone never uses.
 */
object PhoneGoat {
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
fun PhoneButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    red: Boolean = false,
    fontSizeSp: Int = 16
) {
    Box(
        modifier = modifier
            .clip(PhoneGoat.CardShape)
            .background(if (red) PhoneGoat.Red else PhoneGoat.Surface)
            .then(
                if (!red) Modifier.border(1.dp, PhoneGoat.Border, PhoneGoat.CardShape)
                else Modifier
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = if (enabled) PhoneGoat.Text else PhoneGoat.TextDim,
                fontSize = fontSizeSp.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        )
    }
}

@Composable
fun PhoneTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    password: Boolean = false,
    onDone: (() -> Unit)? = null
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .clip(PhoneGoat.FieldShape)
            .background(PhoneGoat.Surface)
            .border(1.dp, PhoneGoat.Border, PhoneGoat.FieldShape)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        textStyle = TextStyle(color = PhoneGoat.Text, fontSize = 16.sp),
        cursorBrush = SolidColor(PhoneGoat.Red),
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        visualTransformation = if (password) {
            androidx.compose.ui.text.input.PasswordVisualTransformation()
        } else {
            androidx.compose.ui.text.input.VisualTransformation.None
        },
        decorationBox = { innerTextField ->
            Box {
                if (value.isEmpty()) {
                    BasicText(
                        text = placeholder,
                        style = TextStyle(color = PhoneGoat.TextDim, fontSize = 16.sp)
                    )
                }
                innerTextField()
            }
        }
    )
}

@Composable
fun PhoneTitle(text: String, modifier: Modifier = Modifier) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = PhoneGoat.Text,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )
    )
}

@Composable
fun PhoneBody(
    text: String,
    modifier: Modifier = Modifier,
    fontSizeSp: Int = 16,
    color: Color = PhoneGoat.TextSecondary
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(color = color, fontSize = fontSizeSp.sp)
    )
}

@Composable
fun PhoneStatus(
    text: String,
    modifier: Modifier = Modifier,
    warning: Boolean = false
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = if (warning) PhoneGoat.Warning else PhoneGoat.TextMuted,
            fontSize = 14.sp
        )
    )
}

@Composable
fun PhoneSectionLabel(text: String, modifier: Modifier = Modifier) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = PhoneGoat.TextMuted,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    )
}

/** One line, ellipsized — channel names and programme titles. */
@Composable
fun PhoneLine(
    text: String,
    modifier: Modifier = Modifier,
    fontSizeSp: Int = 17,
    color: Color = PhoneGoat.Text,
    bold: Boolean = false
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = color,
            fontSize = fontSizeSp.sp,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/**
 * A centred card over a dim scrim, for dialogs. Touch UI: the caller
 * provides the content and a Close action; there is no Material
 * dialog in the offline closure.
 */
@Composable
fun PhoneDialogCard(onClose: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.7f))
            .clickable(onClick = onClose)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(PhoneGoat.CardShape)
                .background(PhoneGoat.Surface)
                .border(1.dp, PhoneGoat.Border, PhoneGoat.CardShape)
                .clickable(enabled = false, onClick = {})
                .padding(20.dp)
        ) {
            content()
        }
    }
}

// ------------------------------------------------------------------ time

private val clockFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

/** "19:30" in the device timezone, from Unix seconds UTC. */
fun formatClock(startSec: Long): String =
    clockFormat.format(Date(startSec * 1_000))

/** "19:30 – 20:00" for one programme. */
fun formatProgrammeRange(startSec: Long, stopSec: Long): String =
    "${formatClock(startSec)} – ${formatClock(stopSec)}"

/** "12:34" for a resume position in ms. */
fun formatPosition(positionMs: Long): String {
    val totalSec = positionMs / 1_000
    val minutes = totalSec / 60
    val seconds = totalSec % 60
    return "%d:%02d".format(minutes, seconds)
}
