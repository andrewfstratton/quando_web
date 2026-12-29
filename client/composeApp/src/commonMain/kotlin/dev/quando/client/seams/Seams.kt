package dev.quando.client.seams

import dev.quando.client.connection.ServerAddress

expect class HttpJson() {
    suspend fun get(url: String): String
    suspend fun put(url: String, body: String): HttpJsonResponse
    suspend fun patch(url: String, body: String): HttpJsonResponse
    suspend fun post(url: String, body: String): HttpJsonResponse
    suspend fun delete(url: String): HttpJsonResponse
}

data class HttpJsonResponse(
    val statusCode: Int,
    val body: String,
) {
    val isSuccessful: Boolean get() = statusCode in 200..299
    val isConflict: Boolean get() = statusCode == 409
}

/**
 * Callbacks delivered by a [WebSocketClient] as the connection lifecycle
 * progresses. Mirrors the legacy web client's onopen/onmessage/onclose/onerror
 * handlers (`web/js/ws.js`).
 */
interface WebSocketListener {
    /** The connection was established. */
    fun onOpen()

    /** A text frame was received from the server. */
    fun onMessage(text: String)

    /** The connection closed (cleanly or after an error). */
    fun onClose()

    /** The connection failed with [error]. */
    fun onError(error: Throwable)
}

expect class WebSocketClient(url: String) {
    fun connect(listener: WebSocketListener)
    fun send(text: String)
    fun close()
}

expect class OrientationSource() {
    fun getCurrentOrientation(): String
}

interface GamepadListener {
    fun onButtonDown(gamepadIndex: Int, buttonIndex: Int)
    fun onButtonUp(gamepadIndex: Int, buttonIndex: Int)
    fun onConnected(gamepadIndex: Int)
    fun onDisconnected(gamepadIndex: Int)
}

expect class GamepadSource(listener: GamepadListener) {
    fun start()
    fun stop()
}

expect class AddressPersistence() {
    fun getSavedAddress(defaultHost: String, defaultPort: Int): Pair<String, Int>
    fun saveAddress(host: String, port: Int)

    /**
     * Raw text of the persisted connection history, or empty when nothing
     * was recorded yet. Parsing lives in common code
     * ([parseConnectionHistory](dev.quando.client.connection.parseConnectionHistory))
     * so the platform seams only store and read strings.
     */
    fun loadConnectionHistory(): String

    /** Persists [text] as the connection history, replacing any previous record. */
    fun saveConnectionHistory(text: String)

    /** Raw text of the persisted editor state, or empty when nothing was recorded yet. */
    fun loadEditorState(): String

    /** Persists [text] as the editor state, replacing any previous record. */
    fun saveEditorState(text: String)
}

/**
 * True on native targets (Android/desktop), where the user can change the
 * server address or pick a previous connection in the connection dialog;
 * false on the browser build, which connects to the server that serves it
 * with no configuration UI (per the `multiplatform-client` spec).
 */
expect val supportsAddressConfiguration: Boolean

/**
 * Derives the same-origin server address for the browser build, or returns
 * a default address on native targets.
 */
expect fun currentSameOriginAddress(): ServerAddress
