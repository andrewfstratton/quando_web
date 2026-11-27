# Tasks

## 1. HTTP Routes and Page Templates

- [ ] 1.1 Add separate `/client` and `/server` page handlers and redirect `/` to `/client`; add HTTP tests verifying redirect status/location and successful page responses.
- [ ] 1.2 Build the operator dashboard with the server address, a QR code targeting `/client`, and an embedded `/log` viewer; verify the rendered dashboard contains the expected URL and live-log panel without initializing the client WebSocket.
- [ ] 1.3 Make the `/client` page contain only configured controls and client status/feedback; verify config injection and ensure the QR/address and server log are absent.

## 2. Operator Navigation and Integration

- [ ] 2.1 Update the system-tray “Open Web Page” action to open `/server`; verify the resulting browser URL uses the active server port and operator route.
- [ ] 2.2 Run an end-to-end browser check for root redirection, QR navigation to `/client`, live log updates, and client WebSocket controls at desktop and mobile viewport sizes.
