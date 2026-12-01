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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import ca.goattees.northstream.data.StreamInfo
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
 * MultiView (plan Phase 6, experimental, default Off) — 2 or 4 streams
 * at once, each with its own independent player. Only the pane with
 * audio focus has sound; the others are muted. Each pane steps through
 * the channel list with Previous / Next. D-pad moves focus between the
 * panes' buttons.
 *
 * 2 panes (side by side) is the layout the probe shipped with in
 * v0.4.0. 4 panes (2×2 grid) is new in v0.5.0 and is UNPROVEN on the
 * real Fire TV hardware — the plan calls four streams "a stretch", and
 * only the owner on the Hisense 55E6SF can prove whether four decoders
 * sustain. The setting says so, and if four stutters, two panes (or
 * off) is the honest fallback.
 */
@Composable
fun MultiViewScreen(
    channels: List<Channel>,
    paneCount: Int,
    displayName: (Channel) -> String,
    cache: ChannelCache,
    /** Stalker channels resolve their temporary link before playing. */
    resolveStreams: ((Channel, (List<StreamInfo>) -> Unit) -> Unit)? = null,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val panes = paneCount.coerceIn(2, 4).let { if (it == 4) 4 else 2 }
    val engines = remember(panes) {
        List(panes) { PlaybackEngine(context, cache, BufferProfile.DEFAULT) }
    }
    DisposableEffect(engines) {
        MultiViewSession.engines = engines
        onDispose {
            engines.forEach { it.release() }
            MultiViewSession.engines = emptyList()
        }
    }

    // Per-pane state: channel index, audio focus, start-once flag, error.
    var indices by remember(panes) {
        mutableStateOf(List(panes) { it.coerceAtMost(channels.lastIndex.coerceAtLeast(0)) })
    }
    var audioPane by remember { mutableStateOf(0) }
    var started by remember { mutableStateOf(false) }
    var resolveErrors by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }

    fun playPane(pane: Int, channel: Channel) {
        resolveErrors = resolveErrors - pane
        val streams = channel.streams.filter { it.url.isNotEmpty() }
        if (streams.isEmpty()) return
        val first = streams.first()
        if (first.url.startsWith("stalker:") && resolveStreams != null) {
            resolveStreams(channel) { resolved ->
                if (resolved.isEmpty()) {
                    resolveErrors = resolveErrors + (pane to "Portal did not return a playable link")
                } else {
                    engines[pane].playChannel(resolved, label = displayName(channel))
                }
            }
        } else {
            engines[pane].playChannel(streams, label = displayName(channel))
        }
    }

    // Start every pane once, when the channel list first arrives. A
    // later catalogue refresh must NOT restart playback.
    LaunchedEffect(channels) {
        if (!started && channels.isNotEmpty()) {
            started = true
            indices.forEachIndexed { pane, index ->
                channels.getOrNull(index.coerceIn(0, channels.lastIndex))
                    ?.let { playPane(pane, it) }
            }
        }
    }
    LaunchedEffect(audioPane, engines) {
        engines.forEachIndexed { pane, engine ->
            engine.setVolume(if (pane == audioPane) 1f else 0f)
        }
    }

    BackHandler(onBack = onBack)

    fun stepPane(pane: Int, delta: Int) {
        if (channels.isEmpty()) return
        val next = (indices[pane] + delta + channels.size) % channels.size
        indices = indices.toMutableList().also { it[pane] = next }
        channels.getOrNull(next)?.let { playPane(pane, it) }
    }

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
                text = if (panes == 4) {
                    "$panes streams at once (2×2). Only the pane with audio focus has " +
                        "sound. Four panes is unproven on the Fire TV hardware — " +
                        "if playback stutters or the TV struggles, switch back to " +
                        "2 panes or turn MultiView off in Settings → Playback."
                } else {
                    "Two streams at once. Only the pane with audio focus has " +
                        "sound. This is an experimental probe — if playback stutters " +
                        "or the TV struggles, turn MultiView off in Settings → Playback."
                },
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 18.sp,
                color = Goat.TextMuted
            )
            Spacer(modifier = Modifier.height(16.dp))
            if (panes == 2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    for (pane in 0 until 2) {
                        MultiViewPane(
                            modifier = Modifier.weight(1f),
                            engine = engines[pane],
                            channel = channels.getOrNull(indices[pane]),
                            displayName = displayName,
                            hasAudio = audioPane == pane,
                            error = resolveErrors[pane],
                            onAudioFocus = { audioPane = pane },
                            onPrev = { stepPane(pane, -1) },
                            onNext = { stepPane(pane, 1) }
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    for (row in 0 until 2) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            for (col in 0 until 2) {
                                val pane = row * 2 + col
                                MultiViewPane(
                                    modifier = Modifier.weight(1f),
                                    engine = engines[pane],
                                    channel = channels.getOrNull(indices[pane]),
                                    displayName = displayName,
                                    hasAudio = audioPane == pane,
                                    error = resolveErrors[pane],
                                    onAudioFocus = { audioPane = pane },
                                    onPrev = { stepPane(pane, -1) },
                                    onNext = { stepPane(pane, 1) }
                                )
                            }
                        }
                    }
                }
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
    error: String?,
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
        if (error != null) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 18.sp,
                color = Goat.Warning
            )
        }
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
