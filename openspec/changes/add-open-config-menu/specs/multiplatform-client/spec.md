# Spec Delta

## MODIFIED Requirements

### Requirement: Component property editing
In edit mode, the system SHALL open a component's property editor when an already selected component is clicked or tapped again, including a double click or double tap. The editor SHALL feature a component type dropdown next to the Component heading, a tabbed navigation interface ('Component', 'Style', 'Action'), an ordered Style tab (colour, width %, height %), and interactive key/toggle chips with quick-add standard key names.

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
- **WHEN** an operator selects a component and clicks or taps it again
- **THEN** its current properties are displayed for editing and saved changes persist to the configuration

#### Scenario: Opening a component with a double click or tap
- **WHEN** an operator double clicks or double taps a component in edit mode
- **THEN** the component is selected and its property editor opens without sending a control action

#### Scenario: Cancelling component editing
- **WHEN** an operator cancels the property editor
- **THEN** the component remains unchanged
