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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import dev.quando.client.connection.ConnectionStatus
import dev.quando.client.editor.EditorState
import dev.quando.client.editor.selectedComponent

val TopNavBackground = Color(0xFF0D182B)
val SegmentActiveColor = Color(0xFF1D61E7)
val BorderColor = Color(0xFF233352)
val ConnectedGreen = Color(0xFF22C55E)
val DisconnectedRed = Color(0xFFEF4444)

/**
 * Top navigation bar:
 * - Left: Touch | Gamepad view toggle pill
 * - Center: Status indicators in Control mode; Edit action toolbar in Edit mode
 * - Right: Control | Edit mode toggle pill and hamburger menu button [ ☰ ]
 */
@Composable
fun TopNavBar(
    isEditMode: Boolean,
    onToggleEditMode: (Boolean) -> Unit,
    connectionStatus: ConnectionStatus,
    gamepadConnected: Boolean,
    editorState: EditorState?,
    editorBusy: Boolean = false,
    activeView: String = "touch",
    onSelectView: ((String) -> Unit)? = null,
    /** Opens the connection dialog (change address / pick a previous one). */
    onServerStatusClick: (() -> Unit)? = null,
    onOpenMenu: (() -> Unit)? = null,
    onUndo: (() -> Unit)? = null,
    onRedo: (() -> Unit)? = null,
    onOpenConfig: (() -> Unit)? = null,
    onSaveAs: (() -> Unit)? = null,
    onCopyLayout: (() -> Unit)? = null,
    onCopy: (() -> Unit)? = null,
    onCut: (() -> Unit)? = null,
    onPaste: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    undoPressed: Boolean = false,
    redoPressed: Boolean = false,
    copyPressed: Boolean = false,
    cutPressed: Boolean = false,
    pastePressed: Boolean = false,
    deletePressed: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(TopNavBackground)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        ViewSelectorSection(activeView = activeView, onSelectView = onSelectView)
        CenterToolbarSection(
            isEditMode = isEditMode,
            editorState = editorState,
            editorBusy = editorBusy,
            connectionStatus = connectionStatus,
            gamepadConnected = gamepadConnected,
            onServerStatusClick = onServerStatusClick,
            onUndo = onUndo,
            onRedo = onRedo,
            onCopy = onCopy,
            onCut = onCut,
            onPaste = onPaste,
            onDelete = onDelete,
            undoPressed = undoPressed,
            redoPressed = redoPressed,
            copyPressed = copyPressed,
            cutPressed = cutPressed,
            pastePressed = pastePressed,
            deletePressed = deletePressed
        )
        RightControlsSection(
            isEditMode = isEditMode,
            onToggleEditMode = onToggleEditMode,
            onServerStatusClick = onServerStatusClick,
            onOpenMenu = onOpenMenu,
            onOpenConfig = onOpenConfig,
            onSaveAs = onSaveAs,
            onCopyLayout = onCopyLayout
        )
    }
}

@Composable
private fun ViewSelectorSection(
    activeView: String,
    onSelectView: ((String) -> Unit)?
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, BorderColor, RoundedCornerShape(16.dp))
                .background(Color(0xFF131D33))
                .padding(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ViewSegmentItem(
                icon = TouchVectorIcon,
                label = "Touch",
                isActive = activeView == "touch",
                onClick = { onSelectView?.invoke("touch") }
            )
            ViewSegmentItem(
                icon = GamepadVectorIcon,
                label = "Gamepad",
                isActive = activeView == "gamepad",
                onClick = { onSelectView?.invoke("gamepad") }
            )
        }
    }
}

@Composable
private fun CenterToolbarSection(
    isEditMode: Boolean,
    editorState: EditorState?,
    editorBusy: Boolean,
    connectionStatus: ConnectionStatus,
    gamepadConnected: Boolean,
    onServerStatusClick: (() -> Unit)?,
    onUndo: (() -> Unit)?,
    onRedo: (() -> Unit)?,
    onCopy: (() -> Unit)?,
    onCut: (() -> Unit)?,
    onPaste: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    undoPressed: Boolean,
    redoPressed: Boolean,
    copyPressed: Boolean,
    cutPressed: Boolean,
    pastePressed: Boolean,
    deletePressed: Boolean,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (isEditMode && editorState != null) {
            EditActionToolbar(
                editorState = editorState,
                editorBusy = editorBusy,
                onUndo = onUndo,
                onRedo = onRedo,
                onCopy = onCopy,
                onCut = onCut,
                onPaste = onPaste,
                onDelete = onDelete,
                undoPressed = undoPressed,
                redoPressed = redoPressed,
                copyPressed = copyPressed,
                cutPressed = cutPressed,
                pastePressed = pastePressed,
                deletePressed = deletePressed
            )
        } else if (!isEditMode) {
            ControlStatusIndicators(
                connectionStatus = connectionStatus,
                gamepadConnected = gamepadConnected,
                onServerStatusClick = onServerStatusClick
            )
        }
    }
}

@Composable
private fun EditActionToolbar(
    editorState: EditorState,
    editorBusy: Boolean,
    onUndo: (() -> Unit)?,
    onRedo: (() -> Unit)?,
    onCopy: (() -> Unit)?,
    onCut: (() -> Unit)?,
    onPaste: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    undoPressed: Boolean,
    redoPressed: Boolean,
    copyPressed: Boolean,
    cutPressed: Boolean,
    pastePressed: Boolean,
    deletePressed: Boolean,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        IconButton(
            icon = UndoVectorIcon,
            enabled = onUndo != null && editorState.undoStack.size > 1,
            isPressed = undoPressed,
            onClick = { onUndo?.invoke() }
        )
        IconButton(
            icon = RedoVectorIcon,
            enabled = onRedo != null && editorState.redoStack.isNotEmpty(),
            isPressed = redoPressed,
            onClick = { onRedo?.invoke() }
        )

        Box(
            modifier = Modifier
                .height(20.dp)
                .width(1.dp)
                .background(BorderColor)
        )

        val hasSelection = !editorBusy && editorState.selectedComponent() != null
        val hasClipboard = !editorBusy && editorState.clipboardButton != null

        IconButton(
            icon = CopyVectorIcon,
            enabled = hasSelection,
            isPressed = copyPressed,
            onClick = { onCopy?.invoke() }
        )
        IconButton(
            icon = CutVectorIcon,
            enabled = hasSelection,
            isPressed = cutPressed,
            onClick = { onCut?.invoke() }
        )
        IconButton(
            icon = PasteVectorIcon,
            enabled = hasClipboard,
            isPressed = pastePressed,
            onClick = { onPaste?.invoke() }
        )
        IconButton(
            icon = TrashVectorIcon,
            enabled = hasSelection,
            isPressed = deletePressed,
            onClick = { onDelete?.invoke() }
        )
    }
}

@Composable
private fun ControlStatusIndicators(
    connectionStatus: ConnectionStatus,
    gamepadConnected: Boolean,
    onServerStatusClick: (() -> Unit)?
) {
    StatusIndicator(
        label = "Server",
        isConnected = connectionStatus == ConnectionStatus.CONNECTED,
        onClick = onServerStatusClick,
    )
    StatusIndicator(
        label = "Gamepad",
        isConnected = gamepadConnected
    )
}

@Composable
private fun RightControlsSection(
    isEditMode: Boolean,
    onToggleEditMode: (Boolean) -> Unit,
    onServerStatusClick: (() -> Unit)?,
    onOpenMenu: (() -> Unit)?,
    onOpenConfig: (() -> Unit)?,
    onSaveAs: (() -> Unit)?,
    onCopyLayout: (() -> Unit)?
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, BorderColor, RoundedCornerShape(16.dp))
                .background(Color(0xFF131D33))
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

        TopNavHamburgerMenu(
            isEditMode = isEditMode,
            onServerStatusClick = onServerStatusClick,
            onOpenMenu = onOpenMenu,
            onOpenConfig = onOpenConfig,
            onSaveAs = onSaveAs,
            onCopyLayout = onCopyLayout
        )
    }
}

@Composable
private fun TopNavHamburgerMenu(
    isEditMode: Boolean,
    onServerStatusClick: (() -> Unit)?,
    onOpenMenu: (() -> Unit)?,
    onOpenConfig: (() -> Unit)?,
    onSaveAs: (() -> Unit)?,
    onCopyLayout: (() -> Unit)?
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Box {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .border(1.dp, BorderColor, RoundedCornerShape(6.dp))
                .background(Color(0xFF131D33))
                .clickable {
                    if (onOpenMenu != null) onOpenMenu() else menuExpanded = !menuExpanded
                }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "☰",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            DropdownMenuItem(
                text = { Text("Server Address") },
                onClick = {
                    menuExpanded = false
                    (onServerStatusClick ?: onOpenMenu)?.invoke()
                }
            )
            DropdownMenuItem(
                text = { Text("Open Config") },
                enabled = onOpenConfig != null,
                onClick = {
                    menuExpanded = false
                    onOpenConfig?.invoke()
                }
            )
            DropdownMenuItem(
                text = { Text("Save As…") },
                enabled = onSaveAs != null,
                onClick = {
                    menuExpanded = false
                    onSaveAs?.invoke()
                }
            )
            if (isEditMode) {
                DropdownMenuItem(
                    text = { Text("Copy Layout from…") },
                    enabled = onCopyLayout != null,
                    onClick = {
                        menuExpanded = false
                        onCopyLayout?.invoke()
                    }
                )
            }
        }
    }
}

/**
 * Center status light. When [onClick] is provided (the Server light on
 * native targets) the indicator opens the connection dialog instead of
 * being purely informational.
 */
@Composable
private fun StatusIndicator(
    label: String,
    isConnected: Boolean,
    onClick: (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = if (onClick != null) {
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 2.dp)
        } else {
            Modifier
        },
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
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
private fun ViewSegmentItem(icon: ImageVector, label: String, isActive: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (isActive) SegmentActiveColor else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}

@Composable
private fun IconButton(
    icon: ImageVector? = null,
    text: String? = null,
    enabled: Boolean = true,
    isPressed: Boolean = false,
    onClick: () -> Unit
) {
    var localPressed by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val effectivePressed = isPressed || localPressed
    val alpha = if (enabled) 1f else 0.3f
    val background = if (!enabled) {
        Color(0xFF0F1728)
    } else if (effectivePressed) {
        SegmentActiveColor
    } else {
        Color(0xFF131D33)
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, if (enabled) BorderColor else BorderColor.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
            .background(background)
            .clickable(
                enabled = enabled,
                onClick = {
                    coroutineScope.launch {
                        localPressed = true
                        delay(150)
                        localPressed = false
                    }
                    onClick()
                }
            )
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White.copy(alpha = alpha),
                modifier = Modifier.size(18.dp)
            )
        } else if (text != null) {
            Text(
                text = text,
                color = Color.White.copy(alpha = alpha),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
