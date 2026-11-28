package ca.goattees.northstream.ui

import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import ca.goattees.northstream.playback.PlaybackEngine
import ca.goattees.northstream.playback.PlaybackUiState

/**
 * Player screen. Video surface is a plain SurfaceView via AndroidView +
 * player.setVideoSurfaceView() (media3-ui is NOT in the offline closure).
 * Overlay controls are D-pad focusable; Back returns to Home and stops
 * playback.
 */
@Composable
fun PlayerScreen(
    engine: PlaybackEngine,
    title: String,
    onBack: () -> Unit
) {
    val state by engine.uiState.collectAsState()
    val backFocus = remember { FocusRequester() }

    BackHandler(onBack = onBack)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).also { engine.attachSurface(it) }
            },
            onRelease = { engine.detachSurface() },
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
                Button(
                    onClick = onBack,
                    modifier = Modifier.focusRequester(backFocus)
                ) { Text("Back") }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PlaybackStatusLine(state)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Button(onClick = {
                        if (state.isPlaying) engine.pause() else engine.resume()
                    }) {
                        Text(if (state.isPlaying) "Pause" else "Play")
                    }
                    Button(onClick = onBack) { Text("Stop") }
                }
            }
        }
    }
}

@Composable
private fun PlaybackStatusLine(state: PlaybackUiState) {
    val lines = buildList {
        when {
            state.isOffline -> add("Offline — waiting for connectivity")
            state.errorMessage != null -> add("Error: ${state.errorMessage}")
            state.isBuffering -> add("Buffering…")
            state.isPlaying -> add("Playing")
            else -> add("Paused")
        }
        state.recoveryStep?.let { add(it) }
        if (state.bitrateKbps > 0) add("~${state.bitrateKbps} kbps")
        if (state.rebufferCount > 0) add("Rebuffers: ${state.rebufferCount}")
    }
    Text(
        text = lines.joinToString("  ·  "),
        style = MaterialTheme.typography.bodyMedium,
        color = Color(0xFFCCCCCC)
    )
}
