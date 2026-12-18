package dev.quando.client.gamepad

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GamepadMappingTest {
    @Test
    fun testStandard17ButtonMappingRoundTrip() {
        assertEquals(17, STANDARD_GAMEPAD_BUTTONS.size)
        for ((index, name) in STANDARD_GAMEPAD_BUTTONS.withIndex()) {
            assertEquals(index, resolveGamepadButtonIndex(name))
            assertEquals(name, resolveGamepadButtonName(index))
        }
    }

    @Test
    fun testUnknownButtonResolution() {
        assertEquals(-1, resolveGamepadButtonIndex("Unknown"))
        assertNull(resolveGamepadButtonName(99))
    }
}
