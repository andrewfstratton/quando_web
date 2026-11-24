# Tasks

## 1. Configuration

- [ ] 1.1 Add ordered mixed row items for buttons and noninteractive labels, including optional positive weights and a default of 100; preserve the existing `buttons` configuration as a compatibility path and verify both formats with `go test ./internal/controller`.
- [ ] 1.2 Add sample configuration for a mixed row with a weighted button, a text label, and an empty spacer; verify it parses and legacy button-only rows still load.

## 2. Client Layout and Text

- [ ] 2.1 Pass normalized row items, including text, type, and effective weight, from server startup to the browser client; verify served layout data preserves item order and legacy button rows.
- [ ] 2.2 Render buttons and labels in order, keep labels noninteractive, and preserve width for empty labels; verify with focused client tests that labels do not dispatch input actions.
- [ ] 2.3 Allocate each row proportionally and automatically shrink nonempty button and label text without a minimum font size; verify 50:200 widths are 1:4, equal or omitted weights are equal, and long text is fully visible rather than clipped or truncated.

## 3. Integration

- [ ] 3.1 Verify mixed rows and text fitting at supported orientations and viewport sizes, then run `go test ./...` and the available client test suite.
