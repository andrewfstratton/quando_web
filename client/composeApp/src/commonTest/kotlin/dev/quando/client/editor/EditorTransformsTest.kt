package dev.quando.client.editor

import dev.quando.client.model.Button
import dev.quando.client.model.Config
import dev.quando.client.model.Layout
import dev.quando.client.model.Row
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class EditorTransformsTest {
    @Test
    fun testSelectAndDeleteButton() {
        val config = Config(
            landscape = Layout(
                listOf(Row(listOf(Button(label = "A"), Button(label = "B"))))
            )
        )
        val state = EditorState(config = config, activeLayoutName = "landscape")
            .select(EditorSelection.ButtonSelection("landscape", 0, 0))
            .deleteSelected()

        val layout = state.activeLayout()
        assertEquals(1, layout.rows[0].buttons.size)
        assertEquals("B", layout.rows[0].buttons[0].label)
    }

    @Test
    fun testCopyAndPasteButton() {
        val config = Config(
            landscape = Layout(
                listOf(Row(listOf(Button(label = "A"))))
            )
        )
        val state = EditorState(config = config, activeLayoutName = "landscape")
            .select(EditorSelection.ButtonSelection("landscape", 0, 0))
            .copySelected()
            .pasteInto(0)

        val layout = state.activeLayout()
        assertEquals(2, layout.rows[0].buttons.size)
        assertEquals("A", layout.rows[0].buttons[1].label)
    }

    @Test
    fun testSetRowHeight() {
        val config = Config(
            landscape = Layout(
                listOf(Row(listOf(Button(label = "A")), weight = 100.0))
            )
        )
        val state = EditorState(config = config, activeLayoutName = "landscape")
            .setRowHeight(0, 250.0)

        val layout = state.activeLayout()
        assertEquals(250.0, layout.rows[0].weight)
    }
}
