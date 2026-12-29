# Proposal

## Why

The client is a browser-only HTML/JavaScript page (`web/index.html` + `web/js/grid.js` + `web/js/ws.js`) served at `/client`. It cannot run as a native app, so Android and desktop users are limited to a browser tab, with no native gamepad/touch integration, no installable app, and no shared codebase across platforms. A Compose Multiplatform (Kotlin) client lets one UI codebase target an Android app, a desktop application, and the browser, while the Go server and its wire protocol stay untouched.

## What Changes

- Add a new Compose Multiplatform client project (Kotlin/Gradle, separate from the Go module) with three targets: **Android app**, **desktop application (JVM)**, and **browser (Compose for Web)**.
- Port the `/client` page at full parity — both modes:
  - **Control mode**: layout rendering from server config (weighted rows, labels, auto-shrinking text), button behaviors (key, toggle, and type actions with modifier-key decoration, activated by pointer or gamepad), WebSocket input dispatch to `/ws` with auto-reconnect, connection status, gamepad connection indicator.
  - **Edit mode**: component selection, drag/resize, delete/copy/cut/paste, height configuration, undo/redo, save via `/api/config`, live reload on `config_changed`.
- Clients obtain their layout via the existing `GET /api/config` endpoint; no changes to the `/ws` wire protocol, input simulation, dashboard, editor, log, tray, or hotspot behavior.
- **BREAKING** (browser delivery): the Go server serves the Compose browser build at `/client`, replacing the legacy HTML client; `web/index.html`, `web/js/grid.js`, `web/js/ws.js`, and `web/js/grid_gamepad_test.js` are removed.
- Development tooling expands beyond Go: JDK, Gradle, and Android SDK join the build environment; README build/run docs are updated.

## Capabilities

### New Capabilities

- `multiplatform-client`: the Quando client as a Compose Multiplatform application — its three platform targets (Android, desktop, browser), shared UI codebase, server connection (address configuration, WebSocket connect/reconnect, config loading and live reload), and delivery of the browser build by the Go server at `/client`.

### Modified Capabilities

None. Existing client-facing requirements (`weighted-button-layout`, `component-manipulation`, `gamepad-controls`, `server-client-entry-pages`) describe behavior that remains satisfied by the new client; the `/ws` protocol and server behavior (`remote-input-controller`, `network-hotspot`) are unchanged.

## Impact

- **New**: top-level Gradle/Kotlin client project (sources, build scripts, Android app manifest, desktop packaging, web bundle) — exact layout decided in design.
- **Removed**: `web/index.html`, `web/js/grid.js`, `web/js/ws.js`, `web/js/grid_gamepad_test.js` (legacy HTML client).
- **Modified (Go server, minimal)**: the `/client` handler and static-file routing serve the compiled Compose web bundle instead of the HTML page; `internal/webui/pages.go` and `cmd/server/main.go` routing adjust accordingly.
- **Unchanged**: `/ws` protocol and message schema, `internal/input` simulation, config management APIs, dashboard (`/`), YAML editor (`/edit`), log pages, tray, hotspot.
- **Dependencies/toolchain**: JDK + Gradle + Android SDK for the client; Go server build (`-tags=win`) unchanged.