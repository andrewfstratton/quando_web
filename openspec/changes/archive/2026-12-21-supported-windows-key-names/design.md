# Design: Explicitly Specify Supported Windows Special/Named Keys and Normalization Rules

## Context

See `proposal.md` for background. We need to formalize the inventory of supported Windows special/named keys and normalization rules for `type: key` actions in the configuration specification under the `remote-input-controller` capability.

## Goals / Non-Goals

**Goals:**
- Formally specify the 6 categories of Windows named keys (`Shift`, `Ctrl`, `Alt`, `Win`, `CapsLock`, `NumLock`, `ScrollLock`, arrow/navigation keys, editing keys, system keys, function keys `F1`–`F12`, and media keys).
- Define normalization rules (multi-character capitalization, single-character case preservation).

**Non-Goals:**
- Changes to input simulation backend code (existing robotgo/input implementations already support these standard key names).
