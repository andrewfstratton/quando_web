@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.quando.client.seams

import dev.quando.client.connection.ServerAddress
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsString
import kotlin.js.unsafeCast
import kotlin.js.JsAny
import kotlinx.browser.window
import kotlinx.coroutines.await
import org.w3c.dom.WebSocket
import org.w3c.fetch.Response
import org.w3c.fetch.RequestInit

private val emptySaveRequestInit: JsAny = js("{}")
private val emptyJsonHeaders: JsonHeaders = js("{}").unsafeCast<JsonHeaders>()

external interface JsonHeaders : JsAny {
    @JsName("Content-Type")
    var contentType: String
}

external interface SaveRequestInit : RequestInit {
    override var method: String
    override var headers: JsAny
    override var body: JsString?
}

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

    actual suspend fun put(url: String, body: String): HttpJsonResponse =
        send(url, "PUT", body)

    actual suspend fun patch(url: String, body: String): HttpJsonResponse =
        send(url, "PATCH", body)

    private suspend fun send(url: String, method: String, body: String): HttpJsonResponse {
        val init = emptySaveRequestInit.unsafeCast<SaveRequestInit>()
        init.method = method
        val headers = emptyJsonHeaders
        headers.contentType = "application/json"
        init.headers = headers
        init.body = JsString(body)
        val response = window.fetch(url, init).await<Response>()
        return HttpJsonResponse(
            statusCode = response.status.toInt(),
            body = response.text().await<JsString>().toString(),
        )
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
 * GamepadSource implementation for wasmJs using browser Gamepad API and requestAnimationFrame polling.
 */
actual class GamepadSource actual constructor(private val listener: GamepadListener) {
    private var running = false
    private val pressedButtons = mutableMapOf<String, Boolean>()

    private val connectHandler: (org.w3c.dom.events.Event) -> Unit = { _ ->
        listener.onConnected(0)
    }

    private val disconnectHandler: (org.w3c.dom.events.Event) -> Unit = { _ ->
        listener.onDisconnected(0)
    }

    private val visibilityHandler: (org.w3c.dom.events.Event) -> Unit = { _ ->
        if (window.document.hidden) {
            pressedButtons.clear()
        }
    }

    actual fun start() {
        if (running) return
        running = true
        window.addEventListener("gamepadconnected", connectHandler)
        window.addEventListener("gamepaddisconnected", disconnectHandler)
        window.document.addEventListener("visibilitychange", visibilityHandler)
        pollGamepads()
    }

    actual fun stop() {
        if (!running) return
        running = false
        window.removeEventListener("gamepadconnected", connectHandler)
        window.removeEventListener("gamepaddisconnected", disconnectHandler)
        window.document.removeEventListener("visibilitychange", visibilityHandler)
        pressedButtons.clear()
    }

    private fun pollGamepads() {
        if (!running) return
        try {
            val gamepads = window.navigator.asDynamic().getGamepads()
            if (gamepads != null) {
                val length = gamepads.length as Int
                for (i in 0 until length) {
                    val gp = gamepads[i]
                    if (gp != null) {
                        val index = gp.index as Int
                        val buttons = gp.buttons
                        if (buttons != null) {
                            val btnLen = buttons.length as Int
                            for (b in 0 until btnLen) {
                                val btn = buttons[b]
                                val pressed = btn.pressed as Boolean
                                val key = "$index:$b"
                                val wasPressed = pressedButtons[key] ?: false
                                if (pressed && !wasPressed) {
                                    pressedButtons[key] = true
                                    listener.onButtonDown(index, b)
                                } else if (!pressed && wasPressed) {
                                    pressedButtons[key] = false
                                    listener.onButtonUp(index, b)
                                }
                            }
                        }
                    }
                }
            }
        } catch (_: Throwable) {
        }
        if (running) {
            window.requestAnimationFrame { _ -> pollGamepads() }
        }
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