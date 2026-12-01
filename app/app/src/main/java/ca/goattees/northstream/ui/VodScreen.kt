package ca.goattees.northstream.ui

import android.graphics.Bitmap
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import ca.goattees.northstream.data.ArchiveClient
import ca.goattees.northstream.data.ArchiveEpisode
import ca.goattees.northstream.data.ArchiveMovie
import ca.goattees.northstream.data.ArchiveSeriesGroup
import ca.goattees.northstream.data.VodPosition
import ca.goattees.northstream.data.formatRecordingDuration
import kotlinx.coroutines.delay

/**
 * Movies + Series (VOD — app-side only, plan §12): public-domain
 * feature films and classic TV from the Internet Archive, browsed and
 * played direct from archive.org. No backend involvement, no other
 * source.
 *
 * Posters come from the Archive's services/img endpoint and are
 * fetched on demand (in-memory cache only — there is no image loader
 * in the offline closure). A film with no playable MP4 is shown as
 * unplayable, never substituted.
 *
 * Series (v0.6.0): titles from the classic TV collection are grouped
 * into series with seasons and episodes ONLY where the uploader-written
 * title carries an explicit marker ("S01E03", "Season 1 Episode 3",
 * "Ep03"). The Archive carries no series/season/episode metadata
 * fields on these items — verified against archive.org 2026-12-01 —
 * so no episode structure is ever invented: a title with no marker
 * shows under "Single titles" with that said plainly. Each episode
 * remembers where playback stopped and offers to resume from there.
 */
@Composable
fun VodScreen(
    movies: List<ArchiveMovie>,
    query: String,
    statusMessage: String?,
    busy: Boolean,
    selectedMovie: ArchiveMovie?,
    selectedPlayUrl: String?,
    selectedPoster: Bitmap?,
    selectedDetail: String?,
    posters: Map<String, Bitmap>,
    onRequestPoster: (String) -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSelectMovie: (ArchiveMovie) -> Unit,
    onPlayMovie: () -> Unit,
    onBack: () -> Unit,
    // Series tab (v0.6.0).
    tab: String = "movies",
    onTabChange: (String) -> Unit = {},
    seriesQuery: String = "",
    onSeriesQueryChange: (String) -> Unit = {},
    onSeriesSearch: () -> Unit = {},
    seriesGroups: List<ArchiveSeriesGroup> = emptyList(),
    seriesUngrouped: List<ArchiveMovie> = emptyList(),
    seriesStatus: String? = null,
    seriesBusy: Boolean = false,
    seriesTotalFound: Int = 0,
    seriesPartial: Boolean = false,
    selectedSeries: ArchiveSeriesGroup? = null,
    onSelectSeries: (ArchiveSeriesGroup?) -> Unit = {},
    // Continue-watching (v0.6.0): position per film / episode.
    vodPositions: Map<String, VodPosition> = emptyMap(),
    selectedResumeMs: Long? = null,
    selectedEpisodeLabel: String? = null,
    onPlayFromStart: () -> Unit = {},
    onSelectEpisode: (ArchiveEpisode) -> Unit = { onSelectMovie(it.movie) }
) {
    val firstFocus = remember { FocusRequester() }
    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(50)
        firstFocus.requestFocus()
    }
    BackHandler(onBack = onBack)
    val isSeriesTab = tab == "series"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Goat.Background)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 48.dp, vertical = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isSeriesTab) "Series" else "Movies",
                        style = MaterialTheme.typography.headlineLarge,
                        fontSize = 36.sp,
                        color = Goat.Text
                    )
                    Button(onClick = onBack) { Text("Back", fontSize = 18.sp) }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { onTabChange("movies") },
                        modifier = if (!isSeriesTab) Modifier.focusRequester(firstFocus) else Modifier
                    ) {
                        Text(
                            if (!isSeriesTab) "● Movies" else "Movies",
                            fontSize = 18.sp
                        )
                    }
                    Button(onClick = { onTabChange("series") }) {
                        Text(
                            if (isSeriesTab) "● Series" else "Series",
                            fontSize = 18.sp
                        )
                    }
                }
            }
            if (!isSeriesTab) {
                item {
                    SettingsBody(
                        "Public-domain feature films from the Internet Archive, " +
                            "played direct from archive.org."
                    )
                }
                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            SettingsTextField(
                                label = "Search films",
                                value = query,
                                onValueChange = onQueryChange,
                                placeholder = "Title, e.g. Night of the Living Dead",
                                focusRequester = searchFocus
                            )
                        }
                        Button(
                            onClick = onSearch,
                            enabled = !busy
                        ) { Text("Search", fontSize = 18.sp) }
                    }
                }
                if (statusMessage != null) {
                    item {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 18.sp,
                            color = Goat.TextSecondary
                        )
                    }
                }
            } else {
                item {
                    SettingsBody(
                        "Classic TV from the Internet Archive, played direct " +
                            "from archive.org. Series are grouped only where " +
                            "the Archive title itself says the season and " +
                            "episode (\"S01E03\", \"Season 1 Episode 3\", " +
                            "\"Ep03\") — the Archive has no season/episode " +
                            "fields for these titles, so nothing is grouped " +
                            "by guessing. A title with no such marker is " +
                            "listed below as a single title."
                    )
                }
                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            SettingsTextField(
                                label = "Search series",
                                value = seriesQuery,
                                onValueChange = onSeriesQueryChange,
                                placeholder = "Series name, e.g. Beverly Hillbillies",
                                focusRequester = searchFocus
                            )
                        }
                        Button(
                            onClick = onSeriesSearch,
                            enabled = !seriesBusy
                        ) { Text("Search", fontSize = 18.sp) }
                    }
                }
                if (seriesStatus != null) {
                    item {
                        Text(
                            text = seriesStatus,
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 18.sp,
                            color = Goat.TextSecondary
                        )
                    }
                }
                if (seriesPartial) {
                    item {
                        Text(
                            text = "The Archive matched $seriesTotalFound titles — " +
                                "only the first page is shown here, so more " +
                                "episodes may exist. Narrow the search to see them.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 18.sp,
                            color = Goat.Warning
                        )
                    }
                }
            }
            // Selected title (film or episode) detail card, shared by
            // both tabs: an episode is an ArchiveMovie with a
            // season/episode label.
            val selected = selectedMovie
            if (selected != null) {
                item {
                    Card(
                        onClick = {},
                        shape = Goat.CardShape,
                        colors = CardDefaults.colors(
                            containerColor = Goat.Surface,
                            contentColor = Goat.Text
                        )
                    ) {
                        Row(modifier = Modifier.padding(20.dp)) {
                            if (selectedPoster != null) {
                                Image(
                                    bitmap = selectedPoster.asImageBitmap(),
                                    contentDescription = "Poster for ${selected.title}",
                                    modifier = Modifier
                                        .width(200.dp)
                                        .height(300.dp)
                                )
                                Spacer(modifier = Modifier.width(24.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                if (selectedEpisodeLabel != null) {
                                    Text(
                                        text = selectedEpisodeLabel,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontSize = 22.sp,
                                        color = Goat.TextSecondary
                                    )
                                }
                                Text(
                                    text = selected.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontSize = 30.sp,
                                    color = Goat.Text
                                )
                                val detail = buildList {
                                    selected.year?.takeIf { it.isNotBlank() }?.let { add(it) }
                                    selected.creator?.takeIf { it.isNotBlank() }?.let { add(it) }
                                }.joinToString(" · ")
                                if (detail.isNotEmpty()) {
                                    Text(
                                        text = detail,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontSize = 18.sp,
                                        color = Goat.TextSecondary
                                    )
                                }
                                selected.description
                                    ?.takeIf { it.isNotBlank() }?.let { desc ->
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = desc,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontSize = 18.sp,
                                            color = Goat.TextMuted,
                                            maxLines = 6,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                if (selectedDetail != null) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = selectedDetail,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontSize = 18.sp,
                                        color = Goat.TextSecondary
                                    )
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Button(
                                        onClick = onPlayMovie,
                                        enabled = selectedPlayUrl != null && !busy
                                    ) {
                                        Text(
                                            when {
                                                selectedPlayUrl == null -> "No playable file"
                                                selectedResumeMs != null ->
                                                    "▶ Resume from " +
                                                        formatRecordingDuration(selectedResumeMs)
                                                else -> "▶ Play"
                                            },
                                            fontSize = 18.sp
                                        )
                                    }
                                    if (selectedResumeMs != null && selectedPlayUrl != null) {
                                        Button(
                                            onClick = onPlayFromStart,
                                            enabled = !busy
                                        ) { Text("Play from start", fontSize = 18.sp) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (!isSeriesTab) {
                if (movies.isEmpty() && !busy) {
                    item {
                        SettingsBody(
                            if (statusMessage == null) {
                                "No films found — try a different search."
                            } else {
                                ""
                            }
                        )
                    }
                } else {
                    items(movies, key = { it.identifier }) { movie ->
                        VodMovieRow(
                            movie = movie,
                            poster = posters[movie.identifier],
                            resumeMs = vodPositions[movie.identifier]?.positionMs,
                            onRequestPoster = { onRequestPoster(movie.identifier) },
                            onSelect = { onSelectMovie(movie) }
                        )
                    }
                }
            } else {
                val series = selectedSeries
                if (series != null) {
                    item {
                        Button(onClick = { onSelectSeries(null) }) {
                            Text("← All series", fontSize = 18.sp)
                        }
                    }
                    item {
                        Text(
                            text = series.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontSize = 30.sp,
                            color = Goat.Text
                        )
                    }
                    item {
                        Text(
                            text = "${series.seasonCount} season(s) · " +
                                "${series.episodeCount} episode(s) in this search",
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 18.sp,
                            color = Goat.TextSecondary
                        )
                    }
                    for (season in series.seasons) {
                        item {
                            Text(
                                text = if (season == null) "Season unknown" else "Season $season",
                                style = MaterialTheme.typography.titleMedium,
                                fontSize = 24.sp,
                                color = Goat.Text
                            )
                        }
                        items(
                            series.episodesForSeason(season),
                            key = { "${it.movie.identifier}:${it.label}" }
                        ) { episode ->
                            VodEpisodeRow(
                                episode = episode,
                                resumeMs = vodPositions[episode.movie.identifier]?.positionMs,
                                onSelect = { onSelectEpisode(episode) }
                            )
                        }
                    }
                } else {
                    if (seriesGroups.isEmpty() && seriesUngrouped.isEmpty() && !seriesBusy) {
                        item {
                            SettingsBody(
                                if (seriesStatus == null) {
                                    "No series found — try a different search."
                                } else {
                                    ""
                                }
                            )
                        }
                    } else {
                        items(seriesGroups, key = { it.key }) { group ->
                            Card(
                                onClick = { onSelectSeries(group) },
                                shape = Goat.CardShape,
                                colors = CardDefaults.colors(
                                    containerColor = Goat.Surface,
                                    contentColor = Goat.Text
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(20.dp)) {
                                    Text(
                                        text = group.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontSize = 26.sp,
                                        color = Goat.Text,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${group.seasonCount} season(s) · " +
                                            "${group.episodeCount} episode(s)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontSize = 18.sp,
                                        color = Goat.TextSecondary
                                    )
                                }
                            }
                        }
                        if (seriesUngrouped.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Single titles — the Archive gives no " +
                                        "season/episode structure for these",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontSize = 24.sp,
                                    color = Goat.Text
                                )
                            }
                            items(seriesUngrouped, key = { it.identifier }) { movie ->
                                VodMovieRow(
                                    movie = movie,
                                    poster = posters[movie.identifier],
                                    resumeMs = vodPositions[movie.identifier]?.positionMs,
                                    onRequestPoster = { onRequestPoster(movie.identifier) },
                                    onSelect = { onSelectMovie(movie) }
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
private fun VodMovieRow(
    movie: ArchiveMovie,
    poster: Bitmap?,
    resumeMs: Long? = null,
    onRequestPoster: () -> Unit,
    onSelect: () -> Unit
) {
    // Poster thumbnails are fetched lazily per row by the caller
    // (ArchiveClient's in-memory cache keeps a re-visit cheap). A row
    // without a poster yet shows its initials tile — never a
    // placeholder image.
    LaunchedEffect(movie.identifier) { onRequestPoster() }
    Card(
        onClick = onSelect,
        shape = Goat.CardShape,
        colors = CardDefaults.colors(
            containerColor = Goat.Surface,
            contentColor = Goat.Text
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (poster != null) {
                Image(
                    bitmap = poster!!.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.size(96.dp, 144.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(96.dp, 144.dp)
                        .background(Goat.SurfaceMuted),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = movie.title.take(2).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 26.sp,
                        color = Goat.Text
                    )
                }
            }
            Spacer(modifier = Modifier.width(24.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = movie.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 26.sp,
                    color = Goat.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val detail = buildList {
                    movie.year?.takeIf { it.isNotBlank() }?.let { add(it) }
                    movie.creator?.takeIf { it.isNotBlank() }?.let { add(it) }
                }.joinToString(" · ")
                if (detail.isNotEmpty()) {
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 18.sp,
                        color = Goat.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                movie.description?.takeIf { it.isNotBlank() }?.let { desc ->
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 18.sp,
                        color = Goat.TextMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (resumeMs != null) {
                    Text(
                        text = "Resume from ${formatRecordingDuration(resumeMs)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 18.sp,
                        color = Goat.Warning
                    )
                }
            }
        }
    }
}

@Composable
private fun VodEpisodeRow(
    episode: ArchiveEpisode,
    resumeMs: Long? = null,
    onSelect: () -> Unit
) {
    Card(
        onClick = onSelect,
        shape = Goat.CardShape,
        colors = CardDefaults.colors(
            containerColor = Goat.Surface,
            contentColor = Goat.Text
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp, 144.dp)
                    .background(Goat.SurfaceMuted),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = episode.label,
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 22.sp,
                    color = Goat.Text
                )
            }
            Spacer(modifier = Modifier.width(24.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = episode.episodeTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 26.sp,
                    color = Goat.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val detail = buildList {
                    episode.movie.year?.takeIf { it.isNotBlank() }?.let { add(it) }
                    episode.movie.creator?.takeIf { it.isNotBlank() }?.let { add(it) }
                }.joinToString(" · ")
                if (detail.isNotEmpty()) {
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 18.sp,
                        color = Goat.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (resumeMs != null) {
                    Text(
                        text = "Resume from ${formatRecordingDuration(resumeMs)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 18.sp,
                        color = Goat.Warning
                    )
                }
            }
        }
    }
}
