# Spec Delta

## MODIFIED Requirements

### Requirement: YAML grid configuration
The controller configuration file (`config.yaml`) MUST define two top-level view sections, `touch` and `gamepad`, each holding `landscape` and `portrait` layout sections of rows of button definitions with label, color, and action metadata, below the shared `orientation` mode. Rows render as a dynamic grid of buttons; column count per row is determined by the button count and item widths follow the configured weights (see the weighted-button-layout capability), defaulting to equal widths.

#### Scenario: Row renders its configured buttons
- **WHEN** the client loads a row definition containing N buttons
- **THEN** it renders those N buttons in the row with their weights determining the widths

#### Scenario: View sections hold orientation layouts
- **WHEN** the configuration defines `touch.landscape`, `touch.portrait`, `gamepad.landscape`, and `gamepad.portrait` sections
- **THEN** the touch view and the gamepad view each render their `landscape` or `portrait` rows according to the selected view and orientation mode

### Requirement: Orientation modes
The orientation mode MUST be configurable as `portrait` (fixed), `landscape` (fixed, default), or `auto` (show the layout matching the device orientation), and it selects which of `landscape`/`portrait` the selected view (touch or gamepad) displays.

#### Scenario: Auto orientation follows the device
- **WHEN** the orientation mode is `auto` and the device orientation changes
- **THEN** the client shows the layout matching the current device orientation within the selected view

#### Scenario: Default orientation is landscape
- **WHEN** no orientation mode is configured
- **THEN** the landscape layout is used

#### Scenario: Empty layout falls back to the other orientation
- **WHEN** the selected view's preferred orientation layout contains no rows
- **THEN** the client falls back to the view's other orientation layout

## ADDED Requirements

### Requirement: Legacy configuration migration
The server MUST accept legacy configuration files that place `landscape`, `portrait`, and an optional `gamepad` layout at the top level, normalizing them in memory: legacy `landscape`/`portrait` become the `touch` view layouts and legacy `gamepad` rows become the `gamepad` view's `landscape` layout. When the server rewrites a legacy file, it MUST save the normalized `touch`/`gamepad` structure in place.

#### Scenario: Legacy file loads without edits
- **WHEN** the server parses a legacy configuration file
- **THEN** the normalized configuration serves the touch layouts from the legacy orientation keys and the gamepad layout from the legacy `gamepad` block

#### Scenario: Rewrite migrates the file in place
- **WHEN** the server rewrites a legacy configuration file through a component edit or layout copy
- **THEN** the saved file uses the `touch`/`gamepad` view structure

### Requirement: Cross-configuration layout copy
The server MUST provide an endpoint that copies one view's orientation layout — the `landscape` or `portrait` rows of the `touch` or `gamepad` section — from another configuration file into the same view and orientation slot of the active configuration, leaving the rest of the active file unchanged. The endpoint MUST validate the source file and reject a source that is missing, outside the configuration directory, or the active file, and MUST return the updated revision on success.

#### Scenario: Copying a layout from another configuration
- **WHEN** the client requests the touch landscape layout of another configuration file
- **THEN** the active file's `touch.landscape` rows are replaced with the source rows, the rest of the active file is preserved, and the response carries the new revision

#### Scenario: Invalid source is rejected
- **WHEN** the requested source file is missing or the requested view/orientation slot has no rows
- **THEN** the server returns an error and the active configuration is unchanged