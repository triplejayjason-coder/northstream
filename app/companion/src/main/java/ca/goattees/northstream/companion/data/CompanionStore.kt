package ca.goattees.northstream.companion.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.companionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "northstream_companion"
)

/**
 * What the phone remembers about its pairing: the TV's address and
 * the token the TV issued at pairing. The token is a credential for
 * the local socket only — it is stored on-device, never logged, and
 * never sent anywhere except to the paired TV. Clearing it unpairs
 * this phone (the TV side is revoked from Settings → Companion, or
 * by the unpair command while still connected).
 */
class CompanionStore(private val context: Context) {

    companion object {
        private val KEY_TV_IP = stringPreferencesKey("tv_ip")
        private val KEY_TOKEN = stringPreferencesKey("token")
    }

    val tvIp: Flow<String?> =
        context.companionDataStore.data.map { prefs -> prefs[KEY_TV_IP] }

    val token: Flow<String?> =
        context.companionDataStore.data.map { prefs -> prefs[KEY_TOKEN] }

    suspend fun tvIp(): String? =
        context.companionDataStore.data.first()[KEY_TV_IP]

    suspend fun token(): String? =
        context.companionDataStore.data.first()[KEY_TOKEN]

    suspend fun savePairing(ip: String, token: String) {
        context.companionDataStore.edit { prefs ->
            prefs[KEY_TV_IP] = ip.trim()
            prefs[KEY_TOKEN] = token
        }
    }

    suspend fun clearPairing() {
        context.companionDataStore.edit { prefs ->
            prefs.remove(KEY_TV_IP)
            prefs.remove(KEY_TOKEN)
        }
    }
}
