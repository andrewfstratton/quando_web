package dev.quando.client.editor

import dev.quando.client.model.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EditorHistoryTest {
    @Test
    fun testUndoRedoFlow() {
        val state1 = EditorSnapshotState("yaml1", Config(), 1)
        val state2 = EditorSnapshotState("yaml2", Config(), 2)
        val state3 = EditorSnapshotState("yaml3", Config(), 3)

        val history = EditorHistory(state1)
        assertEquals(state1, history.current())
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)

        history.push(state2)
        assertTrue(history.canUndo)
        assertFalse(history.canRedo)
        assertEquals(state2, history.current())

        history.push(state3)
        assertEquals(state3, history.current())

        val undone1 = history.undo()
        assertNotNull(undone1)
        assertEquals(state2, undone1)
        assertEquals(state2, history.current())
        assertTrue(history.canRedo)

        val undone2 = history.undo()
        assertNotNull(undone2)
        assertEquals(state1, undone2)
        assertFalse(history.canUndo)

        val redone1 = history.redo()
        assertNotNull(redone1)
        assertEquals(state2, redone1)
        assertTrue(history.canUndo)
        assertTrue(history.canRedo)
    }
}
