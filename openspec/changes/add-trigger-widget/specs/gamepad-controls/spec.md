# Spec Delta

## ADDED Requirements

### Requirement: Touch Trigger widget configuration and control
The system SHALL support a touch `trigger` widget (`kind: "trigger"`) in controller layouts allowing operators to drag along an axis (horizontal or vertical) to adjust a value from 0.0 to 1.0, with configurable label text, color, width, height, and Key or Toggle actions.

#### Scenario: Touch drag control for Trigger widget
- **WHEN** an operator drags a `trigger` widget in Control mode
- **THEN** dragging along the primary axis (left-to-right for horizontal, down-to-up for vertical) adjusts the value continuously from 0.0 at minimum position to 1.0 at maximum position
- **AND** the UI displays visual level feedback matching the current value

#### Scenario: Key action dispatch at threshold
- **WHEN** a `trigger` or `game_trigger` widget is configured with a Key action
- **THEN** when the trigger value reaches or exceeds `0.5`, the key is pressed
- **AND** when the trigger value drops below `0.5`, the key is released

#### Scenario: Touch Trigger widget properties and styling
- **WHEN** an operator opens the property editor for a `trigger` widget
- **THEN** the editor supports setting label text, color, width %, height %, orientation (horizontal/vertical), inverted (boolean), return_to_min (-1 or 0–99 seconds), and Key action

### Requirement: Gamepad Trigger widget configuration and control
The system SHALL support a `game_trigger` widget (`kind: "game_trigger"`) representing analog gamepad triggers (`"L2"` or `"R2"`, default `"L2"`), which displays "Left Trigger" or "Right Trigger" on the widget display and updates its visual value from 0.0 (unpressed) to 1.0 (fully pressed) as the physical controller trigger is engaged.

#### Scenario: Gamepad Trigger selection and display
- **WHEN** an operator selects or creates a `game_trigger` widget
- **THEN** the `gamepad_input` field defaults to `"L2"` (Left Trigger) with option for `"R2"` (Right Trigger)
- **AND** the widget display renders "Left Trigger" or "Right Trigger" along with visual level fill matching physical trigger engagement

#### Scenario: Gamepad Trigger action dispatch
- **WHEN** a physical gamepad trigger (`L2`/`R2`) is pressed
- **THEN** the matching `game_trigger` widget updates its visual fill from 0.0 to 1.0
- **AND** dispatches its configured Key action when the value is `>= 0.5` (releasing when `< 0.5`)

### Requirement: Return to minimum timing for triggers
The system SHALL support an optional `return_to_min` configuration for trigger widgets (in seconds), defining how the trigger returns to 0.0 upon release.

#### Scenario: Return to minimum behavior on release
- **WHEN** an operator releases a touch or gamepad trigger widget
- **THEN** if `return_to_min` is `-1` (default), the value remains at its last position
- **AND IF** `return_to_min` is `0`, the value resets immediately to 0.0
- **AND IF** `return_to_min` is between `1` and `99` seconds, the value decays back to 0.0 over the specified duration
