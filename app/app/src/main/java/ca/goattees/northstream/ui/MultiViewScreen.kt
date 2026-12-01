package ca.goattees.northstream.ui

import android.view.SurfaceView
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
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import ca.goattees.northstream.data.Channel
import ca.goattees.northstream.data.ChannelCache
import ca.goattees.northstream.playback.BufferProfile
import ca.goattees.northstream.playback.PlaybackEngine

/**
 * Holder so MainActivity can stop the probe engines when the app
 * leaves the foreground (§8.4: no decoder held while in the background).
 * The probe is experimental and its engines are separate from the main
 * single-stream engine — the single-stream playback path is untouched.
 */
object MultiViewSession {
    var engines: List<PlaybackEngine> = emptyList()
}

/**
 * 2-stream MultiView PROBE (plan Phase 6, experimental, default Off).
 * A separate screen with two independent players side by side. Only
 * the pane with audio focus has sound; the other is muted. Each pane
 * steps through the channel list with Previous / Next.
 *
 * This is a feasibility probe, not a finished feature: it is labelled
 * experimental, it is off unless the user turns it on in Settings →
 * Playback, and it ships only because the two engines are independent
 * of the main playback path. If two streams do not sustain on the
 * reference device, this screen is cut, not shipped broken.
 */
@Composable
fun MultiViewScreen(
    channels: List<Channel>,
    displayName: (Channel) -> String,
    cache: ChannelCache,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val engineA = remember {
        PlaybackEngine(context, cache, BufferProfile.DEFAULT)
    }
    val engineB = remember {
        PlaybackEngine(context, cache, BufferProfile.DEFAULT)
    }
    DisposableEffect(Unit) {
        MultiViewSession.engines = listOf(engineA, engineB)
        onDispose {
            engineA.release()
            engineB.release()
            MultiViewSession.engines = emptyList()
        }
    }

    var indexA by remember { mutableStateOf(0) }
    var indexB by remember { mutableStateOf(1.coerceAtMost(channels.lastIndex.coerceAtLeast(0))) }
    var audioPane by remember { mutableStateOf(0) } // 0 = left, 1 = right
    var started by remember { mutableStateOf(false) }

    fun playPane(engine: PlaybackEngine, channel: Channel) {
        val streams = channel.streams.filter { it.url.isNotEmpty() }
        if (streams.isNotEmpty()) {
            engine.playChannel(streams, label = displayName(channel))
        }
    }

    // Start both panes once, when the channel list first arrives. A
    // later catalogue refresh must NOT restart playback.
    androidx.compose.runtime.LaunchedEffect(channels) {
        if (!started && channels.isNotEmpty()) {
            started = true
            playPane(engineA, channels[indexA.coerceIn(0, channels.lastIndex)])
            if (channels.size > 1) {
                playPane(engineB, channels[indexB.coerceIn(0, channels.lastIndex)])
            }
        }
    }
    androidx.compose.runtime.LaunchedEffect(audioPane) {
        engineA.setVolume(if (audioPane == 0) 1f else 0f)
        engineB.setVolume(if (audioPane == 1) 1f else 0f)
    }

    BackHandler(onBack = onBack)

    val channelA = channels.getOrNull(indexA)
    val channelB = channels.getOrNull(indexB)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Goat.Background)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "MultiView — experimental",
                    style = MaterialTheme.typography.headlineLarge,
                    fontSize = 32.sp,
                    color = Goat.Text
                )
                Button(onClick = onBack) { Text("Back", fontSize = 18.sp) }
            }
            Text(
                text = "Two streams at once. Only the pane with audio focus has " +
                    "sound. This is an experimental probe — if playback stutters " +
                    "or the TV struggles, turn MultiView off in Settings → Playback.",
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 18.sp,
                color = Goat.TextMuted
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                MultiViewPane(
                    modifier = Modifier.weight(1f),
                    engine = engineA,
                    channel = channelA,
                    displayName = displayName,
                    hasAudio = audioPane == 0,
                    onAudioFocus = { audioPane = 0 },
                    onPrev = {
                        if (channels.isNotEmpty()) {
                            indexA = (indexA - 1 + channels.size) % channels.size
                            channels.getOrNull(indexA)?.let { playPane(engineA, it) }
                        }
                    },
                    onNext = {
                        if (channels.isNotEmpty()) {
                            indexA = (indexA + 1) % channels.size
                            channels.getOrNull(indexA)?.let { playPane(engineA, it) }
                        }
                    }
                )
                MultiViewPane(
                    modifier = Modifier.weight(1f),
                    engine = engineB,
                    channel = channelB,
                    displayName = displayName,
                    hasAudio = audioPane == 1,
                    onAudioFocus = { audioPane = 1 },
                    onPrev = {
                        if (channels.isNotEmpty()) {
                            indexB = (indexB - 1 + channels.size) % channels.size
                            channels.getOrNull(indexB)?.let { playPane(engineB, it) }
                        }
                    },
                    onNext = {
                        if (channels.isNotEmpty()) {
                            indexB = (indexB + 1) % channels.size
                            channels.getOrNull(indexB)?.let { playPane(engineB, it) }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun MultiViewPane(
    modifier: Modifier,
    engine: PlaybackEngine,
    channel: Channel?,
    displayName: (Channel) -> String,
    hasAudio: Boolean,
    onAudioFocus: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Goat.Surface)
        ) {
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).also { engine.attachSurface(it) }
                },
                onRelease = { engine.detachSurface() },
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = channel?.let { displayName(it) } ?: "No channel",
            style = MaterialTheme.typography.titleMedium,
            fontSize = 22.sp,
            color = Goat.Text
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onPrev) { Text("◀ Prev", fontSize = 18.sp) }
            Button(onClick = onNext) { Text("Next ▶", fontSize = 18.sp) }
            Button(onClick = onAudioFocus) {
                Text(if (hasAudio) "● Audio" else "○ Audio", fontSize = 18.sp)
            }
        }
    }
}
