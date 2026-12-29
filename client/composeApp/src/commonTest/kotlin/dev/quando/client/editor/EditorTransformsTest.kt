package dev.quando.client.editor

import dev.quando.client.model.Action
import dev.quando.client.model.Button
import dev.quando.client.model.Config
import dev.quando.client.model.Layout
import dev.quando.client.model.Row
import dev.quando.client.model.View
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class EditorTransformsTest {
    @Test
    fun testActivateComponentSelectsThenReopens() {
        val config = Config(
            touch = View(landscape = Layout(listOf(Row(listOf(Button(label = "A"), Button(label = "B"))))))
        )
        val state = EditorState(config = config, activeLayoutName = "touch.landscape")

        val (first, firstReopen) = state.activateComponent(
            EditorSelection.ButtonSelection("touch.landscape", 0, 0)
        )
        assertFalse(firstReopen)
        assertEquals(EditorSelection.ButtonSelection("touch.landscape", 0, 0), first.selection)

        val (second, secondReopen) = first.activateComponent(
            EditorSelection.ButtonSelection("touch.landscape", 0, 0)
        )
        assertTrue(secondReopen)

        val (other, otherReopen) = second.activateComponent(
            EditorSelection.ButtonSelection("touch.landscape", 0, 1)
        )
        assertFalse(otherReopen)
        assertEquals(EditorSelection.ButtonSelection("touch.landscape", 0, 1), other.selection)
    }

    @Test
    fun testSelectedComponentAndPosition() {
        val config = Config(
            touch = View(landscape = Layout(listOf(Row(listOf(Button(label = "A"), Button(label = "B"))))))
        )
        val state = EditorState(config = config, activeLayoutName = "touch.landscape")
        assertNull(state.selectedComponent())
        assertNull(state.selectedPosition())

        val selected = state.select(EditorSelection.ButtonSelection("touch.landscape", 0, 1))
        val (row, button) = assertNotNull(selected.selectedComponent())
        assertEquals("B", button.label)
        assertEquals(1, row.buttons.size - 1)
        assertEquals(0 to 1, selected.selectedPosition())

        val rowSelected = state.select(EditorSelection.RowSelection("touch.landscape", 0))
        assertEquals(0 to 0, rowSelected.selectedPosition())
    }

    @Test
    fun testComputeMovedPositionAdjacentSwap() {
        val rows = listOf(Row(listOf(Button(label = "A"), Button(label = "B"), Button(label = "C"))))
        val moved = computeMovedPosition(rows, sourceRow = 0, sourceButton = 0, targetRow = 0, targetButton = 1, position = "right")
        assertEquals(MovedPosition(row = 0, button = 1), moved)

        val reverse = computeMovedPosition(rows, sourceRow = 0, sourceButton = 1, targetRow = 0, targetButton = 0, position = "left")
        assertEquals(MovedPosition(row = 0, button = 0), reverse)
    }

    @Test
    fun testComputeMovedPositionCrossRowBottom() {
        val rows = listOf(
            Row(listOf(Button(label = "A"), Button(label = "B"))),
            Row(listOf(Button(label = "C"), Button(label = "D"))),
        )
        val moved = computeMovedPosition(rows, sourceRow = 0, sourceButton = 0, targetRow = 1, targetButton = 0, position = "bottom")
        assertEquals(MovedPosition(row = 1, button = 1), moved)
    }

    @Test
    fun testComputeMovedPositionSingleButtonRowRemoved() {
        val rows = listOf(
            Row(listOf(Button(label = "A"))),
            Row(listOf(Button(label = "B"), Button(label = "C"))),
        )
        val moved = computeMovedPosition(rows, sourceRow = 0, sourceButton = 0, targetRow = 1, targetButton = 1, position = "right")
        assertEquals(MovedPosition(row = 0, button = 2), moved)
    }
}
