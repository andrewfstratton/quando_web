# Design: Add Open Config and Save As Options to Client Menu

## Context

See `proposal.md` for background. The Compose client has a hamburger menu (`[ ☰ ]`) in `TopNavBar.kt` which currently provides "Settings / Server Address" and "Save". We need to add "Open Config" and "Save As" options to this menu.

## Goals / Non-Goals

**Goals:**
- Add "Open Config" and "Save As" menu items to the hamburger menu in `TopNavBar.kt`.
- Implement dialogs / state handlers in `ConnectionController` / `App.kt` or `ConnectionDialog` to fetch configuration files (`/api/configs`), switch active config (`/api/config/select`), and save layout under a new name (`/api/config/saveas`).
- Update `multiplatform-client` spec to reflect menu requirements.

**Non-Goals:**
- Changes to server REST API endpoints (existing `/api/configs`, `/api/config/select`, and `/api/config/saveas` will be reused).

## Decisions & Approach

1. **Menu Expansion (`TopNavBar.kt`)**:
   Add two new items to the hamburger `DropdownMenu`:
   - `Open Config`: triggers a dialog listing available configuration files returned by `GET /api/configs`.
   - `Save As`: prompts for a new filename via input dialog and calls `POST /api/config/saveas`.
2. **Client State & API Integration (`ConnectionController.kt`)**:
   - Add methods to fetch config file list, select active config file, and save current config under a new filename.
3. **Dialog UI (`ConnectionDialog.kt` or config picker dialog)**:
   - Provide a clean dialog listing configuration files with radio buttons or clickable list items, plus a "Save As" dialog prompting for a filename input.
