# Specification: Remote Input Controller Server

## Overview

This specification defines the behavior of a Go-based remote input controller server that accepts keyboard and mouse commands from web clients over WebSocket and translates them into Windows input events via robotgo.

## Requirements

### SR-1: Network & Discovery
- The server MUST bind HTTP and WebSocket to a single TCP port, preferring port 80 with automatic fallback to 8080 if 80 is unavailable.
- The server MUST detect its own LAN IP address(es) upon startup and serve an HTML page containing a QR code encoding the server URL.
- The QR code MUST be generated client-side using a lightweight JavaScript library; no separate endpoint required.

### SR-2: WebSocket Protocol (Device → Server)
All messages are JSON over a single `/ws` WebSocket endpoint. Actions are identified by an `action` field:

| Action   | Payload Fields                          | Description                                       |
|----------|----------------------------------------|---------------------------------------------------|
| press    | `key`, `modifiers[]`                   | Press (keydown) the named key with optional modifiers |
| release  | `key`, `modifiers[]`                   | Release (keyup) the named key with optional modifiers |
| type     | `text`                                 | Type a string via robotgo.TypeString()            |
| click    | `button: "left"\|"right"\|"wheel"`   | Mouse left/right click or scroll                  |
| move     | `dx`, `dy`                             | Relative mouse movement                           |
| goto     | `x`, `y`                               | Absolute mouse positioning                        |

- All key names use standard labels ("A", "Enter", "Escape"), not VK codes.
- Modifiers are carried as a string array: `["ctrl"]`, `["alt"]`, `["shift"]`, `["win"]`. Combinations allowed: `["ctrl","shift"]`.
- The server MUST apply modifiers to all subsequent key actions from the same device until they are explicitly released by that device.

### SR-3: Compound Actions (Sequence Mode)
Buttons MAY send a sequence of sub-actions in a single message:

```json
{ "action": "sequence", "steps": [
    { "type": "press",  "key": "Shift" },
    { "type": "type",   "text": "Hello" },
    { "type": "release","key": "Shift" }
]}
```

Steps execute in order. The server MUST track modifier state across steps within a sequence so that modifiers held during `press` remain active for subsequent `type` actions until released.

### SR-4: Modifier Reference Counting
- Each device maintains an in-memory table of currently-held key+modifier combos.
- Physical modifier keys (Ctrl, Shift, Alt, Win) MUST be reference-counted across all combos on the same device.
- On disconnect or explicit release: decrement refcount for each combo's modifiers; only send a physical `release` to robotgo when the count reaches zero.

### SR-5: Disconnect Cleanup
- When a WebSocket client disconnects, the server MUST walk that device's held-combo table and release all keys.
- Reference counting MUST apply: do not immediately release shared modifier keys unless they are exclusive to the disconnected device.
- Any other connected device holding the same modifier continues to function normally after cleanup.

### SR-6: Error Reporting (Server → Device)
- If an input simulation call fails, the server MUST send a JSON error message back over the originating WebSocket connection:
  ```json
  { "error": true, "message": "<human-readable description>" }
  ```

### SR-7: Grid Configuration
- The controller page renders a dynamic grid of buttons. Column count per row is determined by button count (N buttons = N equal-width slots).
- Orientation mode MUST be configurable between three options: `portrait` (fixed), `landscape` (fixed, **default**), or `auto` (show the layout matching the device orientation).
- Configuration lives in a YAML file (`config.yaml`) containing rows of button definitions with label, color, and action metadata.

### SR-8: System Tray & Logging
- The server MUST run as a background process with a Windows system tray icon providing menu items: "Show Log", "Open Web Page", "Quit".
- Selecting "Quit" MUST close active WebSocket clients (running disconnect cleanup) and gracefully stop the HTTP server and application.
- A status indicator on the tray menu MUST show the count of currently connected devices.
- Log entries MUST follow format `[YYYY-MM-DD HH:MM] <message>` and be written to `%LOCALAPPDATA%\quando\log.txt`.
- The server MUST NOT auto-start on Windows login; it runs only when launched manually.

### SR-9: Runtime Configuration Reload
- The server MUST detect changes to `config.yaml` and apply valid configurations without restarting the server process.
- After applying a valid change, the server MUST update the configuration served to new clients and through `/api/config`.
- The server MUST send a `config_changed` notification over WebSocket to connected clients after applying a valid change.
- A client receiving `config_changed` MUST reload its page and render the latest active configuration without requiring manual refresh.
- After each WebSocket connection or reconnection, a client MUST compare its rendered configuration with `/api/config` and reload if they differ.
- If a changed configuration is invalid, the server MUST keep the last valid configuration active, log the error, and not notify clients to reload.

#### Scenario: Valid configuration change
- **WHEN** a valid change to `config.yaml` is detected while the server is running
- **THEN** the server applies the new configuration without restarting
- **AND** connected clients receive `config_changed` and reload to display it

#### Scenario: Invalid configuration change
- **WHEN** a change to `config.yaml` cannot be parsed
- **THEN** the server keeps the last valid configuration active, logs the error, and does not notify clients to reload

## Out of Scope (Deferred)
- Multiple simultaneous controller layouts per server instance
- Accept/reject connection flow between devices  
- Drag-to-hold touch gestures (long press behavior deferred)
- Built-in admin UI for grid configuration (manual YAML editing only in v1)
