# remote-input-controller Specification

## Purpose

Defines the Go remote input controller server: how it listens and is discovered on the LAN, the WebSocket protocol that translates key commands from web clients into Windows input events, modifier reference counting and disconnect cleanup, error reporting, grid configuration rendering, tray and logging behavior, and runtime configuration reload.

## Requirements

### Requirement: Single-port binding with fallback
The server MUST bind both HTTP and WebSocket to a single TCP port, preferring port 80 with automatic fallback to port 8080 when port 80 is unavailable.

#### Scenario: Port 80 available
- **WHEN** the server starts and port 80 can be bound
- **THEN** HTTP and WebSocket are served on port 80

#### Scenario: Port 80 unavailable
- **WHEN** the server starts and port 80 cannot be bound
- **THEN** the server falls back to port 8080 and serves HTTP and WebSocket there

### Requirement: LAN discovery
The server MUST detect its own LAN IP address(es) upon startup and serve an HTML page containing a QR code encoding the server URL. The QR code MUST be generated client-side using a lightweight JavaScript library; no separate endpoint is required.

#### Scenario: Server starts on a LAN
- **WHEN** the server starts and detects at least one LAN IP address
- **THEN** it serves the entry page containing a client-side QR code encoding the server URL

### Requirement: WebSocket input protocol
All client input MUST travel as JSON messages over a single `/ws` WebSocket endpoint. Each message carries an `action` field: `press` with `keys[]` presses (keydown) the named keys, `release` with `keys[]` releases (keyup) the named keys, and `type` with `text` types the string through the input backend.

#### Scenario: Press and release named keys
- **WHEN** a client sends a `press` action with `keys` naming one or more keys
- **THEN** the server presses those keys, and a later `release` with the same keys releases them

#### Scenario: Type a string
- **WHEN** a client sends a `type` action with `text`
- **THEN** the server types that string through the input backend

### Requirement: Key naming and modifier payloads
Key names MUST use standard labels (such as "A", "Enter", "Escape"), not virtual-key codes. The system SHALL support and normalize explicit Windows special/named keys for `type: key` actions, categorized into:
1. **Modifiers & Lock Keys**: `Shift`, `Ctrl`, `Alt`, `Win`, `CapsLock`, `NumLock`, `ScrollLock`
2. **Navigation & Arrow Keys**: `Left`, `Right`, `Up`, `Down`, `PageUp`, `PageDown`, `Home`, `End`
3. **Whitespace & Editing Keys**: `Backspace`, `Tab`, `Enter`, `Escape`, `Space`, `Insert`, `Delete`
4. **System Keys**: `PrintScreen`, `Pause`, `Menu`
5. **Function Keys**: `F1`–`F12`
6. **Media Keys**: `VolumeUp`, `VolumeDown`, `VolumeMute`, `MediaPlayPause`, `MediaStop`, `MediaNextTrack`, `MediaPrevTrack`

Single-character text keys (including shifted characters) are handled separately and are out of scope. Multi-character key names automatically normalize to start with an uppercase character (e.g., `tab` becomes `Tab`), while single-character keys preserve case.

#### Scenario: Supporting explicit Windows named keys
- **WHEN** a configuration action specifies any of the supported Windows special/named keys across modifiers, navigation, editing, system, function, or media categories
- **THEN** the system normalizes and simulates the correct input event via the backend

#### Scenario: Modifier applies to subsequent keys
- **WHEN** a device holds a modifier such as `ctrl` and then presses another key
- **THEN** the server applies the modifier to that key press until the device explicitly releases the modifier

### Requirement: Modifier reference counting
Each device MUST maintain an in-memory table of currently-held key+modifier combos. Physical modifier keys (Ctrl, Shift, Alt, Win) MUST be reference-counted across all combos on the same device, and a physical release MUST only be sent when the count for that modifier reaches zero.

#### Scenario: Shared modifier held by multiple combos
- **WHEN** a device holds two combos that both use the same modifier key and releases one of them
- **THEN** the physical modifier key remains pressed because the other combo still references it

#### Scenario: Modifier count reaches zero
- **WHEN** a device releases the last combo referencing a modifier key
- **THEN** the server sends the physical release for that modifier key

### Requirement: Disconnect cleanup
When a WebSocket client disconnects, the server MUST walk that device's held-combo table and release all keys. Reference counting MUST apply: shared modifier keys MUST NOT be released immediately unless they are exclusive to the disconnected device, and any other connected device holding the same modifier MUST continue to function normally after cleanup.

#### Scenario: Client disconnects while keys are held
- **WHEN** a connected client disconnects while holding keys
- **THEN** the server releases all keys held by that device

#### Scenario: Other device with the same modifier is unaffected
- **WHEN** one device disconnects while another device holds the same modifier key
- **THEN** the other device's modifier continues to function normally after cleanup

### Requirement: Error reporting to devices
If an input simulation call fails, the server MUST send a JSON error message back over the originating WebSocket connection: `{ "error": true, "message": "<human-readable description>" }`.

#### Scenario: Input simulation fails
- **WHEN** an input backend call triggered by a device fails
- **THEN** the server sends an error JSON message with a human-readable description over that device's connection

### Requirement: YAML grid configuration
The controller configuration file (`config.yaml`) MUST define two top-level view sections, `touch` and `gamepad`, each holding `landscape` and `portrait` layout sections of rows of button definitions with label, color, and action metadata. Rows render as a dynamic grid of buttons; column count per row is determined by the button count and item widths follow the configured weights (see the weighted-button-layout capability), defaulting to equal widths.

#### Scenario: Row renders its configured buttons
- **WHEN** the client loads a row definition containing N buttons
- **THEN** it renders those N buttons in the row with their weights determining the widths

#### Scenario: View sections hold orientation layouts
- **WHEN** the configuration defines `touch.landscape`, `touch.portrait`, `gamepad.landscape`, and `gamepad.portrait` sections
- **THEN** the touch view and the gamepad view each render their `landscape` or `portrait` rows according to the selected view and the device orientation

#### Scenario: Device orientation selects the layout
- **WHEN** the device orientation changes
- **THEN** the client shows the selected view's layout matching the current device orientation

#### Scenario: Empty layout falls back to the other orientation
- **WHEN** the selected view's preferred orientation layout contains no rows
- **THEN** the client falls back to the view's other orientation layout

### Requirement: Tray status and graceful shutdown
The server MUST run as a background process with a Windows system tray icon. The tray MUST show a status indicator with the count of currently connected devices, and selecting Quit MUST close active WebSocket clients (running disconnect cleanup) and gracefully stop the HTTP server and application. Page-opening tray actions are specified in the server-client-entry-pages capability. The server MUST NOT auto-start on Windows login; it runs only when launched manually.

#### Scenario: Quit from the tray
- **WHEN** the operator selects Quit from the tray
- **THEN** connected WebSocket clients are closed with disconnect cleanup and the server stops gracefully

#### Scenario: No auto-start on login
- **WHEN** Windows logs in
- **THEN** the server does not start automatically

### Requirement: Log file
Log entries MUST follow the format `[YYYY-MM-DD HH:MM] <message>` and be written to `%LOCALAPPDATA%\quando\log.txt`.

#### Scenario: Log entry is written
- **WHEN** the server logs a message
- **THEN** the entry is appended to `%LOCALAPPDATA%\quando\log.txt` in `[YYYY-MM-DD HH:MM] <message>` format

### Requirement: Server-side configuration reload
The server MUST detect changes to `config.yaml` and apply valid configurations without restarting the server process. After applying a valid change, the server MUST update the configuration served to new clients and through `/api/config`, and MUST send a `config_changed` notification over WebSocket to connected clients.

#### Scenario: Valid configuration change
- **WHEN** a valid change to `config.yaml` is detected while the server is running
- **THEN** the server applies the new configuration without restarting
- **AND** connected clients receive `config_changed` and reload to display it

#### Scenario: Invalid configuration change
- **WHEN** a change to `config.yaml` cannot be parsed
- **THEN** the server keeps the last valid configuration active, logs the error, and does not notify clients to reload

### Requirement: Client-side configuration reconciliation
A client receiving `config_changed` MUST reload its page and render the latest active configuration without manual refresh. After each WebSocket connection or reconnection, a client MUST compare its rendered configuration with `/api/config` and reload if they differ.

#### Scenario: Client reloads after config_changed
- **WHEN** a connected client receives `config_changed`
- **THEN** it reloads its page and renders the latest active configuration without manual refresh

#### Scenario: Client reconciles configuration on reconnect
- **WHEN** a client connects or reconnects and its rendered configuration differs from `/api/config`
- **THEN** the client reloads to match the active configuration

### Requirement: Legacy configuration migration
The server MUST accept legacy configuration files that place `landscape`, `portrait`, and an optional `gamepad` layout at the top level, normalizing them in memory: legacy `landscape`/`portrait` become the `touch` view layouts and legacy `gamepad` rows become the `gamepad` view's `landscape` layout. When the server rewrites a legacy file, it MUST save the normalized `touch`/`gamepad` structure in place.

#### Scenario: Legacy file loads without edits
- **WHEN** the server parses a legacy configuration file
- **THEN** the normalized configuration serves the touch layouts from the legacy orientation keys and the gamepad layout from the legacy `gamepad` block

#### Scenario: Rewrite migrates the file in place
- **WHEN** the server rewrites a legacy configuration file through a component edit or layout copy
- **THEN** the saved file uses the `touch`/`gamepad` view structure

### Requirement: Cross-configuration layout copy
The server MUST provide an endpoint that copies one view's orientation layout — the `landscape` or `portrait` rows of the `touch` or `gamepad` section — from another configuration file into the same view and orientation slot of the active configuration, leaving the rest of the active file unchanged. The endpoint MUST validate the source file and reject a source that is missing, outside the configuration directory, or the active file, and MUST return the updated revision on success.

#### Scenario: Copying a layout from another configuration
- **WHEN** the client requests the touch landscape layout of another configuration file
- **THEN** the active file's `touch.landscape` rows are replaced with the source rows, the rest of the active file is preserved, and the response carries the new revision

#### Scenario: Invalid source is rejected
- **WHEN** the requested source file is missing or the requested view/orientation slot has no rows
- **THEN** the server returns an error and the active configuration is unchanged
