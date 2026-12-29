# Design: Redesign Component Editor Dialog with Tabbed Layout and Key Chips

## Context

See `proposal.md` for background. `ComponentEditor.kt` currently renders all properties in a single vertical list. We will redesign it into a tabbed interface with 'Component', 'Style', and 'Action' tabs, place the component type dropdown at the top right of the Component section header, order Style as colour, width, and height, and implement interactive key chips with quick-add standard key names (Shift, Insert, Ctrl, Alt, Space, Enter, Tab, Escape, etc.) for Key and Toggle actions.

## Goals / Non-Goals

**Goals:**
- Tabbed dialog interface (`Component`, `Style`, `Action`) using Compose M3 tabs or row buttons.
- Component type dropdown positioned beside the Component section heading.
- Style tab ordering: fill colour (with live preview and swatches), width %, height %.
- Action tab: Key, Toggle, Type action selector, and for Key/Toggle, key chips list with single key input/add and quick-add key chips (`Shift`, `Insert`, `Ctrl`, `Alt`, `Space`, `Enter`, `Tab`, `Escape`, `Backspace`, etc.).

**Non-Goals:**
- Changes to server patch payload schemas (keys remain a list of strings sent to the server).

## Architecture & Component Changes

1. **`ComponentEditor.kt`**:
   - Maintain `selectedTab` state (`Component`, `Style`, `Action`).
   - Header row with "Component" text and component type dropdown (`Button`, `Game button`, `Label`).
   - Tab row allowing switching between active tabs.
   - **Component Tab**: Renders label input (for `button`/`label`) or gamepad input dropdown (for `game_button`).
   - **Style Tab**: Renders fill colour input + live preview + palette swatches, followed by width % and height % inputs.
   - **Action Tab**: Renders action type selector (`Key`, `Toggle`, `Type`). If `Type`, renders text input. If `Key` or `Toggle`, renders selected keys as removable chips, text input to type and add a key, and a curated grid/row of quick-add key name chips (`Shift`, `Insert`, `Ctrl`, `Alt`, `Space`, `Enter`, `Tab`, `Escape`, `BackSpace`, `Delete`, `ArrowUp`, `ArrowDown`, `ArrowLeft`, `ArrowRight`, etc.).
