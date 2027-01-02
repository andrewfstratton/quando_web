# Tasks

## 1. Lorca-based Hub Window & Server Commands

- [x] 1.1 Add `github.com/zserge/lorca` dependency to `go.mod`.
- [x] 1.2 Implement Hub window management using `lorca` to embed the browser pointing to `127.0.0.1` on the server's port.
- [x] 1.3 Add server-specific commands menu in the Hub (such as stopping the server).
- [ ] 1.4 Refine Hub dashboard: remove "Edit configuration" link, add scrollable log panel, remove "Show Log" and top client link from Hub menu, rename "Open Client Controller" to "Client..." (opening a new standalone app window), and rename "Quit" to "Quit Server".
- [ ] 1.5 Reconciliation Pass: Compare `git diff` against active delta specs and update specs if necessary.
