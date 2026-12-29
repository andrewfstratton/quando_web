# Design: Standardize Gamepad Button IDs and Cross-Platform Event Matching

## Overview

This design introduces a canonical 17-button ID vocabulary shared across the Go backend (`config.yaml` validation) and the web client (Visual Grid Editor dropdown + Control Mode gamepad event matcher), backed by a platform-aware normalization layer for browser, desktop, and Android inputs.

## Canonical Button ID Registry

The 17 canonical IDs align 1:1 with indices `0–16` of the W3C Gamepad API Standard Gamepad layout:

| Index | Canonical ID | W3C Standard Position | Common Desktop (XInput) | Common Android (`KeyEvent` / `MotionEvent`) |
| :---: | :--- | :--- | :--- | :--- |
| 0 | `A` | Right cluster bottom | A | `KEYCODE_BUTTON_A` |
| 1 | `B` | Right cluster right | B | `KEYCODE_BUTTON_B` |
| 2 | `X` | Right cluster left | X | `KEYCODE_BUTTON_X` |
| 3 | `Y` | Right cluster top | Y | `KEYCODE_BUTTON_Y` |
| 4 | `L1` | Top-left bumper | LB | `KEYCODE_BUTTON_L1` |
| 5 | `R1` | Top-right bumper | RB | `KEYCODE_BUTTON_R1` |
| 6 | `L2` | Bottom-left trigger | LT (analog) | `KEYCODE_BUTTON_L2` / `AXIS_LTRIGGER` / `AXIS_BRAKE` |
| 7 | `R2` | Bottom-right trigger | RT (analog) | `KEYCODE_BUTTON_R2` / `AXIS_RTRIGGER` / `AXIS_GAS` |
| 8 | `Select` | Center cluster left | View / Back | `KEYCODE_BUTTON_SELECT` |
| 9 | `Start` | Center cluster right | Menu / Start | `KEYCODE_BUTTON_START` |
| 10 | `L3` | Left stick press | LS | `KEYCODE_BUTTON_THUMBL` |
| 11 | `R3` | Right stick press | RS | `KEYCODE_BUTTON_THUMBR` |
| 12 | `Up` | Left cluster top | D-Pad Up | `KEYCODE_DPAD_UP` / `AXIS_HAT_Y < -0.5` |
| 13 | `Down` | Left cluster bottom | D-Pad Down | `KEYCODE_DPAD_DOWN` / `AXIS_HAT_Y > 0.5` |
| 14 | `Left` | Left cluster left | D-Pad Left | `KEYCODE_DPAD_LEFT` / `AXIS_HAT_X < -0.5` |
| 15 | `Right` | Left cluster right | D-Pad Right | `KEYCODE_DPAD_RIGHT` / `AXIS_HAT_X > 0.5` |
| 16 | `Home` | Center cluster center | Guide / Xbox | `KEYCODE_BUTTON_MODE` |

## Goals / Non-Goals

**Goals:**
- Establish a single source of truth for the 17 canonical gamepad button IDs (`"A"`, `"B"`, `"X"`, `"Y"`, `"L1"`, `"R1"`, `"L2"`, `"R2"`, `"Select"`, `"Start"`, `"L3"`, `"R3"`, `"Up"`, `"Down"`, `"Left"`, `"Right"`, `"Home"`).
- Replace free-text input for `gamepad_input` in the Visual Grid Editor inspector with a `<select>` dropdown rendering the 17 canonical IDs in standard order.
- Validate `gamepad_input` during layout loading, saving, and hot-reload in both Go backend (`internal/controller/config.go`, `cmd/server/button_editor.go`) and JS/Kotlin frontend models, rejecting invalid values (such as `"LB"` or empty strings) while retaining the last valid configuration.
- Normalize input events across Browser (W3C Gamepad API standard index `0..16`), Desktop (XInput / HID layouts, analog triggers), and Android (Bluetooth / USB controllers, D-pad hat axes `AXIS_HAT_X`/`AXIS_HAT_Y`, analog triggers, and OS Home button interception) into the 17 canonical IDs.
- Support fan-out triggering where multiple visible `game_button` components sharing the same `gamepad_input` ID trigger simultaneously.

**Non-Goals:**
- Custom per-controller button remapping UI or calibration wizards.
- Analog thumbstick continuous axis mapping (X/Y continuous motion).
- Haptic feedback / rumble support.

## Architecture & Component Changes

### 1. Backend Validation (Go — `internal/`)
- Define a package-level slice/set `ValidGamepadButtonIDs` containing the exact 17 strings.
- During `config.yaml` parsing and validation (triggered on startup, 500 ms hot-reload, and `/edit` saves):
  - When `item.Kind == "game_button"`, verify `item.GamepadInput` is present and matches an entry in `ValidGamepadButtonIDs` (exact case-sensitive match).
  - Return a descriptive error (e.g., `invalid gamepad_input "Foo": must be one of A, B, X, Y, ...`) if validation fails, preserving the existing fallback-to-last-valid-config behavior.
- Expose the ordered list of valid IDs so the frontend does not drift.

### 2. Visual Grid Editor UI (`web/`)
- Export `GAMEPAD_BUTTON_IDS` as a frozen array in the exact canonical order:
  ```js
  export const GAMEPAD_BUTTON_IDS = Object.freeze([
    "A", "B", "X", "Y",
    "L1", "R1", "L2", "R2",
    "Select", "Start", "L3", "R3",
    "Up", "Down", "Left", "Right",
    "Home",
  ]);
  ```
- In the `game_button` editor form/inspector:
  - Replace the text input for `gamepad_input` with a `<select>` element populated from `GAMEPAD_BUTTON_IDS`.
  - Default new `game_button` items to `"A"` (or the first unused ID in the current layout, falling back to `"A"`) so newly added items are immediately valid on save.
  - If an existing loaded config ever contains an unrecognized value before validation, display it gracefully or force selection of a valid canonical ID before saving.

### 3. Cross-Platform Gamepad Event Normalization (`web/`)
Introduce a `GamepadNormalizer` module invoked inside the `requestAnimationFrame` polling loop in Control mode. For each connected `Gamepad` snapshot, it produces a `Set<string>` of currently pressed canonical IDs.

#### Strategy by Platform / Mapping Profile
1. **Standard Browser Mapping (`gamepad.mapping === "standard"`):**
   - Covers Chromium/Edge/Safari/Firefox on desktop (Windows XInput, macOS MFi/Xbox/DualSense, Linux) and modern Chrome on Android for most controllers.
   - Iterate `index = 0..16`:
     - For digital buttons (`0–5`, `8–16`): active when `button.pressed === true`.
     - For analog triggers (`6 = L2`, `7 = R2`): apply hysteresis to avoid chatter—press when `button.pressed || button.value >= 0.5`, release when `!button.pressed && button.value <= 0.35`.
2. **Android Quirks (Chrome / WebView / USB-C & Bluetooth Controllers):**
   - Some Android devices/controllers (including certain Razer Kishi modes and generic HID gamepads) report `mapping: ""` or expose D-Pad and triggers on axes even when buttons exist:
     - **Axis D-Pad fallback:** If `buttons[12..15]` are absent or never assert while hat axes exist (commonly `axes[6]`/`axes[7]` or `axes[4]`/`axes[5]` on Android Chrome non-standard profiles), map negative/positive deflections past `±0.5` to `"Left"`/`"Right"` and `"Up"`/`"Down"`.
     - **Axis Trigger fallback:** On non-standard Android profiles where L2/R2 appear on axes (ranging `-1..1` resting at `-1`, or `0..1` resting at `0`), detect resting baseline on connect and trigger `"L2"`/`"R2"` when normalized deflection exceeds `0.5`.
   - **OS-Intercepted Buttons:** Android may intercept Home (`KEYCODE_BUTTON_MODE`) or Select (`KEYCODE_BACK`). Guard array bounds (`index < gamepad.buttons.length`) so missing indices never throw.
3. **Desktop Non-Standard / Native Event Mapping:**
   - **Desktop Browser (`mapping === ""`):** Apply a fallback profile lookup keyed by normalized `gamepad.id` vendor/product substrings (e.g., DirectInput / DualShock / Switch Pro on Firefox/Linux), falling back to positional indices `0..16` with hat-switch axis (`axes[9]` on Windows DirectInput) decoding for `"Up"`, `"Down"`, `"Left"`, `"Right"`.
   - **Native Desktop / Android Event Bridge:** If native desktop or Android key/gamepad events are forwarded over WebSocket or a wrapper bridge, pass them through a `normalizeNativeGamepadEvent(platform, code)` lookup table mapping XInput masks / Android `KEYCODE_*` constants directly to the same 17 canonical IDs.

### 4. State Diffing & Edge Cases
- Maintain `previousPressed: Map<number, Set<string>>` keyed by `gamepad.index`.
- Each frame, compute `pressedNow` and `releasedNow` by diffing against `previousPressed`:
  - `pressedNow`: trigger press / toggle on all visible `game_button` elements whose `gamepad_input` matches the canonical ID.
  - `releasedNow`: trigger release on all matching `game_button` elements (preserving modifier reference counting and key safety on the Go server).
- **Layout / Mode Switch & Disconnect:** Retain existing safety rule—clear active holds on disconnect, and require held buttons to be released before re-triggering after switching layouts or leaving Edit Mode.

## Decisions & Trade-Offs

- **Exact canonical names (`"L1"`, `"R1"`, `"Select"`, `"Start"`, `"Home"`) vs. Xbox names (`"LB"`, `"RB"`, `"View"`, `"Menu"`):** Canonical IDs follow the user-specified standard set so YAML files remain concise, vendor-neutral, and readable.
- **Strict validation vs. silent alias coercion:** Strict validation in Go prevents ambiguous configs; if existing `config.yaml` or `__GAMEPAD__.yaml` files use legacy names, migrate them as part of implementation.
- **Hysteresis on `L2`/`R2` (`0.5` press / `0.35` release):** Prevents rapid key-repeat flicker when an analog trigger hovers near the midpoint.

## Verification Plan

- **Unit tests (Go):** Validate all 17 canonical IDs pass config parsing; verify unknown, lowercase, or empty `gamepad_input` values fail cleanly.
- **Unit tests (JS):** Test `GamepadNormalizer` against recorded mock `Gamepad` snapshots for:
  1. Desktop Chrome (`mapping: "standard"`, Xbox controller).
  2. Desktop Firefox / DirectInput (`mapping: ""`, hat-switch D-Pad).
  3. Android Chrome (Razer Kishi / Bluetooth controller with standard and axis-D-Pad/trigger profiles).
- **Manual E2E:** Add/edit `game_button` in Visual Grid Editor using dropdown, save, and verify press/hold/release in Control mode across desktop browser and Android Chrome.
