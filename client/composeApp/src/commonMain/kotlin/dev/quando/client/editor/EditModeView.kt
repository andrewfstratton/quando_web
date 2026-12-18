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
        if (state.selection != null) {
            Button(onClick = { onStateChange(state.deleteSelected()) }) {
                Text("Delete")
            }
            Button(onClick = { onStateChange(state.copySelected()) }) {
                Text("Copy")
            }
            Button(onClick = { onStateChange(state.cutSelected()) }) {
                Text("Cut")
            }
        }
        if (state.clipboardButton != null) {
            Button(onClick = {
                val sel = state.selection
                val targetRow = if (sel is EditorSelection.ButtonSelection) sel.row else 0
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
