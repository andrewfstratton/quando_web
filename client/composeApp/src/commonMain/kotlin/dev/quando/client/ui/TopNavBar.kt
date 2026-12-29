package dev.quando.client.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.quando.client.connection.ConnectionStatus
import dev.quando.client.editor.EditorState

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
