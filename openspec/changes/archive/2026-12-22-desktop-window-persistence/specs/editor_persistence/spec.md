# editor_persistence Specification

## Purpose

Defines persistence and restoration of editor state and desktop window bounds across sessions, orientation changes, and server reconnections.

## ADDED Requirements

### Requirement: Desktop window size and position persistence
On desktop targets, the system SHALL persist the window dimensions (width and height) and position (x and y coordinates) when the window is resized or moved, and restore them when the application is reopened.

If the saved monitor or position is no longer available (such as an unplugged second monitor), the application SHALL fallback gracefully to placing the window on the main display while preserving the saved width and height (and maintaining landscape vs portrait orientation).

#### Scenario: Reopening desktop app restores window size and position
- **WHEN** a user closes and reopens the desktop application
- **THEN** the application restores the window to its previous size and position on screen (including multi-monitor setups)

#### Scenario: Saved monitor unavailable falls back to main display
- **WHEN** a desktop application is launched and its saved screen position is on a monitor that is no longer connected
- **THEN** the window falls back to the main display while maintaining the saved width and height orientation
