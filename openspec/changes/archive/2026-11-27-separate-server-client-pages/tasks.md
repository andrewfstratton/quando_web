# Tasks

## 1. HTTP Routes and Page Templates

- [x] 1.1 Serve the operator dashboard at `/` and the controller page at `/client`; add HTTP tests verifying both routes return the intended pages without a root redirect.
- [x] 1.2 Build the root dashboard with the server address, a QR code targeting `/client`, and an embedded `/log` viewer; verify the rendered page contains these elements without initializing client controls or a client WebSocket.
- [x] 1.3 Make `/client` show configured controls, connection status, and client-specific feedback/errors; verify config injection and ensure the dashboard QR/address and live server log are absent.

## 2. Operator Navigation and Integration

- [x] 2.1 Keep the system-tray “Open Web Page” action on `/` and add a separate action opening `/client`; verify both browser URLs use the active server port and intended route.
- [x] 2.2 Run an end-to-end browser check for the root dashboard, QR navigation to `/client`, live server-log updates, and client controls and feedback at desktop and mobile viewport sizes.
