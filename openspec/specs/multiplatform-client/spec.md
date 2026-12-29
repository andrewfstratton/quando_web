# multiplatform-client Specification

## Purpose

Defines the Quando client as a Compose Multiplatform application delivered on Android, desktop, and browser targets from a single shared UI codebase, including server connection, configuration loading and live reload, and browser-build delivery by the Go server.

## Requirements

### Requirement: Multi-target client application
The client SHALL run as an installable Android application, a desktop application, and a browser application, all built from a single shared UI codebase.

#### Scenario: Android app provides the full client
- **WHEN** a user installs and launches the Android application
- **THEN** the full client is available natively, including control mode and edit mode

#### Scenario: Desktop application provides the full client
- **WHEN** a user launches the desktop application
- **THEN** the full client is available natively, including control mode and edit mode

#### Scenario: Browser build provides the full client
- **WHEN** a user opens the browser build of the client
- **THEN** the full client is available in the browser, including control mode and edit mode

### Requirement: Consistent behavior across targets
The client MUST provide the same control-mode and edit-mode behavior on every supported target: layout rendering from the server configuration, button activation semantics, input dispatch over the established WebSocket protocol, and the editor's component operations.

#### Scenario: Control activation behaves identically on every target
- **WHEN** a user activates a control on the Android application, the desktop application, or the browser build
- **THEN** the same input is dispatched to the server over the established WebSocket protocol

#### Scenario: Editor operations behave identically on every target
- **WHEN** a user edits the layout on any supported target
- **THEN** the same component operations are available: selection, move, resize, clipboard operations, undo/redo, and save

### Requirement: Component property editing
In edit mode, clicking or tapping a component MUST select it; long press or double click/double tap MUST open its property editor without sending a control action. The editor SHALL provide a component type dropdown, Component/Style/Action tabs, an ordered Style tab (colour, width %, height %), and interactive key/toggle chips with quick-add standard keys. Saved property changes MUST persist through the revision-based configuration API; cancellation leaves the component unchanged.

#### Scenario: Select a component on click
- **WHEN** a user clicks or taps a button, game button, or label in edit mode
- **THEN** it is selected without opening the property editor

#### Scenario: Long press or double click opens the editor
- **WHEN** a user long-presses or double clicks or double taps a component in edit mode
- **THEN** its property editor opens and no control action is sent

#### Scenario: Tabbed property editor navigation
- **WHEN** an operator opens the component property editor
- **THEN** the dialog presents tabs for 'Component', 'Style', and 'Action' (omitted for labels)

#### Scenario: Component type selection and settings
- **WHEN** the operator views the Component tab
- **THEN** the component type dropdown is located at the top right of the Component label, and displays label input for buttons/labels or canonical gamepad button ID selection for game buttons

#### Scenario: Style property ordering
- **WHEN** the operator views the Style tab
- **THEN** the properties are displayed in order: colour choice, width %, and height %

#### Scenario: Action type and key chips management
- **WHEN** the operator views the Action tab for Key or Toggle actions
- **THEN** selected keys are represented as interactive chips, and the operator can type a new key or click quick-add key chips (such as Shift, Insert, Ctrl, Alt, Space, etc.) to add keys to the list

#### Scenario: Opening and saving component properties
- **WHEN** an operator opens a component's property editor
- **THEN** its current properties are displayed for editing and saved changes persist to the configuration

#### Scenario: Cancelling component editing
- **WHEN** an operator cancels the property editor
- **THEN** the component remains unchanged

### Requirement: Component drag reordering
The client MUST let users drag a component to a new position within or across rows on every target. After a successful move, the selection MUST follow the moved component, and the pointer release ending the drag MUST NOT additionally select or open the component. A rejected move MUST leave the displayed layout unchanged.

#### Scenario: Selection follows a moved component
- **WHEN** a user drops a component onto a new position
- **THEN** the component is moved in the configuration and the new position becomes selected

#### Scenario: Drop does not trigger editing
- **WHEN** a drag-and-drop ends over a component
- **THEN** the property editor does not open as a result of the drop

### Requirement: Paste placement
When pasting, the client MUST insert the duplicated component immediately after the currently selected component and MUST move the selection to the pasted component.

#### Scenario: Paste next to the selection
- **WHEN** a user pastes while a component is selected
- **THEN** the duplicate appears directly after the selected component and becomes selected

### Requirement: Component insertion controls
In edit mode, the client MUST provide controls for inserting a button next to the selected component and a row above or below it. Activating an insertion control opens the property editor for the new component; cancelling without saving MUST remove it and leave the configuration unchanged.

#### Scenario: Insert a new button
- **WHEN** a user activates a button insertion control and saves the properties
- **THEN** the button is inserted at the indicated position and persists to the configuration

#### Scenario: Cancel an insertion
- **WHEN** a user closes the insertion editor without saving
- **THEN** the configuration is unchanged

### Requirement: Undo and redo availability
The client MUST offer undo and redo in edit mode on every target. The undo and redo controls MUST be enabled only when history exists, an undo entry MUST be recorded only after the server accepts the change, and undo or redo MUST NOT open the property editor.

#### Scenario: Undo after a saved change
- **WHEN** a user saves an editor change and then activates undo
- **THEN** the previous configuration is restored without opening the property editor

#### Scenario: Rejected change leaves history unchanged
- **WHEN** the server rejects an editor change
- **THEN** no undo entry is recorded

### Requirement: Control-mode appearance parity
The client MUST render control mode with the legacy appearance: the dark page background, the legacy button corner radius, and contrast-aware label text (black on bright button backgrounds, white on dark ones), rather than a light theme with fully rounded buttons.

#### Scenario: Control layout renders with the legacy appearance
- **WHEN** the client displays a control layout from the server configuration
- **THEN** the dark legacy background and button corner radius are used, and each label renders in black text on a bright background or white text on a dark background

### Requirement: Top navigation bar and edit mode toolbar parity
The client MUST render a top navigation bar matching the legacy DHTML interface:
- Center status indicators for Server (connection state) and Gamepad (gamepad availability).
- Right-aligned segmented mode toggle pill (`Control` | `Edit`) and a hamburger menu button `[ ☰ ]`.
- In Edit Mode, a left-aligned editing toolbar with icon actions for Undo, Redo, Copy, Cut, Paste, and Delete (Trash).

#### Scenario: Top bar displays indicators and mode toggle in Control Mode
- **WHEN** the client is in Control Mode
- **THEN** the top bar displays the Server and Gamepad status indicators, the segmented mode toggle with "Control" active, and the menu button

#### Scenario: Top bar displays editing tools in Edit Mode
- **WHEN** the client switches to Edit Mode
- **THEN** the top bar displays the editing toolbar with icon buttons for Undo, Redo, Copy, Cut, Paste, and Delete, alongside the Server and Gamepad status indicators, the mode toggle with "Edit" active, and the menu button

### Requirement: Server address configuration for native targets
The Android and desktop clients MUST allow the user to specify the address of the Quando server to connect to. The browser build MUST connect to the server that serves it without additional configuration.

#### Scenario: Native client connects to a configured server
- **WHEN** a user provides a server address on the Android or desktop client
- **THEN** the client connects to that server and loads its configuration

#### Scenario: Browser build connects to its serving server
- **WHEN** the browser build loads
- **THEN** it connects to the WebSocket endpoint of the server that served it, with no user configuration required

### Requirement: Immediate connection at startup
The native clients MUST open the control panel immediately on launch and MUST attempt to connect to the last used server address without requiring user input, falling back to port 80 on the default host when no address has been used before. A pending or failed connection MUST NOT block the control panel: the client keeps the panel visible and indicates the failure with the server status light.

#### Scenario: Startup connects to the last used server
- **WHEN** a user launches the Android or desktop client
- **THEN** the control panel opens immediately and the client attempts to connect to the last used server address

#### Scenario: First launch uses the default address
- **WHEN** the client launches without a previously used server address
- **THEN** it attempts to connect to the default server address

#### Scenario: Failed connection keeps the control panel visible
- **WHEN** the startup connection fails
- **THEN** the control panel stays open and the server status light shows the connection as failed

### Requirement: Persisted connection history
The native clients MUST persist the details of every attempted server connection client-side, including the date of the last successful connection to each address, and MUST let the user pick from previous connections instead of retyping an address.

#### Scenario: Attempts are recorded
- **WHEN** the client attempts to connect to a server address, including the automatic startup connect
- **THEN** the address is recorded in the persisted connection history

#### Scenario: Last success date is recorded
- **WHEN** a connection to a server address opens successfully
- **THEN** the history records the last successful connection date for that address

#### Scenario: User picks a previous connection
- **WHEN** the user opens the connection dialog on the Android or desktop client
- **THEN** previous connections are listed with their last attempt date and, when the address ever connected successfully, its last success date, and selecting one connects to it

### Requirement: Connection status indication
The client MUST display the current server connection status and update it when the connection state changes.

#### Scenario: Connection is established
- **WHEN** the WebSocket connection to the server opens
- **THEN** the client shows a connected status

#### Scenario: Connection is lost
- **WHEN** the WebSocket connection to the server closes unexpectedly
- **THEN** the client shows a disconnected status

### Requirement: Automatic reconnection
After an unexpected disconnection, the client SHALL automatically attempt to reconnect without user intervention, retrying with exponentially increasing delays starting at 1 second and doubling up to a maximum of 30 seconds, and SHALL reset the delay after a successful connection.

#### Scenario: Reconnection is attempted after disconnection
- **WHEN** the connection to the server drops
- **THEN** the client retries the connection automatically and recovers when the server is reachable again

#### Scenario: Reconnect delay grows while the server is unreachable
- **WHEN** consecutive reconnection attempts fail
- **THEN** the delay between attempts increases up to a maximum of 30 seconds

#### Scenario: Reconnect delay resets after success
- **WHEN** a reconnection succeeds after earlier failures
- **THEN** the reconnection delay resets to its initial value for any subsequent disconnection

### Requirement: Configuration loading and live reload
The client SHALL load the active controller layout from the server through the existing configuration APIs, and MUST apply the server's `config_changed` notification by reloading the displayed layout without user action.

#### Scenario: Layout loads on startup
- **WHEN** the client starts and connects to the server
- **THEN** it fetches the active configuration and renders its controls

#### Scenario: Layout reloads on server notification
- **WHEN** the server broadcasts a `config_changed` notification
- **THEN** the client reloads the displayed layout without requiring a manual refresh

### Requirement: Configuration file management
The client MUST allow the operator to list available configurations, switch the active configuration, save the current layout under a new name, and delete the active configuration, using the server's existing configuration-management APIs, with direct access provided via options in the client hamburger menu.

#### Scenario: Opening configuration list from menu
- **WHEN** the operator opens the client hamburger menu and selects "Open Config"
- **THEN** the client presents the list of available configurations, and selecting another configuration switches the server's active configuration and loads it

#### Scenario: Saving under a new name from menu
- **WHEN** the operator opens the client hamburger menu and selects "Save As"
- **THEN** the client prompts for a new filename, creates a new configuration file on the server, and makes it active

#### Scenario: Listing and switching configurations
- **WHEN** the operator opens the configuration list and selects another configuration
- **THEN** the server's active configuration changes and the client loads and displays it

#### Scenario: Saving under a new name
- **WHEN** the operator saves the current layout as a new configuration name
- **THEN** a new configuration file is created on the server and becomes usable by the client

#### Scenario: Deleting the active configuration
- **WHEN** the operator confirms deletion of the current configuration
- **THEN** the active configuration file is deleted on the server

### Requirement: Browser build delivery at /client
The server MUST serve the browser build of the client at `/client`, replacing the legacy HTML client; the legacy client assets (`web/index.html`, `web/js/grid.js`, `web/js/ws.js`, `web/js/grid_gamepad_test.js`) SHALL be removed.

#### Scenario: Client page serves the new build
- **WHEN** a client navigates to `/client`
- **THEN** the server returns the browser build of the Compose client, which displays the configured controls, connection status, and client-specific feedback

#### Scenario: Legacy client is no longer served
- **WHEN** the migration is complete and a request is made for the legacy client page or its JavaScript assets
- **THEN** the old HTML/JavaScript client is not available from the server

### Requirement: Touch/gamepad view toggle
The client MUST render a segmented Touch | Gamepad view toggle in the top navigation bar on every supported target, in both Control mode and Edit mode, with a pointing-hand icon for Touch view and a game-controller icon for Gamepad view. The selected view chooses the `touch` or `gamepad` section the client renders; the device orientation selects the layout within it. The view toggle (Touch | Gamepad) and mode toggle (Control | Edit) SHALL operate independently of each other. Switching views MUST NOT change the active mode, and switching modes MUST NOT change the selected view or send control actions.

#### Scenario: Toggle is visible in both modes
- **WHEN** the client displays Control mode or Edit mode
- **THEN** the top bar shows the Touch and Gamepad toggle with the selected view highlighted

#### Scenario: Switching views re-renders the layout
- **WHEN** the operator selects the other view
- **THEN** the client renders that view's layout for the current orientation without reloading the configuration

#### Scenario: View and mode toggles operate independently
- **WHEN** the operator toggles between Control mode and Edit mode
- **THEN** the active view selection (Touch or Gamepad) remains unchanged
- **AND WHEN** the operator toggles between Touch view and Gamepad view
- **THEN** the active mode selection (Control or Edit) remains unchanged

#### Scenario: Touch view is the default
- **WHEN** the client loads its configuration
- **THEN** Touch view is selected and the touch layout is displayed

### Requirement: Copy layout from another configuration
In Edit mode, the client MUST offer an option to copy the currently viewed layout — the `landscape` or `portrait` layout of the selected touch/gamepad view — from another configuration file into the same slot of the active configuration via the server's layout-copy endpoint. A successful copy MUST be recorded in the editor's undo history, and undo MUST restore the pre-copy layout.

#### Scenario: Copying from the menu
- **WHEN** the operator selects "Copy Layout from…" in Edit mode and picks another configuration
- **THEN** the viewed layout is replaced with that configuration's corresponding layout and the editor refreshes

#### Scenario: Undo restores the copied layout
- **WHEN** the operator undoes a layout copy
- **THEN** the pre-copy layout is restored
