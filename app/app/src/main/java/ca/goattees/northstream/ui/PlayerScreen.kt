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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import kotlinx.coroutines.delay

/** No remote input for this long while playing hides the controls (v0.4.2). */
private const val CONTROLS_AUTO_HIDE_MS = 5_000L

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
 *
 * Controls auto-hide (v0.4.2): the overlay hides after a few seconds of
 * no remote input while playing and returns on any D-pad press. It is
 * independent of the screen-awake fix — hiding/showing the overlay
 * never touches the SurfaceView or its keepScreenOn flag (PlaybackEngine
 * owns that), so the screen stays awake while playing even with the
 * controls hidden.
 *
 * Recording (v0.6.0): the Record button records the live HLS stream
 * being watched (segment capture, no transcode). It is shown only for
 * live channels — VOD films and catch-up cannot be recorded, and the
 * Recordings screen says so. An encrypted or non-HLS live stream is
 * refused when Record is pressed, with the reason in the status line.
 * Pause-live-TV (time-shift) runs while a live channel plays; the
 * status line says when the player is behind live on the buffer.
 */
@Composable
fun PlayerScreen(
    engine: PlaybackEngine,
    title: String,
    aspectMode: AspectMode,
    playbackSpeed: Float,
    onAspectSelected: (AspectMode) -> Unit,
    onSpeedSelected: (Float) -> Unit,
    onBack: () -> Unit,
    canRecord: Boolean = false,
    isRecording: Boolean = false,
    recordingStatus: String? = null,
    onToggleRecord: () -> Unit = {},
    isTimeshifted: Boolean = false,
    onGoLive: (() -> Unit)? = null,
    onTogglePlayPause: (() -> Unit)? = null
) {
    val state by engine.uiState.collectAsState()
    val backFocus = remember { FocusRequester() }
    val playPauseFocus = remember { FocusRequester() }
    var menuOpen by remember { mutableStateOf(false) }
    var tracks by remember { mutableStateOf(TrackLists()) }
    // Controls overlay visibility (v0.4.2 auto-hide). interactionTick is
    // bumped on every remote press so the hide timer restarts from the
    // last input, not from when the overlay first appeared.
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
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

    // Controls auto-hide (v0.4.2): while playing, with the options menu
    // closed, the overlay hides CONTROLS_AUTO_HIDE_MS after the last
    // remote press. Paused, or with the menu open, the controls stay
    // visible — there is nothing to watch and the user is mid-task.
    // This never touches the SurfaceView or keepScreenOn (PlaybackEngine
    // owns that): the screen stays awake while playing even with the
    // controls hidden, and hiding/showing the overlay cannot clear or
    // reset the screen hold.
    LaunchedEffect(state.isPlaying, menuOpen, controlsVisible, interactionTick) {
        if (!state.isPlaying || menuOpen) {
            controlsVisible = true
        } else if (controlsVisible) {
            delay(CONTROLS_AUTO_HIDE_MS)
            controlsVisible = false
        }
    }

    // When the controls come back, put focus on Play/Pause so the next
    // D-pad press always has somewhere to go — the focused button
    // leaves the composition while the overlay is hidden.
    LaunchedEffect(controlsVisible) {
        if (controlsVisible) playPauseFocus.requestFocus()
    }

    BackHandler(onBack = {
        if (menuOpen) menuOpen = false
        // First Back while the controls are hidden only brings them
        // back — it must not stop playback out from under the user.
        else if (!controlsVisible) controlsVisible = true
        else onBack()
    })

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Goat.Background)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                // Any remote press counts as activity and restarts the
                // hide timer (preview phase: runs before the focused
                // button sees the key). While the controls are hidden
                // the first press only brings them back — consumed, so
                // it cannot also activate the button that still holds
                // focus underneath.
                interactionTick++
                if (!controlsVisible) {
                    controlsVisible = true
                    true
                } else {
                    false
                }
            }
    ) {
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).also { engine.attachSurface(it) }
            },
            onRelease = { engine.detachSurface() },
            modifier = Modifier.fillMaxSize()
        )

        // The controls overlay: title, status line and buttons. Hidden
        // while playing after a few seconds of no input (v0.4.2) — only
        // the video stays on screen. The paused play-button image below
        // is separate and shows whenever playback is paused.
        if (controlsVisible) {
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
                    PlaybackStatusLine(
                        state = state,
                        recordingStatus = recordingStatus,
                        isTimeshifted = isTimeshifted
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Button(
                            onClick = {
                                onTogglePlayPause?.invoke()
                                    ?: run {
                                        if (state.isPlaying) engine.pause()
                                        else engine.resume()
                                    }
                            },
                            modifier = Modifier.focusRequester(playPauseFocus)
                        ) {
                            Text(if (state.isPlaying) "Pause" else "Play", fontSize = 18.sp)
                        }
                        if (canRecord || isRecording) {
                            Button(onClick = onToggleRecord) {
                                Text(
                                    if (isRecording) "■ Stop recording" else "● Record",
                                    fontSize = 18.sp
                                )
                            }
                        }
                        if (isTimeshifted && onGoLive != null) {
                            Button(onClick = onGoLive) {
                                Text("Go live", fontSize = 18.sp)
                            }
                        }
                        Button(onClick = { menuOpen = true }) {
                            Text("Options", fontSize = 18.sp)
                        }
                        Button(onClick = onBack) { Text("Stop", fontSize = 18.sp) }
                    }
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
private fun PlaybackStatusLine(
    state: PlaybackUiState,
    recordingStatus: String? = null,
    isTimeshifted: Boolean = false
) {
    val lines = buildList {
        when {
            state.isOffline -> add("Offline — waiting for connectivity")
            state.errorMessage != null -> add("Error: ${state.errorMessage}")
            state.isBuffering -> add("Buffering…")
            state.isPlaying -> add(if (isTimeshifted) "Playing (time-shifted — behind live)" else "Playing")
            else -> add(if (isTimeshifted) "Paused (time-shifted)" else "Paused")
        }
        state.recoveryStep?.let { add(it) }
        if (state.bitrateKbps > 0) add("~${state.bitrateKbps} kbps")
        if (state.rebufferCount > 0) add("Rebuffers: ${state.rebufferCount}")
        recordingStatus?.let { add(it) }
    }
    Text(
        text = lines.joinToString("  ·  "),
        style = MaterialTheme.typography.bodyMedium,
        fontSize = 18.sp,
        color = Goat.TextMuted
    )
}
