package ca.goattees.northstream.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** VPN connection status (plan §8.3). Status only — NorthStream never
 * controls, disconnects or manipulates third-party VPN apps, and never
 * claims a provider name or server location (Android's network APIs do
 * not reliably provide them). */
enum class VpnStatus(val label: String) {
    CONNECTED("VPN: Connected"),
    NOT_CONNECTED("VPN: Not connected"),
    UNKNOWN("VPN: Unknown")
}

data class VpnDetail(
    val status: VpnStatus,
    /** Human-readable detail for the Settings status page. */
    val detail: String,
    /** Transports on the active network, e.g. "WIFI, VPN". */
    val transports: String,
    /** Whether the active network reports validated internet. */
    val internetValidated: Boolean
)

/**
 * VPN Connection Monitor (plan §8.3): detects a VPN via
 * NetworkCapabilities TRANSPORT_VPN on the active network, refreshed on
 * network change (NetworkCallback), on resume (via [refresh]) and while
 * the status page is open. A VPN is a network whose capabilities include
 * the VPN transport; plain internet is NET_CAPABILITY_INTERNET /
 * VALIDATED without the VPN transport — the two are distinguished, not
 * conflated. When the status cannot reliably be determined (no active
 * network, capabilities unreadable) the status is Unknown with the
 * reason in the detail text.
 */
class VpnMonitor(private val context: Context) {

    private val _detail = MutableStateFlow(
        VpnDetail(VpnStatus.UNKNOWN, "Not checked yet", "—", false)
    )
    val detail: StateFlow<VpnDetail> = _detail.asStateFlow()

    private var callback: ConnectivityManager.NetworkCallback? = null

    fun start() {
        refresh()
        if (callback != null) return
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = refresh()
            override fun onLost(network: Network) = refresh()
            override fun onCapabilitiesChanged(
                network: Network,
                capabilities: NetworkCapabilities
            ) = refresh()
        }
        callback = cb
        runCatching { cm.registerNetworkCallback(request, cb) }
    }

    fun stop() {
        val cb = callback ?: return
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        runCatching { cm.unregisterNetworkCallback(cb) }
        callback = null
    }

    /** Re-read the active network and publish the status. */
    fun refresh() {
        _detail.value = readStatus()
    }

    private fun readStatus(): VpnDetail {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork
            ?: return VpnDetail(
                VpnStatus.UNKNOWN,
                "No active network — the TV is offline or the network state could not be read.",
                "none",
                false
            )
        val caps = cm.getNetworkCapabilities(network)
            ?: return VpnDetail(
                VpnStatus.UNKNOWN,
                "Network capabilities could not be read for the active network.",
                "unknown",
                false
            )
        val transports = buildList {
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) add("Wi-Fi")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) add("Ethernet")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) add("Cellular")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) add("VPN")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) add("Bluetooth")
        }.joinToString(", ").ifEmpty { "unknown" }
        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val hasVpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        return if (hasVpn) {
            VpnDetail(
                VpnStatus.CONNECTED,
                "A VPN transport is active on this network. NorthStream only " +
                    "reports the connection state — it does not control your VPN " +
                    "app, and the provider name and server location are not " +
                    "available from Android's network APIs, so they are not shown.",
                transports,
                validated
            )
        } else {
            VpnDetail(
                VpnStatus.NOT_CONNECTED,
                if (validated) {
                    "Internet is connected and validated, with no VPN transport " +
                        "on the active network."
                } else {
                    "No VPN transport on the active network, and internet " +
                        "connectivity is not currently validated."
                },
                transports,
                validated
            )
        }
    }
}
