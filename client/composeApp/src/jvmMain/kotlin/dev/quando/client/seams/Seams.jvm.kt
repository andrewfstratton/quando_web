package dev.quando.client.seams

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import java.util.prefs.Preferences

actual class HttpJson actual constructor() {
    private val client = OkHttpClient()

    actual suspend fun get(url: String): String {
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw java.io.IOException("Unexpected code $response")
            return response.body?.string() ?: ""
        }
    }
}

actual class WebSocketClient actual constructor(private val url: String) {
    private val client = OkHttpClient()
    private var webSocket: WebSocket? = null

    actual fun connect(listener: WebSocketListener) {
        val request = Request.Builder().url(url).build()
        // OkHttp's WebSocketListener is referenced fully-qualified so the
        // unqualified name resolves to our own seams.WebSocketListener.
        webSocket = client.newWebSocket(request, object : okhttp3.WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                listener.onOpen()
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                listener.onMessage(text)
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                listener.onClose()
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                listener.onError(t)
            }
        })
    }

    actual fun send(text: String) {
        webSocket?.send(text)
    }

    actual fun close() {
        webSocket?.close(1000, "Client closed")
        webSocket = null
    }
}

actual class OrientationSource actual constructor() {
    actual fun getCurrentOrientation(): String = "landscape"
}

actual class GamepadSource actual constructor() {
    // Gamepad source actual placeholder for JVM
}

actual class AddressPersistence actual constructor() {
    private val prefs = Preferences.userNodeForPackage(AddressPersistence::class.java)

    actual fun getSavedAddress(defaultHost: String, defaultPort: Int): Pair<String, Int> {
        val host = prefs.get("host", defaultHost)
        val port = prefs.getInt("port", defaultPort)
        return Pair(host, port)
    }

    actual fun saveAddress(host: String, port: Int) {
        prefs.put("host", host)
        prefs.putInt("port", port)
        prefs.flush()
    }
}

actual val supportsAddressConfiguration: Boolean = true
