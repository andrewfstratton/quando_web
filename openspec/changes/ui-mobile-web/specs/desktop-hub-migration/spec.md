# Spec Delta

## Purpose

Migrates desktop editing and control functionality from the Kotlin Multiplatform desktop application to a Go-based server application featuring a native windowed Hub application using `lorca` with an embedded browser loading local server pages at 127.0.0.1 and a separate menu for server-specific commands such as stopping the server.

## ADDED Requirements

### Requirement: Lorca-based Windowed Hub Application with Embedded Browser
The Go server application SHALL open as a windowed application using `github.com/zserge/lorca` upon startup, embedding a browser that loads local server pages (`127.0.0.1` on the server's port) for the client editor and dashboard.

#### Scenario: Server startup opens Lorca window
- **WHEN** the Go server starts and runs successfully
- **THEN** a windowed application opens using `lorca`, embedding a browser displaying the server's local web pages

### Requirement: Server-Specific Commands Menu and Hub Options
The Hub window dashboard SHALL exclude the whole-file YAML "Edit configuration" link (editing is client-side only), include a scrollable server log panel, feature a Hub dropdown menu with "Client..." (opening a new standalone app window), and "Quit Server".
