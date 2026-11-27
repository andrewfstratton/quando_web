# Tasks: Remote Input Controller Server

## Phase 1: Project Setup & Config Schema (4 hours)
- [x] T01 Initialize Go module (`go mod init quando_web`) and add dependencies (robotgo, gorilla/websocket, gopkg.in/yaml.v3)
- [x] T02 Create directory structure per design.md package layout
- [x] T03 Define `config.yaml` schema with orientation + rows/btns; write a parser in `internal/controller/config.go`
- [x] T04 Implement log file writer at `%LOCALAPPDATA%\quando\log.txt` with `[YYYY-MM-DD HH:MM]` timestamp format

## Phase 2: Core Server & WebSocket Hub (6 hours)
- [x] T10 Write HTTP server in `cmd/server/main.go`: bind port 80, fallback to 8080 if `bind failed`
- [x] T11 Implement `/ws` upgrade handler using gorilla/websocket; register new device on open, run cleanup on close
- [x] T12 Build message dispatcher that routes JSON actions (`press`, `release`, `type`, `click`, `move`, `goto`, `sequence`) to the input package
- [x] T13 Inject server IP + port into served `index.html` so the QR code is always current

## Phase 3: Input Simulation & Modifier Ref Counting (8 hours)
- [x] T20 Implement `simulator.go`: thin wrappers around robotgo calls (`KeyToggle`, `TypeString`, `MouseMove`, `MoveRel`, `MouseClick`)
- [x] T21 Build combo tracker in `combo.go` with per-device held-combo table and modifier refcounts
- [x] T22 Wire press/release/sequence actions through the combo tracker — modifiers increment on press, decrement on release; only physical release when refcount hits zero
- [x] T23 Implement disconnect cleanup in `cleanup.go`: snapshot held combos → walk decrements → send physical releases for zero-count keys

## Phase 4: Tray Icon & Logging Integration (3 hours)
- [x] T30 Add systray library; create icon with menu: Show Log / Open Web Page / Quit
- [x] T31 Update tray status text to show connected device count in real time
- [x] T32 "Show Log" → open `%LOCALAPPDATA%\quando\log.txt` in default editor; "Open Web Page" → launch browser on `http://localhost:<port>`
- [x] T33 Wire tray Quit to close WebSocket clients, run disconnect cleanup, and gracefully stop the HTTP server

## Phase 5: HTML Controller UI (10 hours)
- [x] T40 Build responsive grid layout with dynamic columns per row (N buttons = N equal-width slots); support portrait/landscape/separate orientation modes
- [x] T41 Render each button with label, background color from config; apply one of 8 preset LEGO-style colors or a user-specified custom hex
- [x] T42 Implement press+glow visual feedback: highlight on touch-down, brighter glow after long-press threshold (threshold configurable per button)
- [x] T43 Add drag-off handling: `touchend` outside the originating button's bounding box releases held keys but does NOT fire a type action for pending strings
- [x] T44 Wire WebSocket client logic with auto-reconnect on disconnect; send button events as JSON messages matching protocol spec

## Phase 6: Integration, Testing & Polish (4 hours)
- [ ] T50 End-to-end test: scan QR → tap buttons → verify inputs land on Windows desktop
- [ ] T51 Test modifier reference counting with multiple simultaneous held keys across two browser tabs
- [ ] T52 Test disconnect cleanup: close browser tab → confirm all held keys auto-release
- [ ] T53 Verify UK keyboard layout handling (special characters like @, #, £ not swapped by US defaults)
- [ ] T54 Add minimal `README.md` documenting config format, build steps (`go build ./cmd/server/`), and runtime behavior
- [ ] T55 Detect and validate runtime `config.yaml` changes; update the active configuration without restarting and retain the last valid configuration on parse errors
- [x] T56 Broadcast `config_changed` over WebSocket after a valid update; reload connected clients so they fetch the latest configuration
- [ ] T57 Test valid configuration changes without server restart, connected-client reload, and invalid-configuration fallback/logging

## Estimated Total: ~35 hours, plus runtime configuration reload work
