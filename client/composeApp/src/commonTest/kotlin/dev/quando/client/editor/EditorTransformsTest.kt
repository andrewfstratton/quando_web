package dev.quando.client.editor

import dev.quando.client.model.Action
import dev.quando.client.model.Button
import dev.quando.client.model.Config
import dev.quando.client.model.Layout
import dev.quando.client.model.Row
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class EditorTransformsTest {
    private fun stateOf(vararg rows: Row, active: String = "landscape") = EditorState(
        config = Config(landscape = Layout(rows.toList())),
        activeLayoutName = active,
    )

    @Test
    fun testActivateComponentSelectsThenReopens() {
        val config = Config(
            landscape = Layout(listOf(Row(listOf(Button(label = "A"), Button(label = "B")))))
        )
        val state = EditorState(config = config, activeLayoutName = "landscape")

        val (first, firstReopen) = state.activateComponent(
            EditorSelection.ButtonSelection("landscape", 0, 0)
        )
        assertFalse(firstReopen)
        assertEquals(EditorSelection.ButtonSelection("landscape", 0, 0), first.selection)

        val (second, secondReopen) = first.activateComponent(
            EditorSelection.ButtonSelection("landscape", 0, 0)
        )
        assertTrue(secondReopen)

        val (other, otherReopen) = second.activateComponent(
            EditorSelection.ButtonSelection("landscape", 0, 1)
        )
        assertFalse(otherReopen)
        assertEquals(EditorSelection.ButtonSelection("landscape", 0, 1), other.selection)
    }

    @Test
    fun testSelectedComponentAndPosition() {
        val config = Config(
            landscape = Layout(listOf(Row(listOf(Button(label = "A"), Button(label = "B")))))
        )
        val state = EditorState(config = config, activeLayoutName = "landscape")
        assertNull(state.selectedComponent())
        assertNull(state.selectedPosition())

        val selected = state.select(EditorSelection.ButtonSelection("landscape", 0, 1))
        val (row, button) = assertNotNull(selected.selectedComponent())
        assertEquals("B", button.label)
        assertEquals(1, row.buttons.size - 1)
        assertEquals(0 to 1, selected.selectedPosition())

        val rowSelected = state.select(EditorSelection.RowSelection("landscape", 0))
        assertEquals(0 to 0, rowSelected.selectedPosition())
    }

    @Test
    fun testComputeMovedPositionAdjacentSwap() {
        // Adjacent swap: the moved component takes the target's former slot.
        val rows = listOf(Row(listOf(Button(label = "A"), Button(label = "B"), Button(label = "C"))))
        val moved = computeMovedPosition(rows, sourceRow = 0, sourceButton = 0, targetRow = 0, targetButton = 1, position = "right")
        assertEquals(MovedPosition(row = 0, button = 1), moved)

        // ... and in the reverse direction too.
        val reverse = computeMovedPosition(rows, sourceRow = 0, sourceButton = 1, targetRow = 0, targetButton = 0, position = "left")
        assertEquals(MovedPosition(row = 0, button = 0), reverse)
    }

    @Test
    fun testComputeMovedPositionCrossRowBottom() {
        // Cross-row "bottom" inserts after the target button. The server removes
        // A from row 0 and inserts it at row 1, button 1: [B] / [C, A, D].
        val rows = listOf(
            Row(listOf(Button(label = "A"), Button(label = "B"))),
            Row(listOf(Button(label = "C"), Button(label = "D"))),
        )
        val moved = computeMovedPosition(rows, sourceRow = 0, sourceButton = 0, targetRow = 1, targetButton = 0, position = "bottom")
        assertEquals(MovedPosition(row = 1, button = 1), moved)
    }

    @Test
    fun testComputeMovedPositionSingleButtonRowRemoved() {
        // A source row holding one button is removed; the target row index
        // shifts down when the source row was above it. Server: [B, C, A].
        val rows = listOf(
            Row(listOf(Button(label = "A"))),
            Row(listOf(Button(label = "B"), Button(label = "C"))),
        )
        val moved = computeMovedPosition(rows, sourceRow = 0, sourceButton = 0, targetRow = 1, targetButton = 1, position = "right")
        assertEquals(MovedPosition(row = 0, button = 2), moved)
    }

    @Test
    fun testComputeMovedPositionLeftAndTopLandBeforeTarget() {
        val rows = listOf(Row(listOf(Button(label = "A"), Button(label = "B"), Button(label = "C"))))
        // "left" inserts before the target: server result [C, A, B].
        val left = computeMovedPosition(rows, sourceRow = 0, sourceButton = 2, targetRow = 0, targetButton = 0, position = "left")
        assertEquals(MovedPosition(row = 0, button = 0), left)
        // Same-row "bottom" falls through to the server's "right" branch.
        val bottom = computeMovedPosition(rows, sourceRow = 0, sourceButton = 2, targetRow = 0, targetButton = 0, position = "bottom")
        assertEquals(MovedPosition(row = 0, button = 1), bottom)
    }

    @Test
    fun testInsertRowPlaceholder() {
        val state = stateOf(Row(listOf(Button(label = "A"))))
        val (inserted, anchor) = insertNewComponent(state, EditorInsertTarget.Row("landscape", 0, "before"))

        assertEquals(2, inserted.activeLayout().rows.size)
        val placeholderRow = inserted.activeLayout().rows[0]
        assertEquals(1, placeholderRow.buttons.size)
        assertEquals("label", placeholderRow.buttons[0].kind)
        assertEquals("", placeholderRow.buttons[0].label)
        assertEquals(EditorSelection.ButtonSelection("landscape", 0, 0), inserted.selection)

        assertEquals(EditorInsertAnchor("landscape", "row", 0, 0, "before"), anchor)
    }

    @Test
    fun testInsertRowIntoEmptyLayout() {
        val state = stateOf()
        val (inserted, anchor) = insertNewComponent(state, EditorInsertTarget.Row("landscape", 0, "before"))
        assertEquals(1, inserted.activeLayout().rows.size)
        assertEquals("label", inserted.activeLayout().rows[0].buttons[0].kind)
        assertEquals(EditorInsertAnchor("landscape", "row", 0, 0, "before"), anchor)
    }

    @Test
    fun testInsertButtonPlaceholder() {
        val state = stateOf(Row(listOf(Button(label = "A"), Button(label = "B"))))

        val (after, afterAnchor) = insertNewComponent(
            state,
            EditorInsertTarget.Button("landscape", 0, 0, "after"),
        )
        val buttons = after.activeLayout().rows[0].buttons
        assertEquals(3, buttons.size)
        assertEquals("New button", buttons[1].label)
        assertEquals("#3498db", buttons[1].color)
        assertEquals(Action(type = "key", keys = emptyList()), buttons[1].action)
        assertEquals(EditorSelection.ButtonSelection("landscape", 0, 1), after.selection)
        assertEquals(EditorInsertAnchor("landscape", "button", 0, 0, "after"), afterAnchor)

        val (before, beforeAnchor) = insertNewComponent(
            state,
            EditorInsertTarget.Button("landscape", 0, 1, "before"),
        )
        val beforeButtons = before.activeLayout().rows[0].buttons
        assertEquals(3, beforeButtons.size)
        assertEquals("New button", beforeButtons[1].label)
        assertEquals(EditorSelection.ButtonSelection("landscape", 0, 1), before.selection)
        assertEquals(EditorInsertAnchor("landscape", "button", 0, 1, "before"), beforeAnchor)
    }

    @Test
    fun testComponentChangesForPasteDefaults() {
        val changes = componentChangesForPaste(Button(label = "A", color = "#111111"))
        assertEquals("button", changes.kind)
        assertEquals("A", changes.label)
        assertEquals("#111111", changes.color)
        assertNull(changes.weight)
        assertNull(changes.gamepadInput)
        assertNotNull(changes.action)
        assertEquals("key", changes.action.type)
        assertNull(changes.action.keys)
        assertNull(changes.action.text)
    }

    @Test
    fun testComponentChangesForPasteLabelAndGameButton() {
        val labelChanges = componentChangesForPaste(Button(kind = "label", label = "", color = ""))
        assertEquals("label", labelChanges.kind)
        assertEquals("", labelChanges.label)
        assertEquals("", labelChanges.color)
        assertNull(labelChanges.action)

        val gameChanges = componentChangesForPaste(
            Button(kind = "game_button", label = "ignored", gamepadInput = "BtnA")
        )
        assertEquals("game_button", gameChanges.kind)
        assertEquals("BtnA", gameChanges.gamepadInput)
        assertNull(gameChanges.label)
        assertEquals("#3498db", gameChanges.color)
        assertNotNull(gameChanges.action)
        assertEquals("key", gameChanges.action.type)
    }

    @Test
    fun testComponentChangesForPasteTypeActionAndWeight() {
        val changes = componentChangesForPaste(
            Button(
                action = Action(type = "type", text = "hello"),
                weight = 150.0,
            )
        )
        assertNotNull(changes.action)
        assertEquals("type", changes.action.type)
        assertEquals("hello", changes.action.text)
        assertEquals(150.0, changes.weight)
    }

    @Test
    fun testPlanPasteEmptyLayout() {
        val plan = planPaste(stateOf(), Button(label = "A"))
        assertNotNull(plan)
        assertEquals(PasteTarget.InsertRow("landscape", 0, "before"), plan.target)
        assertEquals(EditorSelection.ButtonSelection("landscape", 0, 0), plan.nextSelection)
        assertEquals(EditorSelection.ButtonSelection("landscape", 0, 0), plan.undoSelection)
    }

    @Test
    fun testPlanPasteEmptyButtonRow() {
        val state = stateOf(
            Row(listOf(Button(label = "A"))),
            Row(emptyList()),
        ).select(EditorSelection.ButtonSelection("landscape", 1, 0))

        val plan = planPaste(state, Button(label = "A"))
        assertNotNull(plan)
        assertEquals(PasteTarget.InsertRow("landscape", 1, "after"), plan.target)
        assertEquals(EditorSelection.ButtonSelection("landscape", 2, 0), plan.nextSelection)
        assertEquals(EditorSelection.ButtonSelection("landscape", 1, 0), plan.undoSelection)
    }

    @Test
    fun testPlanPasteButtonAndClamping() {
        val state = stateOf(
            Row(listOf(Button(label = "A"), Button(label = "B"), Button(label = "C"))),
        ).select(EditorSelection.ButtonSelection("landscape", 5, 9))

        val plan = planPaste(state, Button(label = "A"))
        assertNotNull(plan)
        // Out-of-range selection clamps to the last row/button.
        assertEquals(PasteTarget.InsertButton("landscape", 0, 2, "after"), plan.target)
        assertEquals(EditorSelection.ButtonSelection("landscape", 0, 3), plan.nextSelection)
        assertEquals(EditorSelection.ButtonSelection("landscape", 0, 2), plan.undoSelection)
    }

    @Test
    fun testPlanPasteWithoutClipboard() {
        assertNull(planPaste(stateOf(), null))
    }

    @Test
    fun testUndoRedoBookkeeping() {
        val entry = EditorSnapshotForUndo("yaml-1", Config(), "rev-1", null, "landscape")
        val current = EditorSnapshotForUndo("yaml-2", Config(), "rev-2", null, "landscape")

        val withUndo = stateOf().copy(redoStack = listOf(current)).pushUndo(entry)
        assertEquals(listOf(entry), withUndo.undoStack)
        assertTrue(withUndo.redoStack.isEmpty())

        val (undone, popped) = withUndo.beginUndo(current)
        assertEquals(entry, popped)
        assertTrue(undone.undoStack.isEmpty())
        assertEquals(listOf(current), undone.redoStack)

        val rolledBack = undone.rollbackUndo()
        assertEquals(listOf(current), rolledBack.undoStack)
        assertTrue(rolledBack.redoStack.isEmpty())

        val (redone, redoneEntry) = undone.beginRedo(current)
        assertEquals(current, redoneEntry)
        assertEquals(listOf(current), redone.undoStack)
        assertTrue(redone.redoStack.isEmpty())

        val redoRolledBack = redone.rollbackRedo()
        assertTrue(redoRolledBack.undoStack.isEmpty())
        assertEquals(listOf(current), redoRolledBack.redoStack)
    }

    @Test
    fun testUndoRedoOnEmptyStackIsNoop() {
        val state = stateOf()
        val current = EditorSnapshotForUndo("yaml", Config(), "rev", null, "landscape")

        val (unchangedUndo, undoEntry) = state.beginUndo(current)
        assertSame(state, unchangedUndo)
        assertEquals(current, undoEntry)

        val (unchangedRedo, redoEntry) = state.beginRedo(current)
        assertSame(state, unchangedRedo)
        assertEquals(current, redoEntry)

        assertSame(state, state.rollbackUndo())
        assertSame(state, state.rollbackRedo())
    }

    @Test
    fun testApplyRestoredSnapshot() {
        val restored = Config(landscape = Layout(listOf(Row(listOf(Button(label = "X"))))))
        val entry = EditorSnapshotForUndo(
            yaml = "yaml",
            config = restored,
            revision = "rev-old",
            selection = EditorSelection.ButtonSelection("landscape", 0, 0),
            layout = "landscape",
        )
        val state = stateOf(Row(listOf(Button(label = "Y"))))
            .select(EditorSelection.ButtonSelection("landscape", 0, 0))
            .copy(revision = "rev-current")

        val applied = state.applyRestoredSnapshot(entry, revision = "rev-new")
        assertEquals(restored, applied.config)
        assertEquals("rev-new", applied.revision)
        assertEquals(EditorSelection.ButtonSelection("landscape", 0, 0), applied.selection)

        val withoutSelection = state.applyRestoredSnapshot(entry.copy(selection = null), revision = "rev-new")
        assertEquals(restored, withoutSelection.config)
        assertEquals("rev-new", withoutSelection.revision)
        // Selection and layout stay untouched when the entry carries none.
        assertEquals(EditorSelection.ButtonSelection("landscape", 0, 0), withoutSelection.selection)
        assertEquals("landscape", withoutSelection.activeLayoutName)
    }

    @Test
    fun testClampSelectionAfterDelete() {
        val empty = clampSelectionAfterDelete("landscape", emptyList(), 3, 2)
        assertEquals(EditorSelection.ButtonSelection("landscape", 0, 0), empty)

        val rows = listOf(
            Row(listOf(Button(label = "A"), Button(label = "B"))),
            Row(listOf(Button(label = "C"))),
        )
        assertEquals(
            EditorSelection.ButtonSelection("landscape", 1, 0),
            clampSelectionAfterDelete("landscape", rows, 1, 0),
        )
        assertEquals(
            EditorSelection.ButtonSelection("landscape", 0, 1),
            clampSelectionAfterDelete("landscape", rows, 0, 5),
        )
        assertEquals(
            EditorSelection.ButtonSelection("landscape", 1, 0),
            clampSelectionAfterDelete("landscape", rows, 7, 5),
        )
    }

    @Test
    fun testComputeDropPositionMirrorsLegacyThresholds() {
        // Top band: relY < 0.08 wins regardless of the horizontal half.
        assertEquals(DropPosition.Top, computeDropPosition(0.1f, 0.05f))
        assertEquals(DropPosition.Top, computeDropPosition(0.9f, 0.079f))
        // Bottom band: relY > 0.92.
        assertEquals(DropPosition.Bottom, computeDropPosition(0.2f, 0.95f))
        assertEquals(DropPosition.Bottom, computeDropPosition(0.8f, 0.99f))
        // Middle band: left half drops before, right half after.
        assertEquals(DropPosition.Left, computeDropPosition(0.49f, 0.5f))
        assertEquals(DropPosition.Right, computeDropPosition(0.5f, 0.5f))
        assertEquals(DropPosition.Left, computeDropPosition(0.0f, 0.5f))
        assertEquals(DropPosition.Right, computeDropPosition(1.0f, 0.5f))
        // Band boundaries are exclusive, matching the legacy strict comparisons.
        assertEquals(DropPosition.Right, computeDropPosition(0.5f, 0.08f))
        assertEquals(DropPosition.Right, computeDropPosition(0.5f, 0.92f))
    }
}