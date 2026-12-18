package dev.quando.client.editor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.quando.client.model.Button
import dev.quando.client.model.Row as ConfigRow

internal data class ComponentDraft(
    val kind: String,
    val label: String,
    val color: String,
    val gamepadInput: String,
    val actionType: String,
    val keys: String,
    val text: String,
    val weight: String,
    val rowWeight: String,
) {
    companion object {
        fun from(button: Button, row: ConfigRow) = ComponentDraft(
            kind = button.kind.ifEmpty { "button" },
            label = button.label,
            color = button.color,
            gamepadInput = button.gamepadInput.orEmpty(),
            actionType = button.action.type,
            keys = button.action.keys.joinToString(" "),
            text = button.action.text,
            weight = (button.weight.takeIf { it > 0 } ?: 100.0).toString(),
            rowWeight = (row.weight.takeIf { it > 0 } ?: 100.0).toString(),
        )
    }

    fun changes(original: ComponentDraft): PatchConfigChanges {
        val width = weight.toDoubleOrNull()
        val height = rowWeight.toDoubleOrNull()
        require(width != null && width.isFinite() && width > 0) { "Width must be a positive number." }
        require(height != null && height.isFinite() && height > 0) { "Height must be a positive number." }
        val keysList = keys.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val oldKeys = original.keys.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val action = if (kind == "label") null else PatchActionChanges(
            type = actionType.takeIf { it != original.actionType || original.kind == "label" },
            keys = keysList.takeIf { actionType != "type" && (it != oldKeys || original.kind == "label") },
            text = text.takeIf { actionType == "type" && (it != original.text || original.kind == "label") },
        ).takeIf { it.type != null || it.keys != null || it.text != null }
        return PatchConfigChanges(
            kind = kind.takeIf { it != original.kind },
            label = label.takeIf { kind != "game_button" && it != original.label },
            color = color.takeIf { it != original.color },
            gamepadInput = gamepadInput.takeIf { kind == "game_button" && it != original.gamepadInput },
            weight = width.takeIf { it != original.weight.toDouble() },
            rowWeight = height.takeIf { it != original.rowWeight.toDouble() },
            action = action,
        )
    }
}

@Composable
internal fun ComponentEditor(
    button: Button,
    row: ConfigRow,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (PatchConfigChanges) -> Unit,
) {
    val original = remember { ComponentDraft.from(button, row) }
    var draft by remember { mutableStateOf(original) }
    var validationError by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Edit component") },
        text = {
            Column(Modifier.heightIn(max = 500.dp).verticalScroll(rememberScrollState())) {
                Text("Component type")
                Row {
                    listOf("button" to "Button", "game_button" to "Game button", "label" to "Label").forEach { (value, label) ->
                        TextButton(onClick = { draft = draft.copy(kind = value) }, enabled = !saving && draft.kind != value) {
                            Text(label)
                        }
                    }
                }
                if (draft.kind != "game_button") {
                    OutlinedTextField(draft.label, { draft = draft.copy(label = it) }, label = { Text("Label") }, modifier = Modifier.fillMaxWidth(), enabled = !saving)
                } else {
                    OutlinedTextField(draft.gamepadInput, { draft = draft.copy(gamepadInput = it) }, label = { Text("Gamepad input") }, modifier = Modifier.fillMaxWidth(), enabled = !saving)
                }
                if (draft.kind != "label") {
                    Text("Action")
                    Row {
                        listOf("key" to "Key", "toggle" to "Toggle", "type" to "Type").forEach { (value, label) ->
                            TextButton(onClick = { draft = draft.copy(actionType = value) }, enabled = !saving && draft.actionType != value) {
                                Text(label)
                            }
                        }
                    }
                    if (draft.actionType == "type") {
                        OutlinedTextField(draft.text, { draft = draft.copy(text = it) }, label = { Text("Text") }, modifier = Modifier.fillMaxWidth(), enabled = !saving)
                    } else {
                        OutlinedTextField(draft.keys, { draft = draft.copy(keys = it) }, label = { Text("Keys (space-separated)") }, modifier = Modifier.fillMaxWidth(), enabled = !saving)
                    }
                }
                OutlinedTextField(draft.color, { draft = draft.copy(color = it) }, label = { Text("Fill colour") }, modifier = Modifier.fillMaxWidth(), enabled = !saving)
                OutlinedTextField(draft.weight, { draft = draft.copy(weight = it) }, label = { Text("Width %") }, modifier = Modifier.fillMaxWidth(), enabled = !saving)
                OutlinedTextField(draft.rowWeight, { draft = draft.copy(rowWeight = it) }, label = { Text("Height %") }, modifier = Modifier.fillMaxWidth(), enabled = !saving)
                (validationError ?: error)?.let { Text(it) }
            }
        },
        confirmButton = {
            TextButton(enabled = !saving, onClick = {
                try {
                    val changes = draft.changes(original)
                    validationError = null
                    if (changes == PatchConfigChanges()) onDismiss() else onSave(changes)
                } catch (error: IllegalArgumentException) {
                    validationError = error.message
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("Cancel") } },
    )
}
