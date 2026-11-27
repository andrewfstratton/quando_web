# server-client-entry-pages Specification

## Purpose

Separates the operator dashboard from the remote controller page, giving server users a place to monitor the service while keeping client controls and client-specific feedback available at a dedicated route.

## Requirements

### Requirement: Root route presents the operator dashboard
The server MUST provide an operator dashboard at `/` that displays the server HTTP address, a QR code linking to `/client`, and the live server log.

#### Scenario: Operator opens the root URL
- **WHEN** an operator navigates to `/`
- **THEN** the page shows the server HTTP address, a QR code that resolves to `/client`, and the live server log

#### Scenario: New server log entries arrive
- **WHEN** the server appends log entries while the dashboard is open
- **THEN** the dashboard displays the new entries without requiring a full page navigation

### Requirement: Tray provides server and client page actions
The system tray MUST provide separate actions to open the operator dashboard and the client controller in a browser.

#### Scenario: Operator opens the server page from the tray
- **WHEN** the operator selects “Open Web Page”
- **THEN** the browser opens `/` on the local server

#### Scenario: Operator opens the client page from the tray
- **WHEN** the operator selects the client-page action
- **THEN** the browser opens `/client` on the local server

### Requirement: Client page presents controls and client-specific feedback
The server MUST provide a client page at `/client` with configured controls, client-relevant status and feedback, and client-specific logs or errors, without the operator dashboard's discovery details or server log.

#### Scenario: Client opens its page directly
- **WHEN** a client navigates to `/client`
- **THEN** the page displays the configured controls, connection status, and client-specific feedback or errors
- **AND** the page does not display the dashboard QR code, server address panel, or live server log
