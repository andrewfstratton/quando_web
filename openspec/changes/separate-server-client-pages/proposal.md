# Proposal

## Why

The current controller page combines server discovery details with client controls, so remote users see administration-oriented content and server operators lack one place to monitor the service. Separate the operator dashboard from the controller while keeping remote access simple.

## What Changes

- Add a server dashboard at `/` with the server HTTP address, a QR code linking to `/client`, and the live server log.
- Add a client-only controller page at `/client` with the configured buttons and client-relevant status and feedback.
- Change the system-tray “Open Web Page” action to open `/`; keep the existing `/log` viewer available for reuse by the dashboard.  Add an option open a client view (on the server browser)

## Capabilities

### New Capabilities
- `server-client-entry-pages`: Separate operator and client entry pages, including their routing and page-specific content.

### Modified Capabilities
- None.

## Impact

- HTTP routes and page-template serving in `cmd/server/main.go`.
- The “Open Web Page” system-tray destination in `internal/tray/icon.go`.
- Web templates and assets under `web/`.
- Existing `/log` and `/log/tail` endpoints may be reused for the dashboard’s live log; `/ws` remains the client connection endpoint.
