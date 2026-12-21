package dev.quando.client

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "quando",
        state = rememberWindowState(size = DpSize(800.dp, 480.dp)),
    ) {
        QuandoApp()
    }
}