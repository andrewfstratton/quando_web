# Proposal: Support Standard Keyboard Shortcuts and Visual Feedback for Edit Actions

## Why

Desktop users expect standard keyboard shortcuts (`Ctrl+C` for Copy, `Ctrl+X` for Cut, `Ctrl+V` for Paste, `Delete` / `Backspace` for Delete, and `Ctrl+Z` / `Ctrl+Y` for Undo/Redo) in Edit Mode. Adding these shortcuts alongside visual pressed/released feedback on the corresponding toolbar action icons improves productivity and responsiveness.

## What Changes

- Add keyboard shortcut event handling (`Modifier.onKeyEvent`) in Edit Mode for standard clipboard operations (`Ctrl+C`, `Ctrl+X`, `Ctrl+V`, `Delete`/`Backspace`) and history operations (`Ctrl+Z`, `Ctrl+Y`).
- Ensure toolbar action buttons in `TopNavBar.kt` show visual pressed and released feedback when activated either via mouse click or keyboard shortcut.

## Capabilities

### New Capabilities
- None

### Modified Capabilities
- `component-manipulation`: Add requirements for desktop keyboard shortcuts for cut, copy, paste, delete, undo, and redo in edit mode, with visual press/release feedback on toolbar icons.

## Impact

- **Client Layout (`App.kt`, `TopNavBar.kt`)**: Add `Modifier.onKeyEvent` for keyboard shortcut handling and visual activation state on toolbar buttons.
- **Specs (`component-manipulation/spec.md`)**: Document keyboard shortcut support and icon feedback.
