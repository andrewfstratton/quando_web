package dev.quando.client.editor

import dev.quando.client.model.Button
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PersistedEditorState(
    val file: String = "quando.yaml",
    val isEditMode: Boolean = false,
    val activeLayoutName: String = "touch.landscape",
    val selection: EditorSelection? = null,
    val clipboardButton: Button? = null,
    val undoStack: List<EditorSnapshotForUndo> = emptyList(),
    val redoStack: List<EditorSnapshotForUndo> = emptyList()
)

object EditorStatePersistence {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun parse(raw: String): PersistedEditorState {
        if (raw.isBlank()) return PersistedEditorState()
        return try {
            json.decodeFromString(raw)
        } catch (_: Exception) {
            PersistedEditorState()
        }
    }

    fun format(state: PersistedEditorState): String {
        return try {
            json.encodeToString(state)
        } catch (_: Exception) {
            ""
        }
    }
}

fun EditorState.toPersistedState(isEditMode: Boolean): PersistedEditorState {
    return PersistedEditorState(
        file = file.ifEmpty { "quando.yaml" },
        isEditMode = isEditMode,
        activeLayoutName = activeLayoutName,
        selection = selection,
        clipboardButton = clipboardButton,
        undoStack = undoStack,
        redoStack = redoStack
    )
}

fun EditorState.applyPersistedState(persisted: PersistedEditorState): EditorState {
    val validSelection = when (val sel = persisted.selection) {
        is EditorSelection.ButtonSelection -> {
            val (viewName, orientationName) = parseLayoutName(sel.layout)
            val view = if (viewName == "gamepad") config.gamepad else config.touch
            val layout = if (orientationName == "portrait") view.portrait else view.landscape
            if (sel.row in layout.rows.indices && sel.button in layout.rows[sel.row].buttons.indices) {
                sel
            } else null
        }
        is EditorSelection.RowSelection -> {
            val (viewName, orientationName) = parseLayoutName(sel.layout)
            val view = if (viewName == "gamepad") config.gamepad else config.touch
            val layout = if (orientationName == "portrait") view.portrait else view.landscape
            if (sel.row in layout.rows.indices) {
                sel
            } else null
        }
        null -> null
    }

    return this.copy(
        file = persisted.file.ifEmpty { file.ifEmpty { "quando.yaml" } },
        activeLayoutName = persisted.activeLayoutName.ifEmpty { activeLayoutName },
        selection = validSelection,
        clipboardButton = persisted.clipboardButton,
        undoStack = persisted.undoStack,
        redoStack = persisted.redoStack
    )
}
