# Design

## Context

The root handler currently serves one page that combines the server URL and QR code with controller controls and connection status. The server already exposes `/log` and `/log/tail`, and the system tray has an “Open Web Page” action that opens the root URL.

See `proposal.md` for the motivation and `specs/server-client-entry-pages/spec.md` for the behavior contract.

## Goals / Non-Goals

**Goals:**
- Make `/` the operator entry page and keep the client controller directly addressable at `/client`.
- Keep server discovery and the live server log on the operator page while showing client-specific status and feedback on the controller page.
- Reuse existing HTTP, WebSocket, and live-log behavior where practical.

**Non-Goals:**
- Add authentication or change the current local-network trust model.
- Change button configuration, input behavior, server log format, or WebSocket protocol.
- Add browser-based server configuration or log management beyond existing viewer controls.
- Add a persistent client-side event log or a new logging protocol.

## Decisions

### Serve the operator dashboard at the root and the controller at `/client`

Serve the operator dashboard at `/` and the controller at `/client`; do not redirect the root route. The dashboard QR code encodes the absolute client URL. The tray’s “Open Web Page” action remains the operator entry and opens `/`, with a separate action opening `/client` for operators who want the controller in a local browser.

### Keep page responsibilities separate

Use separate page templates. The client page receives the controller configuration and initializes the existing grid and WebSocket client. It shows connection status and client-specific feedback or errors, without the dashboard address, QR code, or server log. The dashboard receives the server address and client URL, and does not initialize controller controls or a client WebSocket.

### Embed the existing server log viewer

Show the current `/log` viewer in a bounded, responsive panel on `/`, reusing its polling, clear, and export behavior instead of duplicating log-tail logic. Keep `/log` independently addressable. Ensure the viewer’s layout can scroll within the dashboard panel. Do not expose this server log viewer on `/client`.

### Preserve the existing shared service endpoints

Keep `/api/config`, `/ws`, `/log`, and `/log/tail` behavior unchanged. The client continues to use `/api/config` and `/ws`; the dashboard uses the existing log viewer. Client-side feedback remains limited to status and user-visible controller errors; no separate persistent event log or protocol is introduced.

## Risks / Trade-offs

- [Saved root links will now open the operator dashboard instead of the combined controller page] → Keep `/client` as a stable direct route and provide a separate tray action for it.
- [An embedded log page can have nested scrolling or sizing issues] → Give the iframe a clear responsive height and verify log scrolling and toolbar behavior at desktop and mobile viewport sizes.
- [The QR code could point to a host or path that clients cannot reach] → Build its URL from the server’s existing LAN URL logic and include the `/client` path.

## Migration Plan

No persisted data migration is required. Deploy the dashboard at `/` and the controller at `/client`, update the tray menu with separate server and client actions, then verify the root dashboard, QR navigation, live server log, and client feedback. Roll back by restoring the combined root page and tray root destination; existing `/log` and `/ws` endpoints remain available throughout.
