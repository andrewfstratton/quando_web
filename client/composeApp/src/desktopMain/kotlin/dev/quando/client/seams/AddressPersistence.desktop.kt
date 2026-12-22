package dev.quando.client.seams

import java.util.prefs.Preferences

/**
 * Desktop actual for [AddressPersistence] using `java.util.prefs`.
 *
 * On Windows values are stored in the current user's registry hive; on other
 * platforms in an XML file under the user's home. Either way the configured
 * address survives an app restart.
 */
actual class AddressPersistence actual constructor() {
    private val prefs = Preferences.userNodeForPackage(AddressPersistence::class.java)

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

    actual fun loadEditorState(): String = prefs.get(KEY_EDITOR_STATE, "")

    actual fun saveEditorState(text: String) {
        prefs.put(KEY_EDITOR_STATE, text)
        prefs.flush()
    }

    private companion object {
        const val KEY_HISTORY = "history"
        const val KEY_EDITOR_STATE = "editor_state"
    }
}