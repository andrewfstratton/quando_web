# Tasks

## 1. Backend Canonical IDs & Config Validation (`internal/`)

- [x] 1.1 Define package-level `ValidGamepadButtonIDs` containing the exact 17 canonical IDs in standard order (`"A"`, `"B"`, `"X"`, `"Y"`, `"L1"`, `"R1"`, `"L2"`, `"R2"`, `"Select"`, `"Start"`, `"L3"`, `"R3"`, `"Up"`, `"Down"`, `"Left"`, `"Right"`, `"Home"`) in `internal/controller/config.go`.
- [x] 1.2 Update `config.yaml` parsing and validation (startup, 500 ms hot-reload, and `/edit` saves) so items with `kind: game_button` require a non-empty, exact case-sensitive match in `ValidGamepadButtonIDs`, returning a descriptive validation error and retaining the last valid configuration on failure.
- [x] 1.3 Expose or align the canonical ID list with the frontend (via config/metadata endpoint or shared constant) to prevent drift.
- [x] 1.4 Migrate any existing `game_button` entries in `config.yaml`, `__GAMEPAD__.yaml`, and `test.yaml` that use legacy `gamepad_input` names to the 17 canonical IDs.

## 2. Visual Grid Editor Dropdown (`web/`)

- [ ] 2.1 Export `GAMEPAD_BUTTON_IDS` as a frozen array in the exact canonical order (`"A"` through `"Home"`) in `web/`.
- [ ] 2.2 Replace the free-text `gamepad_input` field in the `game_button` editor form/inspector with a `<select>` dropdown populated exclusively from `GAMEPAD_BUTTON_IDS`.
- [ ] 2.3 Default newly created `game_button` items to `"A"` (or the first unused canonical ID in the current layout, falling back to `"A"`).
- [ ] 2.4 Handle any pre-existing unrecognized `gamepad_input` value gracefully in Edit Mode and require selecting a valid canonical ID before saving.
- [ ] 2.5 Verify round-trip persistence: saving updates `config.yaml` with the selected canonical `gamepad_input` and reloading Edit Mode pre-selects that option in the dropdown.

## 3. Cross-Platform Gamepad Event Normalization & Dispatch (`web/`)

- [ ] 3.1 Create the `GamepadNormalizer` module invoked inside the `requestAnimationFrame` polling loop in Control mode, returning a `Set<string>` of pressed canonical IDs per `gamepad.index`.
- [ ] 3.2 Implement W3C standard mapping (`gamepad.mapping === "standard"`) for indices `0–16`, with digital buttons active when `button.pressed === true` and analog triggers (`L2`/`R2`) applying hysteresis (press `>= 0.5`, release `<= 0.35`).
- [ ] 3.3 Implement Android quirks handling (Chrome / WebView / USB-C & Bluetooth controllers), including axis D-Pad fallback (`axes[6]`/`axes[7]` or `axes[4]`/`axes[5]`), axis trigger fallback for `L2`/`R2`, and array-bounds guards (`index < gamepad.buttons.length`) for OS-intercepted `Home` or `Select` buttons.
- [ ] 3.4 Implement desktop non-standard mapping (`mapping === ""`) fallback keyed by normalized `gamepad.id` vendor/product substrings and DirectInput hat-switch axis (`axes[9]`) decoding.
- [ ] 3.5 Add `normalizeNativeGamepadEvent(platform, code)` lookup table mapping XInput masks and Android `KEYCODE_*` constants to the 17 canonical IDs.
- [ ] 3.6 Implement `previousPressed` (`Map<number, Set<string>>`) frame diffing (`pressedNow` / `releasedNow`) to trigger press/hold or toggle actions on all visible matching `game_button` elements, preserving disconnect-clear and layout/mode-switch release safety rules.

## 4. Testing & Verification

- [ ] 4.1 Run Go unit tests verifying all 17 canonical IDs pass config validation and that unknown, lowercase, or empty `gamepad_input` values fail cleanly.
- [ ] 4.2 Run JS unit tests for `GamepadNormalizer` against recorded mock `Gamepad` snapshots for Desktop Chrome standard, Desktop Firefox DirectInput, and Android Chrome (Razer Kishi / Bluetooth).
- [ ] 4.3 Perform manual E2E verification: add/edit `game_button` items via Visual Grid Editor dropdown, save, and verify press/hold/release, multi-button matching, and graceful `Home` interception handling in Control mode on desktop browser and Android Chrome.
