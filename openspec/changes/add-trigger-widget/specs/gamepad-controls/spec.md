# Spec Delta

## ADDED Requirements

### Requirement: Trigger and Gamepad Trigger output types and action compatibility
Widgets support two output types: **Press/Release** and **Value (0.0 to 1.0)**. Press/release actions (such as `Key`, `Toggle`, `Type`) act on discrete press/release state. Timed Key actions operate on continuous values and cannot receive press/release events directly (substituting Key with a warning). Value outputs (0.0 to 1.0) can be mapped to actions like Text output (displaying a note when applied to press/release actions).

### Requirement: Touch Trigger widget configuration and control
The system SHALL support a touch `trigger` widget (`kind: "trigger"`) in controller layouts allowing operators to drag along an axis (horizontal or vertical) to adjust a value from 0.0 to 1.0, with configurable label text, color, width, height, and action mappings.

#### Scenario: Continuous touch drag for Trigger widget
- **WHEN** an operator drags a `trigger` widget in Control mode across pointer move events
- **THEN** continuous movement updates the value smoothly from 0.0 to 1.0 without stopping or dropping touch event streams
- **AND** the UI displays visual level feedback matching the current value

#### Scenario: Return to min edit dialog UX
- **WHEN** an operator views the `return_to_min` setting in the trigger property editor
- **THEN** a value of `-1` is displayed as an empty field with placeholder text `'disabled'`
- **AND** negative values are prohibited in the input box

### Requirement: Timed Key action pulsing and single pulses-per-second setting
The system SHALL support a Timed Key action (`type: "timed_key"`), pulsing configured key(s) with duty cycle equal to the trigger value (0.0 to 1.0), configured via a single **pulses per second** setting rather than Hz.

#### Scenario: Timed Key pulses per second configuration
- **WHEN** an operator configures a Timed Key action
- **THEN** the editor provides a single setting for pulses per second (defaulting to a human-perceivable pulse rate)
