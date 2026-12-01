package ca.goattees.northstream.ui

import android.graphics.BitmapFactory
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import ca.goattees.northstream.R
import ca.goattees.northstream.data.AspectMode
import ca.goattees.northstream.playback.PlaybackEngine
import ca.goattees.northstream.playback.PlaybackUiState
import ca.goattees.northstream.playback.TrackLists

/**
 * Player screen. Video surface is a plain SurfaceView via AndroidView +
 * player.setVideoSurfaceView() (media3-ui is NOT in the offline closure).
 * Overlay controls are D-pad focusable; Back returns to Home and stops
 * playback.
 *
 * Player menu (v0.4.0): audio track, subtitle track, aspect ratio and
 * playback speed — only what the stream being played actually provides
 * is offered. A stream with no audio tracks shows "No audio tracks in
 * this stream" instead of choices that do nothing.
 */
@Composable
fun PlayerScreen(
    engine: PlaybackEngine,
    title: String,
    aspectMode: AspectMode,
    playbackSpeed: Float,
    onAspectSelected: (AspectMode) -> Unit,
    onSpeedSelected: (Float) -> Unit,
    onBack: () -> Unit
) {
    val state by engine.uiState.collectAsState()
    val backFocus = remember { FocusRequester() }
    var menuOpen by remember { mutableStateOf(false) }
    var tracks by remember { mutableStateOf(TrackLists()) }
    val context = LocalContext.current
    val playButtonBitmap = remember {
        runCatching {
            BitmapFactory.decodeResource(
                context.resources, R.drawable.north_streams_play_button
            )
        }.getOrNull()
    }

    LaunchedEffect(menuOpen) {
        if (menuOpen) tracks = engine.currentTracks()
    }

    BackHandler(onBack = {
        if (menuOpen) menuOpen = false else onBack()
    })

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Goat.Background)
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
                    fontSize = 28.sp,
                    color = Goat.Text
                )
                Button(
                    onClick = onBack,
                    modifier = Modifier.focusRequester(backFocus)
                ) { Text("Back", fontSize = 18.sp) }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PlaybackStatusLine(state)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Button(onClick = {
                        if (state.isPlaying) engine.pause() else engine.resume()
                    }) {
                        Text(if (state.isPlaying) "Pause" else "Play", fontSize = 18.sp)
                    }
                    Button(onClick = { menuOpen = true }) {
                        Text("Options", fontSize = 18.sp)
                    }
                    Button(onClick = onBack) { Text("Stop", fontSize = 18.sp) }
                }
            }
        }

        if (!state.isPlaying && playButtonBitmap != null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = playButtonBitmap.asImageBitmap(),
                    contentDescription = "Paused",
                    modifier = Modifier.width(240.dp)
                )
            }
        }

        if (menuOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Goat.Background.copy(alpha = 0.85f)),
                contentAlignment = Alignment.CenterEnd
            ) {
                Column(
                    modifier = Modifier
                        .width(640.dp)
                        .fillMaxSize()
                        .background(Goat.SurfaceMuted)
                        .padding(32.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Player options",
                        style = MaterialTheme.typography.titleLarge,
                        fontSize = 28.sp,
                        color = Goat.Text
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 18.sp,
                        color = Goat.TextSecondary
                    )

                    Text(
                        text = "Audio track",
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 22.sp,
                        color = Goat.Text
                    )
                    if (tracks.audio.isEmpty()) {
                        Text(
                            text = "No audio tracks listed for this stream.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 18.sp,
                            color = Goat.TextMuted
                        )
                    } else {
                        tracks.audio.forEach { option ->
                            Button(onClick = {
                                engine.selectAudioTrack(option)
                                tracks = engine.currentTracks()
                            }) {
                                Text(
                                    (if (option == tracks.selectedAudio) "● " else "") + option.label,
                                    fontSize = 18.sp
                                )
                            }
                        }
                        Button(onClick = {
                            engine.selectAudioTrack(null)
                            tracks = engine.currentTracks()
                        }) { Text("Default audio", fontSize = 18.sp) }
                    }

                    Text(
                        text = "Subtitles",
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 22.sp,
                        color = Goat.Text
                    )
                    Button(onClick = {
                        engine.selectSubtitleTrack(null)
                        tracks = engine.currentTracks()
                    }) {
                        Text(
                            if (tracks.selectedSubtitle == null) "● Subtitles off" else "Subtitles off",
                            fontSize = 18.sp
                        )
                    }
                    if (tracks.subtitles.isEmpty()) {
                        Text(
                            text = "No subtitle tracks in this stream.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 18.sp,
                            color = Goat.TextMuted
                        )
                    } else {
                        tracks.subtitles.forEach { option ->
                            Button(onClick = {
                                engine.selectSubtitleTrack(option)
                                tracks = engine.currentTracks()
                            }) {
                                Text(
                                    (if (option == tracks.selectedSubtitle) "● " else "") + option.label,
                                    fontSize = 18.sp
                                )
                            }
                        }
                    }

                    Text(
                        text = "Aspect ratio",
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 22.sp,
                        color = Goat.Text
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AspectMode.entries.forEach { mode ->
                            Button(onClick = {
                                engine.setAspectMode(mode)
                                onAspectSelected(mode)
                            }) {
                                Text(
                                    (if (mode == aspectMode) "● " else "") + mode.label,
                                    fontSize = 18.sp
                                )
                            }
                        }
                    }

                    Text(
                        text = "Playback speed",
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 22.sp,
                        color = Goat.Text
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                            Button(onClick = {
                                engine.setPlaybackSpeed(speed)
                                onSpeedSelected(speed)
                            }) {
                                Text(
                                    (if (speed == playbackSpeed) "● " else "") +
                                        if (speed == 1.0f) "1×" else "${speed}×",
                                    fontSize = 18.sp
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(onClick = { menuOpen = false }) {
                        Text("Close options", fontSize = 18.sp)
                    }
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
        fontSize = 18.sp,
        color = Goat.TextMuted
    )
}
