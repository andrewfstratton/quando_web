package dev.quando.client.model

import kotlin.test.Test
import kotlin.test.assertEquals

class EditorSnapshotTest {
    @Test
    fun testDecodeEditorSnapshot() {
        val jsonInput = """
            {
                "yaml": "touch:\n  landscape:\n    rows: []\n",
                "revision": "abc123",
                "file": "quando.yaml",
                "config": {
                    "touch": {
                        "landscape": {
                            "rows": []
                        }
                    }
                }
            }
        """.trimIndent()

        val snapshot = EditorSnapshotJson.decode(jsonInput)
        assertEquals("touch:\n  landscape:\n    rows: []\n", snapshot.yaml)
        assertEquals("abc123", snapshot.revision)
        assertEquals("quando.yaml", snapshot.file)
        assertEquals(emptyList(), snapshot.config.touch.landscape.rows)
    }
}
