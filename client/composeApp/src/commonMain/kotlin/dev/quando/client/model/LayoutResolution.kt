package dev.quando.client.model

/**
 * Resolves which orientation layout and view-qualified layout name ("touch.landscape",
 * "touch.portrait", "gamepad.landscape", "gamepad.portrait") to use based on the
 * current view ("touch" or "gamepad") and detected device orientation ("portrait" or "landscape").
 */
fun resolveLayout(
    config: Config,
    view: String = "touch",
    detectedOrientation: String = "landscape"
): Pair<String, Layout> {
    val viewObj = if (view == "gamepad") config.gamepad else config.touch
    val (orientationName, layout) = if (detectedOrientation == "portrait") {
        if (viewObj.portrait.rows.isNotEmpty()) "portrait" to viewObj.portrait
        else if (viewObj.landscape.rows.isNotEmpty()) "landscape" to viewObj.landscape
        else "portrait" to viewObj.portrait
    } else {
        if (viewObj.landscape.rows.isNotEmpty()) "landscape" to viewObj.landscape
        else if (viewObj.portrait.rows.isNotEmpty()) "portrait" to viewObj.portrait
        else "landscape" to viewObj.landscape
    }
    return Pair("$view.$orientationName", layout)
}
