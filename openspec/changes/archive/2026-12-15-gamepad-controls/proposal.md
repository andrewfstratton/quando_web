# Proposal

## Why

Gamepad support—including gamepad button components, connection indicator lights, and input naming mappings—has been implemented in the application codebase but lacks formal specification tracking in OpenSpec. This change reconciles the spec drift by documenting gamepad control capabilities.

## What Changes

- Introduce the `gamepad-controls` capability specification.
- Document gamepad connection status detection and indicator light behavior.
- Document gamepad button configuration using gamepad input names instead of generic labels.

## Capabilities

### New Capabilities
- `gamepad-controls`: Covers gamepad device connection state, connection indicator lighting, gamepad button components, and input name mapping.

### Modified Capabilities
- None.

## Impact

- Establishes a formal specification contract for gamepad features in the Quando Web project.
