package dev.quando.client.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.quando.client.connection.ConnectionStatus
import dev.quando.client.editor.EditorSelection
import dev.quando.client.editor.EditorState
import dev.quando.client.editor.copySelected
import dev.quando.client.editor.cutSelected
import dev.quando.client.editor.deleteSelected
import dev.quando.client.editor.pasteInto

val TopNavBackground = Color(0xFF0F1A30)
val SegmentActiveColor = Color(0xFF1D61E7)
val BorderColor = Color(0xFF2E3D5C)
val ConnectedGreen = Color(0xFF22C55E)
val DisconnectedRed = Color(0xFFEF4444)

/**
 * Top navigation bar matching the legacy DHTML interface:
 * - Center status indicators for Server & Gamepad
 * - Right segmented mode toggle pill [ Control | Edit ] and hamburger menu button [ ☰ ]
 * - Left icon action toolbar when in Edit Mode (Undo, Redo, Copy, Cut, Paste, Delete)
 */
@Composable
fun TopNavBar(
    isEditMode: Boolean,
    onToggleEditMode: (Boolean) -> Unit,
    connectionStatus: ConnectionStatus,
    gamepadConnected: Boolean,
    editorState: EditorState?,
    onEditorStateChange: ((EditorState) -> Unit)?,
    onOpenMenu: (() -> Unit)? = null,
    onUndo: (() -> Unit)? = null,
    onRedo: (() -> Unit)? = null,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(TopNavBackground)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left side: Edit Mode Action Toolbar (when in edit mode)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f, fill = false)
        ) {
            if (isEditMode && editorState != null && onEditorStateChange != null) {
                // Undo / Redo
                IconButton(text = "↶", enabled = onUndo != null, onClick = { onUndo?.invoke() })
                IconButton(text = "↷", enabled = onRedo != null, onClick = { onRedo?.invoke() })

                // Divider
                Box(
                    modifier = Modifier
                        .height(20.dp)
                        .width(1.dp)
                        .background(BorderColor)
                )

                val hasSelection = editorState.selection != null
                val hasClipboard = editorState.clipboardButton != null || editorState.clipboardRow != null

                // Copy
                IconButton(
                    text = "❐",
                    enabled = hasSelection,
                    onClick = { onEditorStateChange(editorState.copySelected()) }
                )
                // Cut
                IconButton(
                    text = "✂",
                    enabled = hasSelection,
                    onClick = { onEditorStateChange(editorState.cutSelected()) }
                )
                // Paste
                IconButton(
                    text = "📋",
                    enabled = hasClipboard,
                    onClick = {
                        val sel = editorState.selection
                        val targetRow = when (sel) {
                            is EditorSelection.ButtonSelection -> sel.row
                            is EditorSelection.RowSelection -> sel.row
                            null -> 0
                        }
                        onEditorStateChange(editorState.pasteInto(targetRow))
                    }
                )
                // Delete / Trash
                IconButton(
                    text = "🗑",
                    enabled = hasSelection,
                    onClick = { onEditorStateChange(editorState.deleteSelected()) }
                )
            }
        }

        // Center: Status Indicators (Server & Gamepad)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            StatusIndicator(
                label = "Server",
                isConnected = connectionStatus == ConnectionStatus.CONNECTED
            )
            StatusIndicator(
                label = "Gamepad",
                isConnected = gamepadConnected
            )
        }

        // Right side: Segmented Mode Toggle Pill [ Control | Edit ] + Hamburger Menu
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Segmented Control Pill
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, BorderColor, RoundedCornerShape(16.dp))
                    .background(Color(0xFF14223E))
                    .padding(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SegmentItem(
                    label = "Control",
                    isActive = !isEditMode,
                    onClick = { onToggleEditMode(false) }
                )
                SegmentItem(
                    label = "Edit",
                    isActive = isEditMode,
                    onClick = { onToggleEditMode(true) }
                )
            }

            // Hamburger Menu Button
            Box {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .border(1.dp, BorderColor, RoundedCornerShape(6.dp))
                        .background(Color(0xFF14223E))
                        .clickable {
                            if (onOpenMenu != null) onOpenMenu() else menuExpanded = !menuExpanded
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "☰",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Settings / Server Address") },
                        onClick = {
                            menuExpanded = false
                            onOpenMenu?.invoke()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusIndicator(label: String, isConnected: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .width(8.dp)
                .height(8.dp)
                .clip(RoundedCornerShape(50))
                .background(if (isConnected) ConnectedGreen else DisconnectedRed)
        )
        Text(
            text = label,
            color = Color(0xFFD1D5DB),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun SegmentItem(label: String, isActive: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (isActive) SegmentActiveColor else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun IconButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, if (enabled) BorderColor else BorderColor.copy(alpha = 0.3f), RoundedCornerShape(6.dp))
            .background(if (enabled) Color(0xFF14223E) else Color(0xFF10192A))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (enabled) Color.White else Color.White.copy(alpha = 0.3f),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
