# Spec Delta: Component and Row Insertion

## Purpose
Enables operators to insert a new component or row.  Components are inserted before/after
the selected component.  Rows are inserted above/below the row that the selected
component is in.

## ADDED Requirements

### Requirement: Row insertion control and execution
In edit mode, the system SHALL provide a '+' Floating Action Button (FAB)
on the bottom right of the display.
The FAB will be visible in edit mode only.
When the FAB is selected, four pop out buttons will be shown around the FAB.
Above and below will show 'row', Left and Right will show 'button'.
When the layout is empty, insert a new row and default button.

### Requirement: Component insertion control and execution

When creating a new component, create a Button component and open the edit component dialog.
When in gamepad mode, create a Gamepad button component instead.  This also applies to new rows.

### Requirement: Row insertion control and execution
When creating a new row, a new button will be created and the edit component dialog
opened.  Cancelling will delete the new component and the new row.
