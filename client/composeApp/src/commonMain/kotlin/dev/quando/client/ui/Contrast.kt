package dev.quando.client.ui

import androidx.compose.ui.graphics.Color
import kotlin.math.pow

/**
 * Luminance threshold at which control-mode labels switch to dark text,
 * matching the legacy `needsDarkText` check in `web/js/grid.js`.
 */
internal const val DARK_TEXT_LUMINANCE_THRESHOLD = 0.60

/**
 * Rec. 709 luminance of [color] after sRGB linearization, mirroring the
 * legacy contrast computation (channels linearized, then weighted 0.2126 /
 * 0.7152 / 0.0722).
 */
internal fun luminance(color: Color): Double {
    fun linear(channel: Float): Double {
        val value = channel.toDouble()
        return if (value <= 0.04045) {
            value / 12.92
        } else {
            ((value + 0.055) / 1.055).pow(2.4)
        }
    }
    return 0.2126 * linear(color.red) +
        0.7152 * linear(color.green) +
        0.0722 * linear(color.blue)
}

/**
 * True when labels on [color] must use dark text: the legacy page applies
 * the `needs-dark-text` class (black text) once the effective background
 * luminance reaches [DARK_TEXT_LUMINANCE_THRESHOLD]; everything else keeps
 * white text.
 */
internal fun needsDarkText(color: Color): Boolean =
    luminance(color) >= DARK_TEXT_LUMINANCE_THRESHOLD

/**
 * The brightness multiplier of the legacy `.pressed` / `.toggle-on` styles
 * (`web/style.css`: `filter: brightness(1.2)`).
 */
internal const val ACTIVE_STATE_BRIGHTNESS: Float = 1.2f

/**
 * Brightens each channel of [color] by [ACTIVE_STATE_BRIGHTNESS], clamping
 * at white, matching the browser `brightness()` filter the legacy page
 * applies to a button's own background while it is pressed or toggled on.
 */
internal fun brightenedForActiveState(color: Color): Color = Color(
    red = (color.red * ACTIVE_STATE_BRIGHTNESS).coerceAtMost(1f),
    green = (color.green * ACTIVE_STATE_BRIGHTNESS).coerceAtMost(1f),
    blue = (color.blue * ACTIVE_STATE_BRIGHTNESS).coerceAtMost(1f),
    alpha = color.alpha,
)

/**
 * True when dark text applies while the button is pressed or toggled on:
 * the legacy page brightens only the button's own background before the
 * luminance check (`needsDarkText` with the active flag, which drives the
 * `needs-dark-text-active` class).
 */
internal fun needsDarkTextActive(color: Color): Boolean =
    luminance(brightenedForActiveState(color)) >= DARK_TEXT_LUMINANCE_THRESHOLD
