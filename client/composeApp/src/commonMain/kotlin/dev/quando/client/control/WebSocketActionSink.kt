package dev.quando.client.control

import dev.quando.client.network.WebSocketMessageEncoder

/**
 * Routes resolved button actions into `{action, keys, text}` frames over the
 * live connection, porting the legacy `sendAction` (`web/js/grid.js`).
 *
 * [send] delivers one encoded frame; when no session is open the frame is
 * silently dropped, matching the legacy `ws.send` behavior.
 */
class WebSocketActionSink(private val send: (String) -> Unit) : ActionSink {
    override fun press(keys: List<String>) {
        send(WebSocketMessageEncoder.encodePress(keys))
    }

    override fun release(keys: List<String>) {
        send(WebSocketMessageEncoder.encodeRelease(keys))
    }

    override fun type(text: String) {
        send(WebSocketMessageEncoder.encodeType(text))
    }
}
