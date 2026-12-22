package dev.quando.client

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

fun main() = application {
    val initialSaved = WindowStatePersistence.load()
    val (initialPos, initialSize) = WindowStatePersistence.resolve(initialSaved)
    val windowState = rememberWindowState(
        position = initialPos,
        size = initialSize
    )

    LaunchedEffect(windowState.position, windowState.size) {
        val pos = windowState.position
        val x = (pos as? WindowPosition.Absolute)?.x?.value?.toInt()
        val y = (pos as? WindowPosition.Absolute)?.y?.value?.toInt()
        val width = windowState.size.width.value.toInt()
        val height = windowState.size.height.value.toInt()
        if (width > 0 && height > 0) {
            WindowStatePersistence.save(
                PersistedWindowState(
                    x = x,
                    y = y,
                    width = width,
                    height = height
                )
            )
        }
    }

    Window(
        onCloseRequest = ::exitApplication,
        title = "quando",
        state = windowState,
    ) {
        QuandoApp()
    }
}
