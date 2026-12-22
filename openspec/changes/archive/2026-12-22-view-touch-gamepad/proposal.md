# Proposal

## Why

The gamepad layout is a special top-level `gamepad` block with no orientation split, and the client never surfaces it — the Compose client's `forceGamepad` flag is never set anywhere, so only the touch layout is ever displayed. Operators want the gamepad view to be a first-class mode toggled from the top bar, one coherent config file describing both views per orientation, and a way to reuse a layout they like from another config file without hand-editing YAML.

## What Changes

- **BREAKING** (config schema): `config.yaml` moves to top-level `touch` and `gamepad` view sections, each holding `landscape` and `portrait` layouts. Remove the `orientation` mode and use landscape or portrait for both if only one is included. Legacy files (top-level `landscape`/`portrait`/`gamepad`) keep parsing; the server normalizes them in memory and migrates them in place whenever it rewrites the file (button edit, layout copy).
- `GET /api/config` and editor snapshot responses serve the new shape; the Compose client config model and layout resolution are updated to match, replacing `forceGamepad` with an explicit touch/gamepad view selection.
- New top-bar segmented toggle — Touch view (pointing-hand icon) and Gamepad view (game controller icon) — visible in both control and edit mode; the device orientation picks the layout within the selected view.
- New edit-mode menu option "Copy Layout from…": copies the currently viewed view + orientation layout from another config file into the same slot of the active config via a new server endpoint; the change is recorded in the editor's undo history.

## Capabilities

### New Capabilities

(none)

### Modified Capabilities

- `remote-input-controller`: the YAML grid configuration requirement is rewritten for the top-level `touch`/`gamepad` view structure with per-view `landscape`/`portrait` layouts; the device orientation selects the layout within the selected view; new requirements cover legacy-config migration and the cross-configuration layout-copy endpoint.
- `multiplatform-client`: new requirement for the touch/gamepad view toggle in the top bar on every target and mode; new requirement for copying the viewed layout from another configuration with undo support.

## Impact

- Go server: `internal/controller/config.go` (model, parse/migration, validation), `cmd/server/button_editor.go` (view-qualified layout addressing), `cmd/server/config_manager.go` (new `copy_layout` endpoint), tests.
- Compose client (`client/composeApp`): `model/Config.kt`, `model/ConfigJson.kt`, `model/LayoutResolution.kt`, `ui/TopNavBar.kt`, `ui/ToolbarIcons.kt`, `ui/ControlModeView.kt`, `editor/EditorState.kt` + `EditorTransforms.kt` (view-qualified layout names), `App.kt` (view state, copy dialog, undo wiring), common tests.
- Repo `config.yaml` sample migrates to the new shape.
- No new client dependencies; toggle icons follow the existing custom-vector pattern in `ToolbarIcons.kt`.
- Browser bundle must be rebuilt (`:composeApp:copyWebClient`) so `/client` serves the updated client.