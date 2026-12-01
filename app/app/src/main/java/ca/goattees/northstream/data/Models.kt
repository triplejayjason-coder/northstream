package ca.goattees.northstream.data

import kotlinx.serialization.Serializable

/**
 * A stream as served by the backend API (GET /api/v1/channels).
 * Each stream carries its own referrer/user-agent (some sources require
 * them) and its source. Only approved+active streams are ever served.
 */
@Serializable
data class StreamInfo(
    val id: Int = 0,
    val title: String? = null,
    val url: String = "",
    val quality: String? = null,
    val referrer: String? = null,
    val user_agent: String? = null,
    val source_id: Int? = null,
    val source_name: String? = null,
    /** Playback method (migration 004, additive; null today). */
    val playback_method: String? = null
)

/**
 * A channel as served by the NorthStream backend API (GET /api/v1/channels).
 * `id` is a JSON integer and `streams` is an array — the Phase 2 model
 * (String id, single stream_url) could not decode the real payload.
 * No channel is ever invented client-side — an empty catalogue is shown
 * honestly as empty.
 */
@Serializable
data class Channel(
    val id: Int = 0,
    val iptv_org_id: String? = null,
    val name: String = "",
    val network: String? = null,
    val country: String? = null,
    val categories: List<String>? = null,
    val languages: List<String>? = null,
    val website: String? = null,
    val logo: String? = null,
    /** Access classification (migration 004, additive; 'free' today). */
    val access_class: String? = null,
    /**
     * Origin of this channel in the app. Null = the shared backend
     * catalogue. "playlist:<name>" = a user-added playlist channel,
     * stored on-device only and never sent to the backend. This field
     * is app-local: it is never read from the API payload (the API
     * does not send it) and is only set when playlist channels are
     * built on-device.
     */
    val origin: String? = null,
    val streams: List<StreamInfo> = emptyList()
) {
    /** True when this channel came from a user-added playlist. */
    val isUserPlaylist: Boolean get() = origin?.startsWith("playlist:") == true

    /** Display name of the playlist this channel came from, or null. */
    val playlistName: String? get() = origin?.removePrefix("playlist:")

    /** First playable stream, or null when the channel has none. */
    val firstStream: StreamInfo? get() = streams.firstOrNull { it.url.isNotEmpty() }

    /** First playable stream URL, or null when the channel has none. */
    val streamUrl: String? get() = firstStream?.url
}

/**
 * A source as served by GET /api/v1/sources (enabled AND approved only).
 * Approving a source never approves its streams — those need their own
 * stream_approvals decision before the channels endpoint serves them.
 */
@Serializable
data class SourceInfo(
    val id: Int = 0,
    val name: String = "",
    val type: String = "",
    val attribution: String? = null
)

/** Result of one API fetch attempt, for honest UI status reporting. */
sealed class ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>()
    data class HttpError(val code: Int, val message: String) : ApiResult<Nothing>()
    data class Failure(val message: String) : ApiResult<Nothing>()
}

/** Version manifest as served by GET /api/v1/version (plan §9.2). */
@Serializable
data class VersionInfo(
    val version_name: String? = null,
    val version_code: Int? = null,
    val apk_url: String? = null,
    val sha256: String? = null,
    val changelog: String? = null
)

/**
 * One programme in the TV guide (GET /api/v1/guide, Phase 5).
 * start/stop are Unix seconds UTC.
 */
@Serializable
data class GuideProgramme(
    val title: String = "",
    val description: String? = null,
    val start: Long = 0,
    val stop: Long = 0,
    val icon: String? = null,
    val categories: List<String>? = null
)

/** One channel's guide slice (GET /api/v1/guide, Phase 5). */
@Serializable
data class GuideChannel(
    val channel_id: Int = 0,
    val name: String = "",
    val logo: String? = null,
    val programmes: List<GuideProgramme> = emptyList()
)

/** Guide payload (GET /api/v1/guide, Phase 5). Programmes are ordered
 * by start ASC. An empty "channels" array is a valid empty guide. */
@Serializable
data class GuideData(
    val generated_at: String? = null,
    val from: Long = 0,
    val to: Long = 0,
    val truncated: Boolean = false,
    val channels: List<GuideChannel> = emptyList()
)

/**
 * A user-added playlist (v0.4.0, TiviMate model). Entered ON THE DEVICE,
 * stored in the on-device SQLite database only, NEVER sent to the shared
 * backend catalogue. The Xtream password is stored on-device only, never
 * logged, and never included in a backup export. Same rule for Stalker
 * portal passwords (v0.5.0).
 */
@Serializable
data class UserPlaylist(
    val id: Int = 0,
    val name: String = "",
    /** "m3u", "xtream" or "stalker" (v0.5.0). */
    val kind: String = "m3u",
    /** M3U playlist URL, the Xtream server base URL, or the Stalker portal URL. */
    val url: String = "",
    /** Xtream username, or the Stalker MAC address / username. */
    val username: String? = null,
    val channelCount: Int = 0,
    val lastRefreshMs: Long = 0,
    val lastError: String? = null,
    /** Stored playlist order (v0.4.1): getPlaylists() returns sort_order ASC. */
    val sortOrder: Int = 0
)

/**
 * One channel parsed from a user playlist (M3U, Xtream or Stalker).
 *
 * Catch-up (v0.5.0) is a PROVIDER capability, never invented: the fields
 * below carry only what the provider itself declared. A channel with no
 * catch-up data here simply has no catch-up in the app.
 */
@Serializable
data class PlaylistChannel(
    val name: String = "",
    val url: String = "",
    val logo: String? = null,
    val group: String? = null,
    val tvgId: String? = null,
    val referrer: String? = null,
    val userAgent: String? = null,
    /** M3U catch-up mode: "shift", "flussonic", "default", "append" or "xc" (null = none declared). */
    val catchupType: String? = null,
    /** M3U catch-up-source template (modes "default" / "append"). */
    val catchupSource: String? = null,
    /** M3U catchup-days: how many past days of archive the provider keeps. */
    val catchupDays: Int? = null,
    /** Xtream / Stalker tv_archive flag: the provider keeps past programmes. */
    val tvArchive: Boolean = false,
    /** Xtream / Stalker tv_archive_duration: archive depth in days. */
    val tvArchiveDurationDays: Int? = null,
    /** Xtream stream_id (needed to build the /timeshift/ URL). */
    val streamId: String? = null,
    /** Stalker raw portal cmd (resolved to a temporary link at play time — never persisted as a URL). */
    val stalkerCmd: String? = null
)

/**
 * A show reminder (v0.5.0): set from a guide programme, stored on-device
 * only. `fired` means the start time arrived (alert shown while the app
 * was running, or the alarm fired while it was closed); `acknowledged`
 * means the user has seen it. A reminder whose start passed while the
 * app was closed is shown as missed the next time the app opens.
 */
data class Reminder(
    val id: Int = 0,
    val channelId: Int = 0,
    val channelName: String = "",
    val programmeTitle: String = "",
    val startMs: Long = 0,
    val stopMs: Long = 0,
    val createdMs: Long = 0,
    val fired: Boolean = false,
    val acknowledged: Boolean = false
)

/**
 * One Internet Archive movie (v0.5.0, VOD — app-side only, plan §12).
 * Only the public-domain feature films collection is searched; nothing
 * is invented — an empty result is shown as empty.
 */
@Serializable
data class ArchiveMovie(
    val identifier: String = "",
    val title: String = "",
    val description: String? = null,
    val creator: String? = null,
    val year: String? = null
)

/**
 * One episode of a series, as grouped from Archive titles (v0.6.0).
 * The grouping comes ONLY from explicit season/episode markers in the
 * uploader-written title (see ArchiveClient.groupSeriesEpisodes) —
 * "S01E03", "Season 1 Episode 3", "Ep03". `season` is null when the
 * title gives an episode number but no season ("Ep03" alone). The
 * episode title is the text after the marker, or "Episode N" when
 * there is none. Nothing here is invented: a title with no marker is
 * never placed in a series.
 */
data class ArchiveEpisode(
    val movie: ArchiveMovie,
    val season: Int?,
    val episode: Int,
    val episodeTitle: String
) {
    /** "S1 E3", or "E3" when the season is unknown. */
    val label: String get() =
        if (season != null) "S$season E$episode" else "E$episode"
}

/**
 * One series as grouped from an Archive search (v0.6.0): episodes that
 * share a normalized series name, from the titles the Archive
 * actually returned for this search (up to one page — a series with
 * more episodes than the page holds is labelled as partial, never
 * completed by guessing).
 */
data class ArchiveSeriesGroup(
    val key: String,
    val name: String,
    val episodes: List<ArchiveEpisode>
) {
    val episodeCount: Int get() = episodes.size
    val seasonCount: Int get() = episodes.map { it.season }.distinct().size
    /** Seasons in order; null (unknown season) sorts last. */
    val seasons: List<Int?> get() =
        episodes.map { it.season }.distinct()
            .sortedWith(compareBy<Int?> { it == null }.thenBy { it })
    fun episodesForSeason(season: Int?): List<ArchiveEpisode> =
        episodes.filter { it.season == season }.sortedBy { it.episode }
}

/** Result of one Archive series search (v0.6.0). */
data class SeriesSearchResult(
    val groups: List<ArchiveSeriesGroup>,
    /** Titles with no season/episode marker — playable singles, never
     * forced into a series. */
    val ungrouped: List<ArchiveMovie>,
    /** Total items the Archive matched for this search (may exceed the
     * page returned — the list is then partial). */
    val totalFound: Int,
    /** True when totalFound exceeds the page, so more episodes may exist. */
    val partial: Boolean
)

/**
 * Continue-watching position for one VOD title (v0.6.0): the Archive
 * identifier of a film or a series episode, where playback stopped,
 * and the title's duration when known. A position under 10 s or within
 * 30 s of the end is not kept (the title counts as unwatched /
 * finished). Stored on-device only.
 */
data class VodPosition(
    val identifier: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedMs: Long
)

/**
 * One completed / in-progress recording (v0.6.0, DVR — app-side only,
 * plan §12 follow-on). The recording is a folder of HLS segments plus
 * a local playlist written as the segments arrive; nothing is
 * transcoded (there is no FFmpeg in this project) and nothing is
 * uploaded anywhere. Status values: "recording", "complete",
 * "stopped" (ended early — app backgrounded, storage full, limit
 * reached), "failed".
 */
data class Recording(
    val id: Int = 0,
    val channelId: Int = 0,
    val channelName: String = "",
    val programmeTitle: String? = null,
    val startedMs: Long = 0,
    val endedMs: Long = 0,
    val status: String = "recording",
    val fileDir: String = "",
    val playlistName: String = "recording.m3u8",
    val sizeBytes: Long = 0,
    val durationMs: Long = 0,
    val reason: String? = null
)

/**
 * One scheduled recording (v0.6.0): a programme to record, set from
 * the guide. Status values: "scheduled", "recording", "done",
 * "missed" (the app was closed for the whole programme — Fire TV
 * background limits mean a recording can only start while North
 * Streams is open), "cancelled", "failed". `seriesKey` links the
 * recordings a series subscription created.
 */
data class ScheduledRecording(
    val id: Int = 0,
    val channelId: Int = 0,
    val channelName: String = "",
    val programmeTitle: String = "",
    val startMs: Long = 0,
    val stopMs: Long = 0,
    val seriesKey: String? = null,
    val status: String = "scheduled",
    val recordingId: Int? = null,
    val reason: String? = null
)

/**
 * One series recording subscription (v0.6.0): "record every future
 * showing of this title on this channel". Matching is exact on the
 * normalized programme title, within the guide the app has fetched —
 * showings beyond the guide window are not known yet and are picked
 * up when the guide refreshes. The subscription itself never invents
 * a programme.
 */
data class SeriesSubscription(
    val id: Int = 0,
    val channelId: Int = 0,
    val channelName: String = "",
    val titleKey: String = "",
    val titleDisplay: String = "",
    val createdMs: Long = 0
)

/** A playable file inside one Archive item (metadata API). */
data class ArchiveMovieFile(
    val name: String = "",
    val format: String? = null,
    val sizeBytes: Long = 0
) {
    /** Direct download URL (plan §12 form). */
    fun directUrl(identifier: String): String {
        val encoded = java.net.URLEncoder.encode(name, Charsets.UTF_8.name())
            .replace("+", "%20")
        return "https://archive.org/download/$identifier/$encoded"
    }
}

/**
 * The app's own update descriptor, read from
 * https://northstream.goat-tees.ca/version.json (plan §9.2). A missing or
 * unreachable descriptor is reported honestly as "couldn't check" — the
 * check is never faked. The sha256 is filled in at release time; an
 * update whose descriptor carries no usable sha256 is not downloaded.
 */
@Serializable
data class VersionDescriptor(
    val version: String? = null,
    val versionCode: Int? = null,
    val apkUrl: String? = null,
    val sha256: String? = null,
    val changelog: String? = null
) {
    /** True when the descriptor carries a real (non-placeholder) hash. */
    val hasUsableSha256: Boolean get() =
        !sha256.isNullOrBlank() && !sha256.contains("filled in")
}
