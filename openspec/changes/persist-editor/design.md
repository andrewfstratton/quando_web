# Design

## Context
See proposal.md - Why. Clients currently maintain editor state entirely in memory during runtime.

## Goals / Non-Goals
- **Goals**: Persist and restore active file, modes, selected component, undo/redo stack, and clipboard across restarts and layout changes.
- **Non-Goals**: Cloud syncing of editor state across different physical devices.

## Decisions
- **Storage Mechanism**: Use local persistent storage / preferences serialization across multiplatform targets.
- **Graceful Fallback**: On startup or state restoration, validate that the referenced file/component still exists; if invalid, clear stale pointers while preserving valid mode/view settings.

## Risks / Trade-offs
- Stale state after manual file deletion on server → Mitigated by validation fallback.
