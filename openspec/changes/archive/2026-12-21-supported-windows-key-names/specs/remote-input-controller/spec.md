# Spec Delta

## MODIFIED Requirements

### Requirement: Key naming and modifier payloads
Key names MUST use standard labels (such as "A", "Enter", "Escape"), not virtual-key codes. The system SHALL support and normalize explicit Windows special/named keys for `type: key` actions, categorized into:
1. **Modifiers & Lock Keys**: `Shift`, `Ctrl`, `Alt`, `Win`, `CapsLock`, `NumLock`, `ScrollLock`
2. **Navigation & Arrow Keys**: `Left`, `Right`, `Up`, `Down`, `PageUp`, `PageDown`, `Home`, `End`
3. **Whitespace & Editing Keys**: `Backspace`, `Tab`, `Enter`, `Escape`, `Space`, `Insert`, `Delete`
4. **System Keys**: `PrintScreen`, `Pause`, `Menu`
5. **Function Keys**: `F1`–`F12`
6. **Media Keys**: `VolumeUp`, `VolumeDown`, `VolumeMute`, `MediaPlayPause`, `MediaStop`, `MediaNextTrack`, `MediaPrevTrack`

Single-character text keys (including shifted characters) are handled separately and are out of scope. Multi-character key names automatically normalize to start with an uppercase character (e.g., `tab` becomes `Tab`), while single-character keys preserve case.

#### Scenario: Supporting explicit Windows named keys
- **WHEN** a configuration action specifies any of the supported Windows special/named keys across modifiers, navigation, editing, system, function, or media categories
- **THEN** the system normalizes and simulates the correct input event via the backend

#### Scenario: Modifier applies to subsequent keys
- **WHEN** a device holds a modifier such as `ctrl` and then presses another key
- **THEN** the server applies the modifier to that key press until the device explicitly releases the modifier
