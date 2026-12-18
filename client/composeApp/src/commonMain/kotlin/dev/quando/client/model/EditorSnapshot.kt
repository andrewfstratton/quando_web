package dev.quando.client.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class EditorSnapshot(
    val yaml: String = "",
    val revision: String = "",
    val file: String = "",
    val config: Config = Config()
)

object EditorSnapshotJson {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    fun decode(text: String): EditorSnapshot = json.decodeFromString(EditorSnapshot.serializer(), text)
}
