package dev.quando.client.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.quando.client.gamepad.GAMEPAD_BUTTON_IDS
import dev.quando.client.model.Button
import dev.quando.client.model.Row as ConfigRow
import dev.quando.client.ui.DEFAULT_BUTTON_COLOR
import dev.quando.client.ui.parseColor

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
            gamepadInput = button.gamepadInput.takeIf { it in GAMEPAD_BUTTON_IDS } ?: "A",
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
            Column(
                modifier = Modifier
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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
                    var gamepadDropdownExpanded by remember { mutableStateOf(false) }
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = draft.gamepadInput,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Gamepad input") },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !saving
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable(enabled = !saving) { gamepadDropdownExpanded = true }
                        )
                        DropdownMenu(
                            expanded = gamepadDropdownExpanded,
                            onDismissRequest = { gamepadDropdownExpanded = false }
                        ) {
                            GAMEPAD_BUTTON_IDS.forEach { id ->
                                DropdownMenuItem(
                                    text = { Text(id) },
                                    onClick = {
                                        draft = draft.copy(gamepadInput = id)
                                        gamepadDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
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

                // Fill Colour Section with Live Color Preview and Palette Swatches
                val currentColor = parseColor(
                    draft.color,
                    if (draft.kind == "label") Color.Transparent else DEFAULT_BUTTON_COLOR
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Fill colour", style = MaterialTheme.typography.labelMedium)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        // Live Color Preview Box
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (currentColor.alpha == 0f) Color.Gray.copy(alpha = 0.3f) else currentColor)
                                .border(2.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (currentColor.alpha == 0f) {
                                Text("∅", color = Color.White, fontSize = 14.sp)
                            }
                        }
                        // Hex Text Field
                        OutlinedTextField(
                            value = draft.color,
                            onValueChange = { draft = draft.copy(color = it) },
                            label = { Text("Hex code (e.g. #3498db)") },
                            modifier = Modifier.weight(1f),
                            enabled = !saving
                        )
                    }

                    // Palette Swatches
                    Text("Palette", style = MaterialTheme.typography.labelSmall)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val paletteColors = listOf(
                            "#3498db", "#2ecc71", "#e74c3c", "#f39c12",
                            "#9b59b6", "#1abc9c", "#e67e22", "#34495e", ""
                        )
                        paletteColors.forEach { hex ->
                            val swatchColor = if (hex.isEmpty()) Color.Transparent else parseColor(hex, Color.Gray)
                            val isSelected = draft.color.equals(hex, ignoreCase = true) || (hex.isEmpty() && draft.color.isEmpty())
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(if (hex.isEmpty()) Color.Gray.copy(alpha = 0.2f) else swatchColor)
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) Color(0xFFF1C40F) else Color.White.copy(alpha = 0.4f),
                                        shape = CircleShape
                                    )
                                    .clickable(enabled = !saving) {
                                        draft = draft.copy(color = hex)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (hex.isEmpty()) {
                                    Text("∅", color = Color.White, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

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
