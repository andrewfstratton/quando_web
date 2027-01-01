# Spec Delta

## Purpose

Migrates desktop editing and control functionality from the Kotlin Multiplatform desktop application to a Go-based server application featuring a native Hub window with an embedded local web browser loading the server's client editor and dashboard pages at 127.0.0.1.

## ADDED Requirements

### Requirement: Desktop Hub Window with Embedded Browser
The Go server application SHALL open a native Hub window upon startup, containing an embedded web browser that loads local server pages (`127.0.0.1` on the server's port) for the client editor and dashboard.

#### Scenario: Server startup opens Hub window
- **WHEN** the Go server starts and runs successfully
- **THEN** a Hub window opens automatically with an embedded browser displaying the server's client editor / dashboard interface

#### Scenario: Hub browser restricted to local server pages
- **WHEN** the embedded browser in the Hub window loads pages
- **THEN** it strictly loads local server-served endpoints (`127.0.0.1` and the server's assigned port) for editing and dashboard monitoring

### Requirement: Hub Dropdown Menu replacing System Tray
The Hub application SHALL provide a dropdown menu in its window containing the controls previously located on the Windows system tray icon, keeping them separate from remote dashboard views.

#### Scenario: Hub window dropdown menu controls
- **WHEN** the user interacts with the Hub window menu
- **THEN** system and application control options (formerly on the system tray) are accessible as a dropdown

### Requirement: Removal of Kotlin Multiplatform Desktop Application
The project SHALL completely remove the Kotlin Multiplatform desktop application target, its source files (`desktopMain`), tests, window persistence, and build configurations.

#### Scenario: Removal of KMP desktop application code
- **WHEN** building and cleaning the repository
- **THEN** all Kotlin desktop application source sets, desktop entry points, window persistence logic, and desktop test suites are fully removed
