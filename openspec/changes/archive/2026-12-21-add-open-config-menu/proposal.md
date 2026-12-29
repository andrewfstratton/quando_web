# Proposal

## Why

The component editor was redesigned in `217e58e` (tabbed dialog, component-type dropdown, ordered Style tab, key chips), but the `multiplatform-client` spec still describes the pre-redesign editor and a long-press-only open trigger. The delta drafted alongside the redesign also described a desktop-only "click-again-on-selected" trigger that was never implemented. The spec needs to match the shipped behaviour: single tap selects, and the editor opens on long press (touch) or double click/tap.

## What Changes

- Modify the `multiplatform-client` "Component property editing" requirement:
  - Single click/tap selects a component; the property editor opens on long press or double click/double tap, without sending a control action.
  - Editor UI contract: component-type dropdown beside the Component heading, Component/Style/Action tabs (Style and Action omitted for labels), Style tab order (colour, width %, height %), interactive key/toggle chips with quick-add standard key names.
  - Saved changes persist through the revision-based configuration API; cancellation leaves the component unchanged.
- No code changes: the shared `commonMain` gesture handling in `ControlModeView.kt` already implements this exact rule set on every target.

## Capabilities

### New Capabilities

(none)

### Modified Capabilities

- `multiplatform-client`: the "Component property editing" requirement is rewritten to codify the implemented editor UI and the merged open-editor trigger (long press / double click), replacing the hold-only trigger and dropping the unimplemented click-again-on-selected rule.

## Impact

- Spec only: `openspec/specs/multiplatform-client/spec.md`.
- No changes to `client/composeApp` sources; existing gesture behaviour already satisfies the merged requirement.
- Desktop keyboard shortcuts (Ctrl+C/X/V/Z, Delete) belong to the `component-manipulation` spec (archived change `2026-12-21-desktop-keyboard-shortcuts`) and are out of scope here.