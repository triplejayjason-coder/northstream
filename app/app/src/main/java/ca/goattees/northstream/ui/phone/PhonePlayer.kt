package ca.goattees.northstream.ui.phone

import android.graphics.BitmapFactory
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ca.goattees.northstream.R
import ca.goattees.northstream.data.AspectMode
import ca.goattees.northstream.playback.TrackLists
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** No touch input for this long while playing hides the controls (same 5 s as the TV). */
private const val CONTROLS_AUTO_HIDE_MS = 5_000L

/**
 * Touch player (v0.7.0). The video surface is a plain SurfaceView via
 * AndroidView + the shared PlaybackEngine (same engine as the TV:
 * same catalogue, same stream fallback, same buffer profiles, same
 * keep-screen-on handling — the engine owns the SurfaceView flag, so
 * hiding/showing this overlay never touches the screen hold).
 *
 * Tap the video to show/hide the controls; they auto-hide after 5 s
 * of no touch while playing. The options menu offers the audio /
 * subtitle tracks the stream actually provides, aspect ratio and
 * playback speed — only what the engine reports, never faked.
 * There is no Record button on the phone (recording/DVR is TV-only
 * in v0.7.0) and no MultiView.
 */
@Composable
fun PhonePlayer(state: PhoneState) {
    val engine = state.engine
    val playback by engine.uiState.collectAsState()
    val aspectMode by state.settingsStore.aspectMode
        .collectAsState(initial = AspectMode.DEFAULT)
    val playbackSpeed by state.settingsStore.playbackSpeed
        .collectAsState(initial = 1.0f)
    var menuOpen by remember { mutableStateOf(false) }
    var tracks by remember { mutableStateOf(TrackLists()) }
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

    // Controls auto-hide: while playing, with the options menu closed,
    // the overlay hides 5 s after the last touch. Paused, or with the
    // menu open, the controls stay visible.
    LaunchedEffect(playback.isPlaying, menuOpen, controlsVisible, interactionTick) {
        if (!playback.isPlaying || menuOpen) {
            controlsVisible = true
        } else if (controlsVisible) {
            delay(CONTROLS_AUTO_HIDE_MS)
            controlsVisible = false
        }
    }

    BackHandler {
        if (menuOpen) menuOpen = false
        else if (!controlsVisible) controlsVisible = true
        else state.exitPlayer()
    }

    // Tap layer: a transparent Box ABOVE the SurfaceView (a native
    // view does not reliably pass taps up to a parent clickable), so
    // a tap anywhere on the video toggles the controls. Buttons are
    // drawn above this layer and are hit-tested first, so a tap on a
    // button never also toggles the overlay.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PhoneGoat.Background)
    ) {
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).also { engine.attachSurface(it) }
            },
            onRelease = { engine.detachSurface() },
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable {
                    interactionTick++
                    controlsVisible = !controlsVisible
                }
        )

        if (controlsVisible) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PhoneLine(state.playerTitle, fontSizeSp = 19, bold = true)
                    Spacer(modifier = Modifier.width(12.dp))
                    PhoneButton(text = "✕", onClick = { state.exitPlayer() })
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PhoneStatus(
                        buildList {
                            when {
                                playback.isOffline -> add("Offline — waiting for connectivity")
                                playback.errorMessage != null ->
                                    add("Error: ${playback.errorMessage}")
                                playback.isBuffering -> add("Buffering…")
                                playback.isPlaying -> add("Playing")
                                else -> add("Paused")
                            }
                            playback.recoveryStep?.let { add(it) }
                            if (playback.bitrateKbps > 0) add("~${playback.bitrateKbps} kbps")
                            if (playback.rebufferCount > 0) {
                                add("Rebuffers: ${playback.rebufferCount}")
                            }
                        }.joinToString("  ·  ")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PhoneButton(
                            text = if (playback.isPlaying) "❚❚ Pause" else "▶ Play",
                            red = true,
                            onClick = {
                                interactionTick++
                                if (playback.isPlaying) engine.pause() else engine.resume()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        PhoneButton(
                            text = "Options",
                            onClick = {
                                interactionTick++
                                menuOpen = true
                            },
                            modifier = Modifier.weight(1f)
                        )
                        PhoneButton(
                            text = "■ Stop",
                            onClick = { state.exitPlayer() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (!playback.isPlaying && playButtonBitmap != null && !menuOpen) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = playButtonBitmap.asImageBitmap(),
                    contentDescription = "Paused",
                    modifier = Modifier.width(160.dp)
                )
            }
        }

        if (menuOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PhoneGoat.Background.copy(alpha = 0.9f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp)
                        .verticalScroll(rememberScrollState())
                        .background(PhoneGoat.Surface)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PhoneTitle("Player options")
                    PhoneBody(state.playerTitle, fontSizeSp = 15)

                    PhoneSectionLabel("AUDIO TRACK")
                    if (tracks.audio.isEmpty()) {
                        PhoneBody(
                            "No audio tracks listed for this stream.",
                            fontSizeSp = 15,
                            color = PhoneGoat.TextMuted
                        )
                    } else {
                        for (option in tracks.audio) {
                            PhoneButton(
                                text = (if (option == tracks.selectedAudio) "● " else "") +
                                    option.label,
                                onClick = {
                                    engine.selectAudioTrack(option)
                                    tracks = engine.currentTracks()
                                }
                            )
                        }
                        PhoneButton(
                            text = "Default audio",
                            onClick = {
                                engine.selectAudioTrack(null)
                                tracks = engine.currentTracks()
                            }
                        )
                    }

                    PhoneSectionLabel("SUBTITLES")
                    PhoneButton(
                        text = if (tracks.selectedSubtitle == null) "● Subtitles off"
                        else "Subtitles off",
                        onClick = {
                            engine.selectSubtitleTrack(null)
                            tracks = engine.currentTracks()
                        }
                    )
                    if (tracks.subtitles.isEmpty()) {
                        PhoneBody(
                            "No subtitle tracks in this stream.",
                            fontSizeSp = 15,
                            color = PhoneGoat.TextMuted
                        )
                    } else {
                        for (option in tracks.subtitles) {
                            PhoneButton(
                                text = (if (option == tracks.selectedSubtitle) "● " else "") +
                                    option.label,
                                onClick = {
                                    engine.selectSubtitleTrack(option)
                                    tracks = engine.currentTracks()
                                }
                            )
                        }
                    }

                    PhoneSectionLabel("ASPECT RATIO")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (mode in AspectMode.entries) {
                            PhoneButton(
                                text = (if (mode == aspectMode) "● " else "") + mode.label,
                                onClick = {
                                    engine.setAspectMode(mode)
                                    state.scope.launch {
                                        state.settingsStore.setAspectMode(mode)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    PhoneSectionLabel("PLAYBACK SPEED")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (speed in listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)) {
                            PhoneButton(
                                text = (if (speed == playbackSpeed) "● " else "") +
                                    if (speed == 1.0f) "1×" else "${speed}×",
                                onClick = {
                                    engine.setPlaybackSpeed(speed)
                                    state.scope.launch {
                                        state.settingsStore.setPlaybackSpeed(speed)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    PhoneSectionLabel("BUFFER PROFILE")
                    PhoneBody(
                        "Change it in Settings → Playback. " +
                            "The profile now playing is applied by the engine.",
                        fontSizeSp = 14,
                        color = PhoneGoat.TextMuted
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    PhoneButton(
                        text = "Close options",
                        red = true,
                        onClick = { menuOpen = false }
                    )
                }
            }
        }
    }
}
