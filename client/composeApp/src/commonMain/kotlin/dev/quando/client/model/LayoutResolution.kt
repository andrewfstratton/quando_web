package dev.quando.client.model

/**
 * Resolves which orientation layout (portrait, landscape, or gamepad)
 * to use based on config orientation mode ("auto", "portrait", "landscape"),
 * detected device orientation ("portrait" or "landscape"), and whether gamepad layout is requested.
 */
fun resolveLayoutOrientation(
    config: Config,
    detectedOrientation: String = "landscape",
    forceGamepad: Boolean = false
): String {
    if (forceGamepad && config.gamepad != null) {
        return "gamepad"
    }
    when (config.orientation) {
        "portrait" -> {
            return if (config.portrait.rows.isNotEmpty()) "portrait"
            else if (config.landscape.rows.isNotEmpty()) "landscape"
            else "portrait"
        }
        "landscape" -> {
            return if (config.landscape.rows.isNotEmpty()) "landscape"
            else if (config.portrait.rows.isNotEmpty()) "portrait"
            else "landscape"
        }
        "auto" -> {
            val preferred = if (detectedOrientation == "portrait") "portrait" else "landscape"
            val fallback = if (preferred == "portrait") "landscape" else "portrait"
            val preferredLayout = if (preferred == "portrait") config.portrait else config.landscape
            val fallbackLayout = if (fallback == "portrait") config.portrait else config.landscape

            if (preferredLayout.rows.isNotEmpty()) return preferred
            if (fallbackLayout.rows.isNotEmpty()) return fallback
            return preferred
        }
        else -> {
            return if (config.landscape.rows.isNotEmpty()) "landscape"
            else if (config.portrait.rows.isNotEmpty()) "portrait"
            else "landscape"
        }
    }
}

fun resolveLayout(
    config: Config,
    detectedOrientation: String = "landscape",
    forceGamepad: Boolean = false
): Pair<String, Layout> {
    val orientationName = resolveLayoutOrientation(config, detectedOrientation, forceGamepad)
    val layout = when (orientationName) {
        "gamepad" -> config.gamepad ?: config.landscape
        "portrait" -> config.portrait
        else -> config.landscape
    }
    return Pair(orientationName, layout)
}
