package dev.quando.client

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.quando.client.connection.ConnectionController
import dev.quando.client.connection.ConnectionStateListener
import dev.quando.client.connection.ConnectionStatus
import dev.quando.client.connection.DEFAULT_SERVER_HOST
import dev.quando.client.connection.DEFAULT_SERVER_PORT
import dev.quando.client.connection.ServerAddress
import dev.quando.client.control.ButtonBehaviorMachine
import dev.quando.client.control.ControlId
import dev.quando.client.control.WebSocketActionSink
import dev.quando.client.editor.ComponentEditor
import dev.quando.client.editor.DropPosition
import dev.quando.client.editor.EditorSelection
import dev.quando.client.editor.EditorSnapshotForUndo
import dev.quando.client.editor.EditorState
import dev.quando.client.editor.PatchConfigPayload
import dev.quando.client.editor.activateComponent
import dev.quando.client.editor.applyRestoredSnapshot
import dev.quando.client.editor.beginRedo
import dev.quando.client.editor.beginUndo
import dev.quando.client.editor.componentChangesForPaste
import dev.quando.client.editor.copySelected
import dev.quando.client.editor.cutSelected
import dev.quando.client.editor.deleteSelected
import dev.quando.client.editor.pasteInto
import dev.quando.client.editor.pushUndo
import dev.quando.client.editor.selectComponent
import dev.quando.client.editor.selectedComponent
import dev.quando.client.editor.staleRevisionPrompt
import dev.quando.client.model.EditorSnapshotJson
import dev.quando.client.model.Config
import dev.quando.client.seams.AddressPersistence
import dev.quando.client.seams.GamepadListener
import dev.quando.client.seams.GamepadSource
import dev.quando.client.seams.currentSameOriginAddress
import dev.quando.client.seams.supportsAddressConfiguration
import dev.quando.client.ui.ControlModeView
import dev.quando.client.ui.TopNavBar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Transient error-toast duration, matching the legacy web client. */
private const val ERROR_TOAST_MILLIS = 3000L

/**
 * Dark background shared by every screen: the legacy page's body color
 * (`web/style.css` body rule), so the Compose client keeps the dark look
 * of the web client it replaces.
 */
internal val QuandoBackground = Color(0xFF1A1A2E)

@Composable
fun QuandoApp() {
    MaterialTheme(
        colorScheme = darkColorScheme(background = QuandoBackground),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = QuandoBackground) {
            if (supportsAddressConfiguration) {
                ServerAddressFlow()
            } else {
                WasmSameOriginConnectionFlow()
            }
        }
    }
}

/**
 * Native connection flow: the settings screen comes first (pre-filled with
 * the saved or default address), then a status screen once the user
 * connects. Server errors surface as a transient toast, matching the legacy
 * web client.
 */
@Composable
private fun ServerAddressFlow() {
    val persistence = remember { AddressPersistence() }
    val saved = remember { persistence.getSavedAddress(DEFAULT_SERVER_HOST, DEFAULT_SERVER_PORT) }

    val statusState = remember { mutableStateOf(ConnectionStatus.DISCONNECTED) }
    val errorState = remember { mutableStateOf<String?>(null) }
    val configState = remember { mutableStateOf<Config?>(null) }
    var controller by remember { mutableStateOf<ConnectionController?>(null) }
    var lastAddress by remember { mutableStateOf<ServerAddress?>(null) }
    var hostText by remember { mutableStateOf(saved.first) }
    var portText by remember { mutableStateOf(saved.second.toString()) }

    val listener = remember {
        object : ConnectionStateListener {
            override fun onStatusChanged(status: ConnectionStatus) {
                statusState.value = status
            }

            override fun onError(message: String) {
                errorState.value = message
            }
        }
    }

    // Stop the connection when the flow leaves the composition.
    DisposableEffect(Unit) {
        onDispose { controller?.stop() }
    }

    // Transient error toast: clears 3 s after the message arrives.
    LaunchedEffect(errorState.value) {
        if (errorState.value != null) {
            delay(ERROR_TOAST_MILLIS)
            errorState.value = null
        }
    }

    val active = controller
    if (active == null) {
        ServerAddressScreen(
            initialHost = hostText,
            initialPortText = portText,
            onConnect = { address ->
                val port = address.port ?: DEFAULT_SERVER_PORT
                persistence.saveAddress(address.host, port)
                hostText = address.host
                portText = port.toString()
                lastAddress = address
                statusState.value = ConnectionStatus.DISCONNECTED
                configState.value = null
                val next = ConnectionController(
                    address,
                    listener,
                    onConfig = { configState.value = it },
                )
                controller = next
                next.connect()
            },
        )
    } else {
        val config = configState.value
        if (statusState.value == ConnectionStatus.CONNECTED && config != null) {
            ControlModeScreen(config, active, statusState.value)
        } else {
            ConnectionStatusScreen(
                address = lastAddress,
                status = statusState.value,
                onChangeAddress = {
                    active.stop()
                    controller = null
                    statusState.value = ConnectionStatus.DISCONNECTED
                    configState.value = null
                },
            )
        }
    }
}

/** Status screen shown after connecting: live status plus address change. */
@Composable
private fun ConnectionStatusScreen(
    address: ServerAddress?,
    status: ConnectionStatus,
    onChangeAddress: () -> Unit,
) {
    val url = address?.webSocketUrl() ?: ""
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        when (status) {
            ConnectionStatus.CONNECTED -> Text("Connected to $url")
            ConnectionStatus.DISCONNECTED -> Text("Connecting to $url…")
        }
        Spacer(Modifier.height(16.dp))
        Button(onClick = onChangeAddress) {
            Text("Change server address")
        }
    }
}

@Composable
private fun WasmSameOriginConnectionFlow() {
    val address = remember { currentSameOriginAddress() }
    val statusState = remember { mutableStateOf(ConnectionStatus.DISCONNECTED) }
    val errorState = remember { mutableStateOf<String?>(null) }
    val configState = remember { mutableStateOf<Config?>(null) }
    var controller by remember { mutableStateOf<ConnectionController?>(null) }

    val listener = remember {
        object : ConnectionStateListener {
            override fun onStatusChanged(status: ConnectionStatus) {
                statusState.value = status
            }

            override fun onError(message: String) {
                errorState.value = message
            }
        }
    }

    LaunchedEffect(Unit) {
        val next = ConnectionController(
            address,
            listener,
            onConfig = { configState.value = it },
        )
        controller = next
        next.connect()
    }

    DisposableEffect(Unit) {
        onDispose { controller?.stop() }
    }

    // Transient error toast: clears 3 s after the message arrives.
    LaunchedEffect(errorState.value) {
        if (errorState.value != null) {
            delay(ERROR_TOAST_MILLIS)
            errorState.value = null
        }
    }

    val config = configState.value
    val active = controller
    if (statusState.value == ConnectionStatus.CONNECTED && config != null && active != null) {
        ControlModeScreen(config, active, statusState.value)
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            val url = address.webSocketUrl()
            when (statusState.value) {
                ConnectionStatus.CONNECTED -> Text("Connected to $url")
                ConnectionStatus.DISCONNECTED -> Text("Connecting to $url…")
            }
            val error = errorState.value
            if (error != null) {
                Spacer(Modifier.height(8.dp))
                Text(text = error, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/**
 * Renders the control-mode layout for [config]. The layout orientation for
 * "auto" configs is resolved from the current window size, matching the
 * legacy page's `matchMedia("(orientation: portrait)")` preference
 * (`autoOrientation` in `web/js/grid.js`).
 */
@Composable
private fun ControlModeScreen(
    config: Config,
    controller: ConnectionController,
    connectionStatus: ConnectionStatus,
) {
    // One machine per connection: its sink dispatches resolved actions
    // through the live controller, which silently drops frames while no
    // session is open.
    val machine = remember(controller) {
        ButtonBehaviorMachine(WebSocketActionSink(controller::send))
    }
    val gamepadConnectedState = remember { mutableStateOf(false) }
    val isEditMode = remember { mutableStateOf(false) }
    val editorState = remember(controller) { mutableStateOf(EditorState(config = config)) }
    val loadedConfig = remember(controller) { mutableStateOf<Config?>(null) }
    val editingComponent = remember { mutableStateOf<EditorSelection.ButtonSelection?>(null) }
    val componentError = remember { mutableStateOf<String?>(null) }
    val savingComponent = remember { mutableStateOf(false) }
    val conflictMessage = remember { mutableStateOf<String?>(null) }
    val saveError = remember { mutableStateOf<String?>(null) }
    val saveScope = rememberCoroutineScope()

    LaunchedEffect(isEditMode.value) {
        if (isEditMode.value) {
            machine.releaseAll()
            loadedConfig.value = null
            try {
                val snapshot = controller.loadEditorSnapshot()
                val initialUndo = EditorSnapshotForUndo(
                    yaml = snapshot.yaml,
                    config = snapshot.config,
                    revision = snapshot.revision,
                    selection = null,
                    layout = "landscape"
                )
                editorState.value = EditorState(
                    config = snapshot.config,
                    yaml = snapshot.yaml,
                    revision = snapshot.revision,
                    file = snapshot.file,
                    undoStack = listOf(initialUndo),
                )
                loadedConfig.value = snapshot.config
            } catch (error: Exception) {
                saveError.value = error.message ?: "Could not load editor snapshot"
            }
        } else {
            editingComponent.value = null
        }
    }

    LaunchedEffect(config) {
        if (isEditMode.value) {
            try {
                val snapshot = controller.loadEditorSnapshot()
                editorState.value = editorState.value.copy(
                    config = snapshot.config,
                    revision = snapshot.revision,
                    yaml = snapshot.yaml,
                    file = snapshot.file,
                )
                loadedConfig.value = snapshot.config
            } catch (_: Exception) {}
        }
    }

    DisposableEffect(machine) {
        val gamepadSource = GamepadSource(object : GamepadListener {
            override fun onButtonDown(gamepadIndex: Int, buttonIndex: Int) {
                if (!isEditMode.value) machine.gamepadButtonDown(gamepadIndex, buttonIndex)
            }

            override fun onButtonUp(gamepadIndex: Int, buttonIndex: Int) {
                machine.gamepadButtonUp(gamepadIndex, buttonIndex)
            }

            override fun onConnected(gamepadIndex: Int) {
                gamepadConnectedState.value = true
            }

            override fun onDisconnected(gamepadIndex: Int) {
                gamepadConnectedState.value = false
            }
        })
        gamepadSource.start()
        onDispose { gamepadSource.stop() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopNavBar(
            isEditMode = isEditMode.value,
            onToggleEditMode = { isEditMode.value = it },
            connectionStatus = connectionStatus,
            gamepadConnected = gamepadConnectedState.value,
            editorState = editorState.value,
            onUndo = {
                val current = EditorSnapshotForUndo(
                    yaml = editorState.value.yaml,
                    config = editorState.value.config,
                    revision = editorState.value.revision,
                    selection = editorState.value.selection,
                    layout = editorState.value.activeLayoutName
                )
                val (newState, entry) = editorState.value.beginUndo(current)
                if (entry != current) {
                    saveScope.launch {
                        try {
                            val result = controller.saveEditorYaml(entry.yaml, editorState.value.revision)
                            if (result.isSuccessful) {
                                val saved = EditorSnapshotJson.decode(result.body)
                                editorState.value = newState.applyRestoredSnapshot(entry, saved.revision)
                            }
                        } catch (_: Throwable) {}
                    }
                }
            },
            onRedo = {
                val current = EditorSnapshotForUndo(
                    yaml = editorState.value.yaml,
                    config = editorState.value.config,
                    revision = editorState.value.revision,
                    selection = editorState.value.selection,
                    layout = editorState.value.activeLayoutName
                )
                val (newState, entry) = editorState.value.beginRedo(current)
                if (entry != current) {
                    saveScope.launch {
                        try {
                            val result = controller.saveEditorYaml(entry.yaml, editorState.value.revision)
                            if (result.isSuccessful) {
                                val saved = EditorSnapshotJson.decode(result.body)
                                editorState.value = newState.applyRestoredSnapshot(entry, saved.revision)
                            }
                        } catch (_: Throwable) {}
                    }
                }
            },
            onCopy = { editorState.value = editorState.value.copySelected() },
            onCut = {
                val sel = editorState.value.selection as? EditorSelection.ButtonSelection ?: return@TopNavBar
                val (_, button) = editorState.value.selectedComponent() ?: return@TopNavBar
                editorState.value = editorState.value.copy(clipboardButton = button)
                val preChange = EditorSnapshotForUndo(
                    yaml = editorState.value.yaml,
                    config = editorState.value.config,
                    revision = editorState.value.revision,
                    selection = editorState.value.selection,
                    layout = editorState.value.activeLayoutName
                )
                val payload = PatchConfigPayload(
                    revision = editorState.value.revision,
                    layout = sel.layout,
                    row = sel.row,
                    button = sel.button,
                    delete = true
                )
                saveScope.launch {
                    try {
                        val response = controller.patchEditorComponent(payload)
                        if (response.isSuccessful) {
                            val saved = EditorSnapshotJson.decode(response.body)
                            editorState.value = editorState.value
                                .pushUndo(preChange)
                                .copy(config = saved.config, revision = saved.revision)
                            val snapshot = controller.loadEditorSnapshot()
                            editorState.value = editorState.value.copy(
                                config = snapshot.config,
                                revision = snapshot.revision,
                                yaml = snapshot.yaml
                            )
                        }
                    } catch (_: Throwable) {}
                }
            },
            onPaste = {
                val sel = editorState.value.selection as? EditorSelection.ButtonSelection ?: return@TopNavBar
                val clipboard = editorState.value.clipboardButton ?: return@TopNavBar
                val preChange = EditorSnapshotForUndo(
                    yaml = editorState.value.yaml,
                    config = editorState.value.config,
                    revision = editorState.value.revision,
                    selection = editorState.value.selection,
                    layout = editorState.value.activeLayoutName
                )
                val changes = componentChangesForPaste(clipboard)
                val payload = PatchConfigPayload(
                    revision = editorState.value.revision,
                    layout = sel.layout,
                    row = sel.row,
                    button = sel.button,
                    insert = "after",
                    changes = changes
                )
                saveScope.launch {
                    try {
                        val response = controller.patchEditorComponent(payload)
                        if (response.isSuccessful) {
                            val saved = EditorSnapshotJson.decode(response.body)
                            editorState.value = editorState.value
                                .pushUndo(preChange)
                                .copy(config = saved.config, revision = saved.revision)
                            val snapshot = controller.loadEditorSnapshot()
                            editorState.value = editorState.value.copy(
                                config = snapshot.config,
                                revision = snapshot.revision,
                                yaml = snapshot.yaml
                            )
                        }
                    } catch (_: Throwable) {}
                }
            },
            onDelete = {
                val sel = editorState.value.selection as? EditorSelection.ButtonSelection ?: return@TopNavBar
                val preChange = EditorSnapshotForUndo(
                    yaml = editorState.value.yaml,
                    config = editorState.value.config,
                    revision = editorState.value.revision,
                    selection = editorState.value.selection,
                    layout = editorState.value.activeLayoutName
                )
                val payload = PatchConfigPayload(
                    revision = editorState.value.revision,
                    layout = sel.layout,
                    row = sel.row,
                    button = sel.button,
                    delete = true
                )
                saveScope.launch {
                    try {
                        val response = controller.patchEditorComponent(payload)
                        if (response.isSuccessful) {
                            val saved = EditorSnapshotJson.decode(response.body)
                            editorState.value = editorState.value
                                .pushUndo(preChange)
                                .copy(config = saved.config, revision = saved.revision)
                            val snapshot = controller.loadEditorSnapshot()
                            editorState.value = editorState.value.copy(
                                config = snapshot.config,
                                revision = snapshot.revision,
                                yaml = snapshot.yaml
                            )
                        }
                    } catch (_: Throwable) {}
                }
            },
            onSave = {
                saveScope.launch {
                    try {
                        if (loadedConfig.value == null || editorState.value.yaml.isEmpty()) {
                            saveError.value = "Load the editor configuration before saving."
                            return@launch
                        }
                        if (editorState.value.config != loadedConfig.value) {
                            saveError.value = "Cannot save unsaved layout changes as YAML."
                            return@launch
                        }
                        val preChange = EditorSnapshotForUndo(
                            yaml = editorState.value.yaml,
                            config = editorState.value.config,
                            revision = editorState.value.revision,
                            selection = editorState.value.selection,
                            layout = editorState.value.activeLayoutName
                        )
                        val result = controller.saveEditorYaml(
                            yaml = editorState.value.yaml,
                            revision = editorState.value.revision,
                        )
                        val prompt = staleRevisionPrompt(result)
                        if (prompt != null) {
                            conflictMessage.value = prompt
                        } else if (result.isSuccessful) {
                            val saved = EditorSnapshotJson.decode(result.body)
                            editorState.value = editorState.value
                                .pushUndo(preChange)
                                .copy(
                                    revision = saved.revision,
                                    file = saved.file.ifEmpty { editorState.value.file },
                                )
                            saveError.value = null
                        } else {
                            saveError.value = result.body.ifBlank {
                                "Save failed (${result.statusCode})"
                            }
                        }
                    } catch (error: Throwable) {
                        saveError.value = error.message ?: "Save failed"
                    }
                }
            },
        )
        conflictMessage.value?.let { message ->
            AlertDialog(
                onDismissRequest = { conflictMessage.value = null },
                title = { Text("Configuration conflict") },
                text = { Text(message) },
                confirmButton = {
                    Button(onClick = {
                        conflictMessage.value = null
                        saveScope.launch {
                            try {
                                val snapshot = controller.loadEditorSnapshot()
                                editorState.value = EditorState(
                                    config = snapshot.config,
                                    yaml = snapshot.yaml,
                                    revision = snapshot.revision,
                                    file = snapshot.file,
                                )
                                loadedConfig.value = snapshot.config
                            } catch (error: Exception) {
                                saveError.value = error.message ?: "Could not reload configuration"
                            }
                        }
                    }) {
                        Text("Reload")
                    }
                },
                dismissButton = {
                    Button(onClick = { conflictMessage.value = null }) {
                        Text("Keep editing")
                    }
                },
            )
        }
        saveError.value?.let { message ->
            AlertDialog(
                onDismissRequest = { saveError.value = null },
                title = { Text("Editor error") },
                text = { Text(message) },
                confirmButton = { Button(onClick = { saveError.value = null }) { Text("OK") } },
            )
        }
        val selected = editingComponent.value
        val component = if (selected == editorState.value.selection) editorState.value.selectedComponent() else null
        if (selected != null && component != null) {
            ComponentEditor(
                button = component.second,
                row = component.first,
                saving = savingComponent.value,
                error = componentError.value,
                onDismiss = {
                    editingComponent.value = null
                    componentError.value = null
                },
                onSave = { changes ->
                    if (loadedConfig.value == null) {
                        componentError.value = "Load the editor configuration before saving."
                    } else if (editorState.value.config != loadedConfig.value) {
                        componentError.value = "Reload before editing a component with unsaved layout changes."
                    } else {
                        savingComponent.value = true
                        componentError.value = null
                        val payload = PatchConfigPayload(
                            revision = editorState.value.revision,
                            layout = selected.layout,
                            row = selected.row,
                            button = selected.button,
                            changes = changes,
                        )
                        val preChange = EditorSnapshotForUndo(
                            yaml = editorState.value.yaml,
                            config = editorState.value.config,
                            revision = editorState.value.revision,
                            selection = editorState.value.selection,
                            layout = editorState.value.activeLayoutName
                        )
                        saveScope.launch {
                            try {
                                val response = controller.patchEditorComponent(payload)
                                if (response.isConflict) {
                                    componentError.value = "Configuration changed on disk. Copy your edits, cancel, and reload."
                                } else if (!response.isSuccessful) {
                                    componentError.value = response.body.ifBlank { "Save failed (${response.statusCode})" }
                                } else {
                                    val saved = EditorSnapshotJson.decode(response.body)
                                    editorState.value = editorState.value
                                        .pushUndo(preChange)
                                        .copy(
                                            config = saved.config,
                                            revision = saved.revision,
                                            yaml = "",
                                        )
                                    loadedConfig.value = null
                                    editingComponent.value = null
                                    val snapshot = controller.loadEditorSnapshot()
                                    editorState.value = editorState.value.copy(
                                        config = snapshot.config,
                                        revision = snapshot.revision,
                                        yaml = snapshot.yaml,
                                        file = snapshot.file,
                                    )
                                    loadedConfig.value = snapshot.config
                                }
                            } catch (error: Exception) {
                                if (editingComponent.value == null) {
                                    saveError.value = "Component saved, but could not reload configuration: ${error.message}"
                                } else {
                                    componentError.value = error.message ?: "Could not save component."
                                }
                            } finally {
                                savingComponent.value = false
                            }
                        }
                    }
                },
            )
        }
        BoxWithConstraints(modifier = Modifier.weight(1f)) {
            val detectedOrientation = if (maxHeight >= maxWidth) "portrait" else "landscape"
            val activeConfig = if (isEditMode.value) editorState.value.config else config
            val activeSelection = editorState.value.selection
            val selectedControlId = if (isEditMode.value && activeSelection is EditorSelection.ButtonSelection) {
                ControlId(activeSelection.layout, activeSelection.row, activeSelection.button)
            } else null

            ControlModeView(
                config = activeConfig,
                machine = machine,
                detectedOrientation = detectedOrientation,
                connectionStatus = connectionStatus,
                gamepadConnected = gamepadConnectedState.value,
                selectedId = selectedControlId,
                onSelectControl = { controlId ->
                    if (isEditMode.value) {
                        val selection = EditorSelection.ButtonSelection(controlId.layout, controlId.row, controlId.button)
                        editorState.value = editorState.value.selectComponent(selection)
                    }
                },
                onEditControl = { controlId ->
                    if (isEditMode.value) {
                        val selection = EditorSelection.ButtonSelection(controlId.layout, controlId.row, controlId.button)
                        editorState.value = editorState.value.selectComponent(selection)
                        editingComponent.value = selection
                    }
                },
                onMoveComponent = { srcRow, srcBtn, tgtRow, tgtBtn, dropPos ->
                    val sel = editorState.value.selection as? EditorSelection.ButtonSelection
                    val layoutName = sel?.layout ?: editorState.value.activeLayoutName
                    val preChange = EditorSnapshotForUndo(
                        yaml = editorState.value.yaml,
                        config = editorState.value.config,
                        revision = editorState.value.revision,
                        selection = editorState.value.selection,
                        layout = editorState.value.activeLayoutName
                    )
                    val positionStr = when (dropPos) {
                        DropPosition.Top -> "top"
                        DropPosition.Bottom -> "bottom"
                        DropPosition.Left -> "left"
                        DropPosition.Right -> "right"
                    }
                    val payload = PatchConfigPayload(
                        revision = editorState.value.revision,
                        layout = layoutName,
                        row = srcRow,
                        button = srcBtn,
                        targetRow = tgtRow,
                        targetButton = tgtBtn,
                        position = positionStr
                    )
                    saveScope.launch {
                        try {
                            val response = controller.patchEditorComponent(payload)
                            if (response.isSuccessful) {
                                val saved = EditorSnapshotJson.decode(response.body)
                                editorState.value = editorState.value
                                    .pushUndo(preChange)
                                    .copy(config = saved.config, revision = saved.revision)
                                val snapshot = controller.loadEditorSnapshot()
                                editorState.value = editorState.value.copy(
                                    config = snapshot.config,
                                    revision = snapshot.revision,
                                    yaml = snapshot.yaml
                                )
                            }
                        } catch (_: Throwable) {}
                    }
                },
                onToggleEditMode = {
                    isEditMode.value = !isEditMode.value
                },
                isEditMode = isEditMode.value,
            )
        }
    }
}
