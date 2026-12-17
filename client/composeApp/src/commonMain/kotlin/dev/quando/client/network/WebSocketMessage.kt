package dev.quando.client.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * WebSocket message format for Quando client.
 *
 * Outbound messages only contain: action, keys, text
 * The server rejects the removed key/modifiers fields.
 *
 * Actions:
 * - "press": Press one or more keys
 * - "release": Release previously pressed keys
 * - "type": Type text
 */
@Serializable
data class WebSocketMessage(
    val action: String,
    val keys: List<String> = emptyList(),
    val text: String = ""
)

/**
 * Encoder for WebSocket messages.
 * Ensures only the allowed fields are emitted (action, keys, text).
 */
object WebSocketMessageEncoder {
    private val json = Json {
        encodeDefaults = false
        prettyPrint = false
    }

    /**
     * Encodes a WebSocketMessage to JSON string.
     * Only emits action, keys, and text fields.
     */
    fun encode(message: WebSocketMessage): String {
        return json.encodeToString(WebSocketMessage.serializer(), message)
    }

    /**
     * Encodes a press action with keys.
     */
    fun encodePress(keys: List<String>): String {
        return encode(WebSocketMessage(action = "press", keys = keys))
    }

    /**
     * Encodes a release action with keys.
     */
    fun encodeRelease(keys: List<String>): String {
        return encode(WebSocketMessage(action = "release", keys = keys))
    }

    /**
     * Encodes a type action with text.
     */
    fun encodeType(text: String): String {
        return encode(WebSocketMessage(action = "type", text = text))
    }
}

/**
 * Decoder for WebSocket messages.
 * Parses JSON strings into WebSocketMessage objects.
 */
object WebSocketMessageDecoder {
    private val json = Json {
        ignoreUnknownKeys = true
    }

    /**
     * Decodes a JSON string to WebSocketMessage.
     * Returns null if parsing fails or the message is invalid.
     */
    fun decode(jsonString: String): WebSocketMessage? {
        return try {
            val message = json.decodeFromString<WebSocketMessage>(jsonString)
            // Validate that action is one of the allowed values
            if (message.action in listOf("press", "release", "type")) {
                message
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }
}