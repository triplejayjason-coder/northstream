package ca.goattees.northstream.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.CardShape

/**
 * GOAT look (v0.4.0): black, red, white. Modern rounded cards and rows —
 * deliberately NOT square boxes. 10-foot type: channel names 26sp,
 * body 18sp, section titles 28sp.
 */
object Goat {
    val Red = Color(0xFFE30613)
    val Background = Color(0xFF0A0A0A)
    val Surface = Color(0xFF1A1A1A)
    val SurfaceFocused = Color(0xFF2A2A2A)
    val SurfaceMuted = Color(0xFF141414)
    val Border = Color(0xFF333333)
    val Text = Color.White
    val TextSecondary = Color(0xFFE0E0E0)
    val TextMuted = Color(0xFFCCCCCC)
    val TextDim = Color(0xFFB0B0B0)
    val Warning = Color(0xFFFFC107)

    /** Rounded card shape used across the app (16dp corners). */
    val CardShape: CardShape
        get() = CardDefaults.shape(
            shape = RoundedCornerShape(16.dp),
            focusedShape = RoundedCornerShape(16.dp),
            pressedShape = RoundedCornerShape(16.dp)
        )

    val ChipShape = RoundedCornerShape(24.dp)
    val FieldShape = RoundedCornerShape(12.dp)
}

/** Friendly display name for a backend source id (verified against the
 * live API 2026-12-01: plex-ca, xumo-play, samsungtvplus-ca, iptv-org,
 * pluto-tv-ca). Unknown ids are shown as-is, never dropped. */
fun friendlySourceName(sourceName: String?): String = when (sourceName) {
    "pluto-tv-ca" -> "Pluto TV"
    "plex-ca" -> "Plex"
    "samsungtvplus-ca" -> "Samsung TV Plus"
    "xumo-play" -> "Xumo Play"
    "iptv-org" -> "iptv-org"
    null -> "Unknown source"
    else -> sourceName
}
