# Tasks

## 1. Scaffold the Compose Multiplatform project

- [x] 1.1 Create the standalone `client/` Gradle project (settings.gradle.kts, root build with Kotlin 2.5.0 + Compose Multiplatform 1.13.0 + AGP 9.5.3 plugins, committed Gradle wrapper) — verify `gradlew --version` runs from `client/` on a clean checkout
- [x] 1.2 Add the `composeApp` shared module (KMP plugin + Android-KMP library plugin `com.android.kotlin.multiplatform.library` with `kotlin { android { ... } }` DSL, minSdk 26; `jvm("desktop")` with `compose.desktop.application` run config; `wasmJs` executable) plus the `androidApp` module (plain `com.android.application`, manifest, launcher Activity) depending on it, with a placeholder screen — verify `:composeApp:assembleAndroidMain`, `:androidApp:assembleDebug`, `:composeApp:run`, and `:composeApp:wasmJsBrowserDistribution` all succeed
- [x] 1.3 Add `.gitignore` entries for Gradle/Android build outputs and the copied web bundle — verify `git status` stays clean after a full build
- [x] 1.4 Add a `commonTest` smoke test and document client build prerequisites (JDK, Gradle, Android SDK) in the README — verify `:composeApp:allTests` passes and the documented commands run as written

## 2. Shared foundations: model, platform seams, connection

- [x] 2.1 Implement `@Serializable` config model mirroring the server JSON exactly (orientation, portrait/landscape/gamepad layouts, rows with weight, buttons with kind/label/color/gamepad_input/weight, action with type/keys/text) — verify commonTest round-trip tests pass against fixtures captured from real `GET /api/config` and `GET /api/config/yaml?parsed=1` responses
- [x] 2.2 Define `expect`/`actual` seams (`HttpJson`, `WebSocketClient`, `OrientationSource`, `GamepadSource`, address persistence) and implement the OkHttp actuals for Android and desktop — verify both JVM targets compile and seam unit tests pass in `commonTest`
- [x] 2.3 Implement the `wasmJs` actuals using browser-native WebSocket and fetch — verify the wasmJs target compiles and `wasmJsBrowserDistribution` builds with the actuals linked in
- [x] 2.4 Implement WebSocket message encode/decode restricted to `{action, keys, text}` with actions `press`/`release`/`type` — verify unit tests cover all three actions plus text payloads and assert no `key`/`modifiers` fields are ever emitted
- [x] 2.5 Implement the shared reconnect policy (initial 1000 ms, doubling per failure, 30000 ms cap, reset on successful open) with an injectable clock — verify unit tests assert the delay sequence, cap, and reset per the spec scenarios
- [x] 2.6 Implement the connection state machine: open/close status transitions, refetch `GET /api/config` on `config_changed`, and surfacing `{error, message}` — verify unit tests with a fake WebSocket cover the connected/disconnected/reload scenarios

## 3. Server address configuration for native targets

- [x] 3.1 Open the control panel immediately on launch with no address-entry gate: auto-connect to the last used server (most recent persisted connection history entry, falling back to the saved address, then `127.0.0.1:80`), keeping the panel visible with a red server light while connecting or on failure — verify the desktop app launches without an address-entry step and connects to a running server
- [x] 3.2 Wire address persistence per platform: Android SharedPreferences actual, desktop `java.util.prefs` actual — verify the configured address survives an app restart on both targets
- [x] 3.3 Implement same-origin address derivation in wasmJs with no configuration UI — verify the browser dist connects to the server that serves it with zero user configuration
- [x] 3.4 Implement the connection dialog (host/port entry plus previous-connections list) opened from the server status light or the hamburger menu — verify the user can connect to a new address or pick a previous connection
- [x] 3.5 Persist the connection history client-side (one line per address: host, port, last attempt, last success date; most recent first, deduped by host:port) with shared format/parse/record logic in `commonMain` — verify `commonTest` covers the format, malformed-line skipping, attempt/success recording, and UTC date rendering, and the history survives an app restart

## 4. Control mode port

- [x] 4.1 Implement shared layout/orientation resolution (auto-detect with fallback to the other orientation when the preferred layout has no rows; explicit portrait/landscape; gamepad layout in the model) — verify unit tests cover auto and fallback cases matching the legacy `autoOrientation` behavior
- [x] 4.2 Render weighted rows, labels, and buttons with auto-shrinking text in Compose (control mode) — verify rendering matches the legacy page side by side against the same server config
- [x] 4.3 Implement the shared button-behavior state machine (key, toggle, and type actions via pointer or gamepad input) — verify commonTest covers each action type and the exact `{action, keys, text}` sequences dispatched
- [x] 4.4 Wire button activation through the connection state machine to `/ws` dispatch — verify activating a control on the desktop app delivers the expected input to a running server
- [x] 4.5 Implement the standard 17-button gamepad mapping and `gamepad_input` name resolution in commonMain — verify unit tests resolve every name to its standard index per the legacy mapping
- [x] 4.6a Implement `GamepadSource` expect/actual structure and desktop JInput polling actual — verify desktop gamepad polling compiles and polls
- [x] 4.6b Implement `GamepadSource` Android actual (GameController/InputManager)
- [x] 4.6c Implement `GamepadSource` web/wasmJs actual (rAF polling of navigator.getGamepads() with connect/disconnect and visibilitychange)
- [x] 4.7 Add the connection status indicator and gamepad connection indicator to the client UI — verify indicators update correctly on connect/disconnect and gamepad plug/unplug on each target
- [x] 4.8 Build top navigation bar matching legacy DHTML interface (Server/Gamepad center indicators, Control/Edit segmented pill toggle, hamburger menu button, and left-aligned icon toolbar in Edit mode)

## 5. Edit mode port

- [x] 5.1 Implement the editor snapshot flow from `GET /api/config/yaml?parsed=1` (`yaml` + `revision` + parsed `config`) as the edit-mode entry point — verify the editor loads the current layout and revision from a running server
- [x] 5.2a Implement editor state model and selection/clipboard structures
- [x] 5.2b Implement pure state transforms (select, move, resize, delete, copy/cut/paste, row height) and unit tests
- [x] 5.3a Implement edit-mode toggle and selection highlight UI in commonMain
- [x] 5.3b Implement edit-mode manipulation toolbar (delete, copy, cut, paste, row height)
- [x] 5.4 Implement the save flow: targeted edits via PATCH `{revision, layout, row/button, position, insert, changes}` and full saves via PUT `{yaml, revision}` — verify a saved edit persists on the server (reflected by `GET /api/config`) and remains readable by the `/edit` text editor
- [x] 5.5 Implement stale-revision conflict handling: HTTP 409 triggers the legacy "copy your edits and reload" prompt — verify by saving after an external YAML change made through `/edit`
- [x] 5.6 Implement undo/redo with `{yaml, config, revision}` snapshots in shared code — verify unit tests cover push/undo/redo ordering, including snapshots taken after a server-driven reload
- [x] 5.7 Implement configuration file management: list via `/api/configs`, switch via `/api/config/select`, save-as via `/api/config/saveas`, and delete with confirmation via `DELETE /api/config` — verify each operation against a running server per the spec scenarios
- [x] 5.8 Apply `config_changed` live reload in edit mode per the live-reload requirement — verify an external edit reloads the displayed layout without user action

## 6. Server delivery of the browser bundle

- [x] 6.1 Add a Gradle task copying `wasmJsBrowserDistribution` output into `web/client/` — verify `web/client/index.html` exists after running the task
- [x] 6.2 Implement the bundle handler in `internal/webui`: serve `index.html` at `/client` and `/client/`, assets under `/client/*`, `Content-Type: application/wasm` for `.wasm` files, `Cache-Control: no-store` — verify Go tests assert file serving, content types, and headers against the built dist
- [x] 6.3 Implement the fallback page when `web/client/` is missing ("browser client not built" with build instructions) — verify a Go test covers the unbuilt case and the fallback is served
- [x] 6.4 Replace the `/client` template handler (drop `window.layoutConfig` injection) and adjust routing in `cmd/server/main.go` — verify `CGO_ENABLED=0 go build -tags=win ./cmd/server/` and `go test ./...` pass, and the served bundle renders controls fetched via `GET /api/config` in a browser
- [x] 6.5 Document the build/run order in the README (Gradle web build before `go build`, run commands) — verify the documented commands run as written from a clean checkout

## 7. Legacy client removal

- [x] 7.1 Delete `web/index.html`, `web/js/grid.js`, `web/js/ws.js`, and `web/js/grid_gamepad_test.js` — verify no source references remain (grep) and `go build` passes
- [x] 7.2 Remove the `/style.css` and `/js/` static routes from `cmd/server/main.go` — verify those paths 404 while the dashboard (`/`), `/edit`, log, and server pages still serve
- [x] 7.3 Verify the legacy client is no longer served: requests for the old page and its JS assets fail while the new bundle serves at `/client` — verify against a running server per the spec's "Legacy client is no longer served" scenario

## 8. Cross-target integration

- [x] 8.1 Run the full manual parity checklist on Android, desktop, and browser against the same server (rendering, activation semantics, editor operations, reconnect, live reload) — verify every `multiplatform-client` spec scenario passes on every target
- [x] 8.2 Run all automated suites: `go test ./...` and `gradlew :composeApp:allTests` across targets — verify everything is green

## Workflow follow-up

- Land the implementation in the design's migration-plan order, keeping the delivery switch (group 6) and legacy removal (group 7) as separate commits so each can be reverted independently.
- [x] Archive the change once review requirements are satisfied (`openspec archive`), after the parity checklist in 8.1 is recorded — change archived as `2026-12-19-architecture`; parity checklist completed manually per task 8.1.