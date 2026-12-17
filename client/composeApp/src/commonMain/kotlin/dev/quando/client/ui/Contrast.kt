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
