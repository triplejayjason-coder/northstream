package ca.goattees.northstream.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

/**
 * Backup & restore (plan §8): export settings, favourites, channel
 * order, hidden state, renames, disabled sources and parental locks
 * as ONE JSON file; import it back. The file is saved wherever the
 * user chooses, and nothing is uploaded anywhere.
 *
 * NOT in the backup: the parental PIN (a restored PIN the user forgot
 * would lock them out) and user playlists with their logins (Xtream
 * passwords must never leave the device in a file). Playlists stay on
 * the TV they were added on.
 */
@Composable
fun BackupScreen(
    statusMessage: String?,
    busy: Boolean,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onBack: () -> Unit
) {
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
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Backup & restore",
                        style = MaterialTheme.typography.headlineLarge,
                        color = Goat.Text
                    )
                    Button(onClick = onBack) { Text("Back") }
                }
            }
            item {
                SettingsBody(
                    "Export saves your settings, favourites, channel order, " +
                        "hidden channels, renames, disabled sources and " +
                        "parental locks to one JSON file. Import reads a file " +
                        "like that back and applies it. Make a backup before " +
                        "updating the app — if a new version ever fails, the " +
                        "backup is how your setup comes back."
                )
            }
            item {
                SettingsBody(
                    "Not included: your parental PIN and your playlists. " +
                        "The PIN is never written to a file, and playlist " +
                        "logins stay on this TV only."
                )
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
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = onExport, enabled = !busy) {
                        Text("Export backup file", fontSize = 18.sp)
                    }
                    Button(onClick = onImport, enabled = !busy) {
                        Text("Import backup file", fontSize = 18.sp)
                    }
                }
            }
        }
    }
}
