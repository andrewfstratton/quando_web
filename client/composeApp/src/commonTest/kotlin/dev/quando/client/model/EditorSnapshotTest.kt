package dev.quando.client.model

import kotlin.test.Test
import kotlin.test.assertEquals

class EditorSnapshotTest {
    @Test
    fun testDecodeEditorSnapshot() {
        val jsonInput = """
            {
                "yaml": "orientation: landscape\n",
                "revision": 3,
                "file": "config.yaml",
                "config": {
                    "orientation": "landscape",
                    "landscape": {
                        "rows": []
                    }
                }
            }
        """.trimIndent()

        val snapshot = EditorSnapshotJson.decode(jsonInput)
        assertEquals("orientation: landscape\n", snapshot.yaml)
        assertEquals(3, snapshot.revision)
        assertEquals("config.yaml", snapshot.file)
        assertEquals("landscape", snapshot.config.orientation)
    }
}
