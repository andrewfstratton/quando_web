package dev.quando.client.seams

expect class HttpJson() {
    suspend fun get(url: String): String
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

expect class GamepadSource() {
    // Gamepad source placeholder
}

expect class AddressPersistence() {
    fun getSavedAddress(defaultHost: String, defaultPort: Int): Pair<String, Int>
    fun saveAddress(host: String, port: Int)
}
