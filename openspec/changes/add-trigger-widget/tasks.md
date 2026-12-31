# Tasks

## 1. UI Shell for Touch Trigger & Gamepad Trigger Widgets

- [ ] 1.1 Create interactive UI shell for touch `trigger` (`kind: "trigger"`) rendering horizontal/vertical orientation, touch drag gestures, visual level feedback (0.0 to 1.0), text label, color style, and return-to-min decay animation in Control mode.
- [ ] 1.2 Create interactive UI shell for `game_trigger` (`kind: "game_trigger"`) displaying "Left Trigger" / "Right Trigger" (`L2`/`R2`) and analog level feedback in Control mode.
- [ ] 1.3 Update property editor dialog (`ComponentEditor.kt`) to support `trigger` (label, color, orientation, inverted, return_to_min, Key action) and `game_trigger` (gamepad_input "L2"/"R2", return_to_min, Key action) widget types.
- [ ] 1.4 [MANUAL CHECKPOINT] Pause implementation and wait for user visual feedback on the Trigger and Gamepad Trigger widget UI shells before wiring up backend APIs and persistence.

## 2. Server & Client Trigger Widget Integration

- [ ] 2.1 Update Go server configuration model and YAML parser (`cmd/server/button_editor.go`, `internal/controller/config.go`) to accept `kind: "trigger"` and `kind: "game_trigger"` with `orientation`, `inverted`, `return_to_min`, and `gamepad_input` properties.
- [ ] 2.2 Implement client runtime trigger event mapping, Key action threshold dispatch (`>= 0.5` press / `< 0.5` release), and return-to-min timer/decay logic (`dev.quando.client.ui.ControlModeView`, `dev.quando.client.gamepad.GamepadNormalizer`).
- [ ] 2.3 Reconciliation Pass: Compare `git diff` against active delta specs and update specs if necessary.
