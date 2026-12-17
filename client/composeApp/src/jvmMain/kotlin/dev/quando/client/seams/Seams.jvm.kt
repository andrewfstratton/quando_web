package dev.quando.client.seams

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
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

    actual fun connect(onMessage: (String) -> Unit, onClose: () -> Unit, onError: (Throwable) -> Unit) {
        val request = Request.Builder().url(url).build()
        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                onMessage(text)
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                onClose()
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                onError(t)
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
