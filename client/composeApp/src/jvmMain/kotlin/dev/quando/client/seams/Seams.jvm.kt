package dev.quando.client.seams

import dev.quando.client.connection.ServerAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket

actual class HttpJson actual constructor() {
    private val client = OkHttpClient()

    actual suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw java.io.IOException("Unexpected code $response")
            response.body?.string() ?: ""
        }
    }

    actual suspend fun put(url: String, body: String): HttpJsonResponse =
        send(url, "PUT", body)

    actual suspend fun patch(url: String, body: String): HttpJsonResponse =
        send(url, "PATCH", body)

    actual suspend fun post(url: String, body: String): HttpJsonResponse =
        send(url, "POST", body)

    actual suspend fun delete(url: String): HttpJsonResponse =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(url).delete().build()
            client.newCall(request).execute().use { response ->
                HttpJsonResponse(
                    statusCode = response.code,
                    body = response.body?.string() ?: "",
                )
            }
        }

    private suspend fun send(url: String, method: String, body: String): HttpJsonResponse = withContext(Dispatchers.IO) {
        val requestBody = body.toRequestBody("application/json".toMediaType())
        val request = Request.Builder()
            .url(url)
            .method(method, requestBody)
            .build()
        client.newCall(request).execute().use { response ->
            HttpJsonResponse(
                statusCode = response.code,
                body = response.body?.string() ?: "",
            )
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

actual val supportsAddressConfiguration: Boolean = true

actual fun currentSameOriginAddress(): ServerAddress = ServerAddress("127.0.0.1", 80)
