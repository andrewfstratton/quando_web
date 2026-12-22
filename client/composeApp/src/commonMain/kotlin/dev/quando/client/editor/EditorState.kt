package dev.quando.client.editor

import dev.quando.client.model.Button
import dev.quando.client.model.Config
import kotlinx.serialization.Serializable

@Serializable
sealed interface EditorSelection {
    @Serializable
    data class ButtonSelection(val layout: String, val row: Int, val button: Int) : EditorSelection
    @Serializable
    data class RowSelection(val layout: String, val row: Int) : EditorSelection
}

/**
 * A single undoable history entry, mirroring the legacy snapshot shape in
 * `web/js/grid.js` (`{yaml, config, revision, selectedRow, selectedButton, layout}`).
 *
 * The PUT response only carries `{revision, file}`, so the snapshot must capture
 * config and selection locally in order to restore them on undo/redo. [layout] is
 * the active layout *name* (e.g. `"touch.landscape"`), matching the legacy
 * `selectedLayout`, so it can be assigned back to [EditorState.activeLayoutName].
 */
@Serializable
data class EditorSnapshotForUndo(
    val yaml: String,
    val config: Config,
    val revision: String,
    val selection: EditorSelection?,
    val layout: String
)

data class EditorState(
    val config: Config = Config(),
    val activeLayoutName: String = "touch.landscape",
    val selection: EditorSelection? = null,
    val clipboardButton: Button? = null,
    val yaml: String = "",
    val revision: String = "",
    val file: String = "",
    val undoStack: List<EditorSnapshotForUndo> = emptyList(),
    val redoStack: List<EditorSnapshotForUndo> = emptyList()
)
