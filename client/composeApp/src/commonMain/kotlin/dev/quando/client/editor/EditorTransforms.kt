package dev.quando.client.editor

import dev.quando.client.model.Button
import dev.quando.client.model.Config
import dev.quando.client.model.Layout
import dev.quando.client.model.Row

// ── Selection helpers ────────────────────────────────────────────────────────

fun parseLayoutName(layoutName: String): Pair<String, String> {
    return when (layoutName) {
        "touch.landscape", "landscape" -> "touch" to "landscape"
        "touch.portrait", "portrait" -> "touch" to "portrait"
        "gamepad.landscape", "gamepad" -> "gamepad" to "landscape"
        "gamepad.portrait" -> "gamepad" to "portrait"
        else -> "touch" to "landscape"
    }
}

fun EditorState.select(selection: EditorSelection?): EditorState = copy(selection = selection)

fun EditorState.selectComponent(selection: EditorSelection.ButtonSelection): EditorState =
    copy(activeLayoutName = selection.layout, selection = selection)

/**
 * Selects [selection] and reports whether it was already selected. Mirrors the
 * legacy re-click rule (`web/js/grid.js` click handler): clicking an
 * already-selected component opens its editor; clicking a different one only
 * selects it without activating its control action.
 */
fun EditorState.activateComponent(selection: EditorSelection.ButtonSelection): Pair<EditorState, Boolean> =
    selectComponent(selection) to (this.selection == selection)

fun EditorState.selectedComponent(): Pair<Row, Button>? {
    val selected = selection as? EditorSelection.ButtonSelection ?: return null
    val (view, orientation) = parseLayoutName(selected.layout)
    val viewObj = if (view == "gamepad") config.gamepad else config.touch
    val layout = if (orientation == "portrait") viewObj.portrait else viewObj.landscape
    val row = layout.rows.getOrNull(selected.row) ?: return null
    return row to (row.buttons.getOrNull(selected.button) ?: return null)
}

/**
 * The selected component's (row, button) position, or null when nothing is
 * selected. A [EditorSelection.RowSelection] maps to button 0 so clipboard and
 * paste operations always have a position to work from.
 */
fun EditorState.selectedPosition(): Pair<Int, Int>? = when (val sel = selection) {
    is EditorSelection.ButtonSelection -> sel.row to sel.button
    is EditorSelection.RowSelection -> sel.row to 0
    null -> null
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
    return withLayout(activeLayoutName, Layout(newRows)).copy(selection = null)
}

fun EditorState.copySelected(): EditorState {
    val (_, button) = selectedComponent() ?: return this
    return copy(clipboardButton = button)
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
    return withLayout(activeLayoutName, Layout(newRows))
}

// ── Layout helpers ───────────────────────────────────────────────────────────

fun EditorState.activeLayout(): Layout {
    val (view, orientation) = parseLayoutName(activeLayoutName)
    val viewObj = if (view == "gamepad") config.gamepad else config.touch
    return if (orientation == "portrait") viewObj.portrait else viewObj.landscape
}

fun EditorState.withLayout(layoutName: String, newLayout: Layout): EditorState {
    val (view, orientation) = parseLayoutName(layoutName)
    val viewObj = if (view == "gamepad") config.gamepad else config.touch
    val newViewObj = if (orientation == "portrait") viewObj.copy(portrait = newLayout) else viewObj.copy(landscape = newLayout)
    val newConfig = if (view == "gamepad") config.copy(gamepad = newViewObj) else config.copy(touch = newViewObj)
    return copy(config = newConfig, activeLayoutName = layoutName)
}

fun EditorState.switchView(targetView: String): EditorState {
    val (_, orientation) = parseLayoutName(activeLayoutName)
    val newLayoutName = "$targetView.$orientation"
    return copy(activeLayoutName = newLayoutName)
}

// ── Move (drag-to-reorder) ───────────────────────────────────────────────────

/** Final selection position after a successful drag-move. */
data class MovedPosition(val row: Int, val button: Int)

/**
 * Mirrors `computeMovedPosition` in `web/js/grid.js`, which mirrors the server's
 * move branches in `cmd/server/button_editor.go`, so the selection can follow
 * the moved component after a successful drop:
 *
 * - Adjacent swap (same row, `|source - target| == 1`): the moved component
 *   takes the target's former slot.
 * - A source row holding a single button is removed entirely; the target row
 *   index shifts down when the source row was above it.
 * - Within a row, removing the source button shifts the target index down when
 *   the source was before the target.
 * - `right`/`bottom` land after the target; `left` (and same-row `top`) land
 *   before it.
 */
fun computeMovedPosition(
    rows: List<Row>,
    sourceRow: Int,
    sourceButton: Int,
    targetRow: Int,
    targetButton: Int,
    position: String,
): MovedPosition {
    val srcButtons = rows.getOrNull(sourceRow)?.buttons ?: emptyList()
    if (sourceRow == targetRow &&
        (sourceButton == targetButton + 1 || sourceButton == targetButton - 1)
    ) {
        // Adjacent swap: the moved component takes the target's former slot.
        return MovedPosition(targetRow, targetButton)
    }
    var tgtRow = targetRow
    var tgtBtn = targetButton
    if (srcButtons.size == 1) {
        // The source row is removed entirely.
        if (sourceRow < tgtRow) tgtRow--
    } else if (sourceRow == tgtRow && sourceButton < tgtBtn) {
        tgtBtn--
    }
    // "right"/"bottom" insert after the target; "left" (and same-row "top")
    // insert before it.
    val insertAfter = position == "right" || position == "bottom"
    return MovedPosition(tgtRow, if (insertAfter) tgtBtn + 1 else tgtBtn)
}

fun EditorState.moveComponent(
    sourceRow: Int,
    sourceButton: Int,
    targetRow: Int,
    targetButton: Int,
    dropPosition: DropPosition
): EditorState {
    val layout = activeLayout()
    val rows = layout.rows.toMutableList()
    val srcRow = rows.getOrNull(sourceRow) ?: return this
    val btn = srcRow.buttons.getOrNull(sourceButton) ?: return this

    val positionStr = when (dropPosition) {
        DropPosition.Top -> "top"
        DropPosition.Bottom -> "bottom"
        DropPosition.Left -> "left"
        DropPosition.Right -> "right"
    }
    val moved = computeMovedPosition(rows, sourceRow, sourceButton, targetRow, targetButton, positionStr)

    val newSrcButtons = srcRow.buttons.toMutableList()
    newSrcButtons.removeAt(sourceButton)
    if (newSrcButtons.isEmpty() && sourceRow != targetRow) {
        rows.removeAt(sourceRow)
    } else {
        rows[sourceRow] = srcRow.copy(buttons = newSrcButtons)
    }

    val adjTargetRow = if (sourceRow < targetRow && newSrcButtons.isEmpty()) targetRow - 1 else targetRow
    val tgtRowObj = rows.getOrNull(adjTargetRow)
    if (tgtRowObj != null) {
        val newTgtButtons = tgtRowObj.buttons.toMutableList()
        val insertIdx = moved.button.coerceIn(0, newTgtButtons.size)
        newTgtButtons.add(insertIdx, btn)
        rows[adjTargetRow] = tgtRowObj.copy(buttons = newTgtButtons)
        return withLayout(activeLayoutName, Layout(rows)).copy(
            selection = EditorSelection.ButtonSelection(activeLayoutName, adjTargetRow, insertIdx)
        )
    } else {
        rows.add(Row(buttons = listOf(btn)))
        val newRowIdx = rows.size - 1
        return withLayout(activeLayoutName, Layout(rows)).copy(
            selection = EditorSelection.ButtonSelection(activeLayoutName, newRowIdx, 0)
        )
    }
}

/**
 * Which edge of the hovered component a drag is pointing at. Mirrors the
 * legacy `computeDropPosition` in `web/js/grid.js`: vertical bands win near
 * the top/bottom edge (drop into a new row); otherwise the horizontal halves
 * drop left/right of the hovered component.
 */
enum class DropPosition { Top, Bottom, Left, Right }

/**
 * Mirrors `computeDropPosition(relX, relY)` in `web/js/grid.js`: relative
 * coordinates within the hovered component (each axis 0..1). Within 8% of the
 * top edge drops above ([DropPosition.Top]); within 8% of the bottom edge
 * drops below ([DropPosition.Bottom]); otherwise the left half drops before
 * ([DropPosition.Left]) and the right half after ([DropPosition.Right]).
 */
fun computeDropPosition(relX: Float, relY: Float): DropPosition = when {
    relY < 0.08f -> DropPosition.Top
    relY > 0.92f -> DropPosition.Bottom
    relX < 0.5f -> DropPosition.Left
    else -> DropPosition.Right
}

// ── Insert (+ buttons) ───────────────────────────────────────────────────────

/**
 * Where a `+` control requested a new component. [side] is `"before"` or
 * `"after"`, relative to the anchor [row]/[button] the control was rendered
 * next to.
 */
sealed interface EditorInsertTarget {
    data class Button(
        val layout: String,
        val row: Int,
        val button: Int,
        val side: String,
    ) : EditorInsertTarget

    data class Row(val layout: String, val row: Int, val side: String) : EditorInsertTarget
}

/**
 * The original (pre-insert) position of the anchor a `+` control was clicked
 * next to. Mirrors the legacy `newRow` draft (`{anchorRow, anchorButton, side,
 * kind}` in `web/js/grid.js`): the insert PATCH and the editor's save both
 * address the anchor, not the placeholder, so the anchor must survive the
 * local placeholder splice.
 */
data class EditorInsertAnchor(
    val layout: String,
    val kind: String,
    val anchorRow: Int,
    val anchorButton: Int,
    val side: String,
)

/**
 * Splices a placeholder component into the layout at the position implied by
 * [target] and selects it, mirroring `insertButton` in `web/js/grid.js`:
 *
 * - Row insert: a row holding one empty label
 *   (`{kind: "label", label: "", color: "", action: {}}`); with no rows at all
 *   it lands at index 0.
 * - Button insert: `{label: "New button", color: "#3498db", action: {type:
 *   "key", keys: []}}` at `button + 1` for `"after"`, else at `button`.
 *
 * Returns the new state plus the anchor (original row/index, side, kind) the
 * caller uses to build the insert PATCH and open the component editor for the
 * placeholder. Returns [state] unchanged when the anchor row is out of range.
 */
fun insertNewComponent(
    state: EditorState,
    target: EditorInsertTarget,
    isGamepad: Boolean = false,
): Pair<EditorState, EditorInsertAnchor> {
    val rows = state.activeLayout().rows.toMutableList()
    val defaultButton = if (isGamepad) {
        Button(
            kind = "game_button",
            gamepadInput = "A",
            color = "#3498db",
            action = dev.quando.client.model.Action(type = "key", keys = emptyList()),
        )
    } else {
        Button(
            label = "New button",
            color = "#3498db",
            action = dev.quando.client.model.Action(type = "key", keys = emptyList()),
        )
    }
    return when (target) {
        is EditorInsertTarget.Row -> {
            val anchor = EditorInsertAnchor(target.layout, "row", target.row, 0, target.side)
            if (target.row < 0 || target.row > rows.size) return state to anchor
            val newRow = if (rows.isEmpty()) 0 else target.row + (if (target.side == "after") 1 else 0)
            rows.add(
                newRow,
                Row(buttons = listOf(defaultButton)),
            )
            state.withLayout(target.layout, Layout(rows)).let {
                it.copy(selection = EditorSelection.ButtonSelection(target.layout, newRow, 0))
            } to anchor
        }
        is EditorInsertTarget.Button -> {
            val anchor = EditorInsertAnchor(target.layout, "button", target.row, target.button, target.side)
            val row = rows.getOrNull(target.row) ?: return state to anchor
            val newIndex = target.button + (if (target.side == "after") 1 else 0)
            val buttons = row.buttons.toMutableList()
            if (newIndex > buttons.size) return state to anchor
            buttons.add(newIndex, defaultButton)
            rows[target.row] = row.copy(buttons = buttons)
            state.withLayout(target.layout, Layout(rows)).let {
                it.copy(selection = EditorSelection.ButtonSelection(target.layout, target.row, newIndex))
            } to anchor
        }
    }
}

// ── Paste ────────────────────────────────────────────────────────────────────

/**
 * Mirrors `componentChangesForPaste` in `web/js/grid.js`: normalizes the kind,
 * applies the legacy color defaults (empty for labels, `#3498db` otherwise),
 * includes the weight only when it is positive, and always carries the action
 * type for non-label kinds (keys when non-empty, text for `type` actions or
 * when set). Game buttons carry their gamepad input instead of a label.
 */
fun componentChangesForPaste(component: Button): PatchConfigChanges {
    val kind = when (component.kind) {
        "label" -> "label"
        "game_button" -> "game_button"
        else -> "button"
    }
    val color = component.color.ifEmpty { if (kind == "label") "" else "#3498db" }
    return PatchConfigChanges(
        kind = kind,
        label = if (kind != "game_button") component.label else null,
        color = color,
        gamepadInput = if (kind == "game_button") component.gamepadInput.orEmpty() else null,
        weight = component.weight.takeIf { it > 0 },
        action = if (kind != "label") {
            PatchActionChanges(
                type = component.action.type,
                keys = component.action.keys.takeIf { it.isNotEmpty() },
                text = if (component.action.type == "type" || component.action.text.isNotEmpty()) {
                    component.action.text
                } else {
                    null
                },
            )
        } else {
            null
        },
    )
}

/** Where a paste inserts the clipboard component; mirrors the legacy target shapes. */
sealed interface PasteTarget {
    /** `{row, insert_row: side}` — inserts a whole row. */
    data class InsertRow(val layout: String, val row: Int, val side: String) : PasteTarget

    /** `{row, button, insert: side}` — inserts a button into an existing row. */
    data class InsertButton(val layout: String, val row: Int, val button: Int, val side: String) : PasteTarget
}

fun EditorState.pasteInto(): EditorState {
    val btn = clipboardButton ?: return this
    val layout = activeLayout()
    val (selRow, selButton) = selectedPosition() ?: (0 to 0)
    if (layout.rows.isEmpty()) {
        val newRows = listOf(Row(buttons = listOf(btn)))
        return withLayout(activeLayoutName, Layout(newRows)).copy(
            selection = EditorSelection.ButtonSelection(activeLayoutName, 0, 0)
        )
    }
    val rowIdx = selRow.coerceIn(0, layout.rows.size - 1)
    val row = layout.rows[rowIdx]
    val btnIdx = if (row.buttons.isEmpty()) 0 else selButton.coerceIn(0, row.buttons.size - 1) + 1
    val newButtons = row.buttons.toMutableList()
    newButtons.add(btnIdx, btn)
    val newRows = layout.rows.mapIndexed { idx, r -> if (idx == rowIdx) r.copy(buttons = newButtons) else r }
    return withLayout(activeLayoutName, Layout(newRows)).copy(
        selection = EditorSelection.ButtonSelection(activeLayoutName, rowIdx, btnIdx)
    )
}

/**
 * Everything a paste needs, computed purely from the current state: where the
 * component lands, which selection follows the paste, and which selection the
 * undo entry should restore.
 */
data class PastePlan(
    val layout: String,
    val target: PasteTarget,
    val nextSelection: EditorSelection.ButtonSelection,
    val undoSelection: EditorSelection.ButtonSelection,
)

/**
 * Mirrors `pasteClipboardComponent` in `web/js/grid.js`:
 *
 * - Empty layout: insert a row before index 0.
 * - Selected row has no buttons: insert a row after it; the selection moves to
 *   the new row `(row + 1, 0)`.
 * - Otherwise: insert after the (clamped) selected button; the selection moves
 *   to `index + 1`.
 *
 * Returns null when there is nothing on the clipboard.
 */
fun planPaste(state: EditorState, clipboard: Button?): PastePlan? {
    if (clipboard == null) return null
    val layoutName = state.activeLayoutName
    val rows = state.activeLayout().rows
    val (selRow, selButton) = state.selectedPosition() ?: (0 to 0)

    if (rows.isEmpty()) {
        return PastePlan(
            layout = layoutName,
            target = PasteTarget.InsertRow(layoutName, 0, "before"),
            nextSelection = EditorSelection.ButtonSelection(layoutName, 0, 0),
            undoSelection = EditorSelection.ButtonSelection(layoutName, 0, 0),
        )
    }
    val row = selRow.coerceIn(0, rows.size - 1)
    val buttons = rows[row].buttons
    return if (buttons.isEmpty()) {
        PastePlan(
            layout = layoutName,
            target = PasteTarget.InsertRow(layoutName, row, "after"),
            nextSelection = EditorSelection.ButtonSelection(layoutName, row + 1, 0),
            undoSelection = EditorSelection.ButtonSelection(layoutName, row, 0),
        )
    } else {
        val index = selButton.coerceIn(0, buttons.size - 1)
        PastePlan(
            layout = layoutName,
            target = PasteTarget.InsertButton(layoutName, row, index, "after"),
            nextSelection = EditorSelection.ButtonSelection(layoutName, row, index + 1),
            undoSelection = EditorSelection.ButtonSelection(layoutName, row, index),
        )
    }
}

/**
 * Clamps a selection to the closest surviving component after a deletion or
 * cut, mirroring the legacy post-delete selection block: an emptied layout
 * selects `(0, 0)`, otherwise the row index clamps to the last row and the
 * button index to the last button (0 when the row is empty).
 */
fun clampSelectionAfterDelete(
    layout: String,
    rows: List<Row>,
    row: Int,
    button: Int,
): EditorSelection.ButtonSelection {
    if (rows.isEmpty()) {
        return EditorSelection.ButtonSelection(layout, 0, 0)
    }
    val clampedRow = row.coerceIn(0, rows.size - 1)
    val btnLen = rows[clampedRow].buttons.size
    val clampedButton = if (btnLen > 0) button.coerceIn(0, btnLen - 1) else 0
    return EditorSelection.ButtonSelection(layout, clampedRow, clampedButton)
}

// ── Undo / redo stack bookkeeping ────────────────────────────────────────────

/**
 * Records a successful server change, mirroring `patchWithUndo` in
 * `web/js/grid.js`: the pre-change snapshot goes on the undo stack and the
 * redo stack is cleared.
 */
fun EditorState.pushUndo(entry: EditorSnapshotForUndo): EditorState =
    copy(undoStack = undoStack + entry, redoStack = emptyList())

/**
 * Begins an undo, mirroring `undoButtonEdit`: pops the latest undo entry and
 * pushes [current] (a snapshot of the state being replaced) onto the redo
 * stack. Returns the new state plus the entry to restore. When the undo stack
 * is empty the state is returned unchanged with [current] as the entry.
 */
fun EditorState.beginUndo(current: EditorSnapshotForUndo): Pair<EditorState, EditorSnapshotForUndo> {
    val entry = undoStack.lastOrNull() ?: return this to current
    return copy(undoStack = undoStack.dropLast(1), redoStack = redoStack + current) to entry
}

/**
 * Rolls back a failed undo, mirroring the legacy catch block
 * (`redoStack.pop(); undoStack.push(prevState)`): the entry pushed at the
 * start of the undo goes back onto the undo stack.
 */
fun EditorState.rollbackUndo(): EditorState {
    val current = redoStack.lastOrNull() ?: return this
    return copy(undoStack = undoStack + current, redoStack = redoStack.dropLast(1))
}

/**
 * Begins a redo, mirroring `redoButtonEdit`: pops the latest redo entry and
 * pushes [current] onto the undo stack. Returns the new state plus the entry
 * to restore. When the redo stack is empty the state is returned unchanged
 * with [current] as the entry.
 */
fun EditorState.beginRedo(current: EditorSnapshotForUndo): Pair<EditorState, EditorSnapshotForUndo> {
    val entry = redoStack.lastOrNull() ?: return this to current
    return copy(redoStack = redoStack.dropLast(1), undoStack = undoStack + current) to entry
}

/**
 * Rolls back a failed redo, mirroring the legacy catch block
 * (`undoStack.pop(); redoStack.push(nextState)`): the entry pushed at the
 * start of the redo goes back onto the redo stack.
 */
fun EditorState.rollbackRedo(): EditorState {
    val entry = undoStack.lastOrNull() ?: return this
    return copy(undoStack = undoStack.dropLast(1), redoStack = redoStack + entry)
}

/**
 * Applies a restored snapshot after a successful undo/redo PUT, mirroring the
 * legacy restore block: config comes from the snapshot and the revision from
 * the PUT response. The selection (and with it the layout) is restored only
 * when the entry carries one.
 */
fun EditorState.applyRestoredSnapshot(entry: EditorSnapshotForUndo, revision: String): EditorState =
    if (entry.selection != null) {
        copy(
            config = entry.config,
            revision = revision,
            activeLayoutName = entry.layout,
            selection = entry.selection,
        )
    } else {
        copy(config = entry.config, revision = revision)
    }
