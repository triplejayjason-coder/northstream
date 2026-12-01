package ca.goattees.northstream.companion.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Client for the TV's companion server (v0.6.1): raw TCP, port 8091,
 * newline-delimited JSON. One short connection per request — connect,
 * send one line, read one reply line, close. The socket is used ONLY
 * for commands and current-state queries (current channel,
 * favourites); the catalogue and guide come from the backend API.
 *
 * Honest failure: a refused connection means North Streams is not
 * open on the TV (the server runs only while the app is open), and
 * the UI says exactly that — it never pretends to connect.
 */
class TvClient {

    companion object {
        /** Fixed port for the companion protocol (documented). */
        const val PORT = 8091

        /** A TV that does not answer within this long is treated as
         * not open — the LAN should answer in well under a second. */
        const val CONNECT_TIMEOUT_MS = 3_000
        const val READ_TIMEOUT_MS = 5_000

        /** What the UI shows when the TV does not answer at all. */
        const val TV_NOT_OPEN_MESSAGE =
            "North Streams isn't open on the TV — open it on the TV " +
                "and try again. The remote only works while the app " +
                "is open."
    }

    private val json = Json { ignoreUnknownKeys = true }

    /** What the TV is playing right now (current_channel reply). */
    data class CurrentChannel(
        val playing: Boolean,
        val channelId: Int?,
        val channelName: String,
        val kind: String
    )

    /** One favourite channel, as the TV reports it. */
    data class Favourite(val id: Int, val name: String)

    /** One request's outcome: ok with an optional payload, or a
     * failure with the honest reason. */
    sealed class Result {
        data class Ok(val payload: JsonObject? = null) : Result()
        data class Fail(val message: String) : Result()
    }

    /**
     * Pair with the TV: send the 6-digit code the TV shows in
     * Settings → Companion. On success returns the token to store.
     */
    suspend fun pair(ip: String, code: String): Pair<String?, String?> =
        withContext(Dispatchers.IO) {
            when (val result = exchange(ip, buildJsonObject {
                put("type", "pair")
                put("code", code.trim())
            })) {
                is Result.Ok -> {
                    val token = result.payload?.get("token")
                        ?.jsonPrimitive?.contentOrNull
                    if (token.isNullOrEmpty()) {
                        null to "The TV paired but sent no token — try again."
                    } else {
                        token to null
                    }
                }
                is Result.Fail -> null to result.message
            }
        }

    /** Send one command (token required). */
    suspend fun command(ip: String, token: String, command: String): Result =
        exchange(ip, buildJsonObject {
            put("type", "command")
            put("token", token)
            put("command", command)
        })

    /** Send play_channel for one channel id. */
    suspend fun playChannel(ip: String, token: String, channelId: Int): Result =
        exchange(ip, buildJsonObject {
            put("type", "command")
            put("token", token)
            put("command", "play_channel")
            put("channelId", channelId)
        })

    /** Send the phone's typed text to the TV's search field. */
    suspend fun setSearchText(ip: String, token: String, text: String): Result =
        exchange(ip, buildJsonObject {
            put("type", "command")
            put("token", token)
            put("command", "set_search_text")
            put("text", text)
        })

    /** Ask the TV what it is playing right now. */
    suspend fun currentChannel(ip: String, token: String): Pair<CurrentChannel?, String?> =
        withContext(Dispatchers.IO) {
            when (val result = command(ip, token, "current_channel")) {
                is Result.Ok -> {
                    val payload = result.payload
                    val current = CurrentChannel(
                        playing = payload?.get("playing")
                            ?.jsonPrimitive?.contentOrNull == "true",
                        channelId = payload?.get("channelId")
                            ?.jsonPrimitive?.intOrNull,
                        channelName = payload?.get("channelName")
                            ?.jsonPrimitive?.contentOrNull ?: "—",
                        kind = payload?.get("kind")
                            ?.jsonPrimitive?.contentOrNull ?: "channel"
                    )
                    current to null
                }
                is Result.Fail -> null to result.message
            }
        }

    /** Ask the TV for its favourites list. */
    suspend fun favourites(ip: String, token: String): Pair<List<Favourite>, String?> =
        withContext(Dispatchers.IO) {
            when (val result = command(ip, token, "favourites")) {
                is Result.Ok -> {
                    val list = result.payload?.get("favourites")?.jsonArray
                        ?.mapNotNull { element ->
                            val obj = runCatching { element.jsonObject }.getOrNull()
                                ?: return@mapNotNull null
                            val id = obj["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: ""
                            Favourite(id, name)
                        } ?: emptyList()
                    list to null
                }
                is Result.Fail -> emptyList<Favourite>() to result.message
            }
        }

    /** Revoke the pairing on the TV, then the phone clears its own
     * token too. A failure to reach the TV still clears the local
     * token — the TV side is revoked from Settings → Companion if
     * it was missed. */
    suspend fun unpair(ip: String, token: String): Result =
        command(ip, token, "unpair")

    /** One request / one reply over a fresh socket. */
    private suspend fun exchange(ip: String, message: JsonObject): Result =
        withContext(Dispatchers.IO) {
            val socket = Socket()
            try {
                socket.connect(InetSocketAddress(ip.trim(), PORT), CONNECT_TIMEOUT_MS)
                socket.soTimeout = READ_TIMEOUT_MS
                val writer = BufferedWriter(
                    OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8)
                )
                val reader = BufferedReader(
                    InputStreamReader(socket.getInputStream(), Charsets.UTF_8)
                )
                writer.write(message.toString())
                writer.write("\n")
                writer.flush()
                val line = reader.readLine() ?: return@withContext Result.Fail(
                    "The TV closed the connection without answering."
                )
                parseReply(line)
            } catch (e: java.net.ConnectException) {
                Result.Fail(TV_NOT_OPEN_MESSAGE)
            } catch (e: java.net.SocketTimeoutException) {
                Result.Fail(
                    "The TV didn't answer in time — check the address " +
                        "and that North Streams is open on the TV."
                )
            } catch (e: Exception) {
                Result.Fail(e.message ?: e.javaClass.simpleName)
            } finally {
                runCatching { socket.close() }
            }
        }

    private fun parseReply(line: String): Result {
        val obj = try {
            json.parseToJsonElement(line).jsonObject
        } catch (e: Exception) {
            return Result.Fail("The TV answered with something unreadable.")
        }
        val ok = obj["ok"]?.jsonPrimitive?.contentOrNull == "true"
        if (!ok) {
            val error = obj["error"]?.jsonPrimitive?.contentOrNull
                ?: "The TV refused the request."
            return Result.Fail(error)
        }
        return Result.Ok(obj)
    }
}
