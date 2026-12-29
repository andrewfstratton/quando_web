package dev.quando.client.control

/**
 * Destination for resolved button actions. Mirrors the legacy `sendAction`
 * (`web/js/grid.js`): key actions carry the key list, type actions carry text.
 * The production wiring encodes these into `{action, keys, text}` frames and
 * sends them over the connection.
 */
interface ActionSink {
    fun press(keys: List<String>)
    fun release(keys: List<String>)
    fun type(text: String)
}
