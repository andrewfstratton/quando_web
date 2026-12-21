package dev.quando.client.editor

import kotlinx.serialization.Serializable

@Serializable
data class ConfigsListResponse(
    val files: List<String> = emptyList(),
    val active: String = ""
)

@Serializable
data class SelectConfigPayload(
    val file: String
)

@Serializable
data class SaveAsConfigPayload(
    val filename: String,
    val yaml: String? = null
)

@Serializable
data class SaveAsConfigResponse(
    val file: String = "",
    val revision: String = "",
    val yaml: String? = null
)

@Serializable
data class CopyLayoutPayload(
    val file: String,
    val view: String,
    val orientation: String,
    val revision: String
)
