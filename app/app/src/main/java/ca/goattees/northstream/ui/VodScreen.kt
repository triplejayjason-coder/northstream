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
import ca.goattees.northstream.data.ArchiveMovie
import kotlinx.coroutines.delay

/**
 * Movies (v0.5.0, VOD — app-side only, plan §12): public-domain
 * feature films from the Internet Archive, browsed and played direct
 * from archive.org. No backend involvement, no other source.
 *
 * Posters come from the Archive's services/img endpoint and are
 * fetched on demand (in-memory cache only — there is no image loader
 * in the offline closure). A film with no playable MP4 is shown as
 * unplayable, never substituted.
 *
 * Series are NOT here: Archive titles are not grouped into seasons
 * and episodes in a form the app can use reliably, so no episode
 * structure is faked — movies only, series deferred to a later
 * version. The screen says so plainly.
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
    onBack: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(50)
        firstFocus.requestFocus()
    }
    BackHandler(onBack = onBack)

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
                        text = "Movies",
                        style = MaterialTheme.typography.headlineLarge,
                        fontSize = 36.sp,
                        color = Goat.Text
                    )
                    Button(onClick = onBack) { Text("Back", fontSize = 18.sp) }
                }
            }
            item {
                SettingsBody(
                    "Public-domain feature films from the Internet Archive, " +
                        "played direct from archive.org. Series aren't in " +
                        "this build — Archive titles aren't grouped into " +
                        "seasons and episodes in a form the app can use " +
                        "reliably, so no episode structure is faked."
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
                        enabled = !busy,
                        modifier = Modifier.focusRequester(firstFocus)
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
                                Button(
                                    onClick = onPlayMovie,
                                    enabled = selectedPlayUrl != null && !busy
                                ) {
                                    Text(
                                        if (selectedPlayUrl != null) "▶ Play" else "No playable file",
                                        fontSize = 18.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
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
                        onRequestPoster = { onRequestPoster(movie.identifier) },
                        onSelect = { onSelectMovie(movie) }
                    )
                }
            }
        }
    }
}

@Composable
private fun VodMovieRow(
    movie: ArchiveMovie,
    poster: Bitmap?,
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
            }
        }
    }
}
