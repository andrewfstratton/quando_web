package dev.quando.client.editor

import dev.quando.client.model.Action
import dev.quando.client.model.Button
import dev.quando.client.model.Config
import dev.quando.client.model.Layout
import dev.quando.client.model.Row
import dev.quando.client.model.View
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EditorStatePersistenceTest {

    @Test
    fun emptyOrInvalidStringParsesToDefaultPersistedState() {
        val empty = EditorStatePersistence.parse("")
        assertEquals("quando.yaml", empty.file)
        assertEquals(false, empty.isEditMode)
        assertEquals("touch.landscape", empty.activeLayoutName)
        assertNull(empty.selection)
        assertNull(empty.clipboardButton)
        assertEquals(emptyList(), empty.undoStack)

        val invalid = EditorStatePersistence.parse("{ invalid json }")
        assertEquals("quando.yaml", invalid.file)
        assertEquals(false, invalid.isEditMode)
    }

    @Test
    fun roundTripSerializationPreservesAllFields() {
        val button = Button(label = "Play", color = "#123456", action = Action(type = "key", keys = listOf("Space")))
        val undoSnapshot = EditorSnapshotForUndo(
            yaml = "touch:\n  landscape:\n    rows: []\n",
            config = Config(touch = View(landscape = Layout(listOf(Row(listOf(button)))))),
            revision = "rev1",
            selection = EditorSelection.ButtonSelection("touch.landscape", 0, 0),
            layout = "touch.landscape"
        )
        val original = PersistedEditorState(
            file = "game.yaml",
            isEditMode = true,
            activeLayoutName = "gamepad.portrait",
            selection = EditorSelection.ButtonSelection("gamepad.portrait", 1, 2),
            clipboardButton = button,
            undoStack = listOf(undoSnapshot),
            redoStack = emptyList()
        )

        val formatted = EditorStatePersistence.format(original)
        val restored = EditorStatePersistence.parse(formatted)

        assertEquals("game.yaml", restored.file)
        assertEquals(true, restored.isEditMode)
        assertEquals("gamepad.portrait", restored.activeLayoutName)
        assertEquals(EditorSelection.ButtonSelection("gamepad.portrait", 1, 2), restored.selection)
        assertEquals(button, restored.clipboardButton)
        assertEquals(1, restored.undoStack.size)
        assertEquals("rev1", restored.undoStack[0].revision)
    }

    @Test
    fun rowSelectionSerializesAndDeserializesCorrectly() {
        val original = PersistedEditorState(
            selection = EditorSelection.RowSelection("touch.landscape", 3)
        )
        val formatted = EditorStatePersistence.format(original)
        val restored = EditorStatePersistence.parse(formatted)
        assertEquals(EditorSelection.RowSelection("touch.landscape", 3), restored.selection)
    }

    @Test
    fun invalidSelectionInConfigIsClearedGracefully() {
        val button = Button(label = "Key")
        val config = Config(touch = View(landscape = Layout(listOf(Row(listOf(button))))))
        val initialEditorState = EditorState(config = config)

        val persistedOutofBoundsRow = PersistedEditorState(
            selection = EditorSelection.ButtonSelection("touch.landscape", 5, 0)
        )
        val restoredState = initialEditorState.applyPersistedState(persistedOutofBoundsRow)
        assertNull(restoredState.selection)

        val persistedOutOfBoundsButton = PersistedEditorState(
            selection = EditorSelection.ButtonSelection("touch.landscape", 0, 99)
        )
        val restoredState2 = initialEditorState.applyPersistedState(persistedOutOfBoundsButton)
        assertNull(restoredState2.selection)
    }

    @Test
    fun validSelectionInConfigIsPreserved() {
        val button = Button(label = "Key")
        val config = Config(touch = View(landscape = Layout(listOf(Row(listOf(button))))))
        val initialEditorState = EditorState(config = config)

        val persistedValid = PersistedEditorState(
            selection = EditorSelection.ButtonSelection("touch.landscape", 0, 0)
        )
        val restoredState = initialEditorState.applyPersistedState(persistedValid)
        assertEquals(EditorSelection.ButtonSelection("touch.landscape", 0, 0), restoredState.selection)
    }
}
