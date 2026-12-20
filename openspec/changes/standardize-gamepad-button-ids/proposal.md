# Proposal: Standardize Gamepad Button IDs and Cross-Platform Event Matching

## Why

Gamepad button components (`kind: game_button`) currently rely on free-form or browser-specific `gamepad_input` strings, which makes configuration error-prone and inconsistent across devices. Standardizing on a fixed set of 17 canonical button IDs—selected via a dropdown in the Visual Grid Editor—and normalizing incoming gamepad events across browser, desktop, and Android ensures that a single `config.yaml` layout works predictably regardless of controller or platform.

## What Changes

- **BREAKING**: Enforce strict validation of `gamepad_input` on `game_button` components against the canonical set of 17 button IDs (`"A"`, `"B"`, `"X"`, `"Y"`, `"L1"`, `"R1"`, `"L2"`, `"R2"`, `"Select"`, `"Start"`, `"L3"`, `"R3"`, `"Up"`, `"Down"`, `"Left"`, `"Right"`, `"Home"`). Legacy or arbitrary `gamepad_input` strings will fail validation during `config.yaml` load and save.
- Replace free-text input for `gamepad_input` on `game_button` items in the Visual Grid Editor inspector with a `<select>` dropdown populated with the 17 canonical button IDs.
- Introduce single source of truth canonical enum definitions in Go backend config validation and JS frontend runtime/editor modules.
- Implement client-side gamepad input normalization layer that translates raw inputs across Browser W3C Gamepad API, Desktop (Windows/macOS/Linux XInput/HID), and Android (Chrome/WebView with Bluetooth/USB-C controllers) into the 17 canonical IDs before matching and dispatching events to `game_button` components.

## Capabilities

### New Capabilities
- None

### Modified Capabilities
- `gamepad-controls`: Standardize `gamepad_input` properties to 17 canonical button IDs with dropdown selection in the editor, backend/frontend schema validation, and cross-platform event normalization across browser, desktop, and Android.

## Impact

- **Backend (Go)**: YAML parser / config validator for `game_button` components to validate `gamepad_input` against 17 canonical IDs.
- **Frontend Editor (JS/HTML)**: Visual Grid Editor inspector for `game_button` items to replace text input with dropdown selection; `/edit` raw YAML editor schema validation.
- **Frontend Client Runtime (JS)**: Gamepad input event adapter/normalizer for W3C Gamepad API (standard indices 0–16), Desktop XInput/HID mappings, and Android Bluetooth/USB gamepad axis/button mappings.
