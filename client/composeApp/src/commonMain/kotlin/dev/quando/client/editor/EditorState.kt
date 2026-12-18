package dev.quando.client.editor

import dev.quando.client.model.Button
import dev.quando.client.model.Config
import dev.quando.client.model.Row

sealed interface EditorSelection {
    data class ButtonSelection(val layout: String, val row: Int, val button: Int) : EditorSelection
    data class RowSelection(val layout: String, val row: Int) : EditorSelection
}

data class EditorState(
    val config: Config = Config(),
    val activeLayoutName: String = "landscape",
    val selection: EditorSelection? = null,
    val clipboardButton: Button? = null,
    val clipboardRow: Row? = null,
    val yaml: String = "",
    val revision: String = "",
    val file: String = ""
)
