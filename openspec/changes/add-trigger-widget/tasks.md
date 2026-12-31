# Tasks

## 1. Trigger Widget Refinements & Bug Fixes

- [x] 1.1 Fix touch trigger drag handling in Control mode so pointer move events continue updating trigger values smoothly without stopping.
- [x] 1.2 Update property editor `ComponentEditor.kt` so `return_to_min` displays `-1` as empty with placeholder `'disabled'` and rejects negative values.
- [x] 1.3 Update property editor for Timed Key action to use a single **pulses per second** setting instead of min/max Hz.
- [x] 1.4 Implement validation and substitution rules for action types (substituting Key with a warning when Timed Key receives press/release, and showing notes when 0.0-1.0 value output applies to press/release actions).
- [x] 1.5 Fix Timed Key coroutine desync on re-touch by ensuring `try { ... } finally { machine.release(keys) }` cleans up pressed keys when the effect restarts or cancels.
- [x] 1.6 Implement off-widget drag boundary handling (dragging past min -> 0.0, dragging past max -> 1.0, dragging to the side -> release behavior) and Timed Key frequency scaling (1 Hz to 10 Hz scaling with value).
- [x] 1.7 Ensure trigger widgets render a visible value fill bar and refactor Timed Key pulsing to update frequency/duty-cycle dynamically within a single continuous coroutine loop without restarting on every drag move.
- [x] 1.8 Reconciliation Pass: Compare `git diff` against active delta specs and update specs if necessary.
