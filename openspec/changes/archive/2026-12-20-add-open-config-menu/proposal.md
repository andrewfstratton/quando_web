# Proposal: Add Open Config and Save As Options to Client Menu

## Why

Operators using the Compose Multiplatform client currently lack direct access in the hamburger menu (`[ ☰ ]`) to open/switch configuration files ("Open Config") or save the current layout under a new name ("Save As"). Exposing these configuration management actions directly in the client navigation menu improves usability and operational control.

## What Changes

- Add an "Open Config" option to the client hamburger menu that opens the configuration selection dialog (listing available configuration files via `/api/configs` and allowing the operator to switch the active configuration).
- Add a "Save As" option to the client hamburger menu that prompts for a new filename and saves the current layout under a new name via the server's configuration-management API (`/api/config/saveas`).
- Update `multiplatform-client` specification to require "Open Config" and "Save As" options in the client hamburger menu.

## Capabilities

### New Capabilities
- None

### Modified Capabilities
- `multiplatform-client`: Add requirements and scenarios for "Open Config" and "Save As" options in the client menu.

## Impact

- **Client UI (`TopNavBar.kt`, `ConnectionDialog.kt`, `ConnectionController.kt`)**: Add menu items to the hamburger menu dropdown and wire up dialogs/handlers for switching configurations and saving configurations as a new file.
- **Specs (`multiplatform-client/spec.md`)**: Document menu availability for Open Config and Save As.
