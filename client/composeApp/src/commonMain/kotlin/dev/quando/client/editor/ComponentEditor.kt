package dev.quando.client.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.quando.client.gamepad.GAMEPAD_BUTTON_IDS
import dev.quando.client.model.Button
import dev.quando.client.model.Row as ConfigRow
import dev.quando.client.ui.DEFAULT_BUTTON_COLOR
import dev.quando.client.ui.parseColor

internal data class QuickAddGroup(val name: String, val keys: List<String>, val color: Color)

internal val quickAddGroups = listOf(
    QuickAddGroup(
        "Modifier/Lock",
        listOf("Shift", "Ctrl", "Alt", "Win", "CapsLock", "NumLock", "ScrollLock"),
        Color(0xFF3B82F6) // Blue
    ),
    QuickAddGroup(
        "Navigation",
        listOf("Left", "Right", "Up", "Down", "PageUp", "PageDown", "Home", "End"),
        Color(0xFF10B981) // Green
    ),
    QuickAddGroup(
        "Whitespace/Edit",
        listOf("Backspace", "Tab", "Enter", "Escape", "Space", "Insert", "Delete"),
        Color(0xFFF59E0B) // Amber
    ),
    QuickAddGroup(
        "System",
        listOf("PrintScreen", "Pause", "Menu"),
        Color(0xFF8B5CF6) // Purple
    ),
    QuickAddGroup(
        "Function",
        listOf("F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10", "F11", "F12"),
        Color(0xFFEF4444) // Red
    ),
)

internal fun findGroupForKey(key: String): QuickAddGroup? {
    return quickAddGroups.firstOrNull { group -> group.keys.any { it.equals(key, ignoreCase = true) } }
}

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
    val orientation: String,
    val inverted: Boolean,
    val returnToMin: String,
    val minHz: String,
    val maxHz: String,
) {
    companion object {
        fun from(button: Button, row: ConfigRow) = ComponentDraft(
            kind = button.kind.ifEmpty { "button" },
            label = button.label,
            color = button.color,
            gamepadInput = if (button.kind == "game_trigger") (button.gamepadInput.takeIf { it in listOf("L2", "R2") } ?: "L2") else (button.gamepadInput.takeIf { it in GAMEPAD_BUTTON_IDS } ?: "A"),
            actionType = button.action.type.ifEmpty { "key" },
            keys = button.action.keys.joinToString(" "),
            text = button.action.text,
            weight = (button.weight.takeIf { it > 0 } ?: 100.0).toString(),
            rowWeight = (row.weight.takeIf { it > 0 } ?: 100.0).toString(),
            orientation = button.orientation.takeIf { it == "vertical" } ?: "horizontal",
            inverted = button.inverted == true,
            returnToMin = (button.returnToMin ?: -1).toString(),
            minHz = (button.action.minHz ?: 3.0).toString(),
            maxHz = (button.action.maxHz ?: 10.0).toString(),
        )
    }

    fun changes(original: ComponentDraft): PatchConfigChanges {
        val width = weight.toDoubleOrNull()
        val height = rowWeight.toDoubleOrNull()
        require(width != null && width.isFinite() && width > 0) { "Width must be a positive number." }
        require(height != null && height.isFinite() && height > 0) { "Height must be a positive number." }
        val rToMin = returnToMin.toIntOrNull()
        require(rToMin != null && (rToMin == -1 || rToMin in 0..99)) { "return_to_min must be -1 or between 0 and 99." }

        var minHzVal: Double? = null
        var maxHzVal: Double? = null
        if (actionType == "timed_key") {
            minHzVal = minHz.toDoubleOrNull()
            maxHzVal = maxHz.toDoubleOrNull()
            require(minHzVal != null && minHzVal.isFinite() && minHzVal >= 0) { "min_hz must be a positive number." }
            require(maxHzVal != null && maxHzVal.isFinite() && maxHzVal >= 0) { "max_hz must be a positive number." }
            require(minHzVal <= maxHzVal) { "min_hz cannot exceed max_hz." }
        }

        val keysList = keys.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val oldKeys = original.keys.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val action = if (kind == "label") null else PatchActionChanges(
            type = actionType.takeIf { it != original.actionType || original.kind == "label" },
            keys = keysList.takeIf { actionType != "type" && (it != oldKeys || original.kind == "label") },
            text = text.takeIf { actionType == "type" && (it != original.text || original.kind == "label") },
            minHz = minHzVal.takeIf { actionType == "timed_key" && (it != original.minHz.toDoubleOrNull() || original.kind == "label") },
            maxHz = maxHzVal.takeIf { actionType == "timed_key" && (it != original.maxHz.toDoubleOrNull() || original.kind == "label") },
        ).takeIf { it.type != null || it.keys != null || it.text != null || it.minHz != null || it.maxHz != null }

        return PatchConfigChanges(
            kind = kind.takeIf { it != original.kind },
            label = label.takeIf { kind != "game_button" && kind != "game_trigger" && it != original.label },
            color = color.takeIf { it != original.color },
            gamepadInput = gamepadInput.takeIf { (kind == "game_button" || kind == "game_trigger") && it != original.gamepadInput },
            orientation = orientation.takeIf { kind == "trigger" && it != original.orientation },
            inverted = inverted.takeIf { kind == "trigger" && it != original.inverted },
            returnToMin = rToMin.takeIf { (kind == "trigger" || kind == "game_trigger") && it != original.returnToMin.toIntOrNull() },
            weight = width.takeIf { it != original.weight.toDouble() },
            rowWeight = height.takeIf { it != original.rowWeight.toDouble() },
            action = action,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
    var selectedTab by remember { mutableStateOf("Component") }
    var newKeyInput by remember { mutableStateOf("") }
    var selectedQuickAddGroup by remember { mutableStateOf(quickAddGroups.first().name) }

    val tabs = if (draft.kind == "label") listOf("Component", "Style") else listOf("Component", "Style", "Action")
    if (selectedTab !in tabs) selectedTab = "Component"

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Edit component", style = MaterialTheme.typography.titleLarge)
                    var kindDropdownExpanded by remember { mutableStateOf(false) }
                    val kindDisplay = when (draft.kind) {
                        "game_button" -> "Game button"
                        "trigger" -> "Trigger"
                        "game_trigger" -> "Gamepad Trigger"
                        "label" -> "Label"
                        else -> "Button"
                    }
                    Box {
                        OutlinedButton(onClick = { kindDropdownExpanded = true }, enabled = !saving) {
                            Text(kindDisplay)
                        }
                        DropdownMenu(
                            expanded = kindDropdownExpanded,
                            onDismissRequest = { kindDropdownExpanded = false }
                        ) {
                            listOf(
                                "button" to "Button",
                                "game_button" to "Game button",
                                "trigger" to "Trigger",
                                "game_trigger" to "Gamepad Trigger",
                                "label" to "Label"
                            ).forEach { (value, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        draft = draft.copy(
                                            kind = value,
                                            gamepadInput = if (value == "game_trigger" && draft.gamepadInput !in listOf("L2", "R2")) "L2" else draft.gamepadInput
                                        )
                                        kindDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tabs.forEach { tab ->
                        val isSelected = (selectedTab == tab)
                        TextButton(
                            onClick = { selectedTab = tab },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.textButtonColors(
                                containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            ),
                            enabled = !saving
                        ) {
                            Text(tab, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 450.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    "Component" -> {
                        Text("Component Settings", style = MaterialTheme.typography.labelMedium)
                        if (draft.kind == "button" || draft.kind == "label") {
                            OutlinedTextField(
                                value = draft.label,
                                onValueChange = { draft = draft.copy(label = it) },
                                label = { Text("Label") },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !saving
                            )
                        } else if (draft.kind == "trigger") {
                            OutlinedTextField(
                                value = draft.label,
                                onValueChange = { draft = draft.copy(label = it) },
                                label = { Text("Label") },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !saving
                            )
                            Text("Orientation", style = MaterialTheme.typography.labelSmall)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("horizontal" to "Horizontal", "vertical" to "Vertical").forEach { (valStr, lbl) ->
                                    val isSel = draft.orientation == valStr
                                    TextButton(
                                        onClick = { draft = draft.copy(orientation = valStr) },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.textButtonColors(
                                            containerColor = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                                        ),
                                        enabled = !saving
                                    ) {
                                        Text(lbl)
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Checkbox(
                                    checked = draft.inverted,
                                    onCheckedChange = { draft = draft.copy(inverted = it) },
                                    enabled = !saving
                                )
                                Text("Inverted axis")
                            }
                            OutlinedTextField(
                                value = draft.returnToMin,
                                onValueChange = { draft = draft.copy(returnToMin = it) },
                                label = { Text("Return to Min (-1 for hold, 0 for immediate, or seconds 1–99)") },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !saving
                            )
                        } else if (draft.kind == "game_trigger") {
                            var trigDropdownExpanded by remember { mutableStateOf(false) }
                            Box(modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = draft.gamepadInput,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Gamepad trigger (L2 or R2)") },
                                    modifier = Modifier.fillMaxWidth(),
                                    enabled = !saving
                                )
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .clickable(enabled = !saving) { trigDropdownExpanded = true }
                                )
                                DropdownMenu(
                                    expanded = trigDropdownExpanded,
                                    onDismissRequest = { trigDropdownExpanded = false }
                                ) {
                                    listOf("L2", "R2").forEach { id ->
                                        DropdownMenuItem(
                                            text = { Text(id) },
                                            onClick = {
                                                draft = draft.copy(gamepadInput = id)
                                                trigDropdownExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = draft.returnToMin,
                                onValueChange = { draft = draft.copy(returnToMin = it) },
                                label = { Text("Return to Min (-1 for hold, 0 for immediate, or seconds 1–99)") },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !saving
                            )
                        } else if (draft.kind == "game_button") {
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
                    }
                    "Style" -> {
                        Text("Style Settings", style = MaterialTheme.typography.labelMedium)

                        val currentColor = parseColor(
                            draft.color,
                            if (draft.kind == "label") Color.Transparent else DEFAULT_BUTTON_COLOR
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Fill colour", style = MaterialTheme.typography.labelSmall)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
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
                                OutlinedTextField(
                                    value = draft.color,
                                    onValueChange = { draft = draft.copy(color = it) },
                                    label = { Text("Hex code (e.g. #3498db)") },
                                    modifier = Modifier.weight(1f),
                                    enabled = !saving
                                )
                            }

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

                        OutlinedTextField(
                            value = draft.weight,
                            onValueChange = { draft = draft.copy(weight = it) },
                            label = { Text("Width %") },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !saving
                        )
                        OutlinedTextField(
                            value = draft.rowWeight,
                            onValueChange = { draft = draft.copy(rowWeight = it) },
                            label = { Text("Height %") },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !saving
                        )
                    }
                    "Action" -> {
                        Text("Action Settings", style = MaterialTheme.typography.labelMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("key" to "Key", "toggle" to "Toggle", "timed_key" to "Timed Key", "type" to "Type").forEach { (value, label) ->
                                TextButton(
                                    onClick = { draft = draft.copy(actionType = value) },
                                    enabled = !saving && draft.actionType != value,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(label, fontSize = 12.sp)
                                }
                            }
                        }

                        if (draft.actionType == "type") {
                            OutlinedTextField(
                                value = draft.text,
                                onValueChange = { draft = draft.copy(text = it) },
                                label = { Text("Text") },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !saving
                            )
                        } else {
                            if (draft.actionType == "timed_key") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = draft.minHz,
                                        onValueChange = { draft = draft.copy(minHz = it) },
                                        label = { Text("Min Hz") },
                                        modifier = Modifier.weight(1f),
                                        enabled = !saving
                                    )
                                    OutlinedTextField(
                                        value = draft.maxHz,
                                        onValueChange = { draft = draft.copy(maxHz = it) },
                                        label = { Text("Max Hz") },
                                        modifier = Modifier.weight(1f),
                                        enabled = !saving
                                    )
                                }
                            }

                            val currentKeys = draft.keys.split(Regex("\\s+")).filter { it.isNotEmpty() }
                            Text("Selected Keys", style = MaterialTheme.typography.labelSmall)
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (currentKeys.isEmpty()) {
                                    Text("No keys assigned", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                } else {
                                    currentKeys.forEach { key ->
                                        val group = findGroupForKey(key)
                                        KeyChip(
                                            label = key,
                                            chipColor = group?.color,
                                            onRemove = if (!saving) {
                                                {
                                                    val updated = currentKeys.filter { it != key }
                                                    draft = draft.copy(keys = updated.joinToString(" "))
                                                }
                                            } else null
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = newKeyInput,
                                    onValueChange = { newKeyInput = if (it.isNotEmpty()) it.takeLast(1) else "" },
                                    label = { Text("Type key to add (single char)") },
                                    modifier = Modifier.weight(1f),
                                    enabled = !saving,
                                    maxLines = 1,
                                )
                                Button(
                                    onClick = {
                                        val trimmed = newKeyInput.trim()
                                        if (trimmed.isNotEmpty() && trimmed !in currentKeys) {
                                            draft = draft.copy(keys = (currentKeys + trimmed).joinToString(" "))
                                            newKeyInput = ""
                                        }
                                    },
                                    enabled = !saving && newKeyInput.isNotBlank()
                                ) {
                                    Text("Add")
                                }
                            }

                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center
                            ) {
                                quickAddGroups.forEach { group ->
                                    val isGroupSelected = (selectedQuickAddGroup == group.name)
                                    val tabBg = if (isGroupSelected) group.color.copy(alpha = 0.35f) else group.color.copy(alpha = 0.12f)
                                    val tabContentColor = if (isGroupSelected) Color.White else group.color
                                    TextButton(
                                        onClick = { selectedQuickAddGroup = group.name },
                                        modifier = Modifier.padding(horizontal = 2.dp),
                                        colors = ButtonDefaults.textButtonColors(
                                            containerColor = tabBg,
                                            contentColor = tabContentColor
                                        ),
                                        enabled = !saving
                                    ) {
                                        Text(
                                            group.name,
                                            fontSize = 11.sp,
                                            fontWeight = if (isGroupSelected) FontWeight.Bold else FontWeight.Normal,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            val activeGroup = quickAddGroups.firstOrNull { it.name == selectedQuickAddGroup } ?: quickAddGroups.first()
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                activeGroup.keys.forEach { qk ->
                                    val alreadyAdded = qk in currentKeys
                                    KeyChip(
                                        label = qk,
                                        enabled = !alreadyAdded && !saving,
                                        chipColor = activeGroup.color,
                                        onClick = if (!saving && !alreadyAdded) {
                                            {
                                                draft = draft.copy(keys = (currentKeys + qk).joinToString(" "))
                                            }
                                        } else null
                                    )
                                }
                            }
                        }
                    }
                }

                (validationError ?: error)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !saving, onClick = {
                try {
                    val changes = draft.changes(original)
                    validationError = null
                    onSave(changes)
                } catch (error: IllegalArgumentException) {
                    validationError = error.message
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun KeyChip(
    label: String,
    enabled: Boolean = true,
    chipColor: Color? = null,
    onRemove: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val alpha = if (enabled) 1f else 0.4f
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (chipColor != null) {
                    if (enabled) chipColor.copy(alpha = 0.22f) else chipColor.copy(alpha = 0.08f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 1f else 0.4f)
                }
            )
            .border(
                width = 1.dp,
                color = if (chipColor != null) {
                    if (enabled) chipColor.copy(alpha = 0.7f) else chipColor.copy(alpha = 0.2f)
                } else {
                    MaterialTheme.colorScheme.outline.copy(alpha = if (enabled) 0.5f else 0.2f)
                },
                shape = RoundedCornerShape(16.dp)
            )
            .then(
                if (enabled && onClick != null) Modifier.clickable(onClick = onClick) else Modifier
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            label,
            fontSize = 13.sp,
            color = if (chipColor != null) {
                if (enabled) chipColor else chipColor.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.4f)
            },
            fontWeight = FontWeight.Medium
        )
        if (onRemove != null) {
            Text(
                "×",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = if (chipColor != null) {
                    if (enabled) chipColor else chipColor.copy(alpha = 0.5f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .clickable(onClick = onRemove)
                    .padding(start = 2.dp)
            )
        }
    }
}
