# Tasks

## 1. Quick-Add Key Groups

- [ ] 1.1 Extract the quick-add keys into internal top-level group data in `ComponentEditor.kt` (five groups — Modifiers & Lock Keys, Navigation & Arrow Keys, Whitespace & Editing Keys, System Keys, Function Keys — each with optional sub-captions and server-canonical key spellings per the spec delta), and add a `ComponentEditorTest` case asserting the group names and exact key lists; verify `.\gradlew.bat :composeApp:desktopTest` passes from `client/`.
- [ ] 1.2 Replace the flat quick-add chip row in the Action tab with a group-pill row plus the selected group's chips (sub-captions where defined, `KeyChip` reuse, `✓`/inert behaviour preserved, first group selected by default), dropping the `Ctrl+C`/`Ctrl+V` and `BackSpace` chips; verify both targets compile (`:composeApp:compileKotlinDesktop` and `:composeApp:compileKotlinWasmJs` from `client/`).

## 2. Verification in the Running App

- [ ] 2.1 Rebuild the served bundle (`.\gradlew.bat :composeApp:copyWebClient` from `client/`) and verify in the browser at `http://localhost/client/`: the Action tab shows the five quick-add group tabs, the selected group's chips render under their sub-captions, clicking a chip appends the key to Selected Keys, an already-selected key's chip shows `✓` and is inert, and manual key entry still works.
- [ ] 2.2 Save a component with keys added from different group tabs and verify the patch persists — the reloaded UI (and `/api/config`) shows the saved keys.

## Workflow follow-up

- Archive the change once review is satisfied (syncs the `component-manipulation` spec).
- Verify the archived result.