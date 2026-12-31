# Spec Delta

## ADDED Requirements

### Requirement: Touch Trigger widget configuration and control
The system SHALL support a touch `trigger` widget (`kind: "trigger"`) in controller layouts allowing operators to drag along an axis (horizontal or vertical) to adjust a value from 0.0 to 1.0, with configurable label text, color, width, height, and Key, Toggle, or Timed Key actions.

#### Scenario: Touch drag control for Trigger widget
- **WHEN** an operator drags a `trigger` widget in Control mode
- **THEN** dragging along the primary axis (left-to-right for horizontal, down-to-up for vertical) adjusts the value continuously from 0.0 at minimum position to 1.0 at maximum position
- **AND** the UI displays visual level feedback matching the current value

#### Scenario: Key or Toggle action dispatch at threshold
- **WHEN** a `trigger` or `game_trigger` widget is configured with a Key or Toggle action
- **THEN** when the trigger value reaches or exceeds `0.5`, the key or toggle is activated (pressed / toggled on)
- **AND** when the trigger value drops below `0.5`, the key or toggle is deactivated (released / toggled off)

#### Scenario: Touch Trigger widget properties and styling
- **WHEN** an operator opens the property editor for a `trigger` widget
- **THEN** the editor supports setting label text, color, width %, height %, orientation (horizontal/vertical), inverted (boolean), return_to_min (-1 or 0–99 seconds), and Key, Toggle, or Timed Key action

### Requirement: Gamepad Trigger widget configuration and control
The system SHALL support a `game_trigger` widget (`kind: "game_trigger"`) representing analog gamepad triggers (`"L2"` or `"R2"`, default `"L2"`), which displays "Left Trigger" or "Right Trigger" on the widget display and updates its visual value from 0.0 (unpressed) to 1.0 (fully pressed) as the physical controller trigger is engaged.

#### Scenario: Gamepad Trigger selection and display
- **WHEN** an operator selects or creates a `game_trigger` widget
- **THEN** the `gamepad_input` field defaults to `"L2"` (Left Trigger) with option for `"R2"` (Right Trigger)
- **AND** the widget display renders "Left Trigger" or "Right Trigger" along with visual level fill matching physical trigger engagement

#### Scenario: Gamepad Trigger action dispatch
- **WHEN** a physical gamepad trigger (`L2`/`R2`) is pressed
- **THEN** the matching `game_trigger` widget updates its visual fill from 0.0 to 1.0
- **AND** dispatches its configured Key or Toggle action at the `>= 0.5` threshold, or Timed Key action based on value ratio

### Requirement: Proportional return to minimum decay
The system SHALL support an optional `return_to_min` configuration for trigger widgets (in seconds), defining how the trigger returns to 0.0 upon release. The return duration SHALL scale linearly with the starting value, where `return_to_min` specifies the duration to return from maximum value 1.0 to 0.0.

#### Scenario: Proportional decay on release
- **WHEN** an operator releases a touch or gamepad trigger widget at current value `V` (between 0.0 and 1.0)
- **THEN** if `return_to_min` is `-1` (default), the value remains at `V`
- **AND IF** `return_to_min` is `0`, the value resets immediately to 0.0
- **AND IF** `return_to_min` is `T` seconds (`1` to `99`), the value decays to 0.0 over a duration of `V * T` seconds

### Requirement: Timed Key action pulsing and frequency settings
The system SHALL support a Timed Key action (`type: "timed_key"`), where a trigger value (0.0 to 1.0) pulses the configured key(s) with duty cycle equal to the value. The Timed Key action SHALL provide optional settings for minimum pulses per second (`min_hz`, default 3 Hz) and maximum pulses per second (`max_hz`, default 10 Hz).

#### Scenario: Timed Key pulse duty cycle
- **WHEN** a trigger widget configured with a Timed Key action has value `V`
- **THEN** a value of `0.0` leaves the key unpressed (0% duty cycle)
- **AND** a value of `1.0` keeps the key continuously pressed (100% duty cycle)
- **AND** a value of `0.5` presses the key 50% of each cycle and releases it 50% of each cycle

#### Scenario: Timed Key custom frequency bounds
- **WHEN** an operator configures custom `min_hz` and `max_hz` settings for a Timed Key action
- **THEN** the active pulse frequency scales between the specified minimum and maximum pulses per second instead of the defaults (3 Hz to 10 Hz)
