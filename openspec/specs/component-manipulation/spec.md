# component-manipulation Specification

## Purpose

Defines widget deletion, clipboard editing operations (copy, paste, cut), drag reordering, widget insertion, undo/redo history, and height configuration settings within the editor. Widgets currently include button, gamepad buttons (`game_button`), and label types.

## Requirements

### Requirement: Widget property editing
In edit mode, the system SHALL open a widget's property editor when an already selected widget is clicked or tapped again, including a double click or double tap. Widgets include button, gamepad buttons (`game_button`), and label types. The editor SHALL feature a widget type dropdown next to the Widget heading, a tabbed navigation interface ('Widget', 'Style', 'Action', with Action tab omitted for labels), an ordered Style tab (colour, width %, height %), and interactive key/toggle chips whose quick-add keys are organised into tabbed groups with distinct color coding.

#### Scenario: Tabbed property editor navigation
- **WHEN** an operator opens the widget property editor
- **THEN** the dialog presents tabs for 'Widget', 'Style', and 'Action' (omitted for labels)

#### Scenario: Widget type selection and settings
- **WHEN** the operator views the Widget tab
- **THEN** the widget type dropdown is located at the top right of the Widget label, and displays label input for buttons/labels or canonical gamepad button ID selection for game buttons

#### Scenario: Style property ordering
- **WHEN** the operator views the Style tab
- **THEN** the properties are displayed in order: colour choice, width %, and height %

#### Scenario: Action type and key chips management
- **WHEN** the operator views the Action tab for Key or Toggle actions
- **THEN** selected keys are represented as interactive chips, the operator can type a single-character key to add to the list, and quick-add keys are presented as tabbed groups whose chips can be clicked to add keys to the list

#### Scenario: Quick-add key group tabs and color coding
- **WHEN** the operator views the quick-add section of the Action tab for Key or Toggle actions
- **THEN** quick-add keys are organised into centered tabs ('Modifier/Lock', 'Navigation', 'Whitespace/Edit', 'System', and 'Function'), each with a distinct color theme that applies to its tab button, quick-add chips, and any matching selected keys

#### Scenario: Quick-add group key contents
- **WHEN** the operator selects a quick-add group tab
- **THEN** the tab offers its keys as un-prefixed chips: Modifier/Lock offers `Shift`, `Ctrl`, `Alt`, `Win`, `CapsLock`, `NumLock`, `ScrollLock`; Navigation offers `Left`, `Right`, `Up`, `Down`, `PageUp`, `PageDown`, `Home`, `End`; Whitespace/Edit offers `Backspace`, `Tab`, `Enter`, `Escape`, `Space`, `Insert`, `Delete`; System offers `PrintScreen`, `Pause`, `Menu`; and Function offers `F1` through `F12`

#### Scenario: Quick-add chip reflects selected keys
- **WHEN** the operator clicks a quick-add key chip
- **THEN** the key is appended to the selected keys, unless it is already selected, in which case the chip is disabled and inert without a checkmark

#### Scenario: Opening and saving widget properties
- **WHEN** an operator selects a widget and clicks or taps it again
- **THEN** its current properties are displayed for editing and saved changes persist to the configuration

#### Scenario: Opening a widget with a double click or tap
- **WHEN** an operator double clicks or double taps a widget in edit mode
- **THEN** the widget is selected and its property editor opens without sending a control action

#### Scenario: Cancelling widget editing
- **WHEN** an operator cancels the property editor
- **THEN** the widget remains unchanged

### Requirement: Widget drag reordering
In edit mode, the system SHALL allow operators to drag a widget to a new position within or across rows. After a successful move, the selection SHALL follow the moved widget, and the click synthesized when the drag ends SHALL NOT select or open a widget. A rejected move SHALL leave the displayed layout unchanged.

#### Scenario: Dragging a widget to a new position
- **WHEN** an operator drags a widget onto a new position and releases the pointer
- **THEN** the widget is moved to that position on the server and the selection follows the moved widget

#### Scenario: Click after a drag does not re-select
- **WHEN** a drag ends and the browser synthesizes a click at the drop location
- **THEN** the click neither selects nor opens a widget, and the next deliberate click behaves normally

#### Scenario: A rejected move leaves the layout unchanged
- **WHEN** the server rejects a move request
- **THEN** the displayed layout is unchanged and an error is reported

### Requirement: Widget insertion
In edit mode, the system SHALL display a Floating Action Button (FAB) at the bottom right of the workspace with sufficient margin below for directional controls. Activating the FAB SHALL reveal directional pop-out buttons around it:
- A right arrow (`→`) on the FAB to add a widget to the right of the selected widget.
- A small button on the left with a left arrow (`←`) to add a widget to the left of the selected widget.
- A small button above with an up arrow (`↑`) to add a row above the selected widget's row.
- A small button below with a down arrow (`↓`) to add a row below the selected widget's row.

When the layout is empty, activating an insertion control SHALL insert a new row and default widget (button, gamepad button, or label). Creating a new widget SHALL create a standard Button widget (or a Gamepad button widget when in gamepad view) and open its property editor. Cancelling the editor or clicking away SHALL revert the insertion and leave the workspace unchanged.

#### Scenario: FAB directional controls display on selection
- **WHEN** an operator activates the FAB in edit mode
- **THEN** directional buttons appear around the FAB: right arrow (`→`) on FAB, left arrow (`←`) on the left, up arrow (`↑`) above, and down arrow (`↓`) below

#### Scenario: Click-away cancellation of insertion menu
- **WHEN** the insertion menu is open and the operator clicks away on the background
- **THEN** the insertion menu collapses without performing an insertion

#### Scenario: Inserting a new button or game button
- **WHEN** an operator activates the left or right insertion control and saves the properties
- **THEN** a new Button widget (or Gamepad button widget in gamepad view) is inserted at the specified position and saved to the configuration

#### Scenario: Inserting a new row
- **WHEN** an operator activates the above or below row insertion control and saves the properties
- **THEN** a new row with a default widget is added above or below the selected row and saved to the configuration

#### Scenario: Cancelling an insertion
- **WHEN** an operator opens an insertion control and cancels or closes the editor without saving
- **THEN** the inserted placeholder widget/row is removed and the workspace is unchanged

### Requirement: Widget deletion
The system SHALL allow operators to delete widgets from the editor workspace.

#### Scenario: Deleting a widget
- **WHEN** an operator triggers the delete action on a selected widget
- **THEN** the widget is removed from the workspace

### Requirement: Widget clipboard operations
The system SHALL support copy, paste, and cut operations for editor widgets (including buttons, gamepad buttons, and labels) on all targets, accepting standard desktop keyboard shortcuts (`Ctrl+C`/`Cmd+C`, `Ctrl+X`/`Cmd+X`, `Ctrl+V`/`Cmd+V`, and `Delete`/`Backspace`), and SHALL visually show toolbar action icons being pressed and released upon activation.

#### Scenario: Keyboard shortcut for copy, cut, paste, and delete
- **WHEN** an operator uses standard keyboard shortcuts in edit mode (`Ctrl+C`, `Ctrl+X`, `Ctrl+V`, `Delete`, or `Backspace`)
- **THEN** the corresponding clipboard operation is executed and the toolbar icon shows visual press and release feedback

#### Scenario: Copying and pasting a widget
- **WHEN** an operator copies and pastes a widget
- **THEN** a duplicate of the widget is created and placed in the workspace

#### Scenario: Pasting next to the selected widget
- **WHEN** an operator pastes while a widget is selected
- **THEN** the duplicate is inserted immediately after the selected widget and the selection moves to the pasted widget

### Requirement: Undo and redo of editor changes
The system SHALL provide undo and redo operations for editor changes in edit mode, supporting standard keyboard shortcuts (`Ctrl+Z`/`Cmd+Z` and `Ctrl+Y`/`Cmd+Y`), with visual press and release feedback on the history toolbar icons.

#### Scenario: Keyboard shortcut for undo and redo
- **WHEN** an operator presses `Ctrl+Z` or `Ctrl+Y` in edit mode
- **THEN** undo or redo is performed and the toolbar icon displays press and release feedback

#### Scenario: Undo restores the previous state
- **WHEN** an operator activates undo after a successful editor change
- **THEN** the previous layout is restored, the selection returns to the position recorded for the change, and the property editor does not open

#### Scenario: Redo re-applies an undone change
- **WHEN** an operator activates redo after undoing
- **THEN** the change is re-applied and the history controls update accordingly

#### Scenario: A rejected change creates no history
- **WHEN** the server rejects an editor change
- **THEN** no undo entry is recorded and the undo and redo controls reflect the unchanged history

### Requirement: Widget height configuration
The system SHALL allow operators to adjust and set widget height configurations.

#### Scenario: Setting widget height
- **WHEN** an operator updates the height setting for a widget
- **THEN** the widget's vertical dimensions update correctly

### Requirement: Edit-mode Floating Action Button (FAB) and directional pop-out controls
In edit mode, the system SHALL display a Floating Action Button (FAB) positioned at the bottom right with sufficient margin below for surrounding small buttons. When a widget is selected (or layout is active), selecting the FAB SHALL display directional controls around it:
- FAB changes to show a right arrow (→) to add a widget to the right.
- A small button on the left with a left arrow (←) to add a widget to the left.
- A small button above with an up arrow (↑) to add a row above.
- A small button below with a down arrow (↓) to add a row below.

#### Scenario: FAB directional controls display on selection
- **WHEN** a widget is selected in edit mode and the operator activates the FAB
- **THEN** the FAB displays a right arrow (→), and three small directional buttons appear (left arrow [←] on the left, up arrow [↑] above, and down arrow [↓] below)

#### Scenario: Cancelling by clicking away
- **WHEN** the pop-out insertion menu is open and the operator clicks away (outside the menu or backdrop)
- **THEN** the insertion menu collapses without performing any action

### Requirement: Widget insertion control and execution
When creating a new widget via the left (←) or right (→) controls, the system SHALL create a Button widget (or Gamepad button widget when in gamepad mode), insert it relative to the selected widget, and open the edit widget dialog. Cancelling the dialog deletes the newly inserted widget.

#### Scenario: Inserting a widget left or right
- **WHEN** the operator selects the left (←) or right (→) insertion control
- **THEN** a new widget is inserted before or after the selected widget and the property editor opens

### Requirement: Row insertion control and execution
When creating a new row via the above (↑) or below (↓) controls, the system SHALL insert a new row above or below the selected widget's row, populate it with a default widget, open the edit widget dialog, and delete the row/widget if cancelled.

#### Scenario: Inserting a row above or below
- **WHEN** the operator selects the above (↑) or below (↓) insertion control
- **THEN** a new row is inserted above or below the selected widget's row and the property editor opens
