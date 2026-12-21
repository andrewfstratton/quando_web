# Tasks

## 1. Server: config model and migration

- [x] 1.1 Reshape `internal/controller.Config` with top-level `touch`/`gamepad` view sections (each `landscape`/`portrait`), normalize legacy files in `Parse`, keep defaults/validation, and update `ActiveLayout`/`AllLayouts` — verify `go test -tags=win ./...` passes
- [x] 1.2 Make layout addressing shape-aware in `cmd/server/button_editor.go` (`touch.landscape`-style names with legacy top-level fallback) and update button-editor tests
- [x] 1.3 Migrate the repo `config.yaml` sample to the new structure

## 2. Server: layout copy endpoint

- [x] 2.1 Implement `POST /api/config/copy_layout` in `cmd/server/config_manager.go`: validate source file/view/orientation, replace the same slot in the active file, emit the normalized structure, and return the updated revision with the existing origin check and revision-conflict rules
- [x] 2.2 Add endpoint tests: successful copy, missing/invalid source, active-file source rejected, legacy source normalized in place

## 3. Client: config model and view state

- [x] 3.1 Update `model/Config.kt` and `model/ConfigJson.kt` to the view-section shape and rewrite `model/LayoutResolution.kt` to resolve view + orientation, dropping `forceGamepad`
- [x] 3.2 Add view state (default Touch) and view-qualified `activeLayoutName`/selection to `App.kt` and `editor/EditorState.kt`, updating PATCH payloads
- [x] 3.3 Add or adjust common tests for layout resolution and editor transforms

## 4. Client: top-bar view toggle

- [x] 4.1 Add pointing-hand and game-controller vector icons to `ui/ToolbarIcons.kt`
- [x] 4.2 Render the segmented Touch | Gamepad pill in `ui/TopNavBar.kt` for Control and Edit mode and wire switching to re-render the selected view in `ui/ControlModeView.kt` and the edit view
- [x] 4.3 Rebuild the web client bundle (`:composeApp:copyWebClient`) and verify the toggle on the browser build

## 5. Client: copy layout menu option

- [x] 5.1 Add the layout-copy call to `connection/ConnectionController.kt`
- [x] 5.2 Add "Copy Layout from…" to the edit-mode menu (config list minus the active file); on success refresh editor state and push the pre-copy undo snapshot
- [x] 5.3 Verify undo/redo after a copy restores the pre-copy layout

## 6. Final checks

- [x] 6.1 Run `go vet -tags=win ./...` and the full Go test suite
- [x] 6.2 Run the client test/build tasks from `client/` and commit