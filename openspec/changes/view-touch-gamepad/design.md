# Design

## Context

See proposal.md - Why. Today `config.yaml` is a flat `orientation` plus top-level `landscape`/`portrait` and an optional single `gamepad` layout (`internal/controller/config.go`), and the Compose client only ever shows the touch layouts: `resolveLayoutOrientation`/`resolveLayout` (`model/LayoutResolution.kt`) accept a `forceGamepad` flag that nothing sets. The editor addresses layouts by top-level name (`portrait`/`landscape`/`gamepad` in `cmd/server/button_editor.go` `selectRows`). Undo/redo snapshots (`EditorSnapshotForUndo`) carry the full YAML, parsed config, and revision; restore happens through the full-YAML PUT on `/api/config/yaml` (`saveEditorYaml`), with revision-hash conflict detection on every write. Config-file management (`/api/configs`, `/api/config/select`, `/api/config/saveas`) already lists and switches files in the config directory.

## Goals / Non-Goals

**Goals:**

- Make Touch and Gamepad first-class views toggled from the top bar in both Control and Edit mode, on every target.
- One configuration file describes both views, each with `landscape` and `portrait` layouts.
- Reuse the currently viewed layout from another configuration file through an edit-mode menu option, recorded in the editor's undo history.
- Legacy configs keep working; a file converges to the new structure on its next server-side rewrite.

**Non-Goals:**

- No orientation modes: the `orientation` key is removed entirely; the detected device orientation selects the layout inside the selected view.
- No changes to button semantics, the action model, or gamepad input naming (`gamepad-controls` is untouched).
- No standalone migration CLI; normalization happens inside the running server.
- No automatic synchronization between the touch and gamepad views.

## Decisions

- **Orientation mode removed**: the `orientation` key is gone; the detected device orientation always selects the layout inside the selected view, and an empty preferred layout falls back to the view's other orientation, so a file defining only one orientation layout serves both. Legacy `orientation` values are ignored during normalization.
- **View-qualified layout names end to end**: layouts become `touch.landscape`, `touch.portrait`, `gamepad.landscape`, `gamepad.portrait` in `EditorState.activeLayoutName`, `EditorSelection`, the PATCH payload, and the server's `selectRows`. Alternative — separate `view` + `orientation` state fields — was rejected: selection and undo already carry a layout string, so a qualified name keeps a single source of truth. The view toggle swaps the view component of the active layout name and keeps the orientation component.
- **Server normalizes legacy files in memory; rewrites emit the new structure**: reads never rewrite (`GET /api/config/yaml` stays file-faithful for the editor), while any server-side rewrite (component edit, layout copy) first migrates the document to the `touch`/`gamepad` structure. Legacy `gamepad` rows map to `gamepad.landscape`; the orientation fallback (an empty preferred layout falls back to the other) preserves the legacy orientation-agnostic gamepad behaviour without duplicating rows.
- **`/api/config` always serves normalized JSON**: the Go `Config` struct gains `Touch`/`Gamepad` view sections and `Parse` normalizes legacy input, so the client model only implements the new structure. `ConfigJson`'s `ignoreUnknownKeys`/`coerceInputValues` keep decoding tolerant.
- **Copy is a server endpoint, `POST /api/config/copy_layout`** with `{file, view, orientation}`: the server validates the source file (must exist in the config directory, must not be the active file), replaces the same view+orientation slot in the active file using the existing YAML-node machinery, validates the result, and returns the updated revision with the same origin check and revision-conflict rules as `/api/config/yaml`. Alternative — client-side merge of two YAML documents — was rejected: it would duplicate the YAML surgery logic and bypass revision/conflict handling.
- **Copy undo reuses the existing snapshot mechanism**: after the server accepts, the client pushes the pre-copy `EditorSnapshotForUndo` via `pushUndo`; undo/redo restore through the existing full-YAML PUT. No new history machinery.
- **Toggle UI follows the existing segmented-pill pattern**: a Touch | Gamepad pill next to the Control | Edit toggle in `TopNavBar.kt`, with pointing-hand and game-controller icons as custom vectors in `ToolbarIcons.kt` (no new dependencies). Default view is Touch, preserving today's behaviour. The "Copy Layout from…" option reuses the config list (`GET /api/configs`) minus the active file; picking a file copies immediately, with undo as the recovery path (a confirmation dialog was considered and rejected as redundant with undo).

## Risks / Trade-offs

- [Risk] YAML surgery against legacy documents during migration could mangle unusual files → Mitigation: shape-aware addressing with tests for both structures; the server keeps the last valid configuration when a rewrite fails to parse or validate.
- [Risk] A copy silently overwrites the viewed slot → Mitigation: revision-checked endpoint, the option is edit-mode only, and the change is undoable.
- [Risk] An updated client paired with an old server (or vice versa) sees mismatched shapes → Mitigation: server and client ship together; the server normalizes JSON so an updated client renders any on-disk file.