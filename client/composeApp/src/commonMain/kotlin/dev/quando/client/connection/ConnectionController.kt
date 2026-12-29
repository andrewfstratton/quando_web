package dev.quando.client.connection

import dev.quando.client.model.Config
import dev.quando.client.model.ConfigJson
import dev.quando.client.editor.PutConfigPayload
import dev.quando.client.editor.PatchConfigPayload
import dev.quando.client.editor.SelectConfigPayload
import dev.quando.client.editor.SaveAsConfigPayload
import dev.quando.client.editor.ConfigsListResponse
import dev.quando.client.editor.CopyLayoutPayload
import dev.quando.client.model.EditorSnapshot
import dev.quando.client.model.EditorSnapshotJson
import dev.quando.client.seams.HttpJson
import dev.quando.client.seams.HttpJsonResponse
import dev.quando.client.seams.WebSocketClient
import dev.quando.client.seams.WebSocketListener
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Production wiring of [ConnectionStateMachine].
 *
 * Adapts the platform seams to the state machine's injectable interfaces:
 * - opens WebSocket connections through the [WebSocketClient] seam
 * - fetches `GET /api/config` through [HttpJson] and decodes it with
 *   [ConfigJson], delivering each result to [onConfig]; fetch and decode
 *   failures are silently ignored, matching the legacy client's
 *   `checkConfigAfterConnect` (`web/js/grid.js`)
 * - schedules reconnect delays as coroutines on an internal scope
 *
 * The controller owns its coroutine scope; [stop] cancels it, so a stopped
 * controller must not be reused — create a new one for the next connection.
 */
class ConnectionController(
    private val address: ServerAddress,
    listener: ConnectionStateListener,
    http: HttpJson = HttpJson(),
    onConfig: (Config) -> Unit = {},
) {
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val httpBaseUrl = address.httpBaseUrl()
    private val httpJson = http
    private val json = Json { encodeDefaults = false }

    /** The most recently fetched config; null until the first successful fetch. */
    var currentConfig: Config? = null
        private set

    private val machine = ConnectionStateMachine(
        opener = SeamsWebSocketOpener(address.webSocketUrl()),
        scheduler = CoroutineReconnectScheduler(scope),
        configLoader = HttpConfigLoader(scope, http, "${address.httpBaseUrl()}/api/config") { config ->
            currentConfig = config
            onConfig(config)
        },
        policy = ReconnectPolicy(systemClock()),
        listener = listener,
    )

    /** Current connection status. */
    val status: ConnectionStatus get() = machine.status

    /**
     * Sends [text] over the live WebSocket connection. When no session is
     * open the frame is silently dropped, matching the legacy `ws.send`
     * semantics.
     */
    fun send(text: String) {
        machine.send(text)
    }

    /** Opens the WebSocket connection; failures retry with the reconnect policy. */
    fun connect() {
        machine.connect()
    }

    /** Intentional teardown: closes the session and cancels pending reconnects. */
    fun stop() {
        machine.stop()
        scope.cancel()
    }

    suspend fun loadEditorSnapshot(): EditorSnapshot =
        EditorSnapshotJson.decode(httpJson.get("$httpBaseUrl/api/config/yaml?parsed=1"))

    suspend fun saveEditorYaml(yaml: String, revision: String): HttpJsonResponse =
        httpJson.put(
            "$httpBaseUrl/api/config/yaml",
            json.encodeToString(PutConfigPayload(yaml = yaml, revision = revision)),
        )

    suspend fun patchEditorComponent(payload: PatchConfigPayload): HttpJsonResponse =
        httpJson.patch("$httpBaseUrl/api/config/yaml", json.encodeToString(payload))

    suspend fun listConfigs(): ConfigsListResponse =
        json.decodeFromString(httpJson.get("$httpBaseUrl/api/configs"))

    suspend fun selectConfig(filename: String): HttpJsonResponse =
        httpJson.post(
            "$httpBaseUrl/api/config/select",
            json.encodeToString(SelectConfigPayload(filename)),
        )

    suspend fun saveAsConfig(filename: String, yaml: String? = null): HttpJsonResponse =
        httpJson.post(
            "$httpBaseUrl/api/config/saveas",
            json.encodeToString(SaveAsConfigPayload(filename = filename, yaml = yaml)),
        )

    suspend fun copyLayout(file: String, view: String, orientation: String, revision: String): HttpJsonResponse =
        httpJson.post(
            "$httpBaseUrl/api/config/copy_layout",
            json.encodeToString(CopyLayoutPayload(file = file, view = view, orientation = orientation, revision = revision)),
        )

    suspend fun deleteActiveConfig(): HttpJsonResponse =
        httpJson.delete("$httpBaseUrl/api/config")
}

/** Opens [WebSocketClient] connections and exposes them as [WebSocketSession]s. */
private class SeamsWebSocketOpener(private val url: String) : WebSocketOpener {
    override fun open(listener: WebSocketListener): WebSocketSession {
        val client = WebSocketClient(url)
        client.connect(listener)
        return object : WebSocketSession {
            override fun send(text: String) {
                client.send(text)
            }

            override fun close() {
                client.close()
            }
        }
    }
}

/** Runs reconnect tasks after a delay on [scope]. */
private class CoroutineReconnectScheduler(private val scope: CoroutineScope) : ReconnectScheduler {
    override fun schedule(delayMillis: Long, task: () -> Unit) {
        scope.launch {
            delay(delayMillis)
            task()
        }
    }
}

/** Fetches and decodes the server config, ignoring failures (legacy parity). */
private class HttpConfigLoader(
    private val scope: CoroutineScope,
    private val http: HttpJson,
    private val url: String,
    private val onConfig: (Config) -> Unit,
) : ConfigLoader {
    override fun loadConfig() {
        scope.launch {
            val text = try {
                http.get(url)
            } catch (_: Exception) {
                return@launch
            }
            try {
                onConfig(ConfigJson.decode(text))
            } catch (_: Exception) {
                // An undecodable config is ignored, matching the legacy client.
            }
        }
    }
}
