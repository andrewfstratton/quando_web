package dev.quando.client.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Frames received from the server on the `/ws` protocol.
 *
 * The server sends exactly two kinds of frames to clients:
 * - `{"action": "config_changed"}` broadcasts that the active configuration
 *   changed (see `cmd/server` config manager / main).
 * - `{"error": true, "message": "..."}` reports a failure, e.g. an invalid
 *   client message (`internal/server/ws.go` WriteError).
 *
 * Any other frame is ignored so future server additions cannot break the
 * client.
 */
sealed interface ServerFrame {
    /** The server's active configuration changed; the client should refetch it. */
    data object ConfigChanged : ServerFrame

    /** The server reported a failure; [message] is human-readable text. */
    data class Error(val message: String) : ServerFrame
}

@Serializable
private data class ServerFrameDto(
    val action: String? = null,
    val error: Boolean = false,
    val message: String? = null,
)

/**
 * Decoder for frames received from the server.
 *
 * Non-JSON payloads and unrecognized frames decode to null (ignored), matching
 * the legacy client: `web/js/grid.js` only reacts to `config_changed` and
 * `error` frames and silently ignores the rest.
 */
object ServerFrameDecoder {
    private val json = Json {
        ignoreUnknownKeys = true
    }

    private const val UNKNOWN_ERROR_MESSAGE = "Unknown error"

    /**
     * Decodes a received text frame into a [ServerFrame], or returns null if
     * the frame is not JSON, is not a recognized frame, or carries no
     * meaningful content.
     */
    fun decode(text: String): ServerFrame? {
        val dto = try {
            json.decodeFromString(ServerFrameDto.serializer(), text)
        } catch (_: Exception) {
            return null
        }
        if (dto.error) {
            // Legacy parity: grid.js uses `data.message || "Unknown error"`,
            // which also falls back for empty strings.
            return ServerFrame.Error(dto.message?.takeIf { it.isNotEmpty() } ?: UNKNOWN_ERROR_MESSAGE)
        }
        return when (dto.action) {
            "config_changed" -> ServerFrame.ConfigChanged
            else -> null
        }
    }
}
