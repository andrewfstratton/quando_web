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
import org.w3c.fetch.RequestInit

@JsFun("(method, body) => ({method, headers: {'Content-Type': 'application/json'}, body})")
private external fun saveRequestInit(method: String, body: String): RequestInit

@JsFun("(method) => ({method, headers: {'Content-Type': 'application/json'}})")
private external fun emptyRequestInit(method: String): RequestInit

@JsFun("() => document.hidden")
private external fun documentHidden(): Boolean

@JsFun("() => navigator.getGamepads?.().length ?? 0")
private external fun gamepadCount(): Int

@JsFun("(index) => navigator.getGamepads()[index]?.buttons.length ?? -1")
private external fun gamepadButtonCount(index: Int): Int

@JsFun("(index, button) => navigator.getGamepads()[index]?.buttons[button]?.pressed ?? false")
private external fun gamepadButtonPressed(index: Int, button: Int): Boolean

@JsFun("(event) => event.gamepad.index")
private external fun gamepadEventIndex(event: org.w3c.dom.events.Event): Int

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

    actual suspend fun post(url: String, body: String): HttpJsonResponse =
        send(url, "POST", body)

    actual suspend fun delete(url: String): HttpJsonResponse {
        val response = window.fetch(url, emptyRequestInit("DELETE")).await<Response>()
        return HttpJsonResponse(
            statusCode = response.status.toInt(),
            body = response.text().await<JsString>().toString(),
        )
    }

    private suspend fun send(url: String, method: String, body: String): HttpJsonResponse {
        val response = window.fetch(url, saveRequestInit(method, body)).await<Response>()
        return HttpJsonResponse(
            statusCode = response.status.toInt(),
            body = response.text().await<JsString>().toString(),
        )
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
 * GamepadSource implementation for wasmJs using browser Gamepad API and requestAnimationFrame polling.
 */
actual class GamepadSource actual constructor(private val listener: GamepadListener) {
    private var running = false
    private val pressedButtons = mutableSetOf<Pair<Int, Int>>()
    private var lastGamepadCount = 0

    private val connectHandler: (org.w3c.dom.events.Event) -> Unit = { event ->
        listener.onConnected(gamepadEventIndex(event))
    }

    private val disconnectHandler: (org.w3c.dom.events.Event) -> Unit = { event ->
        val index = gamepadEventIndex(event)
        releaseButtons(index)
        listener.onDisconnected(index)
    }

    private val visibilityHandler: (org.w3c.dom.events.Event) -> Unit = { _ ->
        if (documentHidden()) {
            releaseButtons()
        }
    }

    actual fun start() {
        if (running) return
        running = true
        window.addEventListener("gamepadconnected", connectHandler)
        window.addEventListener("gamepaddisconnected", disconnectHandler)
        window.document.addEventListener("visibilitychange", visibilityHandler)
        lastGamepadCount = 0
        pollGamepads()
    }

    actual fun stop() {
        if (!running) return
        running = false
        window.removeEventListener("gamepadconnected", connectHandler)
        window.removeEventListener("gamepaddisconnected", disconnectHandler)
        window.document.removeEventListener("visibilitychange", visibilityHandler)
        releaseButtons()
        lastGamepadCount = 0
    }

    private fun releaseButtons(gamepadIndex: Int? = null) {
        val released = pressedButtons.filter { gamepadIndex == null || it.first == gamepadIndex }
        released.forEach { (index, button) -> listener.onButtonUp(index, button) }
        pressedButtons.removeAll(released.toSet())
    }

    private fun pollGamepads() {
        if (!running) return
        if (!documentHidden()) {
            val count = gamepadCount()
            if (count != lastGamepadCount) {
                if (count > lastGamepadCount) {
                    for (i in lastGamepadCount until count) {
                        listener.onConnected(i)
                    }
                } else {
                    for (i in count until lastGamepadCount) {
                        releaseButtons(i)
                        listener.onDisconnected(i)
                    }
                }
                lastGamepadCount = count
            }
            for (index in 0 until count) {
                for (button in 0 until gamepadButtonCount(index)) {
                    val key = index to button
                    if (gamepadButtonPressed(index, button)) {
                        if (pressedButtons.add(key)) listener.onButtonDown(index, button)
                    } else if (pressedButtons.remove(key)) {
                        listener.onButtonUp(index, button)
                    }
                }
            }
        }
        if (running) {
            window.requestAnimationFrame { _ -> pollGamepads() }
        }
    }
}

/**
 * AddressPersistence implementation for wasmJs, backed by localStorage.
 * The browser build derives its address from the serving origin (no
 * configuration UI, per spec), but the seam still stores the address and
 * the connection history so the shared contract holds on every target.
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

    actual fun loadConnectionHistory(): String =
        window.localStorage.getItem(KEY_HISTORY) ?: ""

    actual fun saveConnectionHistory(text: String) {
        window.localStorage.setItem(KEY_HISTORY, text)
    }

    actual fun loadEditorState(): String =
        window.localStorage.getItem(KEY_EDITOR_STATE) ?: ""

    actual fun saveEditorState(text: String) {
        window.localStorage.setItem(KEY_EDITOR_STATE, text)
    }

    private companion object {
        const val KEY_HISTORY = "quando_history"
        const val KEY_EDITOR_STATE = "quando_editor_state"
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