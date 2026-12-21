# Design

## Context

See proposal.md - Why. The editor redesign shipped in `217e58e`. Gesture handling lives in `ControlModeView.kt` (shared `commonMain`, identical on Android, desktop, and wasmJs): a single tap selects, while double tap and long press select and open the property editor. The main spec still describes the pre-redesign editor with a hold-only trigger.

## Goals / Non-Goals

**Goals:**

- Align the "Component property editing" requirement with the implemented editor UI and the shipped gesture behaviour.
- Merge the desktop and touch open-editor triggers into one modality-agnostic rule.

**Non-Goals:**

- No code changes and no new gestures; the implementation already satisfies the merged requirement.
- Desktop keyboard shortcuts for edit mode are covered by the `component-manipulation` spec (change `2026-12-21-desktop-keyboard-shortcuts`).
- The change name `add-open-config-menu` is historical; this change introduces no config-menu behaviour.

## Decisions

- **Modality-agnostic trigger wording**: state "long press or double click/double tap" rather than per-platform rules, because the shared gesture code behaves identically on every target and a long press also works with a mouse hold. Alternative considered (per-target rules): rejected as it would encode input-device detail the behaviour contract does not need.
- **Drop the click-again-on-selected rule**: it was drafted but never implemented and is redundant with double click; the agreed rule is single-tap-select plus long-press/double-click-edit.
- **Keep the "Select a component on click" and persist/cancel scenarios**: they remain true of the implementation and preserve contracts the drafted delta had silently dropped.

## Risks / Trade-offs

- [Risk] The merged requirement drops the explicit "drag release does not open the editor" sentence from this requirement → Mitigation: the separate "Component drag reordering" requirement keeps the "Drop does not trigger editing" scenario.