# Spec Delta

## MODIFIED Requirements

### Requirement: Component clipboard operations
The system SHALL support copy, paste, and cut operations for editor components on all targets, accepting standard desktop keyboard shortcuts (`Ctrl+C`/`Cmd+C`, `Ctrl+X`/`Cmd+X`, `Ctrl+V`/`Cmd+V`, and `Delete`/`Backspace`), and SHALL visually show toolbar action icons being pressed and released upon activation.

#### Scenario: Keyboard shortcut for copy, cut, paste, and delete
- **WHEN** an operator uses standard keyboard shortcuts in edit mode (`Ctrl+C`, `Ctrl+X`, `Ctrl+V`, `Delete`, or `Backspace`)
- **THEN** the corresponding clipboard operation is executed and the toolbar icon shows visual press and release feedback

#### Scenario: Copying and pasting a component
- **WHEN** an operator copies and pastes a component
- **THEN** a duplicate of the component is created and placed in the workspace

#### Scenario: Pasting next to the selected component
- **WHEN** an operator pastes while a component is selected
- **THEN** the duplicate is inserted immediately after the selected component and the selection moves to the pasted component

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
