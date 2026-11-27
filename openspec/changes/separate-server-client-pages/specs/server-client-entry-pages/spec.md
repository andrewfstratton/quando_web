# Spec Delta

## Purpose

Separates the operator-facing server dashboard from the remote controller page, while making the controller the default destination for browser clients.

## ADDED Requirements

### Requirement: Default entry routes to the client controller
The server MUST redirect browser requests for `/` to the client-only controller at `/client`.

#### Scenario: Browser opens the root URL
- **WHEN** a browser navigates to `/`
- **THEN** the server redirects it to `/client`

### Requirement: Server dashboard presents operator information
The server MUST provide an operator dashboard at `/server` that displays the server HTTP address, a QR code for `/client`, and the live server log.

#### Scenario: Operator opens the server dashboard
- **WHEN** an operator navigates to `/server`
- **THEN** the page shows the server HTTP address, a QR code that resolves to `/client`, and the live log

#### Scenario: Operator opens the dashboard from the system tray
- **WHEN** the operator selects “Open Web Page” in the system tray
- **THEN** the browser opens `/server`

#### Scenario: New log entries arrive
- **WHEN** the server appends log entries while the dashboard is open
- **THEN** the dashboard displays those entries without requiring a full page navigation

### Requirement: Client page contains only controller-facing content
The server MUST provide a client page at `/client` that presents the configured controls and client-relevant connection status and feedback, without server-dashboard discovery details or logs.

#### Scenario: Client opens its page directly or through the root redirect
- **WHEN** a client navigates to `/client` or follows the redirect from `/`
- **THEN** the page displays the configured controls and client-relevant status and feedback
- **AND** the page does not display the server dashboard QR code, server address panel, or server log
