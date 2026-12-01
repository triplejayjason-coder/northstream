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
import ca.goattees.northstream.data.VpnDetail
import ca.goattees.northstream.data.VpnStatus

/**
 * VPN & network status page (plan §8.3): status only. NorthStream
 * never controls, disconnects or manipulates third-party VPN apps, and
 * never claims a provider name or server location — Android's network
 * APIs do not reliably provide them.
 */
@Composable
fun VpnScreen(
    detail: VpnDetail,
    onRefresh: () -> Unit,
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
                        text = "VPN & network",
                        style = MaterialTheme.typography.headlineLarge,
                        color = Goat.Text
                    )
                    Button(onClick = onBack) { Text("Back") }
                }
            }
            item {
                Text(
                    text = when (detail.status) {
                        VpnStatus.CONNECTED -> "VPN: Connected"
                        VpnStatus.NOT_CONNECTED -> "VPN: Not connected"
                        VpnStatus.UNKNOWN -> "VPN: Unknown"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 32.sp,
                    color = when (detail.status) {
                        VpnStatus.CONNECTED -> Goat.Red
                        else -> Goat.Text
                    }
                )
            }
            item { SettingsBody(detail.detail) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Active network transports: ${detail.transports}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 18.sp,
                        color = Goat.TextSecondary
                    )
                    Text(
                        text = "Internet validated: ${if (detail.internetValidated) "Yes" else "No"}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 18.sp,
                        color = Goat.TextSecondary
                    )
                }
            }
            item {
                SettingsBody(
                    "How this is detected: the app reads the active network's " +
                        "capabilities and looks for the VPN transport. A VPN is " +
                        "a network with that transport; plain internet has it " +
                        "absent. The status refreshes when the network changes, " +
                        "when the app resumes, and when you tap Refresh below."
                )
            }
            item {
                SettingsBody(
                    "What is NOT shown: the VPN provider name and server " +
                        "location are not reliably available from Android, so " +
                        "they are never displayed as if known. NorthStream " +
                        "cannot turn your VPN on or off — use your VPN app " +
                        "for that."
                )
            }
            item {
                Button(onClick = onRefresh) { Text("Refresh status", fontSize = 18.sp) }
            }
        }
    }
}
