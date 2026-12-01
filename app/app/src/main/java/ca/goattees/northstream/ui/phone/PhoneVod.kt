package ca.goattees.northstream.ui.phone

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import ca.goattees.northstream.data.ArchiveClient
import ca.goattees.northstream.data.ArchiveMovie
import ca.goattees.northstream.data.ArchiveSeriesGroup

/**
 * Movies + Series (v0.7.0, same as the TV): Internet Archive only,
 * app-side, no backend changes. Feature films for movies, classic TV
 * for series. Series are grouped ONLY where the uploader-written
 * title carries an explicit season/episode marker ("S01E03",
 * "Season 1 Episode 3", "Ep03") — a title with no marker is never
 * forced into a series and shows under "Single titles".
 * Continue-watching positions are saved on-device per film/episode.
 */
@Composable
fun PhoneVodTab(state: PhoneState) {
    LaunchedEffect(Unit) {
        if (!state.vodLoaded) state.loadVodMovies("")
        if (!state.seriesLoaded) state.loadSeries("")
    }

    // A selected film/episode replaces the list with its detail card.
    val selected = state.vodSelected
    if (selected != null) {
        PhoneVodDetail(state, selected)
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PhoneGoat.Background)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        PhoneTitle("Movies & Series")
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PhoneButton(
                text = "Movies",
                red = state.vodTab == "movies",
                onClick = { state.vodTab = "movies" },
                modifier = Modifier.weight(1f)
            )
            PhoneButton(
                text = "Series",
                red = state.vodTab == "series",
                onClick = { state.vodTab = "series" },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        if (state.vodTab == "movies") {
            PhoneMoviesList(state)
        } else {
            PhoneSeriesList(state)
        }
    }
}

@Composable
private fun PhoneMoviesList(state: PhoneState) {
    PhoneTextField(
        value = state.vodQuery,
        onValueChange = { state.vodQuery = it },
        placeholder = "Search feature films…",
        onDone = { state.loadVodMovies(state.vodQuery) }
    )
    Spacer(modifier = Modifier.height(8.dp))
    Row {
        PhoneButton(
            text = if (state.vodBusy) "Loading…" else "Search",
            enabled = !state.vodBusy,
            onClick = { state.loadVodMovies(state.vodQuery) },
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        PhoneButton(
            text = "Browse all",
            enabled = !state.vodBusy,
            onClick = {
                state.vodQuery = ""
                state.loadVodMovies("")
            },
            modifier = Modifier.weight(1f)
        )
    }
    state.vodStatus?.let {
        Spacer(modifier = Modifier.height(8.dp))
        PhoneStatus(it)
    }
    Spacer(modifier = Modifier.height(8.dp))
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(state.vodMovies, key = { it.identifier }) { movie ->
            PhoneMovieRow(state, movie)
        }
    }
}

@Composable
private fun PhoneMovieRow(state: PhoneState, movie: ArchiveMovie) {
    val position = state.vodPositions[movie.identifier]
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PhoneGoat.CardShape)
            .background(PhoneGoat.Surface)
            .border(1.dp, PhoneGoat.Border, PhoneGoat.CardShape)
            .clickable { state.selectVodMovie(movie) }
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        PhoneLine(movie.title, bold = true)
        val meta = listOfNotNull(
            movie.year?.takeIf { it.isNotBlank() },
            movie.creator?.takeIf { it.isNotBlank() }
        ).joinToString(" · ")
        if (meta.isNotEmpty()) {
            PhoneBody(meta, fontSizeSp = 13, color = PhoneGoat.TextMuted)
        }
        if (position != null) {
            PhoneBody(
                "Resume from ${formatPosition(position.positionMs)}",
                fontSizeSp = 14,
                color = PhoneGoat.Red
            )
        }
    }
}

@Composable
private fun PhoneSeriesList(state: PhoneState) {
    PhoneTextField(
        value = state.seriesQuery,
        onValueChange = { state.seriesQuery = it },
        placeholder = "Search classic TV…",
        onDone = { state.loadSeries(state.seriesQuery) }
    )
    Spacer(modifier = Modifier.height(8.dp))
    Row {
        PhoneButton(
            text = if (state.seriesBusy) "Loading…" else "Search",
            enabled = !state.seriesBusy,
            onClick = { state.loadSeries(state.seriesQuery) },
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        PhoneButton(
            text = "Browse all",
            enabled = !state.seriesBusy,
            onClick = {
                state.seriesQuery = ""
                state.loadSeries("")
            },
            modifier = Modifier.weight(1f)
        )
    }
    state.seriesStatus?.let {
        Spacer(modifier = Modifier.height(8.dp))
        PhoneStatus(it)
    }
    if (state.seriesPartial) {
        Spacer(modifier = Modifier.height(8.dp))
        PhoneStatus(
            "More episodes may exist — the Archive matched " +
                "${state.seriesTotalFound} titles and only one page was " +
                "loaded. Narrow the search to see the rest.",
            warning = true
        )
    }
    Spacer(modifier = Modifier.height(8.dp))

    val selectedSeries = state.selectedSeries
    if (selectedSeries != null) {
        PhoneSeriesDetail(state, selectedSeries)
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(state.seriesGroups, key = { it.key }) { group ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PhoneGoat.CardShape)
                    .background(PhoneGoat.Surface)
                    .border(1.dp, PhoneGoat.Border, PhoneGoat.CardShape)
                    .clickable { state.selectedSeries = group }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                PhoneLine(group.name, bold = true)
                PhoneBody(
                    "${group.episodeCount} episode(s) · " +
                        "${group.seasonCount} season(s)",
                    fontSizeSp = 14,
                    color = PhoneGoat.TextMuted
                )
            }
        }
        if (state.seriesUngrouped.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                PhoneSectionLabel("SINGLE TITLES — NO SEASON/EPISODE MARKER")
                PhoneBody(
                    "The Archive gives no season/episode structure for " +
                        "these titles, so they are not placed in a series.",
                    fontSizeSp = 14,
                    color = PhoneGoat.TextMuted
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            items(state.seriesUngrouped, key = { it.identifier }) { movie ->
                PhoneMovieRow(state, movie)
            }
        }
    }
}

@Composable
private fun PhoneSeriesDetail(state: PhoneState, group: ArchiveSeriesGroup) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            PhoneButton(text = "← All series", onClick = { state.selectedSeries = null })
            Spacer(modifier = Modifier.width(12.dp))
            PhoneLine(group.name, bold = true, fontSizeSp = 19)
        }
        Spacer(modifier = Modifier.height(12.dp))
        for (season in group.seasons) {
            PhoneSectionLabel(
                if (season == null) "SEASON UNKNOWN"
                else "SEASON $season"
            )
            Spacer(modifier = Modifier.height(6.dp))
            for (episode in group.episodesForSeason(season)) {
                val position = state.vodPositions[episode.movie.identifier]
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PhoneGoat.CardShape)
                        .background(PhoneGoat.Surface)
                        .border(1.dp, PhoneGoat.Border, PhoneGoat.CardShape)
                        .clickable { state.selectVodEpisode(episode) }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    PhoneLine("${episode.label} · ${episode.episodeTitle}", bold = true)
                    if (position != null) {
                        PhoneBody(
                            "Resume from ${formatPosition(position.positionMs)}",
                            fontSizeSp = 14,
                            color = PhoneGoat.Red
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun PhoneVodDetail(state: PhoneState, movie: ArchiveMovie) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PhoneGoat.Background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        PhoneButton(text = "← Back", onClick = {
            state.vodSelected = null
            state.vodSelectedEpisodeLabel = null
        })
        Spacer(modifier = Modifier.height(12.dp))
        state.vodSelectedEpisodeLabel?.let {
            PhoneStatus(it)
            Spacer(modifier = Modifier.height(4.dp))
        }
        PhoneTitle(movie.title)
        val meta = listOfNotNull(
            movie.year?.takeIf { it.isNotBlank() },
            movie.creator?.takeIf { it.isNotBlank() }
        ).joinToString(" · ")
        if (meta.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            PhoneBody(meta, fontSizeSp = 15, color = PhoneGoat.TextMuted)
        }
        state.vodPoster?.let { bitmap ->
            Spacer(modifier = Modifier.height(12.dp))
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Poster for ${movie.title}",
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PhoneGoat.CardShape)
            )
        }
        movie.description?.takeIf { it.isNotBlank() }?.let {
            Spacer(modifier = Modifier.height(12.dp))
            PhoneBody(it, fontSizeSp = 15)
        }
        Spacer(modifier = Modifier.height(12.dp))
        state.vodDetail?.let { PhoneStatus(it) }
        val resumeMs = state.vodSelectedResumeMs
        Spacer(modifier = Modifier.height(16.dp))
        if (resumeMs != null && resumeMs > 0) {
            PhoneButton(
                text = "▶ Resume from ${formatPosition(resumeMs)}",
                red = true,
                enabled = state.vodPlayUrl != null,
                onClick = { state.playVodMovie(fromStart = false) }
            )
            Spacer(modifier = Modifier.height(8.dp))
            PhoneButton(
                text = "Play from start",
                enabled = state.vodPlayUrl != null,
                onClick = { state.playVodMovie(fromStart = true) }
            )
        } else {
            PhoneButton(
                text = "▶ Play",
                red = true,
                enabled = state.vodPlayUrl != null,
                onClick = { state.playVodMovie(fromStart = true) }
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        PhoneBody(
            "From the Internet Archive (${ArchiveClient.SOURCE_LABEL}). " +
                "Public-domain films only.",
            fontSizeSp = 13,
            color = PhoneGoat.TextMuted
        )
    }
}
