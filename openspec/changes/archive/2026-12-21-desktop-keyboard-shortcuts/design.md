# Design: Support Standard Keyboard Shortcuts and Visual Feedback for Edit Actions

## Context

See `proposal.md` for background. Desktop users need keyboard shortcuts (`Ctrl+C`, `Ctrl+X`, `Ctrl+V`, `Delete`/`Backspace`, `Ctrl+Z`, `Ctrl+Y`) for editing components, along with visual button press/release states on toolbar icons.

## Goals / Non-Goals

**Goals:**
- Implement `Modifier.onKeyEvent` in `App.kt` for Edit Mode keybindings.
- Ensure toolbar buttons in `TopNavBar.kt` show tactile press/release feedback.

**Non-Goals:**
- Changes to server-side patch APIs.
