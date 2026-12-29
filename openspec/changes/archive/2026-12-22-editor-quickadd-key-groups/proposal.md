# Proposal: Tabbed Quick-Add Key Groups in the Component Editor

## Why

The component editor's Action tab currently offers a single flat row of 19 quick-add key chips (a mix of modifiers, arrows, a few function keys, and combos such as `Ctrl+C`), which is hard to scan and stops scaling as the curated set grows. The server already supports and formally categorizes the full set of Windows named keys (`remote-input-controller` spec), so the editor's quick-add list should mirror those categories as tabbed groups for faster discovery.

## What Changes

- Replace the flat quick-add key chip row in the Action tab with **tabbed key groups**; each tab lists the keys of one category:
  1. **Modifiers & Lock Keys** — Modifiers: `Shift`, `Ctrl`, `Alt`, `Win`; Lock keys: `CapsLock`, `NumLock`, `ScrollLock`
  2. **Navigation & Arrow Keys** — Arrows: `Left`, `Right`, `Up`, `Down`; Paging & Bounds: `PageUp`, `PageDown`, `Home`, `End`
  3. **Whitespace & Editing Keys** — `Backspace`, `Tab`, `Enter`, `Escape`, `Space`; `Insert`, `Delete`
  4. **System Keys** — `PrintScreen`, `Pause`, `Menu`
  5. **Function Keys** — `F1`–`F12`
- Preserve existing quick-add behaviour: a chip whose key is already selected shows as checked and is inert; clicking an available chip appends the key to Selected Keys.
- Drop the flat-list extras that are not part of the categories: the `Ctrl+C`/`Ctrl+V` combo chips (combos remain addable via the "Type key to add" field) and the `BackSpace` spelling in favour of the server-canonical `Backspace`.

## Capabilities

### New Capabilities

- None

### Modified Capabilities

- `component-manipulation`: The "Component property editing" requirement changes — quick-add key chips are organised into tabbed groups mirroring the server's named-key categories (Modifiers & Lock Keys, Navigation & Arrow Keys, Whitespace & Editing Keys, System Keys, Function Keys) instead of one flat chip list.

## Impact

- **Client editor UI (`ComponentEditor.kt`)**: quick-add section gains a group-tab row and per-group key data; chip interaction logic is unchanged.
- **Specs (`component-manipulation/spec.md`)**: the "Action type and key chips management" scenario is updated to describe tabbed quick-add groups.
- **No server or protocol changes**: keys remain a list of name strings; the server already normalizes every listed name (`internal/input/combo.go`).