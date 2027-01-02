# desktop-hub-migration Specification

## Purpose

Migrates desktop editing and control functionality from the Kotlin Multiplatform desktop application to a Go-based server application featuring a windowed Hub application spawning Chrome/Edge directly in `--app` mode loading local server pages at 127.0.0.1 and a separate menu for server-specific commands such as stopping the server.

## Requirements

### Requirement: Windowed Hub Application with Embedded App Browser
The Go server application SHALL open a windowed browser application spawning Chrome/Edge directly in `--app` mode upon startup, displaying the server's local server pages (`127.0.0.1` on the server's port) for the client editor and dashboard.

#### Scenario: Server startup opens app-mode window
- **WHEN** the Go server starts and runs successfully
- **THEN** a windowed application opens spawning Chrome/Edge directly in `--app` mode displaying the server's local web pages

### Requirement: Server-Specific Commands Menu and Hub Options
The Hub window dashboard SHALL exclude the whole-file YAML "Edit configuration" link (editing is client-side only), include a scrollable server log panel, feature a Hub dropdown menu with "Client..." (opening a new standalone app window), and "Quit Server".

#### Scenario: Hub menu provides Client and Quit Server options
- **WHEN** the user opens the Hub dropdown menu
- **THEN** they see connection status, "Client..." option, and "Quit Server" option
