# Spec Delta

## ADDED Requirements

### Requirement: Touch/gamepad view toggle
The client MUST render a segmented Touch | Gamepad view toggle in the top navigation bar on every supported target, in both Control mode and Edit mode, with a pointing-hand icon for Touch view and a game-controller icon for Gamepad view. The selected view chooses the `touch` or `gamepad` section the client renders; the device orientation selects the layout within it. Switching views MUST NOT change the active configuration or send control actions.

#### Scenario: Toggle is visible in both modes
- **WHEN** the client displays Control mode or Edit mode
- **THEN** the top bar shows the Touch and Gamepad toggle with the selected view highlighted

#### Scenario: Switching views re-renders the layout
- **WHEN** the operator selects the other view
- **THEN** the client renders that view's layout for the current orientation without reloading the configuration

#### Scenario: Touch view is the default
- **WHEN** the client loads its configuration
- **THEN** Touch view is selected and the touch layout is displayed

### Requirement: Copy layout from another configuration
In Edit mode, the client MUST offer an option to copy the currently viewed layout — the `landscape` or `portrait` layout of the selected touch/gamepad view — from another configuration file into the same slot of the active configuration via the server's layout-copy endpoint. A successful copy MUST be recorded in the editor's undo history, and undo MUST restore the pre-copy layout.

#### Scenario: Copying from the menu
- **WHEN** the operator selects "Copy Layout from…" in Edit mode and picks another configuration
- **THEN** the viewed layout is replaced with that configuration's corresponding layout and the editor refreshes

#### Scenario: Undo restores the copied layout
- **WHEN** the operator undoes a layout copy
- **THEN** the pre-copy layout is restored