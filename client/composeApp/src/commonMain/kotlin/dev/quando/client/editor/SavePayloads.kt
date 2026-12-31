package dev.quando.client.editor

import dev.quando.client.seams.HttpJsonResponse
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val STALE_REVISION_PROMPT =
    "Configuration changed on disk. Copy your edits and reload."

fun staleRevisionPrompt(response: HttpJsonResponse): String? =
    if (response.isConflict) STALE_REVISION_PROMPT else null

@Serializable
data class PutConfigPayload(
    val yaml: String,
    val revision: String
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
    val orientation: String? = null,
    val inverted: Boolean? = null,
    @SerialName("return_to_min")
    val returnToMin: Int? = null,
    val action: PatchActionChanges? = null
)

@Serializable
data class PatchActionChanges(
    val type: String? = null,
    val keys: List<String>? = null,
    val text: String? = null,
    @SerialName("min_hz")
    val minHz: Double? = null,
    @SerialName("max_hz")
    val maxHz: Double? = null,
)

@Serializable
data class PatchConfigPayload(
    val revision: String,
    val layout: String? = null,
    val row: Int? = null,
    val button: Int? = null,
    /**
     * Drop position for a move operation, mirroring the server's
     * `position` field (`web/js/grid.js`): `"left"`, `"right"`, `"top"`, or
     * `"bottom"`. Omitted for non-move patches.
     */
    val position: String? = null,
    @SerialName("target_row")
    val targetRow: Int? = null,
    @SerialName("target_button")
    val targetButton: Int? = null,
    val insert: String? = null,
    @SerialName("insert_row")
    val insertRow: String? = null,
    val delete: Boolean? = null,
    val changes: PatchConfigChanges? = null
)
