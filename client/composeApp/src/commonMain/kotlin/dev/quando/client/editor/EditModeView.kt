package dev.quando.client.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun EditModeToolbar(
    state: EditorState,
    onStateChange: (EditorState) -> Unit,
    onSave: () -> Unit,
    onToggleMode: () -> Unit
) {
    Row(
        modifier = Modifier
            .background(Color(0xEE2C3E50))
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Button(onClick = onToggleMode) {
            Text("Control Mode")
        }
        val sel = state.selection
        if (sel != null) {
            Button(onClick = { onStateChange(state.deleteSelected()) }) {
                Text("Delete")
            }
            Button(onClick = { onStateChange(state.copySelected()) }) {
                Text("Copy")
            }
            Button(onClick = { onStateChange(state.cutSelected()) }) {
                Text("Cut")
            }

            val targetRow = when (sel) {
                is EditorSelection.RowSelection -> sel.row
                is EditorSelection.ButtonSelection -> sel.row
            }
            val currentLayout = state.activeLayout()
            val currentRow = currentLayout.rows.getOrNull(targetRow)
            val currentWeight = if (currentRow != null && currentRow.weight > 0) currentRow.weight else 100.0

            Button(onClick = { onStateChange(state.setRowHeight(targetRow, (currentWeight + 20.0).coerceAtMost(500.0))) }) {
                Text("+ Height")
            }
            Button(onClick = { onStateChange(state.setRowHeight(targetRow, (currentWeight - 20.0).coerceAtLeast(20.0))) }) {
                Text("- Height")
            }
        }
        if (state.clipboardButton != null) {
            Button(onClick = {
                val targetRow = when (sel) {
                    is EditorSelection.ButtonSelection -> sel.row
                    is EditorSelection.RowSelection -> sel.row
                    null -> 0
                }
                onStateChange(state.pasteInto(targetRow))
            }) {
                Text("Paste")
            }
        }
        Button(onClick = onSave) {
            Text("Save")
        }
    }
}
