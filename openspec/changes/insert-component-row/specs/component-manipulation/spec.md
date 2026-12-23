# Spec Delta: Component and Row Insertion

## Purpose
Enables operators to insert a new component or row in edit mode using a Floating Action Button (FAB) with contextual pop-out controls. Components are inserted before/after the selected component, and rows are inserted above/below the row containing the selected component.

## ADDED Requirements

### Requirement: Edit-mode Floating Action Button (FAB) and pop-out controls
In edit mode, the system SHALL display a '+' Floating Action Button (FAB) at the bottom right of the viewport. The FAB SHALL be visible only in edit mode. Selecting the FAB SHALL reveal four pop-out action buttons around it: Top and Bottom for inserting rows, and Left and Right for inserting components. When the layout is completely empty, selecting the action automatically inserts a new row and default button.

#### Scenario: FAB visibility in edit mode
- **WHEN** the operator is in control mode
- **THEN** the insertion FAB is hidden, and when switching to edit mode, the FAB renders at the bottom right of the display

#### Scenario: FAB pop-out controls display
- **WHEN** the operator taps or clicks the insertion FAB in edit mode
- **THEN** four pop-out buttons appear around the FAB: 'row' on Top and Bottom, and 'button' on Left and Right

#### Scenario: Inserting into an empty layout
- **WHEN** the layout is empty and the operator activates an insertion control
- **THEN** a new row and default button are inserted into the workspace

### Requirement: Component insertion control and execution
When creating a new component via the Left or Right pop-out controls, the system SHALL create a Button component (or a Gamepad button component when in gamepad mode), insert it relative to the selected component, and immediately open the edit component dialog. Cancelling the dialog SHALL delete the newly inserted component.

#### Scenario: Inserting a new component in touch mode
- **WHEN** the operator selects Left or Right insertion in touch mode
- **THEN** a new standard Button component is inserted and the component property editor opens

#### Scenario: Inserting a new component in gamepad mode
- **WHEN** the operator selects Left or Right insertion in gamepad mode
- **THEN** a new Gamepad button component is inserted and the component property editor opens

#### Scenario: Cancelling a component insertion
- **WHEN** a newly inserted component's property editor is cancelled without saving
- **THEN** the newly inserted component is removed from the workspace

### Requirement: Row insertion control and execution
When creating a new row via the Top or Bottom pop-out controls, the system SHALL insert a new row above or below the row containing the selected component, create a default button within the new row (Gamepad button if in gamepad mode), open the edit component dialog, and delete the new row and component if cancelled.

#### Scenario: Inserting a new row above or below
- **WHEN** the operator selects Top or Bottom insertion relative to a selected component
- **THEN** a new row is created above or below the selected component's row, populated with a default button, and the property editor opens

#### Scenario: Cancelling a row insertion
- **WHEN** the property editor for a newly inserted row's component is cancelled without saving
- **THEN** both the new component and the new row are removed from the workspace
