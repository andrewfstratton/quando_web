# editor_persistence Specification

## Purpose

Defines persistence and restoration of editor state and desktop window bounds across sessions, orientation changes, and server reconnections.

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

### Requirement: Desktop window size and position persistence
On desktop targets, the system SHALL persist the window dimensions (width and height) and position (x and y coordinates) when the window is resized or moved, and restore them when the application is reopened.

If the saved monitor or position is no longer available (such as an unplugged second monitor), the application SHALL fallback gracefully to placing the window on the main display while preserving the saved width and height (and maintaining landscape vs portrait orientation).

#### Scenario: Reopening desktop app restores window size and position
- **WHEN** a user closes and reopens the desktop application
- **THEN** the application restores the window to its previous size and position on screen (including multi-monitor setups)

#### Scenario: Saved monitor unavailable falls back to main display
- **WHEN** a desktop application is launched and its saved screen position is on a monitor that is no longer connected
- **THEN** the window falls back to the main display while maintaining the saved width and height orientation
