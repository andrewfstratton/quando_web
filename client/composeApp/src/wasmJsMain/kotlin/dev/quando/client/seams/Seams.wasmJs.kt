package dev.quando.client.seams

import kotlinx.browser.window
import kotlinx.coroutines.await
import org.khronos.webgl.WebSocket

/**
 * HttpJson implementation for wasmJs using browser-native fetch API.
 */
actual class HttpJson actual constructor() {
    actual suspend fun get(url: String): String {
        val response = window.fetch(url).await()
        if (!response.ok) {
            throw RuntimeException("HTTP request failed: ${response.status}")
        }
        return response.text().await()
    }
}

/**
 * WebSocketClient implementation for wasmJs using browser-native WebSocket API.
 */
actual class WebSocketClient actual constructor(private val url: String) {
    private var webSocket: WebSocket? = null

    actual fun connect(onMessage: (String) -> Unit, onClose: () -> Unit, onError: (Throwable) -> Unit) {
        try {
            webSocket = WebSocket(url).also { ws ->
                ws.onmessage = { event ->
                    val data = event.asDynamic().data
                    if (data != null) {
                        onMessage(data.toString())
                    }
                }
                ws.onclose = { event ->
                    webSocket = null
                    onClose()
                }
                ws.onerror = { event ->
                    webSocket = null
                    onError(RuntimeException("WebSocket error occurred"))
                }
            }
        } catch (e: Throwable) {
            onError(e)
        }
    }

    actual fun send(text: String) {
        webSocket?.send(text)
    }

    actual fun close() {
        webSocket?.close()
        webSocket = null
    }
}

/**
 * OrientationSource implementation for wasmJs using browser media queries.
 */
actual class OrientationSource actual constructor() {
    actual fun getCurrentOrientation(): String {
        val portraitQuery = window.matchMedia("(orientation: portrait)")
        return if (portraitQuery.matches) "portrait" else "landscape"
    }
}

/**
 * GamepadSource implementation for wasmJs (placeholder - will be implemented in task 4.6).
 */
actual class GamepadSource actual constructor() {
    // Gamepad source actual placeholder for wasmJs
}

/**
 * AddressPersistence implementation for wasmJs.
 * For browser targets, address persistence is handled via localStorage or session,
 * but same-origin derivation means no configuration UI is needed (per spec).
 * This is a no-op implementation since browser derives address from serving origin.
 */
actual class AddressPersistence actual constructor() {
    actual fun getSavedAddress(defaultHost: String, defaultPort: Int): Pair<String, Int> {
        // For browser, derive from current window location (same-origin)
        val host = window.location.hostname.ifEmpty { defaultHost }
        val port = window.location.port.toIntOrNull() ?: defaultPort
        return Pair(host, port)
    }

    actual fun saveAddress(host: String, port: Int) {
        // No-op for browser - address is derived from serving origin
        // Could use localStorage for explicit overrides if needed in future
    }
}