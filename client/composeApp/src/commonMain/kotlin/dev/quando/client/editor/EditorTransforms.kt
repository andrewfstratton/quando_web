package dev.quando.client.editor

import dev.quando.client.model.Button
import dev.quando.client.model.Config
import dev.quando.client.model.Layout
import dev.quando.client.model.Row

fun EditorState.select(selection: EditorSelection?): EditorState = copy(selection = selection)

fun EditorState.selectComponent(selection: EditorSelection.ButtonSelection): EditorState =
    copy(activeLayoutName = selection.layout, selection = selection)

fun EditorState.activateComponent(selection: EditorSelection.ButtonSelection): Pair<EditorState, Boolean> =
    selectComponent(selection) to (this.selection == selection)

fun EditorState.selectedComponent(): Pair<Row, Button>? {
    val selected = selection as? EditorSelection.ButtonSelection ?: return null
    val layout = when (selected.layout) {
        "portrait" -> config.portrait
        "landscape" -> config.landscape
        "gamepad" -> config.gamepad ?: return null
        else -> return null
    }
    val row = layout.rows.getOrNull(selected.row) ?: return null
    return row to (row.buttons.getOrNull(selected.button) ?: return null)
}

fun EditorState.deleteSelected(): EditorState {
    val sel = selection ?: return this
    val layout = activeLayout()
    val newRows = mutableListOf<Row>()
    for ((rIdx, row) in layout.rows.withIndex()) {
        when (sel) {
            is EditorSelection.RowSelection -> {
                if (sel.layout == activeLayoutName && sel.row == rIdx) continue
                newRows.add(row)
            }
            is EditorSelection.ButtonSelection -> {
                if (sel.layout == activeLayoutName && sel.row == rIdx) {
                    val newButtons = row.buttons.filterIndexed { bIdx, _ -> bIdx != sel.button }
                    newRows.add(row.copy(buttons = newButtons))
                } else {
                    newRows.add(row)
                }
            }
        }
    }
    return updateActiveLayout(Layout(newRows)).copy(selection = null)
}

fun EditorState.copySelected(): EditorState {
    val sel = selection ?: return this
    val layout = activeLayout()
    return when (sel) {
        is EditorSelection.RowSelection -> {
            val row = layout.rows.getOrNull(sel.row) ?: return this
            copy(clipboardRow = row, clipboardButton = null)
        }
        is EditorSelection.ButtonSelection -> {
            val row = layout.rows.getOrNull(sel.row) ?: return this
            val button = row.buttons.getOrNull(sel.button) ?: return this
            copy(clipboardButton = button, clipboardRow = null)
        }
    }
}

fun EditorState.cutSelected(): EditorState {
    val next = copySelected()
    return next.deleteSelected()
}

fun EditorState.pasteInto(targetRow: Int): EditorState {
    val layout = activeLayout()
    val row = layout.rows.getOrNull(targetRow) ?: return this
    val btn = clipboardButton ?: return this
    val newButtons = row.buttons + btn
    val newRows = layout.rows.mapIndexed { idx, r -> if (idx == targetRow) r.copy(buttons = newButtons) else r }
    return updateActiveLayout(Layout(newRows))
}

fun EditorState.setRowHeight(rowIndex: Int, weight: Double): EditorState {
    val layout = activeLayout()
    val newRows = layout.rows.mapIndexed { idx, r -> if (idx == rowIndex) r.copy(weight = weight) else r }
    return updateActiveLayout(Layout(newRows))
}

fun EditorState.activeLayout(): Layout {
    return when (activeLayoutName) {
        "portrait" -> config.portrait
        "landscape" -> config.landscape
        "gamepad" -> config.gamepad ?: Layout()
        else -> config.landscape
    }
}

fun EditorState.updateActiveLayout(newLayout: Layout): EditorState {
    val newConfig = when (activeLayoutName) {
        "portrait" -> config.copy(portrait = newLayout)
        "landscape" -> config.copy(landscape = newLayout)
        "gamepad" -> config.copy(gamepad = newLayout)
        else -> config.copy(landscape = newLayout)
    }
    return copy(config = newConfig)
}
