# Spec Delta

## Purpose

Migrates desktop editing and control functionality from the Kotlin Multiplatform desktop application to a Go-based server application featuring a native windowed Hub application using `lorca` with an embedded browser loading local server pages at 127.0.0.1 and a separate menu for server-specific commands such as stopping the server.

## ADDED Requirements

### Requirement: Lorca-based Windowed Hub Application with Embedded Browser
The Go server application SHALL open as a windowed application using `github.com/zserge/lorca` upon startup, embedding a browser that loads local server pages (`127.0.0.1` on the server's port) for the client editor and dashboard.

#### Scenario: Server startup opens Lorca window
- **WHEN** the Go server starts and runs successfully
- **THEN** a windowed application opens using `lorca`, embedding a browser displaying the server's local web pages

### Requirement: Server-Specific Commands Menu
The Hub window SHALL feature a separate menu or UI panel dedicated to server-specific commands, including stopping the server.

#### Scenario: Server stop command via Hub menu
- **WHEN** the operator triggers the stop server command from the Hub menu
- **THEN** the server and Lorca window shut down cleanly
