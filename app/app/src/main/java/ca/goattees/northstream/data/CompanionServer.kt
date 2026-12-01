package ca.goattees.northstream.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import kotlin.coroutines.coroutineContext

/**
 * Companion phone-remote server (v0.6.1).
 *
 * A small raw-TCP server on a fixed port ([PORT]), newline-delimited
 * JSON, no new dependencies. It runs ONLY while North Streams is open
 * on the TV (foreground-only): MainActivity starts it in onStart and
 * stops it in onStop. There is no background service and no foreground
 * service — when the app is closed the port is closed, and the phone
 * says so instead of pretending to connect.
 *
 * Protocol (one JSON object per line, one response per request):
 *
 *   Pair (no token yet):
 *     phone -> {"type":"pair","code":"123456"}
 *     tv    -> {"type":"paired","ok":true,"token":"<hex>"}
 *            | {"type":"error","ok":false,"error":"..."}
 *
 *   Command (token required):
 *     phone -> {"type":"command","token":"<hex>","command":"dpad_up"}
 *     phone -> {"type":"command","token":"<hex>","command":"play_channel","channelId":123}
 *     phone -> {"type":"command","token":"<hex>","command":"set_search_text","text":"cbc"}
 *     tv    -> {"type":"result","ok":true[, ...data]}
 *            | {"type":"error","ok":false,"error":"..."}
 *
 *   Commands: dpad_up, dpad_down, dpad_left, dpad_right, ok, back, home,
 *   play_pause, stop, volume_up, volume_down, mute, play_channel,
 *   set_search_text, current_channel, favourites, unpair.
 *
 * Pairing: the TV shows a 6-digit code in Settings → Companion. The
 * code is single-use and expires after 5 minutes. A correct code
 * issues a random token, stored on the TV in SettingsStore and on the
 * phone in its own store — never logged on either side. Every later
 * message carries the token; a bad or missing token is refused.
 * "Unpair" (Settings → Companion on the TV, or the phone's unpair
 * command) revokes the token.
 *
 * The socket carries ONLY commands and current-state queries (current
 * channel, favourites). The phone fetches the channel catalogue and
 * the guide from the same backend API as the TV, keeping this protocol
 * small.
 */
class CompanionServer(
    private val settingsStore: SettingsStore,
    private val handler: Handler
) {

    companion object {
        /** Fixed port for the companion protocol (documented). */
        const val PORT = 8091

        /** A pairing code is single-use and expires after 5 minutes. */
        const val CODE_VALID_MS = 5 * 60 * 1000L

        const val CMD_DPAD_UP = "dpad_up"
        const val CMD_DPAD_DOWN = "dpad_down"
        const val CMD_DPAD_LEFT = "dpad_left"
        const val CMD_DPAD_RIGHT = "dpad_right"
        const val CMD_OK = "ok"
        const val CMD_BACK = "back"
        const val CMD_HOME = "home"
        const val CMD_PLAY_PAUSE = "play_pause"
        const val CMD_STOP = "stop"
        const val CMD_VOLUME_UP = "volume_up"
        const val CMD_VOLUME_DOWN = "volume_down"
        const val CMD_MUTE = "mute"
        const val CMD_PLAY_CHANNEL = "play_channel"
        const val CMD_SET_SEARCH_TEXT = "set_search_text"
        const val CMD_CURRENT_CHANNEL = "current_channel"
        const val CMD_FAVOURITES = "favourites"
        const val CMD_UNPAIR = "unpair"

        val COMMANDS = setOf(
            CMD_DPAD_UP, CMD_DPAD_DOWN, CMD_DPAD_LEFT, CMD_DPAD_RIGHT,
            CMD_OK, CMD_BACK, CMD_HOME, CMD_PLAY_PAUSE, CMD_STOP,
            CMD_VOLUME_UP, CMD_VOLUME_DOWN, CMD_MUTE, CMD_PLAY_CHANNEL,
            CMD_SET_SEARCH_TEXT, CMD_CURRENT_CHANNEL, CMD_FAVOURITES,
            CMD_UNPAIR
        )
    }

    /**
     * What one command returns. `data` is merged into the top level of
     * the response object (e.g. current_channel carries playing /
     * channelId / channelName; favourites carries a favourites array).
     */
    data class Outcome(
        val ok: Boolean,
        val error: String? = null,
        val data: Map<String, JsonElement>? = null
    ) {
        companion object {
            fun ok(data: Map<String, JsonElement>? = null) = Outcome(true, null, data)
            fun fail(error: String) = Outcome(false, error, null)
        }
    }

    /** Actions the server maps onto the TV app's existing internals.
     * Every method runs on an IO thread; implementations that touch UI
     * state must hop to the main thread themselves. */
    interface Handler {
        /** Inject a D-pad / OK key event into the TV UI. */
        suspend fun injectKey(keyCode: Int): Outcome
        suspend fun pressBack(): Outcome
        suspend fun goHome(): Outcome
        suspend fun togglePlayPause(): Outcome
        suspend fun stopPlayback(): Outcome
        suspend fun volumeUp(): Outcome
        suspend fun volumeDown(): Outcome
        suspend fun toggleMute(): Outcome
        suspend fun playChannel(channelId: Int): Outcome
        suspend fun setSearchText(text: String): Outcome
        suspend fun currentChannel(): Outcome
        suspend fun favourites(): Outcome
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val random = SecureRandom()

    private var scope: CoroutineScope? = null
    private var serverSocket: ServerSocket? = null

    /** The pending pairing code (in memory only — never persisted,
     * never logged), with the wall-clock ms it expires at. */
    @Volatile
    private var pendingCode: String? = null

    @Volatile
    private var pendingCodeExpiresMs: Long = 0L

    /** True while the accept loop is running. */
    @Volatile
    var running: Boolean = false
        private set

    /** Last bind/start failure, or null. */
    @Volatile
    var startError: String? = null
        private set

    /**
     * Generate a fresh 6-digit pairing code, invalidating any previous
     * unexpired code. Returns the code and the ms it expires at.
     */
    fun generateCode(): Pair<String, Long> {
        val code = "%06d".format(random.nextInt(1_000_000))
        val expiresMs = System.currentTimeMillis() + CODE_VALID_MS
        pendingCode = code
        pendingCodeExpiresMs = expiresMs
        return code to expiresMs
    }

    /** The code currently on screen, if it has not expired yet. */
    fun currentCode(): String? {
        val code = pendingCode ?: return null
        if (System.currentTimeMillis() > pendingCodeExpiresMs) {
            pendingCode = null
            return null
        }
        return code
    }

    fun codeExpiresMs(): Long = pendingCodeExpiresMs

    /** Start listening. Safe to call twice; a bind failure is recorded
     * in [startError] and reported to the Companion settings screen —
     * it never crashes the app. */
    fun start() {
        if (running) return
        startError = null
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        this.scope = scope
        scope.launch {
            try {
                val socket = ServerSocket(PORT)
                serverSocket = socket
                running = true
                while (coroutineContext.isActive) {
                    val client = try {
                        socket.accept()
                    } catch (e: Exception) {
                        break
                    }
                    scope.launch { handleClient(client) }
                }
            } catch (e: Exception) {
                startError = e.message ?: e.javaClass.simpleName
            } finally {
                running = false
                runCatching { serverSocket?.close() }
                serverSocket = null
            }
        }
    }

    /** Stop listening and drop any pending pairing code. */
    fun stop() {
        pendingCode = null
        runCatching { serverSocket?.close() }
        scope?.cancel()
        scope = null
        running = false
    }

    private suspend fun handleClient(client: Socket) {
        withContext(Dispatchers.IO) {
            try {
                client.soTimeout = 30_000
                val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8))
                val writer = BufferedWriter(OutputStreamWriter(client.getOutputStream(), Charsets.UTF_8))
                while (true) {
                    val line = try {
                        reader.readLine()
                    } catch (e: Exception) {
                        break
                    } ?: break
                    if (line.isBlank()) continue
                    val response = handleMessage(line)
                    try {
                        writer.write(response)
                        writer.write("\n")
                        writer.flush()
                    } catch (e: Exception) {
                        break
                    }
                }
            } catch (e: Exception) {
                // Client went away; nothing to report.
            } finally {
                runCatching { client.close() }
            }
        }
    }

    private suspend fun handleMessage(line: String): String {
        val obj = try {
            json.parseToJsonElement(line).jsonObject
        } catch (e: Exception) {
            return errorJson("Not valid JSON — send one JSON object per line.")
        }
        return when (obj["type"]?.jsonPrimitive?.contentOrNull) {
            "pair" -> handlePair(obj)
            "command" -> handleCommand(obj)
            else -> errorJson("Unknown message type — send \"pair\" or \"command\".")
        }
    }

    private suspend fun handlePair(obj: JsonObject): String {
        val code = obj["code"]?.jsonPrimitive?.contentOrNull?.trim()
        val pending = currentCode()
        if (code.isNullOrEmpty() || pending == null || code != pending) {
            return errorJson(
                "Wrong or expired code — generate a fresh code in " +
                    "Settings → Companion on the TV."
            )
        }
        // Single-use: consume it before issuing the token.
        pendingCode = null
        val token = randomToken()
        settingsStore.setCompanionToken(token)
        return buildJsonObject {
            put("type", "paired")
            put("ok", true)
            put("token", token)
        }.toString()
    }

    private suspend fun handleCommand(obj: JsonObject): String {
        val token = obj["token"]?.jsonPrimitive?.contentOrNull
        val stored = settingsStore.companionToken()
        if (stored.isNullOrEmpty() || token.isNullOrEmpty() || token != stored) {
            return errorJson(
                "Not paired — pair this phone from Settings → " +
                    "Companion on the TV."
            )
        }
        val command = obj["command"]?.jsonPrimitive?.contentOrNull
        if (command !in COMMANDS) {
            return errorJson("Unknown command \"$command\".")
        }
        val outcome = try {
            when (command) {
                CMD_DPAD_UP -> handler.injectKey(android.view.KeyEvent.KEYCODE_DPAD_UP)
                CMD_DPAD_DOWN -> handler.injectKey(android.view.KeyEvent.KEYCODE_DPAD_DOWN)
                CMD_DPAD_LEFT -> handler.injectKey(android.view.KeyEvent.KEYCODE_DPAD_LEFT)
                CMD_DPAD_RIGHT -> handler.injectKey(android.view.KeyEvent.KEYCODE_DPAD_RIGHT)
                CMD_OK -> handler.injectKey(android.view.KeyEvent.KEYCODE_DPAD_CENTER)
                CMD_BACK -> handler.pressBack()
                CMD_HOME -> handler.goHome()
                CMD_PLAY_PAUSE -> handler.togglePlayPause()
                CMD_STOP -> handler.stopPlayback()
                CMD_VOLUME_UP -> handler.volumeUp()
                CMD_VOLUME_DOWN -> handler.volumeDown()
                CMD_MUTE -> handler.toggleMute()
                CMD_PLAY_CHANNEL -> {
                    val id = obj["channelId"]?.jsonPrimitive?.intOrNull
                    if (id == null) Outcome.fail("play_channel needs a channelId.")
                    else handler.playChannel(id)
                }
                CMD_SET_SEARCH_TEXT -> {
                    val text = obj["text"]?.jsonPrimitive?.contentOrNull
                    if (text == null) Outcome.fail("set_search_text needs text.")
                    else handler.setSearchText(text)
                }
                CMD_CURRENT_CHANNEL -> handler.currentChannel()
                CMD_FAVOURITES -> handler.favourites()
                CMD_UNPAIR -> {
                    settingsStore.setCompanionToken(null)
                    Outcome.ok()
                }
                else -> Outcome.fail("Unknown command \"$command\".")
            }
        } catch (e: Exception) {
            Outcome.fail(e.message ?: e.javaClass.simpleName)
        }
        return if (outcome.ok) {
            buildJsonObject {
                put("type", "result")
                put("ok", true)
                outcome.data?.forEach { (key, value) -> put(key, value) }
            }.toString()
        } else {
            errorJson(outcome.error ?: "Command failed.")
        }
    }

    private fun errorJson(message: String): String = buildJsonObject {
        put("type", "error")
        put("ok", false)
        put("error", message)
    }.toString()

    private fun randomToken(): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
