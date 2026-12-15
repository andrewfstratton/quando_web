# Design

## Context

See proposal.md - Why. Component editing features (delete, copy/paste/cut, height settings) exist in the codebase without formal spec coverage.

## Goals / Non-Goals

**Goals:**
- Document component manipulation requirements in `component-manipulation/spec.md`.

**Non-Goals:**
- Altering clipboard event architecture or undo/redo engines.

## Decisions

- **Unified capability**: Group deletion, clipboard, and height settings under `component-manipulation`.

## Risks / Trade-offs

- **Drift recurrence** → Mitigation: Keep specifications updated with future editor improvements.
