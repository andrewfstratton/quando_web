# Spec Delta

## ADDED Requirements

### Requirement: Trigger and Gamepad Trigger value feedback bar
Touch trigger (`kind: "trigger"`) and gamepad trigger (`kind: "game_trigger"`) widgets SHALL render a clear visual fill bar representing their current value (0.0 to 1.0) in Control mode.

#### Scenario: Visual fill bar on trigger widgets
- **WHEN** a touch trigger or gamepad trigger widget changes its value
- **THEN** a fill bar renders across the widget (horizontally or vertically according to orientation) reflecting the exact value from 0.0 to 1.0

### Requirement: Timed Key smooth pulse pattern merging
Timed Key action pulsing SHALL update its frequency and duty cycle dynamically within an ongoing pulse loop without restarting the coroutine on every touch drag position update, preventing spurious press/release event generation during drag movement.

#### Scenario: Smooth pulse pattern updates during drag
- **WHEN** an operator drags a trigger widget configured with a Timed Key action
- **THEN** the pulse frequency and duty cycle update smoothly inside the active cycle loop, ensuring clean pulse transitions without redundant press/release events
