package dev.quando.client.gamepad

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GamepadNormalizerTest {
    @Test
    fun testStandardMappingAndHysteresis() {
        val normalizer = GamepadNormalizer()

        // Press button 0 (A) and trigger 6 (L2) with value 0.6
        val buttons = MutableList(17) { false }.apply {
            this[0] = true
        }
        val values = MutableList(17) { 0.0 }.apply {
            this[6] = 0.6
        }
        val (pressed, released) = normalizer.normalize(0, "standard", "Xbox Controller", buttons, values, emptyList())

        assertTrue("A" in pressed)
        assertTrue("L2" in pressed)

        // Release button 0, lower L2 value to 0.3 (within release hysteresis threshold <= 0.35)
        buttons[0] = false
        values[6] = 0.3
        val (pressed2, released2) = normalizer.normalize(0, "standard", "Xbox Controller", buttons, values, emptyList())

        assertTrue("A" in released2)
        assertTrue("L2" in released2)
    }

    @Test
    fun testAndroidAxisDPadFallback() {
        val normalizer = GamepadNormalizer()
        val buttons = List(17) { false }
        val values = List(17) { 0.0 }
        val axes = listOf(0.0, -0.9) // Axis 1 negative -> Up

        val (pressed, _) = normalizer.normalize(0, "", "Generic Gamepad", buttons, values, axes)
        assertTrue("Up" in pressed)
    }

    @Test
    fun testNativeEventNormalization() {
        assertEquals("A", GamepadNormalizer.normalizeNativeEvent("android", 96))
        assertEquals("Home", GamepadNormalizer.normalizeNativeEvent("android", 82))
        assertEquals("Up", GamepadNormalizer.normalizeNativeEvent("android", 19))
    }
}
