package dev.quando.client.control

import dev.quando.client.model.Action

/** Identifies a rendered control by its position in the active layout. */
data class ControlId(val layout: String, val row: Int, val button: Int)

/** Identifies a physical gamepad button, e.g. gamepad 0's first face button. */
data class GamepadButtonId(val gamepadIndex: Int, val buttonIndex: Int)

/** The slice of a rendered control the state machine needs. */
data class ControlDescriptor(
    val id: ControlId,
    val gamepadInput: String? = null,
    val action: Action = Action(),
)

/** Standard gamepad button names by button index (`web/js/grid.js`). */
val GAMEPAD_BUTTON_NAMES = listOf(
    "A / ✖", "B / ⬤", "X / ◼", "Y / ▲",
    "L1", "R1", "L2", "R2",
    "Select / Share", "Start / Options",
    "L3", "R3",
    "Up", "Down", "Left", "Right",
    "Home / PS"
)
//val GAMEPAD_BUTTON_NAMES = listOf(
//    "A", "B", "X", "Y", "L1", "R1", "L2", "R2", "Select",
//    "Start", "L3", "R3", "Up", "Down", "Left", "Right", "Home",
//)

/**
 * Maps a key to its modifier display name, or null when the key is not a
 * modifier. Ports `modifierName` (`web/js/grid.js`).
 */
internal fun modifierName(key: String): String? = when (key.trim().lowercase()) {
    "ctrl", "control" -> "Ctrl"
    "alt" -> "Alt"
    "shift" -> "Shift"
    "win", "meta", "cmd" -> "Win"
    else -> null
}
