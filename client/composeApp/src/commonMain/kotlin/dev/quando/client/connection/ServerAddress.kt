package dev.quando.client.connection

/**
 * Default address pre-filled on the native settings screen. The Go server
 * listens on port 80, falling back to 8080 (`internal/server/http.go`).
 */
const val DEFAULT_SERVER_HOST = "127.0.0.1"
const val DEFAULT_SERVER_PORT = 80

private const val MIN_PORT = 1
private const val MAX_PORT = 65535

/**
 * A Quando server address entered by the user on native targets. The server
 * serves both the REST API and the `/ws` WebSocket on one HTTP port, so both
 * URLs derive from the same host/port. The server is plain HTTP (no TLS),
 * so URLs always use the `ws`/`http` schemes.
 */
data class ServerAddress(val host: String, val port: Int? = null, val secure: Boolean = false) {
    constructor(host: String, port: Int) : this(host, port, false)

    /** WebSocket endpoint of the server (`internal/server/ws.go`). */
    fun webSocketUrl(): String {
        val scheme = if (secure) "wss" else "ws"
        val portSuffix = if (port != null && port > 0) ":$port" else ""
        return "$scheme://$host$portSuffix/ws"
    }

    /** HTTP base URL for REST calls such as `GET /api/config`. */
    fun httpBaseUrl(): String {
        val scheme = if (secure) "https" else "http"
        val portSuffix = if (port != null && port > 0) ":$port" else ""
        return "$scheme://$host$portSuffix"
    }
}

/**
 * Parses the host/port text of the settings screen. Returns null when the
 * host is blank or the port is not a valid TCP port number (1..65535).
 */
fun parseServerAddress(host: String, portText: String): ServerAddress? {
    val trimmedHost = host.trim()
    if (trimmedHost.isEmpty()) return null
    val port = portText.trim().toIntOrNull() ?: return null
    if (port < MIN_PORT || port > MAX_PORT) return null
    return ServerAddress(trimmedHost, port)
}