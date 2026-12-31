# Tasks

## 1. UI Shell for Touch Trigger & Gamepad Trigger Widgets

- [x] 1.1 Create interactive UI shell for touch `trigger` (`kind: "trigger"`) rendering horizontal/vertical orientation, touch drag gestures, visual level feedback (0.0 to 1.0), text label, color style, and proportional return-to-min decay animation (`V * T` seconds) in Control mode.
- [x] 1.2 Create interactive UI shell for `game_trigger` (`kind: "game_trigger"`) displaying "Left Trigger" / "Right Trigger" (`L2`/`R2`) and analog level feedback in Control mode.
- [x] 1.3 Update property editor dialog (`ComponentEditor.kt`) to support `trigger` (label, color, orientation, inverted, return_to_min, Key/Toggle/Timed Key action with optional `min_hz`/`max_hz`) and `game_trigger` (`gamepad_input` "L2"/"R2", return_to_min, Key/Toggle/Timed Key action) widget types, including Timed Key action configuration tab.
- [x] 1.4 [MANUAL CHECKPOINT] Pause implementation and wait for user visual feedback on the Trigger and Gamepad Trigger widget UI shells before wiring up backend APIs and persistence.

## 2. Server & Client Trigger Widget Integration

- [x] 2.1 Update Go server configuration model and YAML parser (`cmd/server/button_editor.go`, `internal/controller/config.go`) to accept `kind: "trigger"` and `kind: "game_trigger"` with `orientation`, `inverted`, `return_to_min`, `gamepad_input`, and `timed_key` action types (`min_hz`, `max_hz`).
- [x] 2.2 Implement client runtime trigger event mapping, Key/Toggle threshold dispatch (`>= 0.5` active / `< 0.5` inactive), proportional decay (`V * T` seconds), and Timed Key pulse engine (`min_hz` – `max_hz` pulse frequency, duty cycle matching trigger value).
- [x] 2.3 Reconciliation Pass: Compare `git diff` against active delta specs and update specs if necessary.
