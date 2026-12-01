package ca.goattees.northstream.data

import ca.goattees.northstream.proapi.SettingsSnapshot
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Backup / restore (plan §8): export settings, favourites, channel
 * order, hidden state, renames, disabled sources and parental locks as
 * ONE JSON file; import it back. The file is the user's own — it lives
 * wherever they save it, and nothing is uploaded anywhere.
 *
 * Deliberately NOT in the backup: the parental PIN hash (a restored PIN
 * the user forgot would lock them out with no recovery except clearing
 * app data) and user-playlist definitions/credentials (Xtream passwords
 * must never leave the device in a file). Playlists stay on the device
 * they were added on; the backup screen says so.
 */
@Serializable
data class BackupChannelPref(
    val channelId: Int,
    val favorite: Boolean = false,
    val hidden: Boolean = false,
    val displayName: String? = null,
    val sortOrder: Int = 0
)

@Serializable
data class BackupFile(
    val app: String = "North Streams",
    val backupVersion: Int = 1,
    val exportedAtMs: Long = 0,
    val settings: SettingsSnapshot? = null,
    val channelPrefs: List<BackupChannelPref> = emptyList()
)

object BackupManager {

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    fun buildBackup(
        settings: SettingsSnapshot,
        prefs: Map<Int, ChannelPrefs>
    ): String {
        val file = BackupFile(
            exportedAtMs = System.currentTimeMillis(),
            settings = settings,
            channelPrefs = prefs.values.map {
                BackupChannelPref(
                    channelId = it.channelId,
                    favorite = it.favorite,
                    hidden = it.hidden,
                    displayName = it.displayName,
                    sortOrder = it.sortOrder
                )
            }.sortedBy { it.channelId }
        )
        return json.encodeToString(file)
    }

    /** Parse a backup file. Returns null with a reason when it is not one. */
    fun parseBackup(text: String): Result<BackupFile> {
        val parsed = runCatching { json.decodeFromString<BackupFile>(text) }
            .getOrElse { return Result.failure(it) }
        if (parsed.app != "North Streams") {
            return Result.failure(
                IllegalStateException("This file is not a North Streams backup")
            )
        }
        if (parsed.backupVersion != 1) {
            return Result.failure(
                IllegalStateException(
                    "Backup version ${parsed.backupVersion} is not supported by this app version"
                )
            )
        }
        return Result.success(parsed)
    }
}
