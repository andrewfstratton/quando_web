package dev.quando.client.gamepad

/**
 * Standard 17-button gamepad mapping matching the legacy web client (`web/js/grid.js`).
 */
val STANDARD_GAMEPAD_BUTTONS = listOf(
    "A", "B", "X", "Y", "L1", "R1", "L2", "R2", "Select",
    "Start", "L3", "R3", "Up", "Down", "Left", "Right", "Home"
)

/**
 * Frozen array of the 17 canonical gamepad button IDs in standard order.
 */
val GAMEPAD_BUTTON_IDS = STANDARD_GAMEPAD_BUTTONS

/**
 * Resolves a gamepad input button name to its standard index (0..16), or -1 if not found.
 */
fun resolveGamepadButtonIndex(name: String): Int {
    return STANDARD_GAMEPAD_BUTTONS.indexOf(name)
}

/**
 * Resolves a standard button index (0..16) to its button name, or null if out of range.
 */
fun resolveGamepadButtonName(index: Int): String? {
    return STANDARD_GAMEPAD_BUTTONS.getOrNull(index)
}
