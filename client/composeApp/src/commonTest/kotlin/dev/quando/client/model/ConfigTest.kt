package dev.quando.client.model

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class ConfigTest {
    @Test
    fun testConfigJsonRoundTrip() {
        val jsonString = """
            {
              "touch": {
                "landscape": {
                  "rows": [
                    {
                      "weight": 100.0,
                      "buttons": [
                        {
                          "kind": "button",
                          "label": "Test",
                          "color": "#3498db",
                          "gamepad_input": "A",
                          "weight": 100.0,
                          "action": {
                            "type": "key",
                            "keys": ["Ctrl", "a"],
                            "text": ""
                          }
                        }
                      ]
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val json = Json { ignoreUnknownKeys = true }
        val config = json.decodeFromString<Config>(jsonString)

        assertEquals(1, config.touch.landscape.rows.size)
        val button = config.touch.landscape.rows[0].buttons[0]
        assertEquals("Test", button.label)
        assertEquals("#3498db", button.color)
        assertEquals("A", button.gamepadInput)
        assertEquals("key", button.action.type)
        assertEquals(listOf("Ctrl", "a"), button.action.keys)

        val encoded = json.encodeToString(Config.serializer(), config)
        val decodedAgain = json.decodeFromString<Config>(encoded)
        assertEquals(config, decodedAgain)
    }
}
