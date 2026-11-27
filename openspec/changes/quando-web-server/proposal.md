# Proposal: Remote Input Controller Server (quando_web)

## Summary

Build a Go server application for Windows that provides a web-based remote control interface over local Wi-Fi. Users can send keyboard and mouse inputs from any device on the same network through a browser-accessible grid of configurable buttons, with the server running silently in the background via a system tray icon.

## Motivation & Background

The existing [quando](https://github.com/andrewfstratton/quando) project provides similar functionality but is not yet production-ready for this use case. This implementation focuses on:
- A clean, maintainable Go codebase using [robotgo](https://github.com/go-viper/robotgo) for Windows input simulation
- UK English keyboard layout support (critical difference from US layouts)
- Reliable modifier key reference counting to prevent stuck keys
- Seamless device discovery via QR code in the browser UI

## Scope

### In Scope
- Go server running on Windows with HTTP + WebSocket on a single port (80 → fallback 8080)
- Browser-based controller page accessible over local Wi-Fi
- Grid of configurable colored buttons supporting key press/release, sequences, and typed strings
- Runtime reload of valid `config.yaml` changes, with connected clients notified to reload
- System tray icon for management (show log, open web page, quit, connected device count)
- Log file at `%LOCALAPPDATA%\quando\log.txt` with timestamped entries
- Auto-release all held inputs on device disconnect via reference counting

### Out of Scope (Deferred)
- Accept/reject connection flow between devices
- Multiple simultaneous controller layouts per server instance
- Drag-to-hold touch gestures on buttons
- Built-in admin UI for grid configuration (manual YAML editing only for v1)

## Technical Approach
- **Input simulation**: robotgo library abstracts Windows API details and handles UK layout internally
- **Protocol**: Human-readable JSON over WebSocket with actions: `press`, `release`, `type`, `click`, `move`, `goto`
- **Modifier reference counting**: Physical keys (Ctrl, Shift, Alt, Win) tracked per device; released only when refcount reaches zero across all held combos
- **Grid configuration**: YAML file defining rows of buttons with dynamic column sizing based on button count

## Acceptance Criteria
1. Server starts and serves HTML controller page with QR code showing its IP:port
2. Mobile devices can scan the QR or manually navigate to the URL over Wi-Fi
3. Tapping a button sends the configured input (key press, string, sequence) to Windows
4. Dragging off a held key releases it; dragging off during type cancels pending output
5. Disconnecting a device auto-releases all its held keys via reference counting
6. System tray icon shows connected count and allows log/webpage access
7. Valid configuration edits take effect without restarting the server, and connected clients reload automatically

## Open Questions
- None — all design decisions resolved during specification phase
