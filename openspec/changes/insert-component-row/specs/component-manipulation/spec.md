# Spec Delta: Component and Row Insertion

## Purpose
Enables operators to insert a new component or row in edit mode using a Floating Action Button (FAB) with contextual directional arrow controls. Components are inserted left/right of the selected component, and rows are inserted above/below the row containing the selected component.

## ADDED Requirements

### Requirement: Edit-mode Floating Action Button (FAB) and directional pop-out controls
In edit mode, the system SHALL display a Floating Action Button (FAB) positioned at the bottom right with sufficient margin below for surrounding small buttons. When a component is selected (or layout is active), selecting the FAB SHALL display directional controls around it:
- FAB changes to show a right arrow (→) to add a component to the right.
- A small button on the left with a left arrow (←) to add a component to the left.
- A small button above with an up arrow (↑) to add a row above.
- A small button below with a down arrow (↓) to add a row below.

#### Scenario: FAB directional controls display on selection
- **WHEN** a component is selected in edit mode and the operator activates the FAB
- **THEN** the FAB displays a right arrow (→), and three small directional buttons appear (left arrow [←] on the left, up arrow [↑] above, and down arrow [↓] below)

#### Scenario: Cancelling by clicking away
- **WHEN** the pop-out insertion menu is open and the operator clicks away (outside the menu or backdrop)
- **THEN** the insertion menu collapses without performing any action

### Requirement: Component insertion control and execution
When creating a new component via the left (←) or right (→) controls, the system SHALL create a Button component (or Gamepad button component when in gamepad mode), insert it relative to the selected component, and open the edit component dialog. Cancelling the dialog deletes the newly inserted component.

#### Scenario: Inserting a component left or right
- **WHEN** the operator selects the left (←) or right (→) insertion control
- **THEN** a new component is inserted before or after the selected component and the property editor opens

### Requirement: Row insertion control and execution
When creating a new row via the above (↑) or below (↓) controls, the system SHALL insert a new row above or below the selected component's row, populate it with a default button, open the edit component dialog, and delete the row/component if cancelled.

#### Scenario: Inserting a row above or below
- **WHEN** the operator selects the above (↑) or below (↓) insertion control
- **THEN** a new row is inserted above or below the selected component's row and the property editor opens
