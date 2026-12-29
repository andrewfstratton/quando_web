package dev.quando.client.editor

import dev.quando.client.model.Config

data class EditorSnapshotState(
    val yaml: String,
    val config: Config,
    val revision: Int
)

class EditorHistory(
    initialState: EditorSnapshotState,
    private val maxCapacity: Int = 50
) {
    private val undoStack = mutableListOf<EditorSnapshotState>().apply { add(initialState) }
    private val redoStack = mutableListOf<EditorSnapshotState>()

    val canUndo: Boolean get() = undoStack.size > 1
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun current(): EditorSnapshotState = undoStack.last()

    fun push(state: EditorSnapshotState) {
        if (state == current()) return
        undoStack.add(state)
        if (undoStack.size > maxCapacity) {
            undoStack.removeAt(0)
        }
        redoStack.clear()
    }

    fun undo(): EditorSnapshotState? {
        if (!canUndo) return null
        val current = undoStack.removeAt(undoStack.size - 1)
        redoStack.add(current)
        return undoStack.last()
    }

    fun redo(): EditorSnapshotState? {
        if (!canRedo) return null
        val next = redoStack.removeAt(redoStack.size - 1)
        undoStack.add(next)
        return next
    }
}
