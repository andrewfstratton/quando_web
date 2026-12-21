package dev.quando.client.model

import kotlin.test.Test
import kotlin.test.assertEquals

class LayoutResolutionTest {
    @Test
    fun testExplicitPortrait() {
        val config = Config(
            touch = View(
                portrait = Layout(listOf(Row(listOf(Button(label = "P"))))),
                landscape = Layout(listOf(Row(listOf(Button(label = "L")))))
            )
        )
        val (name, _) = resolveLayout(config, view = "touch", detectedOrientation = "landscape")
        assertEquals("touch.landscape", name)
    }

    @Test
    fun testExplicitPortraitFallback() {
        val config = Config(
            touch = View(
                portrait = Layout(emptyList()),
                landscape = Layout(listOf(Row(listOf(Button(label = "L")))))
            )
        )
        val (name, _) = resolveLayout(config, view = "touch", detectedOrientation = "portrait")
        assertEquals("touch.landscape", name)
    }

    @Test
    fun testGamepadLayoutModel() {
        val config = Config(
            gamepad = View(
                landscape = Layout(listOf(Row(listOf(Button(label = "G")))))
            )
        )
        val (name, layout) = resolveLayout(config, view = "gamepad", detectedOrientation = "landscape")
        assertEquals("gamepad.landscape", name)
        assertEquals("G", layout.rows[0].buttons[0].label)
    }
}
