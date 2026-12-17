package dev.quando.client.model

import kotlin.test.Test
import kotlin.test.assertEquals

class LayoutResolutionTest {
    @Test
    fun testExplicitPortrait() {
        val config = Config(
            orientation = "portrait",
            portrait = Layout(listOf(Row(listOf(Button(label = "P"))))),
            landscape = Layout(listOf(Row(listOf(Button(label = "L")))))
        )
        val (name, _) = resolveLayout(config, detectedOrientation = "landscape")
        assertEquals("portrait", name)
    }

    @Test
    fun testExplicitPortraitFallback() {
        val config = Config(
            orientation = "portrait",
            portrait = Layout(emptyList()),
            landscape = Layout(listOf(Row(listOf(Button(label = "L")))))
        )
        val (name, _) = resolveLayout(config, detectedOrientation = "portrait")
        assertEquals("landscape", name)
    }

    @Test
    fun testExplicitLandscape() {
        val config = Config(
            orientation = "landscape",
            portrait = Layout(listOf(Row(listOf(Button(label = "P"))))),
            landscape = Layout(listOf(Row(listOf(Button(label = "L")))))
        )
        val (name, _) = resolveLayout(config, detectedOrientation = "portrait")
        assertEquals("landscape", name)
    }

    @Test
    fun testAutoOrientationPreferred() {
        val config = Config(
            orientation = "auto",
            portrait = Layout(listOf(Row(listOf(Button(label = "P"))))),
            landscape = Layout(listOf(Row(listOf(Button(label = "L")))))
        )
        val (namePortrait, _) = resolveLayout(config, detectedOrientation = "portrait")
        assertEquals("portrait", namePortrait)

        val (nameLandscape, _) = resolveLayout(config, detectedOrientation = "landscape")
        assertEquals("landscape", nameLandscape)
    }

    @Test
    fun testAutoOrientationFallback() {
        // Preferred is portrait (detected), but portrait has no rows. Should fall back to landscape.
        val config = Config(
            orientation = "auto",
            portrait = Layout(emptyList()),
            landscape = Layout(listOf(Row(listOf(Button(label = "L")))))
        )
        val (name, _) = resolveLayout(config, detectedOrientation = "portrait")
        assertEquals("landscape", name)
    }

    @Test
    fun testGamepadLayoutModel() {
        val config = Config(
            orientation = "landscape",
            landscape = Layout(listOf(Row(listOf(Button(label = "L"))))),
            gamepad = Layout(listOf(Row(listOf(Button(label = "G")))))
        )
        val (name, layout) = resolveLayout(config, forceGamepad = true)
        assertEquals("gamepad", name)
        assertEquals("G", layout.rows[0].buttons[0].label)
    }
}
