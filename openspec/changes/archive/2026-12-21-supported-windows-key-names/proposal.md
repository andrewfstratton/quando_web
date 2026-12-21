# Proposal: Explicitly Specify Supported Windows Special/Named Keys and Normalization Rules

## Why

To ensure consistent and reliable key simulation across Windows via `type: key` actions in `config.yaml`, the configuration specification must explicitly define the supported Windows special/named keys and normalization rules. Single-character text keys (including shifted characters) are handled separately and are out of scope.

## What Changes

- Add explicit specifications for supported Windows special/named keys and normalization rules under the `remote-input-controller` capability, covering:
  1. **Modifiers & Lock Keys**: `Shift`, `Ctrl`, `Alt`, `Win`, `CapsLock`, `NumLock`, `ScrollLock`
  2. **Navigation & Arrow Keys**: `Left`, `Right`, `Up`, `Down`, `PageUp`, `PageDown`, `Home`, `End`
  3. **Whitespace & Editing Keys**: `Backspace`, `Tab`, `Enter`, `Escape`, `Space`, `Insert`, `Delete`
  4. **System Keys**: `PrintScreen`, `Pause`, `Menu`
  5. **Function Keys**: `F1`–`F12`
  6. **Media Keys**: `VolumeUp`, `VolumeDown`, `VolumeMute`, `MediaPlayPause`, `MediaStop`, `MediaNextTrack`, `MediaPrevTrack`

## Capabilities

### New Capabilities
- None

### Modified Capabilities
- `remote-input-controller`: Explicitly specify supported Windows special/named keys and normalization rules for `type: key` actions.

## Impact

- **Documentation & Spec (`remote-input-controller/spec.md`)**: Formalize the complete inventory and normalization rules for Windows special/named keys.
