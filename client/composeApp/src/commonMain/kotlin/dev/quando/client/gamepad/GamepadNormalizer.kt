package dev.quando.client.gamepad

/**
 * Normalizes gamepad input snapshots and events across browser, desktop, and Android
 * to the 17 canonical button IDs with hysteresis, axis fallbacks, and frame diffing.
 */
class GamepadNormalizer {
    private val previousPressed = mutableMapOf<Int, Set<String>>()

    fun normalize(
        gamepadIndex: Int,
        mapping: String,
        gamepadId: String,
        buttonsPressed: List<Boolean>,
        buttonValues: List<Double>,
        axes: List<Double>
    ): Pair<Set<String>, Set<String>> {
        val pressedNow = mutableSetOf<String>()
        val prevSet = previousPressed[gamepadIndex] ?: emptySet()

        // Process standard button indices 0..16 with bounds guard
        for (i in 0..16) {
            if (i < buttonsPressed.size) {
                val pressed = buttonsPressed[i]
                val value = buttonValues.getOrNull(i) ?: if (pressed) 1.0 else 0.0
                val buttonName = STANDARD_GAMEPAD_BUTTONS.getOrNull(i) ?: continue

                // Hysteresis for analog triggers L2 (index 6) and R2 (index 7)
                if (i == 6 || i == 7) {
                    val wasPressed = prevSet.contains(buttonName)
                    val active = if (wasPressed) value > 0.35 || pressed else value >= 0.5 || pressed
                    if (active) {
                        pressedNow.add(buttonName)
                    }
                } else {
                    if (pressed || value >= 0.5) {
                        pressedNow.add(buttonName)
                    }
                }
            }
        }

        // Android / non-standard D-Pad axis fallback
        if ("Up" !in pressedNow && "Down" !in pressedNow && "Left" !in pressedNow && "Right" !in pressedNow) {
            for (axisIndex in axes.indices) {
                val axisVal = axes[axisIndex]
                if (axisVal < -0.5) {
                    if (axisIndex == 1 || axisIndex == 5 || axisIndex == 7 || axisIndex == 9) pressedNow.add("Up")
                    if (axisIndex == 0 || axisIndex == 4 || axisIndex == 6 || axisIndex == 8) pressedNow.add("Left")
                } else if (axisVal > 0.5) {
                    if (axisIndex == 1 || axisIndex == 5 || axisIndex == 7 || axisIndex == 9) pressedNow.add("Down")
                    if (axisIndex == 0 || axisIndex == 4 || axisIndex == 6 || axisIndex == 8) pressedNow.add("Right")
                }
            }
        }

        // Axis trigger fallback for L2/R2
        if ("L2" !in pressedNow && axes.size > 2) {
            val l2Axis = axes.getOrNull(2) ?: axes.getOrNull(4) ?: 0.0
            if (l2Axis > 0.5) pressedNow.add("L2")
        }
        if ("R2" !in pressedNow && axes.size > 3) {
            val r2Axis = axes.getOrNull(3) ?: axes.getOrNull(5) ?: 0.0
            if (r2Axis > 0.5) pressedNow.add("R2")
        }

        val pressedNowSet = pressedNow.toSet()
        previousPressed[gamepadIndex] = pressedNowSet

        val newlyPressed = pressedNowSet.subtract(prevSet)
        val newlyReleased = prevSet.subtract(pressedNowSet)

        return Pair(newlyPressed, newlyReleased)
    }

    fun clear(gamepadIndex: Int? = null) {
        if (gamepadIndex != null) {
            previousPressed.remove(gamepadIndex)
        } else {
            previousPressed.clear()
        }
    }

    companion object {
        fun normalizeNativeEvent(platform: String, code: Int): String? {
            return when (code) {
                0, 96 -> "A"
                1, 97 -> "B"
                2, 98 -> "X"
                3, 99 -> "Y"
                4, 100 -> "L1"
                5, 101 -> "R1"
                6, 102 -> "L2"
                7, 103 -> "R2"
                8, 108 -> "Select"
                9, 109 -> "Start"
                10, 104 -> "L3"
                11, 105 -> "R3"
                19, 1000 -> "Up"
                20, 1001 -> "Down"
                21, 1002 -> "Left"
                22, 1003 -> "Right"
                82, 110 -> "Home"
                else -> null
            }
        }
    }
}
