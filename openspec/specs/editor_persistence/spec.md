# editor_persistence Specification

## Purpose

TBD - created by archiving change persist-editor. Update Purpose after archive.

## Requirements

### Requirement: Persist and restore editor state across sessions and layout changes
All clients (Android, desktop, and browser) SHALL persist the active editor state and automatically restore it when the client is reopened, when the layout changes, or after a server restart.

The persisted state SHALL include at least:
- The loaded config file
- The active edit/control mode
- The active touch/gamepad mode
- The currently selected component
- The undo/redo history
- The currently copied component (clipboard)

#### Scenario: Client is reopened
- **WHEN** a user closes and reopens the Android, desktop, or browser client
- **THEN** the client reloads the last active config file and restores the edit/control mode, touch/gamepad mode, selected component, undo/redo history, and copied component

#### Scenario: Layout changes while editing
- **WHEN** the client layout changes (such as screen orientation change, window resize, or breakpoint switch)
- **THEN** the client preserves and restores the loaded config file, edit/control mode, touch/gamepad mode, selected component, undo/redo history, and copied component without resetting the editor

#### Scenario: Server is restarted
- **WHEN** the server restarts and a client reconnects or reloads
- **THEN** the client restores the last active config file, edit/control mode, touch/gamepad mode, selected component, undo/redo history, and copied component

#### Scenario: Previously loaded config or selected component no longer exists
- **WHEN** a client attempts to restore persisted state referencing a deleted or unavailable config file or component
- **THEN** the client falls back gracefully without crashing, clears only the invalid references (such as selected component or undo/redo entries tied to the missing config), and preserves valid mode settings
