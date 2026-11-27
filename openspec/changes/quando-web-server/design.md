# Design: Remote Input Controller Server

## Architecture Overview

```
┌───────────────────────────────────────────────────────┐
│  Windows Host                                            │
│                                                        │
│  ┌──────────────┐    ┌──────────────┐    ┌─────────┐ │
│  │ Tray Icon    │◄──►│ HTTP Server   │◄──►│ robotgo │ │
│  │ (sys tray)   │    │ :80/:8080     │    │ DLL     │ │
│  │ + log viewer │    │ /ws endpoint  │    │         │ │
│  └──────────────┘    └──────┬───────┘    └─────────┘ │
│                             │                          │
│                    ┌───────▼────────┐                  │
│                    │ WebSocket Hub  │                  │
│                    │ + Device Mgr   │                  │
│                    └───────┬────────┘                  │
│                            │                           │
│                   ┌────────▼────────┐                  │
│                   │ Held-Input Table │                  │
│                   │ (ref counting)  │                  │
│                   └─────────────────┘                  │
└───────────────────────────────────────────────────────┘
                              ↕ WebSocket / JSON
                     ┌────────▼────────┐
                     │   Browser       │
                     │   (phone/tablet)│
                     │   QR code URL   │
                     └─────────────────┘
```

## Package Structure

```
quando_web/
├── main.go                          # Entry point: init tray + start server
├── config.yaml                      # Grid layout configuration
├── go.mod / go.sum
│
├── cmd/server/
│   └── main.go                      # Server bootstrap (HTTP listen, tray init)
│
├── internal/
│   ├── server/
│   │   ├── http.go                  # HTTP handler: serve index.html, QR generation
│   │   └── ws.go                    # WebSocket hub + message dispatcher
│   │
│   ├── input/
│   │   ├── simulator.go             # robotgo wrappers (key toggle, mouse, type)
│   │   ├── combo.go                 # Press/release with modifier ref counting
│   │   └── cleanup.go               # Disconnect handler: walk held combos → release
│   │
│   ├── controller/
│   │   ├── device.go                # Per-device state (held keys, modifiers)
│   │   └── config.go                # Load and reload YAML grid layout
│   │
│   └── tray/
│       └── icon.go                  # System tray menu + status updates
│
├── web/
│   ├── index.html                   # Controller page template (injected IP/port)
│   ├── style.css                    # Grid layout + glow animations
│   └── js/
│       ├── ws.js                    # WebSocket connection + reconnect logic
│       └── grid.js                  # Render buttons, handle touch/mouse events
│
├── logs/                            # Optional: append-only log output
└── %LOCALAPPDATA%\quando\log.txt  # Persistent log file (Windows)
```

## Key Design Decisions

### 1. HTTP + WebSocket on Single Port
- Use `http.ServeMux` with `/ws` for upgrade, root path serves HTML
- Avoids firewall prompts and simplifies discovery to one port number
- Fallback logic: try bind :80 → if `bind: address already in use`, try :8080

### 2. Modifier Reference Counting Model
```go
type heldCombo struct {
    deviceID   string
    key        string          // "A", "Shift", etc.
    modifiers  []string        // e.g. ["ctrl", "shift"]
}

// Per-device map: combo → refcount of each physical modifier key
refCounts := map[string]int{ "Ctrl": 2, "Shift": 1 }
```
- On `press`: increment refcounts for all modifiers in the combo
- On `release` or disconnect: decrement; only call robotgo's release when count hits zero
- Prevents stuck keys when multiple buttons share a modifier

### 3. Sequence Actions
A single JSON message carries an ordered list of sub-actions:
```json
{ "action": "sequence", "steps": [
    { "type": "press",  "key": "Shift" },
    { "type": "type",   "text": "Hello" },
    { "type": "release","key": "Shift" }
]}
```
The server processes steps sequentially, maintaining modifier state across them.

### 4. Disconnect Cleanup Algorithm
1. Snapshot device's held combos into a list
2. For each combo: decrement refcount for its key and all modifiers
3. If any refcount drops to zero → send physical `release` via robotgo
4. Remove the device from the active table

### 5. Browser Discovery
- Server embeds its own LAN IP + port into `index.html` at startup
- A small QR code library (e.g., `qrcode-terminal` on server side, or client-side `qrcode.js`) renders it in the HTML page
- No separate endpoint needed — one URL covers everything

### 6. Configuration File Format (YAML)
```yaml
orientation: landscape          # portrait | landscape | separate
portrait:                       # only used when orientation == "separate"
  rows: ...
landscape:                      # always present (default layout)
  rows:
    - buttons:
        - label: "A"
          color: blue
          action:
            type: key
            key: A
        - label: "B"
          color: red
          action:
            type: sequence
            steps:
              - type: press;  key: Shift
              - type: type;   text: "!"
              - type: release; key: Shift
```

### 7. Runtime Configuration Reload
- Monitor `config.yaml` while the server is running. Parse a changed file into a new configuration before replacing the active configuration.
- Serve the active configuration through `/api/config` and inject it into newly loaded client pages.
- After a valid configuration is activated, broadcast `{"action":"config_changed"}` to connected clients over WebSocket.
- On `config_changed`, clients reload the current page; initialization fetches and renders the latest configuration.
- If parsing fails, retain the last valid configuration, log the error, and do not send a reload notification.

## Error Handling

- robotgo failures → `{error: true, message: "..."}` sent back over WebSocket to originating device
- Port bind failure (neither 80 nor 8080 available) → log error + exit with code 1
- YAML config parse failure at startup → use built-in default grid; log warning
- YAML config parse failure during runtime reload → retain the last valid configuration; log the error and do not notify clients
- WebSocket close on unexpected disconnect → run cleanup routine

## Security Considerations

- Local network only — no authentication required (out of scope for v1)
- Server binds to all interfaces (`0.0.0.0`) so LAN devices can connect
- No TLS in v1 (local network trust model); can be added later if needed
