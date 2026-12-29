package dev.quando.client.model

import kotlinx.serialization.json.Json

/**
 * Decodes the `GET /api/config` response into a [Config].
 *
 * The Go server (`cmd/server/config_manager.go`) marshals `internal/controller.Config`,
 * which emits `null` for nil slices (`keys`, `rows`, `buttons`) and omits
 * defaulted fields. `coerceInputValues` applies the Kotlin defaults for those
 * null values, and `ignoreUnknownKeys` keeps future server additions from
 * breaking the client.
 */
object ConfigJson {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    /** Decodes [text] into a [Config]; throws on undecodable input. */
    fun decode(text: String): Config = json.decodeFromString(Config.serializer(), text)
}
