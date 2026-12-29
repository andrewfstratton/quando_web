package dev.quando.client.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Config(
    val touch: View = View(),
    val gamepad: View = View()
)

@Serializable
data class View(
    val landscape: Layout = Layout(),
    val portrait: Layout = Layout()
)

@Serializable
data class Layout(
    val rows: List<Row> = emptyList()
)

@Serializable
data class Row(
    val buttons: List<Button> = emptyList(),
    val weight: Double = 0.0
)

@Serializable
data class Button(
    val kind: String = "",
    val label: String = "",
    val color: String = "",
    @SerialName("gamepad_input")
    val gamepadInput: String? = null,
    val action: Action = Action(),
    val weight: Double = 0.0
)

@Serializable
data class Action(
    val type: String = "key",
    val keys: List<String> = emptyList(),
    val text: String = ""
)
