# Proposal

## Why

Rows currently have no way to give individual controller buttons more or less space or to add noninteractive text and spacer areas. Weighted buttons and labels make layouts more flexible, while automatic text fitting keeps their content visible in the space allocated to them.

## What Changes

- Add an optional numeric weight to button and label items, with an omitted weight treated as 100.
- Add noninteractive label items to rows; labels may contain text or be empty spacers and may have weights like buttons.
- Allocate each row's available width in proportion to its buttons' and labels' weights, defaulting omitted weights to 100.
- Automatically shrink button and label text as needed to keep it visible, without a minimum font size.
- Preserve existing button-only configurations and equal widths when weights are omitted.

## Capabilities

### New Capabilities
- `weighted-button-layout`: Configure weighted buttons and noninteractive labels, and render their row widths proportionally with fitted text.

### Modified Capabilities
- None.

## Impact

- `internal/controller/config.go` and `config.yaml` for row item configuration and examples.
- The browser client layout renderer and styles under `web/`; the client assets are currently absent from the repository.
- No protocol or server input behavior changes are expected.
