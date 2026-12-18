package dev.quando.client.editor

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import dev.quando.client.seams.HttpJsonResponse

class SavePayloadsTest {
    private val json = Json { encodeDefaults = false }

    @Test
    fun testPutPayloadSerialization() {
        val put = PutConfigPayload(yaml = "orientation: landscape\n", revision = "abc123")
        val encoded = json.encodeToString(put)
        assertTrue(encoded.contains("\"revision\":\"abc123\""))
        assertTrue(encoded.contains("\"yaml\":\"orientation: landscape\\n\""))
    }

    @Test
    fun testPatchPayloadSerialization() {
        val patch = PatchConfigPayload(
            revision = "abc123",
            layout = "landscape",
            row = 0,
            button = 1,
            changes = PatchConfigChanges(label = "New Label", weight = 150.0)
        )
        val encoded = json.encodeToString(patch)
        assertTrue(encoded.contains("\"revision\":\"abc123\""))
        assertTrue(encoded.contains("\"layout\":\"landscape\""))
        assertTrue(encoded.contains("\"label\":\"New Label\""))
    }

    @Test
    fun testStaleRevisionPrompt() {
        val conflict = HttpJsonResponse(
            statusCode = 409,
            body = "configuration changed on disk; copy your edits and reload",
        )
        assertEquals(STALE_REVISION_PROMPT, staleRevisionPrompt(conflict))
    }
}
