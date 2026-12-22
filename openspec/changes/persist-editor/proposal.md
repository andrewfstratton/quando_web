# Proposal

## Why

Currently, when closing or reopening the client (Android, desktop, or browser) or when the server restarts or the client layout changes (e.g. orientation switch), the editor state (selected component, undo/redo history, active file, control mode) is reset, requiring the user to re-navigate and re-select their editing context.

## What Changes

- Implement persistence and automatic restoration of editor state across client restarts, layout changes, and server reconnections.
- Persist loaded config file, active edit/control mode, touch/gamepad mode, selected component, undo/redo history, and clipboard.
- Gracefully handle restoration failures or missing config references without crashing.

## Capabilities

### New Capabilities
- `editor_persistence`: State persistence and restoration across sessions, layout orientation changes, and server reconnections.

## Impact
- Client-side storage and session state restoration logic across multiplatform targets (Android, desktop, browser).
