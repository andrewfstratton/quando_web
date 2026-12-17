package dev.quando.client.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConfigJsonTest {

    @Test
    fun decodesConfigWithNullSlicesFromGo() {
        // The Go server marshals nil slices as null: keys/rows/buttons.
        val text = """
            {
              "orientation": "landscape",
              "portrait": { "rows": null },
              "landscape": {
                "rows": [
                  { "buttons": null, "weight": 2 },
                  { "buttons": [
                    { "kind": "button", "label": "A", "color": "red",
                      "action": { "type": "key", "keys": null, "text": "" },
                      "weight": 1 }
                  ] }
                ]
              },
              "gamepad": null
            }
        """

        val config = ConfigJson.decode(text)

        assertEquals("landscape", config.orientation)
        assertEquals(emptyList(), config.portrait.rows)
        assertEquals(2, config.landscape.rows.size)
        assertEquals(emptyList(), config.landscape.rows[0].buttons)
        assertEquals(2.0, config.landscape.rows[0].weight)

        val button = config.landscape.rows[1].buttons[0]
        assertEquals("A", button.label)
        assertTrue(button.action.keys.isEmpty(), "null keys coerce to the empty-list default")
        assertEquals("key", button.action.type)
        assertNull(config.gamepad)
    }

    @Test
    fun decodesEmptyObjectWithAllDefaults() {
        val config = ConfigJson.decode("{}")

        assertEquals("landscape", config.orientation)
        assertEquals(emptyList(), config.portrait.rows)
        assertEquals(emptyList(), config.landscape.rows)
        assertNull(config.gamepad)
    }

    @Test
    fun ignoresUnknownKeys() {
        val config = ConfigJson.decode("""{"orientation":"portrait","future_field":42}""")

        assertEquals("portrait", config.orientation)
    }
}
