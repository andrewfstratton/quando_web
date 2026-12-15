# Design

## Context

See proposal.md - Why. Network/hotspot features are implemented in code without spec coverage.

## Goals / Non-Goals

**Goals:**
- Document network and hotspot requirements in `network-hotspot/spec.md`.

**Non-Goals:**
- Changing underlying Wi-Fi AP or network stack protocols.

## Decisions

- **Dedicated capability**: Group network display and hotspot controls under `network-hotspot`.

## Risks / Trade-offs

- **Drift recurrence** → Mitigation: Keep network/hotspot specifications aligned with implementation updates.
