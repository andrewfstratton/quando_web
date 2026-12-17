package dev.quando.client.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WebSocketMessageTest {

    @Test
    fun testEncodePressAction() {
        val json = WebSocketMessageEncoder.encodePress(listOf("A", "B"))

        // Verify only action and keys are present (text should be omitted as default)
        assertTrue(json.contains("\"action\":\"press\""))
        assertTrue(json.contains("\"keys\":[\"A\",\"B\"]"))
        assertTrue(!json.contains("\"text\""))

        // Verify key/modifiers fields are never emitted
        assertTrue(!json.contains("\"key\""))
        assertTrue(!json.contains("\"modifiers\""))
    }

    @Test
    fun testEncodeReleaseAction() {
        val json = WebSocketMessageEncoder.encodeRelease(listOf("Ctrl", "Shift"))

        assertTrue(json.contains("\"action\":\"release\""))
        assertTrue(json.contains("\"keys\":[\"Ctrl\",\"Shift\"]"))
        assertTrue(!json.contains("\"text\""))
        assertTrue(!json.contains("\"key\""))
        assertTrue(!json.contains("\"modifiers\""))
    }

    @Test
    fun testEncodeTypeAction() {
        val json = WebSocketMessageEncoder.encodeType("Hello World")

        assertTrue(json.contains("\"action\":\"type\""))
        assertTrue(json.contains("\"text\":\"Hello World\""))
        assertTrue(!json.contains("\"keys\"")) // keys should be omitted when empty
        assertTrue(!json.contains("\"key\""))
        assertTrue(!json.contains("\"modifiers\""))
    }

    @Test
    fun testDecodePressAction() {
        val json = """{"action":"press","keys":["A","B"]}"""
        val message = WebSocketMessageDecoder.decode(json)

        assertNotNull(message)
        assertEquals("press", message.action)
        assertEquals(listOf("A", "B"), message.keys)
        assertEquals("", message.text)
    }

    @Test
    fun testDecodeReleaseAction() {
        val json = """{"action":"release","keys":["Ctrl","Shift"]}"""
        val message = WebSocketMessageDecoder.decode(json)

        assertNotNull(message)
        assertEquals("release", message.action)
        assertEquals(listOf("Ctrl", "Shift"), message.keys)
        assertEquals("", message.text)
    }

    @Test
    fun testDecodeTypeAction() {
        val json = """{"action":"type","text":"Hello World"}"""
        val message = WebSocketMessageDecoder.decode(json)

        assertNotNull(message)
        assertEquals("type", message.action)
        assertEquals(emptyList(), message.keys)
        assertEquals("Hello World", message.text)
    }

    @Test
    fun testDecodeInvalidAction() {
        val json = """{"action":"invalid","keys":["A"]}"""
        val message = WebSocketMessageDecoder.decode(json)

        // Invalid actions should be rejected
        assertNull(message)
    }

    @Test
    fun testDecodeMalformedJson() {
        val json = """{"action":"press","keys":["A"""  // Malformed JSON
        val message = WebSocketMessageDecoder.decode(json)

        assertNull(message)
    }

    @Test
    fun testRoundTripPressAction() {
        val original = WebSocketMessage(action = "press", keys = listOf("A", "B"))
        val json = WebSocketMessageEncoder.encode(original)
        val decoded = WebSocketMessageDecoder.decode(json)

        assertNotNull(decoded)
        assertEquals(original, decoded)
    }

    @Test
    fun testRoundTripReleaseAction() {
        val original = WebSocketMessage(action = "release", keys = listOf("Ctrl", "Shift"))
        val json = WebSocketMessageEncoder.encode(original)
        val decoded = WebSocketMessageDecoder.decode(json)

        assertNotNull(decoded)
        assertEquals(original, decoded)
    }

    @Test
    fun testRoundTripTypeAction() {
        val original = WebSocketMessage(action = "type", text = "Test text")
        val json = WebSocketMessageEncoder.encode(original)
        val decoded = WebSocketMessageDecoder.decode(json)

        assertNotNull(decoded)
        assertEquals(original, decoded)
    }

    @Test
    fun testEncoderNeverEmitsKeyOrModifiersFields() {
        // Test all three actions
        val pressJson = WebSocketMessageEncoder.encodePress(listOf("A"))
        val releaseJson = WebSocketMessageEncoder.encodeRelease(listOf("B"))
        val typeJson = WebSocketMessageEncoder.encodeType("test")

        // Verify no key/modifiers fields in any encoding
        assertTrue(!pressJson.contains("\"key\""))
        assertTrue(!pressJson.contains("\"modifiers\""))
        assertTrue(!releaseJson.contains("\"key\""))
        assertTrue(!releaseJson.contains("\"modifiers\""))
        assertTrue(!typeJson.contains("\"key\""))
        assertTrue(!typeJson.contains("\"modifiers\""))
    }

    @Test
    fun testComplexKeysList() {
        val complexKeys = listOf("Ctrl", "Shift", "Alt", "Delete")
        val json = WebSocketMessageEncoder.encodePress(complexKeys)
        val decoded = WebSocketMessageDecoder.decode(json)

        assertNotNull(decoded)
        assertEquals(complexKeys, decoded.keys)
    }

    @Test
    fun testEmptyKeysListIsOmitted() {
        val json = WebSocketMessageEncoder.encodePress(emptyList())

        // keys equal to their default (empty) are omitted; the server treats
        // missing keys as no keys, the same as an empty list.
        assertTrue(json.contains("\"action\":\"press\""))
        assertTrue(!json.contains("\"keys\""))
        assertTrue(!json.contains("\"key\""))
        assertTrue(!json.contains("\"modifiers\""))
    }

    @Test
    fun testSpecialCharactersInText() {
        val specialText = "Hello\nWorld\tTabbed"
        val json = WebSocketMessageEncoder.encodeType(specialText)
        val decoded = WebSocketMessageDecoder.decode(json)

        assertNotNull(decoded)
        assertEquals(specialText, decoded.text)
    }
}