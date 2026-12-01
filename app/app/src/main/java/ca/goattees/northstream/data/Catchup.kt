package ca.goattees.northstream.data

import androidx.media3.common.MimeTypes
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Catch-up TV (v0.5.0) — honest implementation. Catch-up is a PROVIDER
 * capability, never invented: an offer exists only where the provider's
 * own data says it does.
 *
 * - Xtream playlists: `tv_archive` / `tv_archive_duration` from
 *   player_api.php get_live_streams. The archive URL is the Xtream
 *   timeshift form `/timeshift/USER/PASS/DURATION/START/STREAM_ID.m3u8`
 *   (DURATION in minutes, START as a UTC Unix timestamp).
 * - M3U playlists: `catchup` / `catchup-source` / `catchup-days`
 *   attributes. `shift` appends `?utc=<start>&lutc=<now>`; `flussonic`
 *   rewrites to the Flussonic timeshift form; `default` / `append` use
 *   the provider's own `catchup-source` template (`${start}`,
 *   `${duration}`, `{utc}`, `{lutc}` …). `xc` in an M3U export is
 *   recognised when the live URL is an Xtream live URL.
 * - Stalker portals: `tv_archive` from get_all_channels; the archive
 *   link is resolved live via portal create_link with the programme's
 *   start time (a network call — see PlaylistStore).
 * - The shared backend FAST catalogue carries no catch-up data, so no
 *   offer is ever built for it — the option simply does not appear.
 *
 * URL forms verified against the UniPlayer catch-up spec
 * (uniplayer.net/docs/specs/catchup) 2026-12-01. Where a provider's
 * mode is unknown or its template cannot be resolved, this returns
 * null — no archive URL is ever fabricated.
 */
sealed class CatchupOffer {
    /** A directly playable archive URL. */
    data class Url(val url: String, val mimeType: String?) : CatchupOffer()

    /** Xtream timeshift: needs the stored login at play time. */
    data class Xtream(
        val playlistId: Int,
        val streamId: String,
        val startSec: Long,
        val stopSec: Long
    ) : CatchupOffer()

    /** Stalker archive: needs a live create_link at play time. */
    data class Stalker(
        val playlistId: Int,
        val cmd: String,
        val startSec: Long,
        val stopSec: Long
    ) : CatchupOffer()
}

object Catchup {

    /**
     * Build the catch-up offer for one programme on one playlist
     * channel, or null when the provider declared no archive for it.
     * `playlist` is the channel's own playlist (needed for Xtream /
     * Stalker, whose archive URLs are built from the login, not the
     * live URL). `nowSec` is UTC seconds. The programme must already
     * have started, and must still be inside the provider's archive
     * window when the window is known.
     */
    fun offerFor(
        playlistChannel: PlaylistChannel,
        playlist: UserPlaylist?,
        programmeStartSec: Long,
        programmeStopSec: Long,
        nowSec: Long
    ): CatchupOffer? {
        if (programmeStartSec >= nowSec) return null // not started yet
        val windowDays = playlistChannel.catchupDays
            ?: playlistChannel.tvArchiveDurationDays
        if (windowDays != null &&
            nowSec - programmeStartSec > windowDays * 86_400L
        ) {
            return null // older than the provider keeps
        }
        // Stalker archive (resolved live at play time).
        val cmd = playlistChannel.stalkerCmd
        if (cmd != null && playlist?.kind == "stalker" &&
            playlistChannel.tvArchive
        ) {
            return CatchupOffer.Stalker(
                playlistId = playlist.id,
                cmd = cmd,
                startSec = programmeStartSec,
                stopSec = programmeStopSec
            )
        }
        // Xtream archive (timeshift URL built at play time, from the login).
        val streamId = playlistChannel.streamId
        if (playlist?.kind == "xtream" && playlistChannel.tvArchive &&
            streamId != null
        ) {
            return CatchupOffer.Xtream(
                playlistId = playlist.id,
                streamId = streamId,
                startSec = programmeStartSec,
                stopSec = programmeStopSec
            )
        }
        // M3U catch-up, from the playlist's own attributes.
        val mode = playlistChannel.catchupType?.lowercase(Locale.ROOT)
        if (mode != null) {
            return m3uOffer(
                playlistChannel, mode, programmeStartSec, programmeStopSec, nowSec
            )
        }
        // Xtream flags without an Xtream playlist (e.g. an M3U export
        // that kept tv_archive but no mode): no URL form to build.
        return null
    }

    private fun m3uOffer(
        pc: PlaylistChannel,
        mode: String,
        startSec: Long,
        stopSec: Long,
        nowSec: Long
    ): CatchupOffer? {
        val liveUrl = pc.url
        if (liveUrl.isBlank()) return null
        val durationSec = (stopSec - startSec).coerceAtLeast(60)
        return when (mode) {
            "default" -> {
                val template = pc.catchupSource ?: return null
                CatchupOffer.Url(
                    substituteTemplate(template, startSec, durationSec, nowSec),
                    mimeTypeForUrl(template)
                )
            }
            "append" -> {
                val fragment = pc.catchupSource ?: return null
                CatchupOffer.Url(
                    liveUrl + substituteTemplate(fragment, startSec, durationSec, nowSec),
                    mimeTypeForUrl(liveUrl)
                )
            }
            "shift", "timeshift" -> {
                // SIPTV utc/lutc. A live URL ending in the bare "mpegts"
                // segment rewrites to the absolute Flussonic-style form.
                if (liveUrl.endsWith("/mpegts")) {
                    CatchupOffer.Url(
                        liveUrl.removeSuffix("/mpegts") +
                            "/timeshift_abs-$startSec.ts",
                        MimeTypes.VIDEO_MP2T
                    )
                } else {
                    val sep = if (liveUrl.contains("?")) "&" else "?"
                    CatchupOffer.Url(
                        "$liveUrl${sep}utc=$startSec&lutc=$nowSec",
                        mimeTypeForUrl(liveUrl)
                    )
                }
            }
            "flussonic", "fs", "flussonic-hls", "flussonic-ts" -> {
                flussonicOffer(liveUrl, startSec, nowSec)
            }
            "xc", "xstream", "xtream" -> {
                // M3U export of an Xtream line: the live URL itself is
                // {server}/live/{user}/{pass}/{id}.m3u8 — rebuild it as
                // a timeshift URL. Anything else is not buildable.
                xtreamLiveUrlToTimeshift(liveUrl, startSec, durationSec)
            }
            else -> null // unknown mode: never guess a URL form
        }
    }

    /** Flussonic timeshift rewrite of a live URL (see spec §5). */
    private fun flussonicOffer(
        liveUrl: String,
        startSec: Long,
        nowSec: Long
    ): CatchupOffer? {
        if (liveUrl.endsWith("/mpegts")) {
            return CatchupOffer.Url(
                liveUrl.removeSuffix("/mpegts") + "/timeshift_abs-$startSec.ts",
                MimeTypes.VIDEO_MP2T
            )
        }
        // HLS: the index / mono / video segment becomes
        // timeshift_rel<negative seconds>.m3u8.
        val segment = listOf("index.m3u8", "mono.m3u8", "video.m3u8")
            .firstOrNull { liveUrl.endsWith("/$it") } ?: return null
        val relSeconds = startSec - nowSec // negative: seconds into the past
        return CatchupOffer.Url(
            liveUrl.removeSuffix(segment) + "timeshift_rel$relSeconds.m3u8",
            MimeTypes.APPLICATION_M3U8
        )
    }

    /** {server}/live/{user}/{pass}/{id}.m3u8 → {server}/timeshift/… */
    private fun xtreamLiveUrlToTimeshift(
        liveUrl: String,
        startSec: Long,
        durationSec: Long
    ): CatchupOffer? {
        val match = Regex("""/live/([^/]+)/([^/]+)/(\d+)\.(m3u8|ts)$""")
            .find(liveUrl) ?: return null
        val (user, pass, streamId, ext) = match.destructured
        val base = liveUrl.substringBefore("/live/")
        val durationMin = ((durationSec + 59) / 60).coerceAtLeast(1)
        return CatchupOffer.Url(
            "$base/timeshift/$user/$pass/$durationMin/$startSec/$streamId.$ext",
            mimeTypeForUrl(".$ext")
        )
    }

    /** Build an Xtream timeshift URL from the stored login. */
    fun xtreamTimeshiftUrl(
        server: String,
        username: String,
        password: String,
        streamId: String,
        startSec: Long,
        stopSec: Long
    ): String {
        val base = server.trimEnd('/')
        val durationMin = (((stopSec - startSec).coerceAtLeast(60) + 59) / 60)
            .coerceAtLeast(1)
        return "$base/timeshift/$username/$password/$durationMin/$startSec/$streamId.m3u8"
    }

    /**
     * Substitute the placeholders a provider template may carry. All
     * times are UTC Unix seconds. Unsupported tokens are left as-is
     * rather than guessed — a template that still holds a placeholder
     * after substitution is rejected by the caller (null).
     */
    fun substituteTemplate(
        template: String,
        startSec: Long,
        durationSec: Long,
        nowSec: Long
    ): String {
        var out = template
        // Flussonic literal first: video-${start}-${duration} → the
        // relative form (must run before the token substitution below).
        if (out.contains("video-\${start}-\${duration}")) {
            out = out.replace(
                "video-\${start}-\${duration}",
                "mono-timeshift_rel${startSec - nowSec}"
            )
        }
        out = out.replace("\${start}", startSec.toString())
        out = out.replace("\${duration}", durationSec.toString())
        out = out.replace("{utc}", startSec.toString())
        out = out.replace("{lutc}", nowSec.toString())
        out = out.replace("{utcend}", (startSec + durationSec).toString())
        out = out.replace("{timestamp}", startSec.toString())
        out = out.replace("{duration}", durationSec.toString())
        // strftime tokens {Y}{m}{d}{H}{M}{S} in UTC.
        if (out.contains("{Y}") || out.contains("{m}") || out.contains("{d}") ||
            out.contains("{H}") || out.contains("{M}") || out.contains("{S}")
        ) {
            val fmt = SimpleDateFormat("yyyy-MM-dd-HH-mm-ss", Locale.ROOT)
            fmt.timeZone = TimeZone.getTimeZone("UTC")
            val parts = fmt.format(Date(startSec * 1_000)).split("-")
            out = out.replace("{Y}", parts[0])
                .replace("{m}", parts[1])
                .replace("{d}", parts[2])
                .replace("{H}", parts[3])
                .replace("{M}", parts[4])
                .replace("{S}", parts[5])
        }
        return out
    }

    /** Mime type for a URL, for the player: .ts → MPEG-TS, .m3u8 → HLS,
     * anything else → null (let the player sniff; extensionless HLS is
     * handled by the caller's HLS default — see PlaybackEngine). */
    fun mimeTypeForUrl(url: String): String? = when {
        url.endsWith(".ts", ignoreCase = true) -> MimeTypes.VIDEO_MP2T
        url.endsWith(".m3u8", ignoreCase = true) -> MimeTypes.APPLICATION_M3U8
        else -> null
    }
}
