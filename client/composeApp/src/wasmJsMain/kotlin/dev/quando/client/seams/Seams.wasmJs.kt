@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.quando.client.seams

import dev.quando.client.connection.ServerAddress
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsString
import kotlin.js.unsafeCast
import kotlinx.browser.window
import kotlinx.coroutines.await
import org.w3c.dom.WebSocket
import org.w3c.fetch.Response

/**
 * HttpJson implementation for wasmJs using browser-native fetch API.
 */
actual class HttpJson actual constructor() {
    actual suspend fun get(url: String): String {
        // Explicit type arguments are required: kotlinx-coroutines 1.9.0's
        // wasmJs klib does not allow inferring the type parameter of
        // Promise<T>.await() under the Kotlin 2.5.0 compiler.
        val response = window.fetch(url).await<Response>()
        if (!response.ok) {
            throw RuntimeException("Unexpected code ${response.status}")
        }
        return response.text().await<JsString>().toString()
    }
}

/**
 * WebSocketClient implementation for wasmJs using browser-native WebSocket API.
 * The server only exchanges JSON text frames, so only text data is handled here.
 */
actual class WebSocketClient actual constructor(private val url: String) {
    private var webSocket: WebSocket? = null

    actual fun connect(listener: WebSocketListener) {
        try {
            webSocket = WebSocket(url).also { ws ->
                ws.onopen = { listener.onOpen() }
                ws.onmessage = { event ->
                    val data = event.data?.unsafeCast<JsString>()?.toString()
                    if (data != null) {
                        listener.onMessage(data)
                    }
                }
                ws.onclose = {
                    webSocket = null
                    listener.onClose()
                }
                ws.onerror = {
                    webSocket = null
                    listener.onError(RuntimeException("WebSocket error occurred"))
                }
            }
        } catch (e: Throwable) {
            listener.onError(e)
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
actual class GamepadSource actual constructor(listener: GamepadListener) {
    actual fun start() {}
    actual fun stop() {}
}
}

/**
 * AddressPersistence implementation for wasmJs.
 * For browser targets, address persistence is handled via localStorage or session,
 * but same-origin derivation means no configuration UI is needed (per spec).
 * This is a no-op implementation since browser derives address from serving origin.
 */
actual class AddressPersistence actual constructor() {
    actual fun getSavedAddress(defaultHost: String, defaultPort: Int): Pair<String, Int> {
        val storedHost = window.localStorage.getItem("quando_host")
        val storedPort = window.localStorage.getItem("quando_port")?.toIntOrNull()
        val host = storedHost?.ifEmpty { null } ?: window.location.hostname.ifEmpty { defaultHost }
        val port = storedPort ?: window.location.port.toIntOrNull() ?: defaultPort
        return Pair(host, port)
    }

    actual fun saveAddress(host: String, port: Int) {
        window.localStorage.setItem("quando_host", host)
        window.localStorage.setItem("quando_port", port.toString())
    }
}

actual val supportsAddressConfiguration: Boolean = false

actual fun currentSameOriginAddress(): ServerAddress {
    val protocol = window.location.protocol
    val host = window.location.hostname.ifEmpty { "127.0.0.1" }
    val portStr = window.location.port
    val secure = protocol == "https:"
    val port = portStr.toIntOrNull()
    return ServerAddress(host, port, secure)
}