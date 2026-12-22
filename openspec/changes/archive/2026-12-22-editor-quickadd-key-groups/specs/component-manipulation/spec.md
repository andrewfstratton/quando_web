# Spec Delta

## MODIFIED Requirements

### Requirement: Component property editing
In edit mode, the system SHALL open a component's property editor when an already selected component is clicked or tapped again, including a double click or double tap. The editor SHALL feature a component type dropdown next to the Component heading, a tabbed navigation interface ('Component', 'Style', 'Action'), an ordered Style tab (colour, width %, height %), and interactive key/toggle chips whose quick-add keys are organised into tabbed groups.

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
- **THEN** selected keys are represented as interactive chips, the operator can type a new key to add to the list, and quick-add keys are presented as tabbed groups whose chips can be clicked to add keys to the list

#### Scenario: Quick-add key group tabs
- **WHEN** the operator views the quick-add section of the Action tab for Key or Toggle actions
- **THEN** quick-add keys are organised into the tabs 'Modifiers & Lock Keys', 'Navigation & Arrow Keys', 'Whitespace & Editing Keys', 'System Keys', and 'Function Keys', and the chips of the selected group are displayed

#### Scenario: Quick-add group key contents
- **WHEN** the operator selects a quick-add group tab
- **THEN** the tab offers its keys as chips: Modifiers & Lock Keys offers `Shift`, `Ctrl`, `Alt`, `Win`, `CapsLock`, `NumLock`, `ScrollLock`; Navigation & Arrow Keys offers `Left`, `Right`, `Up`, `Down`, `PageUp`, `PageDown`, `Home`, `End`; Whitespace & Editing Keys offers `Backspace`, `Tab`, `Enter`, `Escape`, `Space`, `Insert`, `Delete`; System Keys offers `PrintScreen`, `Pause`, `Menu`; and Function Keys offers `F1` through `F12`

#### Scenario: Quick-add chip reflects selected keys
- **WHEN** the operator clicks a quick-add key chip
- **THEN** the key is appended to the selected keys, unless it is already selected, in which case the chip is shown as checked and the click does not add a duplicate

#### Scenario: Opening and saving component properties
- **WHEN** an operator selects a component and clicks or taps it again
- **THEN** its current properties are displayed for editing and saved changes persist to the configuration

#### Scenario: Opening a component with a double click or tap
- **WHEN** an operator double clicks or double taps a component in edit mode
- **THEN** the component is selected and its property editor opens without sending a control action

#### Scenario: Cancelling component editing
- **WHEN** an operator cancels the property editor
- **THEN** the component remains unchanged