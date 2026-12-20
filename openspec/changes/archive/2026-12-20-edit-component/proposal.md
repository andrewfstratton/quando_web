# Proposal: Redesign Component Editor Dialog with Tabbed Layout and Key Chips

## Why

The current component editor dialog presents all property fields in a single vertical scrollable column, making it cluttered. Additionally, managing shortcut keys requires free-form text entry. Redesigning the editor dialog with a tabbed layout ('Component', 'Style', 'Action'), a dropdown for component type alongside the Component label, structured ordering (colour, width, height under Style), and interactive key chips with quick-add standard key names for Key/Toggle actions significantly improves usability and editing efficiency.

## What Changes

- **Component Editor Header**: Position the component type dropdown choice directly to the right of the "Component" section label.
- **Tabbed Layout**: Introduce three tabs inside the editor dialog:
  - **Component**: Shows component settings (label for button/label, or canonical gamepad button ID dropdown for game_button).
  - **Style**: Shows colour choice, width %, and height (row weight) % in that exact order.
  - **Action**: Shown for button and game_button (omitted for label), offering Key, Toggle, or Type action types.
- **Key & Toggle Chips**: For Key and Toggle actions, render interactive chips for selected keys, allowing users to type a single key to add to the list, plus quick-add chips for standard/legacy key names (such as `Shift`, `Ctrl`, `Alt`, `Space`, `Enter`, `Insert`, `BackSpace`, `Tab`, `Escape`, arrow keys, etc.).

## Capabilities

### New Capabilities
- None

### Modified Capabilities
- `component-manipulation`: Update component property editing requirements to specify the tabbed dialog structure (Component, Style, Action), component type dropdown placement, style ordering (colour, width, height), action type selection, and interactive key chips with quick-add key names.

## Impact

- **Client Editor UI (`ComponentEditor.kt`)**: Refactor dialog to include tabs, dropdown placement, ordered style fields, and key chip input/quick-add elements.
- **Specs (`component-manipulation/spec.md`)**: Document tabbed editor requirements and key chip management.
