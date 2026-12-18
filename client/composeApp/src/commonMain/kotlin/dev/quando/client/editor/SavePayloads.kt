package dev.quando.client.editor

import dev.quando.client.model.Action
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PutConfigPayload(
    val yaml: String,
    val revision: Int
)

@Serializable
data class PatchConfigChanges(
    val kind: String? = null,
    val label: String? = null,
    val color: String? = null,
    @SerialName("gamepad_input")
    val gamepadInput: String? = null,
    val weight: Double? = null,
    @SerialName("row_weight")
    val rowWeight: Double? = null,
    val action: Action? = null
)

@Serializable
data class PatchConfigPayload(
    val revision: Int,
    val layout: String? = null,
    val row: Int? = null,
    val button: Int? = null,
    val position: Int? = null,
    val insert: String? = null,
    @SerialName("insert_row")
    val insertRow: String? = null,
    val delete: Boolean? = null,
    val changes: PatchConfigChanges? = null
)
