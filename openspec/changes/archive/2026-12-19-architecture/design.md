# Design: Compose Multiplatform Client

## Context

See proposal.md — Why. The current client is a browser-only page (`web/index.html` + `web/js/grid.js` + `web/js/ws.js`) served at `/client` as a template that injects `window.layoutConfig` (`internal/webui/pages.go`); static serving is limited to `/style.css` and `/js/`. The migration must port both modes (Control and Edit) to a Compose Multiplatform codebase while leaving the Go server's behavior and the `/ws` wire protocol untouched.

Server contracts the new client must speak (verified against current code):

- **WebSocket `/ws`** (`internal/server/ws.go`): outbound messages are `{action, keys, text}` with `action` one of `press` | `release` | `type`; the server rejects the removed `key`/`modifiers` fields. Inbound: `{action:"config_changed"}` broadcast and `{error, message}` failures.
- **`GET /api/config`**: active configuration JSON — `orientation` (`portrait` | `landscape` | `auto`), `portrait`/`landscape`/`gamepad` layouts; each layout has `rows[]` with `weight` and `buttons[]`; each Button has `kind` (empty/`button`, `label`, `game_button`), `label`, `color`, `gamepad_input`, `weight`, and `action` (`type`: `key` | `type` | `toggle`, plus `keys` list and `text`).
- **Revision-based YAML editing** (`cmd/server/config_editor.go`, `cmd/server/button_editor.go`): `GET /api/config/yaml?parsed=1` returns `{yaml, revision, file, config}`; `PUT` saves a full `{yaml, revision}`; `PATCH` applies targeted structural/property edits `{revision, layout, row, button/target_row/target_button, position, insert, insert_row, delete, changes{kind, label, color, gamepad_input, weight, row_weight, action{type, keys, text}}}` with the server re-serializing the YAML; a stale revision yields HTTP 409 ("configuration changed on disk; copy your edits and reload"). PATCH refuses YAML with anchors/aliases or multiple documents.
- **Config file management** (`cmd/server/config_manager.go`): `GET /api/configs` → `{files, active}`; `POST /api/config/select {file}`; `POST /api/config/saveas {filename, yaml?}` (response includes a fresh `revision`); `DELETE /api/config`.

Legacy behaviors that define parity (from `web/js/grid.js` / `ws.js`): gamepad polling via `requestAnimationFrame` over the 17 standard buttons with `gamepadconnected`/`gamepaddisconnected` events and held-control release on visibility change; orientation auto-detect via `matchMedia("(orientation: portrait)")` with fallback to the other orientation when the preferred layout has no rows; editor undo/redo holding yaml+config+revision snapshots; WebSocket reconnect with 1 s initial delay doubling to a 30 s maximum, reset on success.

Constraints: the Go server builds on Windows with `CGO_ENABLED=0 go build -tags=win ./cmd/server/`; the deployment is a disk-based folder (config.yaml is read from disk at runtime), not a self-contained binary.

## Goals / Non-Goals

**Goals:**

- One shared UI codebase (`commonMain`) with thin `expect`/`actual` seams for platform APIs, building to Android, desktop (JVM), and browser (Kotlin/Wasm) targets.
- Full behavioral parity with the legacy client in both modes, verified per feature group during development.
- Go server delivers the browser build at `/client` with zero changes to the `/ws` protocol or any config API.

**Non-Goals:**

- No changes to `/ws` message schema, input simulation, dashboard (`/`), YAML text editor (`/edit`), log/server pages, tray, or hotspot.
- No new server APIs; the client uses only existing endpoints.
- No native desktop installer (a runnable distribution is enough); no iOS target.
- No compression middleware for the web bundle (noted as future work under Risks).

## Decisions

### 1. Project layout: top-level `client/` Gradle project with a shared `composeApp` module and a separate `androidApp` module

A new `client/` directory holds a standalone Gradle Kotlin Multiplatform project (separate from the Go module) split into two modules: a shared `composeApp` module and an `androidApp` module providing the Android entry point. The split is required by AGP 9: the KMP plugin is no longer compatible with `com.android.application` in the same module, so the Android entry point must be extracted into its own module and the shared module moves to the Android-KMP library plugin (`com.android.kotlin.multiplatform.library`).

- `composeApp` — shared KMP module (`org.jetbrains.kotlin.multiplatform` + `com.android.kotlin.multiplatform.library`) carrying three targets: `androidTarget` (minSdk 26), `jvm("desktop")` (with the `application` plugin for the runnable distribution), and `wasmJs`. Sources split into `commonMain`/`commonTest`, `androidMain`, `desktopMain`, `wasmJsMain`.
- `androidApp` — `com.android.application` module with the manifest and launcher Activity, depending on `composeApp`.

*Alternative considered:* keeping everything in one `composeApp` module with the Android application plugin — rejected: under AGP 9 the KMP plugin is incompatible with `com.android.application`/`com.android.library` in a single module, and JetBrains' migration guidance requires extracting the Android entry point; per-target modules — rejected because they duplicate shared setup.

### 2. Shared-first architecture with expect/actual seams

All logic lives in `commonMain`: config model, connection state machine, reconnect policy, WebSocket message encode/decode, layout/orientation resolution, button-behavior state machines, editor operations and undo/redo, and the Compose UI screens. Platform differences are confined to `expect`/`actual` interfaces: `HttpJson` (REST calls), `WebSocketClient`, `OrientationSource`, `GamepadSource`, and server-address persistence. Unit tests for all shared logic run in `commonTest`.

*Alternatives considered:* reimplementing logic per target — rejected, it guarantees parity drift; putting platform code in shared code via runtime checks — rejected, `expect`/`actual` is the compile-safe idiom.

### 3. Networking: OkHttp on JVM targets, browser interop on wasmJs

Android and desktop use OkHttp for both WebSocket and JSON HTTP (mature, identical on both JVM targets). The `wasmJs` actual uses the browser's native WebSocket and `fetch` through Kotlin/Wasm interop. Connection status and the reconnect policy (shared, see Decision 4) sit above the seam.

*Alternative considered:* Ktor client for all targets — rejected: the wasmJs engine adds dependency weight and maturity risk for no functional gain over browser-native WebSocket/fetch; `java.net.http` — rejected, it has no WebSocket support.

### 4. Wire contract and reconnect semantics kept byte-identical

Outbound messages only ever contain `action`, `keys`, `text` (never `key`/`modifiers`, which the server rejects). Inbound `config_changed` triggers a refetch of `GET /api/config`; `{error, message}` is surfaced as client feedback. The reconnect policy is a pure shared class: initial delay 1000 ms, doubling per failed attempt, capped at 30000 ms, reset to 1000 ms after a successful open — matching legacy `ws.js`.

### 5. Config model mirrors the server JSON exactly

`@Serializable` data classes with the server's field names (`kind`, `label`, `color`, `gamepad_input`, `weight`, `action{type, keys, text}`, `orientation`, `rows`, `weight`), tested by round-tripping fixtures captured from real `GET /api/config` and `GET /api/config/yaml?parsed=1` responses. Row/button weight defaults (100) are handled in rendering, not deserialization.

### 6. Editor persistence uses the revision-based YAML flow

This reconciles the proposal's looser "save via `/api/config`" wording with the actual server APIs: the visual editor works against `GET /api/config/yaml?parsed=1` as its snapshot source (`yaml` + `revision` + parsed `config`), saves targeted structural/property edits via `PATCH` (the server re-serializes YAML, preserving untouched content and comments), and full saves via `PUT {yaml, revision}`. Undo/redo stacks hold `{yaml, config, revision}` snapshots, mirroring the legacy editor. HTTP 409 triggers the legacy conflict prompt (copy edits / reload). Config file management (list/switch/save-as/delete) uses `/api/configs`, `/api/config/select`, `/api/config/saveas`, and `DELETE /api/config`. After a save the server broadcasts `config_changed`, so the saving client reloads like every other client.

*Alternative considered:* always `PUT` full YAML — rejected: it loses PATCH's server-side YAML surgery, diverges from legacy conflict semantics, and would rewrite user YAML formatting on every small edit.

### 7. Browser delivery: Gradle-copied bundle served from disk at `/client`

The `wasmJs` production distribution (`wasmJsBrowserDistribution`) is copied by a Gradle task into `web/client/`. The Go server serves that directory at `/client`: `index.html` at both `/client` and `/client/`, asset lookup under `/client/*`, explicit `application/wasm` content type for `.wasm` files (Go's mime table does not guarantee it), `no-store` caching to match current behavior, and a helpful fallback page ("browser client not built — run the Gradle web task") when the directory is missing. The `/client` template injection (`window.layoutConfig`) is removed — the browser client fetches `GET /api/config` itself, same-origin. `internal/webui` gains the bundle handler; `cmd/server/main.go` drops the `/style.css` and `/js/` routes (only the legacy client referenced them).

*Alternatives considered:* `go:embed` for a self-contained binary — rejected: it couples `go build` to the JDK/Gradle toolchain, forces build artifacts into the repo, and contradicts the existing disk-based deployment (config.yaml is already read from disk). Serving uncompressed without cache-busting filenames — accepted for v1 (see Risks).

### 8. Orientation handling mirrors legacy resolution

Shared resolution logic in `commonMain`: for `orientation: auto`, prefer the detected orientation, falling back to the other when the preferred layout has no rows (parity with legacy `autoOrientation`); explicit `portrait`/`landscape` behave as legacy. Platform detectors behind `OrientationSource`: web via `matchMedia` change events, Android via configuration changes, desktop via window aspect ratio on resize. The `gamepad` layout stays part of the model and editor (PATCH `layout: "gamepad"`), while control-mode rendering follows the orientation rules exactly as the legacy client does.

### 9. Gamepad: shared mapping, per-platform sources

The standard 17-button mapping and `gamepad_input` name resolution live in `commonMain`. Sources behind `GamepadSource`: web polls `navigator.getGamepads()` on animation frames with `gamepadconnected`/`gamepaddisconnected` events; Android uses the GameController/InputManager APIs; desktop polls JInput (`net.java.games.input`). Held controls are released on gamepad disconnect and (web) on `visibilitychange`, matching legacy.

*Alternatives considered:* GLFW/LWJGL on desktop — rejected as a heavy dependency; deferring desktop gamepad — rejected, native gamepad integration is a stated motivation and the spec requires consistent behavior across targets.

### 10. Server address configuration

Native targets open the control panel immediately on launch — no address-entry gate. The client auto-connects to the last used server: the most recent entry of the persisted connection history, falling back to the saved address, then `127.0.0.1:80`. A pending or failed connection keeps the panel visible with the server status light red; the connection dialog (server light or hamburger menu) offers a host/port field and a list of previous connections with last-attempt and last-success dates. Every connect records an attempt and every successful open records the last-success date. The history persists as one line per address (`host<TAB>port<TAB>lastAttemptedAtMillis[<TAB>lastSuccessAtMillis]`, most recent first, deduped by host:port) via Android SharedPreferences and desktop `java.util.prefs`; the shared format/parse/record logic lives in `commonMain` with `commonTest` coverage, and the platform seams only store/read the raw string. The browser build derives `ws://`/`wss://` from its serving origin with no configuration UI, per the spec.

### 11. Toolchain

Kotlin 2.5.0 (Wasm stabilized), Compose Multiplatform 1.13.0, and Android Gradle Plugin 9.5.3 — the latest stable 9.x (9.6.0-rc01 is a pre-release); AGP 9 is why Decision 1 splits the modules, since its KMP plugin is incompatible with `com.android.application`/`com.android.library`. Android minSdk 26; Gradle wrapper committed to the repo. Desktop ships as a runnable distribution via the Gradle `application` plugin (`installDist` + launcher script); native installers are out of scope.

### 12. Top Navigation Bar and Edit Mode Toolbar layout parity

The top bar spans the width of the app header with a dark background (`#1A1A2E`):
- **Center**: Status indicators for Server (green/red dot + "Server") and Gamepad (green/red dot + "Gamepad").
- **Right**: Segmented control pill `[ Control | Edit ]` with the active mode highlighted in blue (`#3498DB`), plus a hamburger menu button `[ ☰ ]`.
- **Left (Edit Mode)**: Icon-based editing toolbar containing:
  - `[ ↶ ]` Undo
  - `[ ↷ ]` Redo
  - Divider
  - `[ 📋 ]` Copy
  - `[ ✂ ]` Cut
  - `[ 📋↙ ]` Paste
  - `[ 🗑 ]` Delete / Trash

## Risks / Trade-offs

- [Kotlin/Wasm and Compose for Web are Beta] → Pin Kotlin 2.5.0 / CMP 1.13.0; the scaffolding task group smoke-builds all three targets before any porting work; platform interop is isolated in `wasmJsMain` actuals so Beta quirks cannot contaminate shared code.
- [Browser Gamepad API only activates after first user interaction] → Same limitation as the legacy client; the connection indicator reflects reality and the parity checklist documents it.
- [JInput is aging; desktop gamepad support may be fragile] → Isolated behind the `GamepadSource` actual so it can be swapped without touching shared code; Windows-first, consistent with the server platform.
- [Web bundle is far larger than the legacy JS, and the server has no compression] → Accepted for v1; revisit with a gzip middleware as a follow-up change if load time matters.
- [`web/client/` must exist before a release `go build`/deploy] → Fallback page with build instructions, README build-order documentation, and a Go test covering the unbuilt case.
- [Editor 409 conflict handling diverges from legacy UX] → Mirror the legacy message and prompt; verify against the real server with a concurrent external edit.
- [Removing legacy assets invalidates cached pages] → `/client` keeps the same URL and serves `no-store`; the removal lands as its own commit so it can be reverted independently.
- [Gamepad parity needs hardware on Android/desktop] → Mapping logic is unit-tested in `commonTest`; hardware checks are manual items in the integration checklist.

## Migration Plan

1. Scaffold the Gradle project and smoke-build all three targets (placeholder screen) — toolchain risk retired first.
2. Port shared foundations (model, platform seams, connection/reconnect) with unit tests.
3. Port Control mode; while the legacy page is still served, compare rendering and behavior side-by-side against the same server.
4. Port Edit mode, including the revision-based save flow and config file management.
5. Add native server-address configuration; verify browser same-origin connection.
6. Server switch: serve the bundle at `/client` (commit), then remove legacy assets and dead routes (separate commit).
7. Final cross-target parity pass, README build/run docs, full test suites.

Rollback: steps 6's two commits are independent — reverting the delivery switch restores the template page; reverting the removal restores legacy assets from git history. Until step 6 the legacy client is untouched, so development can always be verified against it.

## Open Questions

- Exact Android compile/target SDK levels and desktop launcher-script details — implementation-level, answers later without changing the specs or task breakdown.
- Whether to add compression (gzip/brotli) for the web bundle in a follow-up — performance-only, safely deferrable.