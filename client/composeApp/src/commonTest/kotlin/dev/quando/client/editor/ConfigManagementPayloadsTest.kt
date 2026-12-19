package dev.quando.client.editor

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ConfigManagementPayloadsTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    @Test
    fun testConfigsListResponseDecoding() {
        val raw = """{"files":["game.yaml","presentation.yaml"],"active":"game.yaml"}"""
        val decoded = json.decodeFromString<ConfigsListResponse>(raw)
        assertEquals(listOf("game.yaml", "presentation.yaml"), decoded.files)
        assertEquals("game.yaml", decoded.active)
    }

    @Test
    fun testSelectConfigPayloadEncoding() {
        val payload = SelectConfigPayload("presentation.yaml")
        val encoded = json.encodeToString(payload)
        assertTrue(encoded.contains("\"file\":\"presentation.yaml\""))
    }

    @Test
    fun testSaveAsConfigPayloadEncoding() {
        val payload = SaveAsConfigPayload("custom.yaml", "orientation: portrait\n")
        val encoded = json.encodeToString(payload)
        assertTrue(encoded.contains("\"filename\":\"custom.yaml\""))
        assertTrue(encoded.contains("\"yaml\":\"orientation: portrait\\n\""))
    }
}
