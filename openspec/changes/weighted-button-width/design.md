# Design

## Context

Rows are configured with a `buttons` list and represented by `ButtonRow` and `ButtonDef` in `internal/controller/config.go`. Buttons currently have a display label and action, but no width weight or noninteractive row item. `cmd/server/main.go` loads the configuration, while the current HTTP handler does not receive it. The `web` directory contains no client assets to extend.

## Goals / Non-Goals

**Goals:**
- Support mixed button and label items in ordered rows while retaining existing button-only configuration.
- Send each item's effective weight and display text to the client for layout and fitting.

**Non-Goals:**
- Change button input actions, WebSocket messages, or row ordering.
- Add layout editing to the browser or introduce new dependencies.

## Decisions

- Represent new mixed rows as an ordered `items` list with a `type` discriminator for buttons and labels. Keep the existing `buttons` list as a compatibility path and normalize its entries to button items when no `items` list is supplied. This allows labels to be placed between buttons without changing existing YAML layouts.
- Give each row item an optional positive numeric weight, defaulting to 100 when omitted. Use CSS Grid fractional columns derived from the ordered weights so each item receives its relative share of the available row width. This is simpler and more responsive than fixed pixel widths or manually calculated percentages.
- Keep label items noninteractive; an empty label still occupies its weighted grid column. Button items retain their existing actions.
- Pass the loaded normalized row data from startup through the HTTP serving path to the client. The current handler does not receive configuration, so this requires wiring the existing config into the handler rather than adding a separate layout API.
- Fit nonempty text in both buttons and labels to each item's available area by measuring its rendered content and reducing font size until it fits. Recalculate after layout changes, including viewport or orientation changes. Do not impose a minimum font size, per the clarified requirement; ellipsis or clipping would violate the full-text behavior.

## Risks / Trade-offs

- The client assets are absent, so the row renderer and sizing behavior need to be established during implementation → preserve this design's ordered mixed-item model, proportion rules, and fitting behavior when locating or creating the client files.
- Very long text can become extremely small because there is no minimum font size → this follows the requested visibility behavior and avoids truncating content.
- Maintaining both `buttons` and `items` input shapes adds a compatibility branch → normalize legacy button rows once before passing layout data to the client.

## Migration Plan

Existing `buttons` rows remain valid and retain equal widths when weights are omitted. New layouts can use ordered `items` entries for buttons and labels. No migration of existing configuration files is required; rollback can remove mixed-item handling while leaving legacy button rows unchanged.
