# Design

## Context

See proposal.md - Why. Gamepad support features (connection light, gamepad button component, input name mapping) have been integrated into the codebase without corresponding specifications.

## Goals / Non-Goals

**Goals:**
- Document existing gamepad control features in an OpenSpec delta spec (`gamepad-controls`).
- Establish formal requirements for connection indicator lights and gamepad input naming.

**Non-Goals:**
- Redesigning the gamepad event processing architecture or adding new hardware controller drivers.

## Decisions

- **Capability-based spec layout**: Group gamepad connection status and game button input mapping under the `gamepad-controls` capability.

## Risks / Trade-offs

- **Drift recurrence** → Mitigation: Ensure any future gamepad enhancements update this capability spec.
