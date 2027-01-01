# Tasks

## 1. Go Server Hub Window & Embedded Browser

- [ ] 1.1 Implement Go-based application window (Hub) with an embedded web browser pointing to `127.0.0.1` on the server's port.
- [ ] 1.2 Move existing system tray / window menu controls into a Hub dropdown menu.
- [ ] 1.3 Verify feature parity between the removed KMP desktop app and the new Go server Hub / client editor / dashboard.

## 2. Removal of Kotlin Multiplatform Desktop Application

- [ ] 2.1 Remove `desktopMain`, `desktopTest`, window persistence, and desktop entry points from `client/`.
- [ ] 2.2 Update Gradle build configurations in `client/` to remove desktop targets and dependencies.
- [ ] 2.3 Reconciliation Pass: Compare `git diff` against active delta specs and update specs if necessary.
