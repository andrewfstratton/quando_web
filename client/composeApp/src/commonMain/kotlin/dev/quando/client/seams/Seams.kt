package dev.quando.client.seams

expect class HttpJson() {
    suspend fun get(url: String): String
}

expect class WebSocketClient(url: String) {
    fun connect(onMessage: (String) -> Unit, onClose: () -> Unit, onError: (Throwable) -> Unit)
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
