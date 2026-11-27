# Design

## Context

The root handler currently injects both the server URL and controller configuration into one page. The page combines the QR code and address with the controller and connection status. The server already exposes `/log` and `/log/tail`, and the tray's “Open Web Page” action currently opens the root URL.

See `proposal.md` for the motivation and `specs/server-client-entry-pages/spec.md` for the behavior contract.

## Goals / Non-Goals

**Goals:**
- Keep operator-only discovery and log information off the client controller page.
- Keep the client controller directly addressable and make it the default root destination.
- Reuse existing HTTP, WebSocket, and live-log behavior where practical.

**Non-Goals:**
- Add authentication or change the current local-network trust model.
- Change button configuration, input behavior, log format, or WebSocket protocol.
- Add browser-based server configuration or log management beyond existing viewer controls.

## Decisions

### Use explicit page routes and a client-default redirect

Serve the operator dashboard at `/server` and the controller at `/client`; have `/` issue a temporary redirect to `/client`. The server dashboard QR code encodes the absolute client URL. This avoids inferring operator intent from the request host, which can vary between localhost, LAN addresses, and bookmarks. The system-tray “Open Web Page” action is the explicit operator entry and therefore opens `/server`.

### Keep page responsibilities separate

Use separate page templates. The client page receives the controller configuration and initializes the existing grid and WebSocket client. The server dashboard receives the server address and client URL, but does not initialize controller controls or a client WebSocket.

### Embed the existing log viewer

Show the current `/log` viewer in a bounded, responsive panel on `/server`, reusing its polling, clear, and export behavior instead of duplicating log-tail logic. Keep `/log` independently addressable. Ensure the viewer's layout can scroll within the dashboard panel.

### Preserve the existing shared service endpoints

Keep `/api/config`, `/ws`, `/log`, and `/log/tail` behavior unchanged. The client continues to use `/api/config` and `/ws`; the dashboard uses the existing log viewer. No new dependency or protocol is needed.

## Risks / Trade-offs

- [Saved root links will now open the client page instead of the combined page] → Keep `/server` as a stable operator route and update the tray shortcut to use it.
- [An embedded log page can have nested scrolling or sizing issues] → Give the iframe a clear responsive height and verify log scrolling and toolbar behavior at desktop and mobile viewport sizes.
- [The QR code could point to a host or path that clients cannot reach] → Build its URL from the server's existing LAN URL logic and include the `/client` path.

## Migration Plan

No persisted data migration is required. Deploy the new templates and routes together, update the tray shortcut, then verify `/` redirects to `/client`, `/server` displays the dashboard, and a scanned QR opens the client page. Roll back by restoring the combined root page and tray root destination; existing `/log` and `/ws` endpoints remain available throughout.
