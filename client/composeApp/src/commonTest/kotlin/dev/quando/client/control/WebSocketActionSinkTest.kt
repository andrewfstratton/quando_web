package dev.quando.client.control

import kotlin.test.Test
import kotlin.test.assertTrue

class WebSocketActionSinkTest {
    private val frames = mutableListOf<String>()
    private val sink = WebSocketActionSink { frames.add(it) }

    @Test
    fun pressSendsKeysFrame() {
        sink.press(listOf("A", "B"))

        val frame = frames.single()
        assertTrue(frame.contains("\"action\":\"press\""))
        assertTrue(frame.contains("\"keys\":[\"A\",\"B\"]"))
    }

    @Test
    fun releaseSendsKeysFrame() {
        sink.release(listOf("Ctrl", "Shift"))

        val frame = frames.single()
        assertTrue(frame.contains("\"action\":\"release\""))
        assertTrue(frame.contains("\"keys\":[\"Ctrl\",\"Shift\"]"))
    }

    @Test
    fun typeSendsTextFrame() {
        sink.type("hello")

        val frame = frames.single()
        assertTrue(frame.contains("\"action\":\"type\""))
        assertTrue(frame.contains("\"text\":\"hello\""))
    }
}
