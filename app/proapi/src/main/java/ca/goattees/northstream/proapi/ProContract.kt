package ca.goattees.northstream.proapi

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/**
 * Premium contract (v0.8.0, open-core).
 *
 * This module is the ONLY thing the public app knows about Premium. It
 * holds the contract — interfaces, state, and sync payload shapes — and
 * NOTHING else: no licence validation, no sync client, no Premium
 * screen. Those live in the private `northstream-pro` repo (module
 * `:pro`), which implements [ProProvider]. The public repo builds the
 * free app alone: when `:pro` is absent, [ProBridge] hands the app a
 * [FreeProProvider] and no Premium UI appears anywhere.
 *
 * Hard rules the contract exists to enforce:
 * - No playlist password, PIN hash, companion token, or other
 *   credential ever appears in a sync payload. The payload models
 *   below have no field for one — there is nowhere to put it.
 * - Nothing already free is ever gated by this contract: the only
 *   thing [ProProvider] unlocks is cloud sync (and future Pro
 *   features built the same way). The free app never asks it for
 *   permission to play, browse, record, or use the Companion.
 * - Sync is last-write-wins per data type, by updated_at. Reminders
 *   are NOT a sync type in v1 (they stay on-device only).
 */

/** One syncable data type. The string is the server's `data_type`. */
enum class SyncType(val id: String) {
    FAVOURITES("favourites"),
    PLAYLISTS("playlists"),
    SETTINGS("settings"),
    VOD_POSITIONS("vod_positions");

    companion object {
        fun fromId(id: String?): SyncType? = entries.firstOrNull { it.id == id }
    }
}

/** One channel-prefs row, as synced (the whole `channel_prefs` table). */
@Serializable
data class ChannelPrefSync(
    val channel_id: Int,
    val favorite: Boolean = false,
    val hidden: Boolean = false,
    val display_name: String? = null,
    val sort_order: Int = 0
)

/** Favourites payload: the full channel-prefs table, last-write-wins. */
@Serializable
data class FavouritesPayload(
    val prefs: List<ChannelPrefSync> = emptyList()
)

/**
 * One playlist, as synced: name, order, type and URL only. No
 * username, no password — an Xtream/Stalker playlist restored on a
 * new device has no credentials and needs the owner to sign in again
 * on that device. The M3U URL is the only credential-free locator.
 */
@Serializable
data class PlaylistSyncItem(
    val name: String,
    val kind: String,
    val url: String,
    val sort_order: Int = 0
)

/** Playlists payload: every playlist the licence holds. */
@Serializable
data class PlaylistsPayload(
    val playlists: List<PlaylistSyncItem> = emptyList()
)

/** One continue-watching position, as synced. */
@Serializable
data class VodPositionSync(
    val identifier: String,
    val position_ms: Long,
    val duration_ms: Long,
    val updated_ms: Long
)

/** VOD positions payload: every saved position. */
@Serializable
data class VodPositionsPayload(
    val positions: List<VodPositionSync> = emptyList()
)

/**
 * Snapshot of the settings the backup file carries AND the settings
 * sync payload carries. Moved here from SettingsStore (v0.8.0) so the
 * Pro module and the backup code share one definition.
 *
 * The parental PIN hash is deliberately NOT included (a restored PIN
 * the user forgot would lock them out with no recovery except
 * clearing app data), the companion pairing token is NOT included,
 * and playlist credentials are never in a backup or a sync payload
 * either.
 */
@Serializable
data class SettingsSnapshot(
    val bufferProfile: String,
    val startOnBoot: Boolean,
    val disabledSourceIds: Set<Int>,
    val clockFormat: String,
    val accent: String,
    val aspectMode: String,
    val playbackSpeed: Float,
    val decoderFallback: Boolean,
    val guideHoursAhead: Int,
    val multiViewEnabled: Boolean,
    val multiViewLayout: Int = 2,
    val lockedCategories: Set<String>,
    val lockedChannelIds: Set<Int>,
    val recordingStorage: String = "external",
    val timeshiftEnabled: Boolean = true,
    val timeshiftMinutes: Int = 30,
    val recordingRetentionDays: Int = 30,
    val maxRecordingMinutes: Int = 120
)

/** One registered device on a licence, as the server reports it. */
@Serializable
data class LicenceDevice(
    val device_short: String,
    val device_label: String? = null,
    val last_seen: Long? = null
)

/**
 * Everything the Premium UI shows about the licence + sync state.
 * `licensed` is the cached answer (valid licence, including the
 * offline cache); `lastError` is the last honest failure, or null.
 * Times are Unix milliseconds (the server reports seconds — the
 * provider converts on the way in). Serializable so the provider
 * can cache the whole state in its own DataStore.
 */
@Serializable
data class LicenceState(
    val licensed: Boolean = false,
    val hasKey: Boolean = false,
    val plan: String? = null,
    val status: String? = null,
    val devicesUsed: Int = 0,
    val deviceLimit: Int = 5,
    val expiresAtMs: Long? = null,
    val devices: List<LicenceDevice> = emptyList(),
    val checkoutUrl: String = "",
    val lastSyncText: String = "Never synced",
    val lastSyncMs: Long = 0,
    val lastError: String? = null
) {
    /** "Yearly" / "Lifetime" for display, or null when unlicensed. */
    val planLabel: String? get() = when (plan) {
        "yearly" -> "Yearly"
        "lifetime" -> "Lifetime"
        else -> null
    }
}

/** Result of entering (or refreshing) a licence key. */
sealed class EnterKeyResult {
    data class Accepted(val state: LicenceState) : EnterKeyResult()
    data class Rejected(val reason: String) : EnterKeyResult()
    data object Offline : EnterKeyResult()
    data class Error(val message: String) : EnterKeyResult()
}

/** Result of a sync run. */
sealed class SyncResult {
    data class Done(val downloaded: Boolean, val uploaded: Boolean) : SyncResult()
    data object NotLicensed : SyncResult()
    data object Offline : SyncResult()
    data class Failed(val reason: String) : SyncResult()
}

/**
 * What the Pro module needs from the app to sync. Implemented in the
 * app (MainActivity / PhoneMainActivity) — the Pro module never
 * touches ChannelCache or SettingsStore directly, so the contract
 * stays the only coupling between the two.
 *
 * Read methods return the CURRENT local state; apply methods replace
 * local state with a downloaded copy (last-write-wins per type).
 * `localUpdatedAt` is the local "version" of a type: the last time
 * local data of that type changed (a dirty timestamp the app keeps
 * in SettingsStore). The provider uploads only when the local
 * version is newer than the last server version it saw.
 */
interface SyncLocalData {
    suspend fun readFavourites(): FavouritesPayload
    suspend fun applyFavourites(payload: FavouritesPayload)
    suspend fun readPlaylists(): PlaylistsPayload
    /**
     * Apply a downloaded playlist list. Matching is by (kind, url):
     * matched rows keep their LOCAL credentials and channel data
     * (only name/order change); missing rows are inserted (M3U
     * playlists are refreshed; Xtream/Stalker rows wait for the owner
     * to sign in again on this device); local rows absent from the
     * server list are removed (last-write-wins).
     */
    suspend fun applyPlaylists(payload: PlaylistsPayload)
    suspend fun readSettings(): SettingsSnapshot
    suspend fun applySettings(snapshot: SettingsSnapshot)
    suspend fun readVodPositions(): VodPositionsPayload
    suspend fun applyVodPositions(payload: VodPositionsPayload)
    suspend fun localUpdatedAt(type: SyncType): Long
}

/**
 * The Premium provider. Implemented by the private `:pro` module;
 * the free build gets [FreeProProvider]. The app calls this interface
 * only — it never imports the `:pro` module directly.
 */
interface ProProvider {
    /** True for the real Pro implementation; false for the free fallback. */
    val isProBuild: Boolean

    /** Current licence + sync state for the UI. */
    val state: StateFlow<LicenceState>

    /** Cached answer: is Pro currently enabled? Never blocks on network. */
    fun isLicensed(): Boolean

    /** Load the cached licence and re-validate when online. Call once at app start. */
    suspend fun initialize()

    /** Enter a licence key (typed by the owner). */
    suspend fun enterKey(rawKey: String): EnterKeyResult

    /** Remove the stored licence key (Pro off on this device). */
    suspend fun removeLicence()

    /** Re-validate the stored key against the server. */
    suspend fun refreshLicence(): EnterKeyResult

    /** Full sync now: download newer server data, then upload local changes. */
    suspend fun syncNow(): SyncResult

    /** Debounced upload of local changes (no-op when unlicensed). */
    fun requestSync()

    /** Startup sync: download newer server data, then upload local changes. */
    suspend fun startupSync()

    /** TV Premium screen (Settings → Premium). */
    @Composable
    fun PremiumScreen(onBack: () -> Unit)

    /** Phone Premium section content (Phone Settings → Premium). */
    @Composable
    fun PhonePremiumSection()
}

/**
 * Free fallback: no Pro module on the classpath. Every call is a
 * no-op; the Premium screens say plainly that Premium is not in
 * this build. The app hides the Premium entry entirely when this
 * is in use, so these screens are normally unreachable — they exist
 * so a stray navigation never crashes.
 */
class FreeProProvider : ProProvider {
    override val isProBuild: Boolean = false
    override val state: StateFlow<LicenceState> =
        kotlinx.coroutines.flow.MutableStateFlow(LicenceState())

    override fun isLicensed(): Boolean = false
    override suspend fun initialize() {}
    override suspend fun enterKey(rawKey: String): EnterKeyResult =
        EnterKeyResult.Error("Premium is not included in this build.")
    override suspend fun removeLicence() {}
    override suspend fun refreshLicence(): EnterKeyResult =
        EnterKeyResult.Error("Premium is not included in this build.")
    override suspend fun syncNow(): SyncResult = SyncResult.NotLicensed
    override fun requestSync() {}
    override suspend fun startupSync() {}

    @Composable
    override fun PremiumScreen(onBack: () -> Unit) {
        androidx.compose.foundation.layout.Column(
            modifier = androidx.compose.ui.Modifier
                .fillMaxSize()
                .padding(48.dp)
        ) {
            androidx.compose.foundation.text.BasicText(
                text = "Premium is not included in this build.",
                style = androidx.compose.ui.text.TextStyle(
                    color = androidx.compose.ui.graphics.Color.White,
                    fontSize = 22.sp
                )
            )
        }
    }

    @Composable
    override fun PhonePremiumSection() {
        androidx.compose.foundation.text.BasicText(
            text = "Premium is not included in this build.",
            style = androidx.compose.ui.text.TextStyle(
                color = androidx.compose.ui.graphics.Color.White,
                fontSize = 16.sp
            )
        )
    }
}
