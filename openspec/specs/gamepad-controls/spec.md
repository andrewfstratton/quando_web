# gamepad-controls Specification

## Purpose

Provides gamepad device detection, connection indicator lighting, gamepad button configuration components, and input name mapping for remote interactions.

## Requirements

### Requirement: Gamepad connection status indication
The system SHALL display a visual indicator showing whether a gamepad is currently connected.

#### Scenario: Gamepad connection state changes
- **WHEN** a gamepad connects or disconnects from the client or server
- **THEN** the UI updates the gamepad connected light indicator to reflect the current connection state

### Requirement: Gamepad button component input naming
A `game_button` item in `config.yaml` SHALL require `gamepad_input` to be one of the 17 canonical button IDs rather than an arbitrary input string, and SHALL continue to support `label`, `color`, `weight`, and `action`.

#### Scenario: Configuring a Game Button
- **WHEN** an operator or client configures a Game Button component
- **THEN** the component utilizes the designated Gamepad Input name for interaction mapping

#### Scenario: Matching multiple game buttons to the same canonical ID
- **GIVEN** two visible `game_button` items in the active layout both configured with `gamepad_input: "X"`
- **WHEN** the runtime matches an incoming gamepad event to canonical ID `"X"`
- **THEN** both `game_button` items execute their configured actions simultaneously

### Requirement: Canonical Gamepad Button ID Set
The system SHALL define the exact set of 17 canonical gamepad button IDs: `"A"`, `"B"`, `"X"`, `"Y"`, `"L1"`, `"R1"`, `"L2"`, `"R2"`, `"Select"`, `"Start"`, `"L3"`, `"R3"`, `"Up"`, `"Down"`, `"Left"`, `"Right"`, `"Home"`.

#### Scenario: Valid canonical button ID in configuration
- **GIVEN** a `config.yaml` containing a `game_button` item with `gamepad_input: "L1"`
- **WHEN** the server loads or validates the configuration
- **THEN** the configuration is accepted as valid
- **AND** the `game_button` is bound to canonical ID `"L1"`

#### Scenario: Invalid button ID rejected on validation
- **GIVEN** a `config.yaml` containing a `game_button` item with `gamepad_input: "LB"` or an empty value
- **WHEN** the server validates the configuration via hot-reload or `/edit` save
- **THEN** the configuration is rejected with a validation error identifying the invalid `gamepad_input`
- **AND** the server retains the last valid configuration

### Requirement: Gamepad Button ID Dropdown Selection
The Visual Grid Editor SHALL allow users to select a `game_button` component's `gamepad_input` exclusively from a dropdown menu containing the 17 canonical button IDs in standard order.

#### Scenario: Selecting a button ID when configuring a game button
- **GIVEN** the user is in Edit Mode in the Visual Grid Editor
- **WHEN** the user creates or selects a `game_button` component
- **THEN** the `gamepad_input` field is rendered as a dropdown menu
- **AND** the dropdown lists all 17 canonical IDs (`"A"` through `"Home"`)
- **AND** selecting an option updates the component's `gamepad_input` to that exact canonical string

#### Scenario: Preserving selected button ID on save and reload
- **GIVEN** a user selects `"R2"` from the `gamepad_input` dropdown and saves the layout
- **WHEN** the configuration is persisted to `config.yaml` and reloaded by connected clients
- **THEN** the saved `game_button` stores `gamepad_input: "R2"`
- **AND** reopening the component in Edit Mode shows `"R2"` selected in the dropdown

### Requirement: Cross-Platform Gamepad Event Matching
The client runtime SHALL normalize gamepad input events from browser, desktop, and Android environments to the 17 canonical button IDs and trigger all matching `game_button` components in the active layout.

#### Scenario: Standard browser gamepad button press
- **GIVEN** a connected controller reporting W3C `mapping: "standard"` in a desktop or mobile browser
- **WHEN** the user presses the physical button at W3C index `0` (bottom face button)
- **THEN** the runtime resolves the event to canonical ID `"A"`
- **AND** all visible `game_button` components with `gamepad_input: "A"` trigger their configured press/hold or toggle action

#### Scenario: Android controller D-Pad reported as axes
- **GIVEN** a controller connected to Android (e.g., Razer Kishi or Bluetooth gamepad) that reports D-Pad input via hat/axis values rather than discrete button indices
- **WHEN** the user presses D-Pad Up on the controller
- **THEN** the runtime normalizes the axis deflection to canonical ID `"Up"`
- **AND** triggers all visible `game_button` components with `gamepad_input: "Up"` until released

#### Scenario: Analog trigger press on desktop or Android
- **GIVEN** a controller whose `L2` or `R2` trigger reports analog values (via button `value` or an analog axis)
- **WHEN** the trigger value crosses the press activation threshold
- **THEN** the runtime emits a press event for canonical ID `"L2"` or `"R2"`
- **AND** emits a release event once the value drops below the release threshold

#### Scenario: Platform-intercepted Home button degradation
- **GIVEN** a desktop OS (e.g., Windows Xbox Game Bar) or Android system intercepts the physical Home/Guide button before the browser receives it
- **WHEN** the physical Home button is pressed
- **THEN** the runtime remains stable without throwing errors
- **AND** triggers `"Home"` whenever the browser/platform does surface button index `16` or an equivalent native Home event

### Requirement: Android Hardware Gamepad Event Capture & Unified Visual Pressed State
The Android client runtime SHALL intercept hardware gamepad key events and generic motion events (`MotionEvent` D-pad hats and analog triggers), mapping them to canonical gamepad inputs. In Control mode (including when the touch view is active), physical gamepad presses and releases SHALL trigger action dispatch and update the visual pressed state of all matching `game_button` components immediately via observable Compose state updates.

#### Scenario: Physical gamepad button press and release in Control mode
- **GIVEN** a physical gamepad connected to Android and the client is displaying the touch or control view
- **WHEN** the user presses and releases a physical gamepad button (e.g., `A` or D-Pad Up or L2 trigger)
- **THEN** the mapped `game_button` action is dispatched (held until release or toggled)
- **AND** the corresponding `game_button` component visually transitions to its pressed state on down and un-presses on up

#### Scenario: Gamepad disconnection and lifecycle safety
- **GIVEN** one or more gamepad buttons are currently held down
- **WHEN** the physical gamepad disconnects or the app activity pauses/loses focus
- **THEN** all held gamepad actions are cleanly released and visual pressed states reset
