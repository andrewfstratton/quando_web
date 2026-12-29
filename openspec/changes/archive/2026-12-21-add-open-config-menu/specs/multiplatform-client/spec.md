# Spec Delta

## MODIFIED Requirements

### Requirement: Component property editing
In edit mode, clicking or tapping a component MUST select it; long press or double click/double tap MUST open its property editor without sending a control action. The editor SHALL provide a component type dropdown, Component/Style/Action tabs, an ordered Style tab (colour, width %, height %), and interactive key/toggle chips with quick-add standard keys. Saved property changes MUST persist through the revision-based configuration API; cancellation leaves the component unchanged.

#### Scenario: Select a component on click
- **WHEN** a user clicks or taps a button, game button, or label in edit mode
- **THEN** it is selected without opening the property editor

#### Scenario: Long press or double click opens the editor
- **WHEN** a user long-presses or double clicks or double taps a component in edit mode
- **THEN** its property editor opens and no control action is sent

#### Scenario: Tabbed property editor navigation
- **WHEN** an operator opens the component property editor
- **THEN** the dialog presents tabs for 'Component', 'Style', and 'Action' (omitted for labels)

#### Scenario: Component type selection and settings
- **WHEN** the operator views the Component tab
- **THEN** the component type dropdown is located at the top right of the Component label, and displays label input for buttons/labels or canonical gamepad button ID selection for game buttons

#### Scenario: Style property ordering
- **WHEN** the operator views the Style tab
- **THEN** the properties are displayed in order: colour choice, width %, and height %

#### Scenario: Action type and key chips management
- **WHEN** the operator views the Action tab for Key or Toggle actions
- **THEN** selected keys are represented as interactive chips, and the operator can type a new key or click quick-add key chips (such as Shift, Insert, Ctrl, Alt, Space, etc.) to add keys to the list

#### Scenario: Opening and saving component properties
- **WHEN** an operator opens a component's property editor
- **THEN** its current properties are displayed for editing and saved changes persist to the configuration

#### Scenario: Cancelling component editing
- **WHEN** an operator cancels the property editor
- **THEN** the component remains unchanged