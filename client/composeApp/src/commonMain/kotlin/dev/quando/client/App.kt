package dev.quando.client

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import kotlinx.coroutines.CancellationException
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import dev.quando.client.connection.ConnectionController
import dev.quando.client.connection.ConnectionStateListener
import dev.quando.client.connection.ConnectionStatus
import dev.quando.client.connection.DEFAULT_SERVER_HOST
import dev.quando.client.connection.DEFAULT_SERVER_PORT
import dev.quando.client.connection.ServerAddress
import dev.quando.client.connection.formatConnectionHistory
import dev.quando.client.connection.parseConnectionHistory
import dev.quando.client.connection.recordAttemptedConnection
import dev.quando.client.connection.recordSuccessfulConnection
import dev.quando.client.connection.systemClock
import dev.quando.client.control.ButtonBehaviorMachine
import dev.quando.client.control.ControlId
import dev.quando.client.control.WebSocketActionSink
import dev.quando.client.editor.ComponentEditor
import dev.quando.client.editor.DropPosition
import dev.quando.client.editor.parseLayoutName
import dev.quando.client.editor.switchView
import dev.quando.client.editor.EditorSelection
import dev.quando.client.editor.EditorSnapshotForUndo
import dev.quando.client.editor.EditorState
import dev.quando.client.editor.EditorStatePersistence
import dev.quando.client.editor.insertNewComponent
import dev.quando.client.editor.EditorInsertTarget
import dev.quando.client.editor.applyPersistedState
import dev.quando.client.editor.toPersistedState
import dev.quando.client.editor.PatchConfigPayload
import dev.quando.client.editor.PatchConfigChanges
import dev.quando.client.editor.PatchActionChanges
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
import dev.quando.client.model.resolveLayout
import dev.quando.client.seams.AddressPersistence
import dev.quando.client.seams.GamepadListener
import dev.quando.client.seams.GamepadSource
import dev.quando.client.seams.currentSameOriginAddress
import dev.quando.client.seams.supportsAddressConfiguration
import dev.quando.client.ui.ConnectionDialog
import dev.quando.client.ui.ConfigListDialog
import dev.quando.client.ui.SaveAsDialog
import dev.quando.client.ui.CopyLayoutDialog
import dev.quando.client.ui.ControlModeView
import dev.quando.client.ui.TopNavBar
import dev.quando.client.ui.InsertionFabMenu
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
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            color = QuandoBackground
        ) {
            if (supportsAddressConfiguration) {
                ServerAddressFlow()
            } else {
                WasmSameOriginConnectionFlow()
            }
        }
    }
}

/**
 * Native connection flow: the control panel opens immediately on launch and
 * connects to the last used server — the most recent entry of the persisted
 * connection history, falling back to the saved address, then the default
 * `127.0.0.1:80`. No address-entry gate blocks startup; a pending or failed
 * connection keeps the panel visible with the server light red. The
 * connection dialog (server light or hamburger menu) changes the address or
 * picks a previous connection. Every connect records an attempt and every
 * successful open records the last-success date in the persisted history.
 */
@Composable
private fun ServerAddressFlow() {
    val persistence = remember { AddressPersistence() }
    val clock = remember { systemClock() }

    val statusState = remember { mutableStateOf(ConnectionStatus.DISCONNECTED) }
    val errorState = remember { mutableStateOf<String?>(null) }
    val configState = remember { mutableStateOf<Config?>(null) }
    val historyState = remember {
        mutableStateOf(parseConnectionHistory(persistence.loadConnectionHistory()))
    }
    var controller by remember { mutableStateOf<ConnectionController?>(null) }
    var currentAddress by remember { mutableStateOf<ServerAddress?>(null) }
    var connectionDialogOpen by remember { mutableStateOf(false) }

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

    fun persistHistory() {
        persistence.saveConnectionHistory(formatConnectionHistory(historyState.value))
    }

    /**
     * Connects to [address]: stops any previous controller, records the
     * attempt in the history, saves the address, and opens the connection.
     */
    fun connectTo(address: ServerAddress) {
        val port = address.port ?: DEFAULT_SERVER_PORT
        controller?.stop()
        currentAddress = address
        statusState.value = ConnectionStatus.DISCONNECTED
        errorState.value = null
        configState.value = null
        persistence.saveAddress(address.host, port)
        historyState.value = recordAttemptedConnection(
            historyState.value, address.host, port, clock.nowMillis(),
        )
        persistHistory()
        val next = ConnectionController(
            address,
            listener,
            onConfig = { configState.value = it },
        )
        controller = next
        next.connect()
    }

    // Stop the connection when the flow leaves the composition.
    DisposableEffect(Unit) {
        onDispose { controller?.stop() }
    }

    // Auto-connect on launch: the most recent history entry is the last
    // used server; without history fall back to the saved address (which
    // itself defaults to 127.0.0.1:80).
    LaunchedEffect(Unit) {
        val initial = historyState.value.firstOrNull()
            ?.let { ServerAddress(it.host, it.port) }
            ?: run {
                val (host, port) = persistence.getSavedAddress(
                    DEFAULT_SERVER_HOST, DEFAULT_SERVER_PORT,
                )
                ServerAddress(host, port)
            }
        connectTo(initial)
    }

    // Record the last-success date whenever the connection opens.
    LaunchedEffect(statusState.value) {
        if (statusState.value == ConnectionStatus.CONNECTED) {
            val address = currentAddress
            if (address != null) {
                historyState.value = recordSuccessfulConnection(
                    historyState.value,
                    address.host,
                    address.port ?: DEFAULT_SERVER_PORT,
                    clock.nowMillis(),
                )
                persistHistory()
            }
        }
    }

    // Transient error toast: clears 3 s after the message arrives.
    LaunchedEffect(errorState.value) {
        if (errorState.value != null) {
            delay(ERROR_TOAST_MILLIS)
            errorState.value = null
        }
    }

    val active = controller
    val config = configState.value
    if (statusState.value == ConnectionStatus.CONNECTED && config != null && active != null) {
        ControlModeScreen(
            config,
            active,
            statusState.value,
            onOpenConnectionDialog = { connectionDialogOpen = true },
        )
    } else {
        ServerOfflinePanel(
            address = currentAddress,
            status = statusState.value,
            error = errorState.value,
            onOpenConnectionDialog = { connectionDialogOpen = true },
        )
    }

    if (connectionDialogOpen) {
        ConnectionDialog(
            currentAddress = currentAddress,
            history = historyState.value,
            onDismiss = { connectionDialogOpen = false },
            onConnect = { address ->
                connectionDialogOpen = false
                connectTo(address)
            },
        )
    }
}

/**
 * Panel shown while the connection is pending, failed, or the configuration
 * has not arrived yet: the full app chrome (top bar with the server light —
 * red unless connected — and the connection-dialog triggers) around a
 * status message. Keeps the control panel visible on launch and on failed
 * connects instead of gating on address entry.
 */
@Composable
private fun ServerOfflinePanel(
    address: ServerAddress?,
    status: ConnectionStatus,
    error: String?,
    onOpenConnectionDialog: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopNavBar(
            isEditMode = false,
            onToggleEditMode = { },
            connectionStatus = status,
            gamepadConnected = false,
            editorState = null,
            onServerStatusClick = onOpenConnectionDialog,
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            val url = address?.webSocketUrl() ?: DEFAULT_SERVER_HOST
            when (status) {
                ConnectionStatus.CONNECTED -> Text("Connected to $url — loading configuration…")
                ConnectionStatus.DISCONNECTED -> Text("Connecting to $url…")
            }
            val message = error
            if (message != null) {
                Spacer(Modifier.height(8.dp))
                Text(text = message, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(16.dp))
            Button(onClick = onOpenConnectionDialog) {
                Text("Change server address")
            }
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
    /** Opens the connection dialog; null keeps the server light inert (browser build). */
    onOpenConnectionDialog: (() -> Unit)? = null,
) {
    // One machine per connection: its sink dispatches resolved actions
    // through the live controller, which silently drops frames while no
    // session is open.
    val machine = remember(controller) {
        ButtonBehaviorMachine(WebSocketActionSink(controller::send))
    }
    val gamepadConnectedState = remember { mutableStateOf(false) }
    val isEditMode = remember { mutableStateOf(false) }
    val activeView = remember { mutableStateOf("touch") }
    val editorState = remember(controller) { mutableStateOf(EditorState(config = config)) }
    val loadedConfig = remember(controller) { mutableStateOf<Config?>(null) }
    val editingComponent = remember { mutableStateOf<EditorSelection.ButtonSelection?>(null) }
    val newlyInsertedSelection = remember { mutableStateOf<EditorSelection.ButtonSelection?>(null) }
    val componentError = remember { mutableStateOf<String?>(null) }
    val preInsertState = remember { mutableStateOf<EditorState?>(null) }
    val savingComponent = remember { mutableStateOf(false) }
    val conflictMessage = remember { mutableStateOf<String?>(null) }
    val saveError = remember { mutableStateOf<String?>(null) }
    val saveScope = rememberCoroutineScope()
    val insertTarget = remember { mutableStateOf<EditorInsertTarget?>(null) }
    val handleInsert: (EditorInsertTarget) -> Unit = { target ->
        val currentView = if (isEditMode.value) parseLayoutName(editorState.value.activeLayoutName).first else activeView.value
        val isGamepad = currentView == "gamepad" || editorState.value.activeLayoutName.startsWith("gamepad")
        preInsertState.value = editorState.value
        insertTarget.value = target
        val (newState, _) = insertNewComponent(editorState.value, target, isGamepad)
        editorState.value = newState
        loadedConfig.value = newState.config
        val newSel = newState.selection as? EditorSelection.ButtonSelection
        newlyInsertedSelection.value = newSel
        if (newSel != null) {
            editingComponent.value = newSel
        }
    }
    var configListDialogVisible by remember { mutableStateOf(false) }
    var saveAsDialogVisible by remember { mutableStateOf(false) }
    var copyLayoutDialogVisible by remember { mutableStateOf(false) }
    var availableConfigs by remember { mutableStateOf<List<String>>(emptyList()) }
    var activeConfigFile by remember { mutableStateOf("") }
    val gamepadVersion = remember { mutableStateOf(0) }
    val undoFlash = remember { mutableStateOf(false) }
    val redoFlash = remember { mutableStateOf(false) }
    val copyFlash = remember { mutableStateOf(false) }
    val cutFlash = remember { mutableStateOf(false) }
    val pasteFlash = remember { mutableStateOf(false) }
    val deleteFlash = remember { mutableStateOf(false) }

    fun flash(state: androidx.compose.runtime.MutableState<Boolean>) {
        saveScope.launch {
            state.value = true
            delay(150)
            state.value = false
        }
    }

    val persistence = remember { AddressPersistence() }

    LaunchedEffect(controller) {
        val raw = persistence.loadEditorState()
        if (raw.isNotBlank()) {
            val persisted = EditorStatePersistence.parse(raw)
            if (persisted.isEditMode != isEditMode.value) {
                isEditMode.value = persisted.isEditMode
            }
            editorState.value = editorState.value.applyPersistedState(persisted)
            val (viewName, _) = parseLayoutName(editorState.value.activeLayoutName)
            if (viewName in listOf("touch", "gamepad") && viewName != activeView.value) {
                activeView.value = viewName
            }
        }
    }

    LaunchedEffect(editorState.value, isEditMode.value) {
        val persisted = editorState.value.toPersistedState(isEditMode.value)
        persistence.saveEditorState(EditorStatePersistence.format(persisted))
    }

    LaunchedEffect(isEditMode.value) {
        if (isEditMode.value) {
            machine.releaseAll()
            loadedConfig.value = null
            try {
                val snapshot = controller.loadEditorSnapshot()
                val currentLayoutName = editorState.value.activeLayoutName.ifEmpty { "${activeView.value}.landscape" }
                val initialUndo = EditorSnapshotForUndo(
                    yaml = snapshot.yaml,
                    config = snapshot.config,
                    revision = snapshot.revision,
                    selection = editorState.value.selection,
                    layout = currentLayoutName
                )
                val baseUndo = editorState.value.undoStack.ifEmpty { listOf(initialUndo) }
                editorState.value = editorState.value.copy(
                    config = snapshot.config,
                    activeLayoutName = currentLayoutName,
                    yaml = snapshot.yaml,
                    revision = snapshot.revision,
                    file = snapshot.file,
                    undoStack = baseUndo,
                ).applyPersistedState(editorState.value.toPersistedState(isEditMode = true))
                loadedConfig.value = snapshot.config
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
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
                machine.gamepadButtonDown(gamepadIndex, buttonIndex)
                gamepadVersion.value += 1
            }

            override fun onButtonUp(gamepadIndex: Int, buttonIndex: Int) {
                machine.gamepadButtonUp(gamepadIndex, buttonIndex)
                gamepadVersion.value += 1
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .onKeyEvent { event ->
                if (isEditMode.value && event.type == KeyEventType.KeyDown) {
                    val isCtrl = event.isCtrlPressed || event.isMetaPressed
                    when {
                        isCtrl && event.key == Key.C -> {
                            flash(copyFlash)
                            editorState.value = editorState.value.copySelected()
                            true
                        }
                        isCtrl && event.key == Key.X -> {
                            flash(cutFlash)
                            val sel = editorState.value.selection as? EditorSelection.ButtonSelection ?: return@onKeyEvent false
                            val (_, button) = editorState.value.selectedComponent() ?: return@onKeyEvent false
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
                            true
                        }
                        isCtrl && event.key == Key.V -> {
                            flash(pasteFlash)
                            val sel = editorState.value.selection as? EditorSelection.ButtonSelection ?: return@onKeyEvent false
                            val clipboard = editorState.value.clipboardButton ?: return@onKeyEvent false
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
                            true
                        }
                        isCtrl && event.key == Key.Z -> {
                            flash(undoFlash)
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
                            true
                        }
                        isCtrl && event.key == Key.Y -> {
                            flash(redoFlash)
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
                            true
                        }
                        event.key == Key.Delete || event.key == Key.Backspace -> {
                            flash(deleteFlash)
                            val sel = editorState.value.selection as? EditorSelection.ButtonSelection ?: return@onKeyEvent false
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
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }
    ) {
        gamepadVersion.value // Observe gamepad state changes to trigger recomposition
        TopNavBar(
            isEditMode = isEditMode.value,
            onToggleEditMode = { isEditMode.value = it },
            connectionStatus = connectionStatus,
            gamepadConnected = gamepadConnectedState.value,
            editorState = editorState.value,
            activeView = if (isEditMode.value) parseLayoutName(editorState.value.activeLayoutName).first else activeView.value,
            onSelectView = { view ->
                activeView.value = view
                if (isEditMode.value) {
                    editorState.value = editorState.value.switchView(view)
                }
            },
            onServerStatusClick = onOpenConnectionDialog,
            onOpenConfig = {
                saveScope.launch {
                    try {
                        val res = controller.listConfigs()
                        availableConfigs = res.files
                        activeConfigFile = res.active
                        configListDialogVisible = true
                    } catch (_: Throwable) {}
                }
            },
            onSaveAs = {
                saveAsDialogVisible = true
            },
            onCopyLayout = {
                saveScope.launch {
                    try {
                        val res = controller.listConfigs()
                        availableConfigs = res.files
                        activeConfigFile = res.active
                        copyLayoutDialogVisible = true
                    } catch (_: Throwable) {}
                }
            },
            undoPressed = undoFlash.value,
            redoPressed = redoFlash.value,
            copyPressed = copyFlash.value,
            cutPressed = cutFlash.value,
            pastePressed = pasteFlash.value,
            deletePressed = deleteFlash.value,
            onUndo = {
                flash(undoFlash)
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
                flash(redoFlash)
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
            onCopy = {
                flash(copyFlash)
                editorState.value = editorState.value.copySelected()
            },
            onCut = {
                flash(cutFlash)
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
                flash(pasteFlash)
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
                flash(deleteFlash)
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
                            } catch (error: Throwable) {
                                if (error is CancellationException) throw error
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
                    if (editingComponent.value == newlyInsertedSelection.value && preInsertState.value != null) {
                        editorState.value = preInsertState.value!!
                        loadedConfig.value = preInsertState.value!!.config
                    }
                    editingComponent.value = null
                    newlyInsertedSelection.value = null
                    preInsertState.value = null
                    insertTarget.value = null
                    componentError.value = null
                },
                onSave = { changes ->
                    val target = if (selected == newlyInsertedSelection.value) insertTarget.value else null
                    if (target == null && changes == PatchConfigChanges()) {
                        editingComponent.value = null
                    } else if (loadedConfig.value == null) {
                        componentError.value = "Load the editor configuration before saving."
                    } else if (editorState.value.config != loadedConfig.value) {
                        componentError.value = "Reload before editing a component with unsaved layout changes."
                    } else {
                        savingComponent.value = true
                        componentError.value = null
                        val currentView = if (isEditMode.value) parseLayoutName(editorState.value.activeLayoutName).first else activeView.value
                        val isGamepad = currentView == "gamepad" || editorState.value.activeLayoutName.startsWith("gamepad")

                        val effectiveChanges = if (target != null) {
                            PatchConfigChanges(
                                kind = changes.kind ?: (if (isGamepad) "game_button" else "button"),
                                label = if (isGamepad) null else (changes.label ?: "New button"),
                                color = changes.color ?: "#3498db",
                                gamepadInput = if (isGamepad) (changes.gamepadInput ?: "A") else null,
                                weight = changes.weight,
                                rowWeight = changes.rowWeight,
                                action = changes.action ?: PatchActionChanges(type = "key", keys = emptyList())
                            )
                        } else {
                            changes
                        }

                        val payload = when (target) {
                            is EditorInsertTarget.Row -> PatchConfigPayload(
                                revision = editorState.value.revision,
                                layout = target.layout,
                                row = target.row,
                                insertRow = target.side,
                                changes = effectiveChanges
                            )
                            is EditorInsertTarget.Button -> PatchConfigPayload(
                                revision = editorState.value.revision,
                                layout = target.layout,
                                row = target.row,
                                button = target.button,
                                insert = target.side,
                                changes = effectiveChanges
                            )
                            else -> PatchConfigPayload(
                                revision = editorState.value.revision,
                                layout = selected.layout,
                                row = selected.row,
                                button = selected.button,
                                changes = effectiveChanges
                            )
                        }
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
                                    newlyInsertedSelection.value = null
                                    preInsertState.value = null
                                    insertTarget.value = null
                                    val snapshot = controller.loadEditorSnapshot()
                                    editorState.value = editorState.value.copy(
                                        config = snapshot.config,
                                        revision = snapshot.revision,
                                        yaml = snapshot.yaml,
                                        file = snapshot.file,
                                    )
                                    loadedConfig.value = snapshot.config
                                }
                            } catch (error: Throwable) {
                                if (error is CancellationException) throw error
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

            val view = if (isEditMode.value) parseLayoutName(editorState.value.activeLayoutName).first else activeView.value

            ControlModeView(
                config = activeConfig,
                machine = machine,
                detectedOrientation = detectedOrientation,
                view = view,
                connectionStatus = connectionStatus,
                gamepadConnected = gamepadConnectedState.value,
                gamepadVersion = gamepadVersion.value,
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

            if (isEditMode.value) {
                val (_, activeLayout) = resolveLayout(editorState.value.config, view, detectedOrientation)
                val layoutName = (editorState.value.selection as? EditorSelection.ButtonSelection)?.layout ?: editorState.value.activeLayoutName
                InsertionFabMenu(
                    rows = activeLayout.rows,
                    activeSelection = editorState.value.selection,
                    layoutName = layoutName,
                    onInsert = handleInsert
                )
            }
        }
    }

    if (configListDialogVisible) {
        ConfigListDialog(
            files = availableConfigs,
            activeFile = activeConfigFile,
            onDismiss = { configListDialogVisible = false },
            onSelect = { file ->
                configListDialogVisible = false
                saveScope.launch {
                    try {
                        val res = controller.selectConfig(file)
                        if (res.isSuccessful) {
                            val snapshot = controller.loadEditorSnapshot()
                            editorState.value = EditorState(
                                config = snapshot.config,
                                activeLayoutName = editorState.value.activeLayoutName,
                                revision = snapshot.revision,
                                yaml = snapshot.yaml,
                                file = snapshot.file,
                            )
                            loadedConfig.value = snapshot.config
                        }
                    } catch (_: Throwable) {}
                }
            }
        )
    }

    if (saveAsDialogVisible) {
        SaveAsDialog(
            currentFile = editorState.value.file,
            onDismiss = { saveAsDialogVisible = false },
            onSaveAs = { filename ->
                saveAsDialogVisible = false
                saveScope.launch {
                    try {
                        val res = controller.saveAsConfig(filename, editorState.value.yaml)
                        if (res.isSuccessful) {
                            val snapshot = controller.loadEditorSnapshot()
                            editorState.value = EditorState(
                                config = snapshot.config,
                                activeLayoutName = editorState.value.activeLayoutName,
                                revision = snapshot.revision,
                                yaml = snapshot.yaml,
                                file = snapshot.file,
                            )
                            loadedConfig.value = snapshot.config
                        }
                    } catch (_: Throwable) {}
                }
            }
        )
    }

    if (copyLayoutDialogVisible) {
        CopyLayoutDialog(
            files = availableConfigs,
            activeFile = activeConfigFile,
            onDismiss = { copyLayoutDialogVisible = false },
            onSelect = { sourceFile ->
                copyLayoutDialogVisible = false
                saveScope.launch {
                    val (view, orientation) = parseLayoutName(editorState.value.activeLayoutName)
                    val preCopySnapshot = EditorSnapshotForUndo(
                        yaml = editorState.value.yaml,
                        config = editorState.value.config,
                        revision = editorState.value.revision,
                        selection = editorState.value.selection,
                        layout = editorState.value.activeLayoutName
                    )
                    try {
                        val res = controller.copyLayout(sourceFile, view, orientation, editorState.value.revision)
                        if (res.isSuccessful) {
                            val saved = EditorSnapshotJson.decode(res.body)
                            val snapshot = controller.loadEditorSnapshot()
                            val newState = EditorState(
                                config = snapshot.config,
                                revision = saved.revision,
                                yaml = snapshot.yaml,
                                file = snapshot.file,
                                activeLayoutName = editorState.value.activeLayoutName,
                                selection = editorState.value.selection,
                            ).pushUndo(preCopySnapshot)
                            editorState.value = newState
                            loadedConfig.value = snapshot.config
                        }
                    } catch (_: Throwable) {}
                }
            }
        )
    }
}
