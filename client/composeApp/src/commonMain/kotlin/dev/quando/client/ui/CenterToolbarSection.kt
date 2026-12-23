package dev.quando.client.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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

@Composable
internal fun CenterToolbarSection(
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
