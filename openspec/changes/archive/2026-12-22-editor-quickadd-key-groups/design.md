# Design: Tabbed Quick-Add Key Groups in the Component Editor

## Context

See `proposal.md` for motivation. `ComponentEditor.kt` renders the Action tab with a Selected Keys chip list, a "Type key to add" field, and a flat `quickKeys` list (19 chips incl. `Ctrl+C`/`Ctrl+V` and `BackSpace`) in one `FlowRow`. The existing top-level tabs (Component/Style/Action) and the action-type selector (Key/Toggle/Type) are rows of `TextButton` pills; `KeyChip` is a private composable shared by Selected Keys and quick-add chips. The server (`internal/input/combo.go`) normalizes key names case-insensitively and already supports every key in the new groups; `remote-input-controller`'s spec defines the same categories.

## Goals / Non-Goals

**Goals:**
- Replace the flat quick-add row with five tabbed groups inside the Action tab's quick-add section.
- Offer exactly the keys listed in the proposal, using server-canonical spellings.
- Keep chip interaction identical: click adds, already-selected chips show `✓` and are inert.

**Non-Goals:**
- No server, protocol, or `ComponentDraft.changes()` changes; keys remain a space-joined string.
- No media-key group (server category 6) — out of the user's list; can be added as another tab later.
- No changes to the Selected Keys section, the "Type key to add" flow, or editor keyboard shortcuts.

## Decisions

1. **Sub-tabs inside the quick-add section, not new top-level tabs.** A compact row of five group pills (same `TextButton` pill style as the top-level tabs, smaller labels) sits under the "Quick-Add Keys" label; the selected group's chips render below in a `FlowRow`. Alternative considered: accordion/grouped sections — rejected because the request is explicitly "tabbed groups", and tabs keep the dialog height bounded.
2. **Group data as a private file-level list** of `(group label → sub-caption → keys)` entries near `KeyChip`. Keys use canonical spellings from `remote-input-controller` (`Backspace`, not `BackSpace`).
3. **Sub-category captions within a group.** Groups with sub-categories render a small `labelSmall` caption above each chip row: Modifiers & Lock Keys → "Modifiers" / "Lock keys"; Navigation & Arrow Keys → "Arrows" / "Paging & Bounds"; Whitespace & Editing Keys → "Whitespace & Editing" / "Insert & Delete". System Keys and Function Keys render a single chip row with no caption. This mirrors the category structure the user enumerated without adding more tabs.
4. **Default group is the first tab** ("Modifiers & Lock Keys"), held in `remember { mutableStateOf(...) }` scoped to the dialog instance, so reopening the editor resets it.
5. **Drop `Ctrl+C`/`Ctrl+V` quick-add chips.** They are not part of any category; combos remain addable via "Type key to add". Trade-off accepted (see Risks).
6. **Reuse `KeyChip` unchanged** for group chips, preserving `+`/`✓` prefixes and `saving`/already-added inertness.

## Risks / Trade-offs

- [Combo chips removed → less discoverable way to add `Ctrl+C`/`Ctrl+V`] → combos still work via manual entry; if requested, a follow-up can add a Combos tab.
- [Five group pills may crowd narrow dialog widths] → use compact weighted pills in a `Row` (matching the existing action-type selector); worst case the pills wrap via the dialog's existing scrollable column.
- [Browser clients won't see the change until the served bundle is rebuilt] → rebuild with `:composeApp:copyWebClient` (output goes to repo-root `web/client/`) as part of verification.

## Migration Plan

Pure client UI change; no config or protocol migration. Rollback is reverting the `ComponentEditor.kt` change.