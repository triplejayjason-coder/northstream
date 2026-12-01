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
import ca.goattees.northstream.data.VersionDescriptor

/**
 * Updates screen (plan §9.2): check, download, SHA-256-validate,
 * signature-validate, install.
 *
 * The check reads https://northstream.goat-tees.ca/version.json. If
 * the descriptor is missing or unreachable the screen says so
 * honestly — the result is never faked. A download is SHA-256-checked
 * against the descriptor and signature-checked against the installed
 * app before the system install flow is offered. On Fire TV the
 * install needs "Install unknown apps" allowed for North Streams.
 */
@Composable
fun UpdatesScreen(
    appVersionText: String,
    checkStatus: String,
    available: VersionDescriptor?,
    downloadProgress: Int?,
    downloadStatus: String?,
    installReady: Boolean,
    busy: Boolean,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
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
                        text = "Updates",
                        style = MaterialTheme.typography.headlineLarge,
                        color = Goat.Text
                    )
                    Button(onClick = onBack) { Text("Back") }
                }
            }
            item {
                Text(
                    text = "Installed version: $appVersionText",
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 22.sp,
                    color = Goat.Text
                )
            }
            item { SettingsBody(checkStatus) }
            if (available != null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Update available: ${available.version ?: "unknown"} " +
                                "(version code ${available.versionCode ?: "?"})",
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 22.sp,
                            color = Goat.Text
                        )
                        available.changelog?.takeIf { it.isNotBlank() }?.let { changelog ->
                            SettingsBody(changelog)
                        }
                        SettingsBody(
                            "Before installing, make a backup under Backup & " +
                                "restore — an update cannot be undone without " +
                                "uninstalling first."
                        )
                    }
                }
                item {
                    Button(onClick = onDownload, enabled = !busy) {
                        Text("Download update", fontSize = 18.sp)
                    }
                }
            }
            if (downloadProgress != null) {
                item {
                    Text(
                        text = "Downloading… ${downloadProgress}%",
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 18.sp,
                        color = Goat.TextSecondary
                    )
                }
            }
            if (downloadStatus != null) {
                item {
                    Text(
                        text = downloadStatus,
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 18.sp,
                        color = Goat.TextSecondary
                    )
                }
            }
            if (installReady) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SettingsBody(
                            "The download passed its SHA-256 check and its " +
                                "signature matches the installed app. The system " +
                                "will ask you to confirm the install."
                        )
                        Button(onClick = onInstall, enabled = !busy) {
                            Text("Install update", fontSize = 18.sp)
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = onCheck, enabled = !busy) {
                        Text("Check for updates", fontSize = 18.sp)
                    }
                    SettingsBody(
                        "Installing an update needs \"Install unknown apps\" " +
                            "allowed for North Streams. If the install is " +
                            "blocked, allow it in Settings → Apps → North " +
                            "Streams → Install unknown apps, then try again."
                    )
                }
            }
        }
    }
}
