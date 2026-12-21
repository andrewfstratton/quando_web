package dev.quando.client.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ConfigJsonTest {

    @Test
    fun decodesConfigWithNullSlicesFromGo() {
        val text = """
            {
              "touch": {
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
                }
              },
              "gamepad": null
            }
        """

        val config = ConfigJson.decode(text)

        assertEquals(emptyList(), config.touch.portrait.rows)
        assertEquals(2, config.touch.landscape.rows.size)
        assertEquals(emptyList(), config.touch.landscape.rows[0].buttons)
        assertEquals(2.0, config.touch.landscape.rows[0].weight)

        val button = config.touch.landscape.rows[1].buttons[0]
        assertEquals("A", button.label)
        assertTrue(button.action.keys.isEmpty(), "null keys coerce to the empty-list default")
        assertEquals("key", button.action.type)
    }

    @Test
    fun decodesEmptyObjectWithAllDefaults() {
        val config = ConfigJson.decode("{}")

        assertEquals(emptyList(), config.touch.portrait.rows)
        assertEquals(emptyList(), config.touch.landscape.rows)
        assertEquals(emptyList(), config.gamepad.landscape.rows)
    }

    @Test
    fun ignoresUnknownKeys() {
        val config = ConfigJson.decode("""{"touch":{"portrait":{"rows":[]}},"future_field":42}""")

        assertEquals(emptyList(), config.touch.portrait.rows)
    }
}
