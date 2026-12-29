package dev.quando.client.seams

import java.io.File
import java.util.prefs.Preferences

/**
 * Desktop actual for [AddressPersistence] using `java.util.prefs` for simple
 * key-value strings and local file storage for larger editor state payloads.
 */
actual class AddressPersistence actual constructor() {
    private val prefs = Preferences.userNodeForPackage(AddressPersistence::class.java)

    private val editorStateFile: File by lazy {
        val dir = File(System.getProperty("user.home"), ".quando")
        dir.mkdirs()
        File(dir, "editor_state.json")
    }

    actual fun getSavedAddress(defaultHost: String, defaultPort: Int): Pair<String, Int> {
        val host = prefs.get("host", defaultHost)
        val port = prefs.getInt("port", defaultPort)
        return Pair(host, port)
    }

    actual fun saveAddress(host: String, port: Int) {
        prefs.put("host", host)
        prefs.putInt("port", port)
        prefs.flush()
    }

    actual fun loadConnectionHistory(): String = prefs.get(KEY_HISTORY, "")

    actual fun saveConnectionHistory(text: String) {
        prefs.put(KEY_HISTORY, text)
        prefs.flush()
    }

    actual fun loadEditorState(): String {
        return try {
            if (editorStateFile.exists()) {
                editorStateFile.readText()
            } else {
                prefs.get(KEY_EDITOR_STATE, "")
            }
        } catch (_: Exception) {
            ""
        }
    }

    actual fun saveEditorState(text: String) {
        try {
            editorStateFile.writeText(text)
        } catch (_: Exception) {
            try {
                if (text.length < 8000) {
                    prefs.put(KEY_EDITOR_STATE, text)
                    prefs.flush()
                }
            } catch (_: Exception) {}
        }
    }

    private companion object {
        const val KEY_HISTORY = "history"
        const val KEY_EDITOR_STATE = "editor_state"
    }
}
